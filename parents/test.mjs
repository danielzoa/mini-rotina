// Teste do servidor e do app dos pais. Uso: node parents/test.mjs (requer miniflare@4 e playwright).
import { readFileSync, mkdirSync } from 'node:fs';
import { createRequire } from 'node:module';
import { generateKeyPairSync, sign } from 'node:crypto';
import assert from 'node:assert/strict';
const require = createRequire((process.env.DEPS || process.cwd()) + '/');
const { Miniflare, Response: MfResponse } = require('miniflare');
const { chromium } = createRequire(import.meta.url)('playwright');
const dir = new URL('.', import.meta.url), read = f => readFileSync(new URL(f, dir), 'utf8');
const art = process.env.ART || new URL('../showcase/', dir).pathname, shots = process.env.SHOTS || '/tmp/shots';
mkdirSync(shots, { recursive: true });

// Google e Firebase falsos: chave própria para assinar tokens e uma lista de usuários de email.
const { publicKey, privateKey } = generateKeyPairSync('rsa', { modulusLength: 2048 });
const CLIENT = 'cliente-teste', users = { 'tok-ok': { email: 'Pai@x.com', emailVerified: true }, 'tok-novo': { email: 'novo@x.com', emailVerified: false } };
const b64 = data => Buffer.from(JSON.stringify(data)).toString('base64url');
const idToken = (claims, key = privateKey) => {
  const text = b64({ alg: 'RS256', kid: 'k1' }) + '.' + b64({ iss: 'https://accounts.google.com', aud: CLIENT, exp: Date.now() / 1000 + 600, email_verified: true, ...claims });
  return text + '.' + sign('RSA-SHA256', Buffer.from(text), key).toString('base64url');
};
const outside = async request => {
  if (request.url.includes('oauth2/v3/certs')) return MfResponse.json({ keys: [{ ...publicKey.export({ format: 'jwk' }), kid: 'k1' }] });
  if (request.url.includes(':lookup')) { const user = users[(await request.json()).idToken]; return user ? MfResponse.json({ users: [user] }) : MfResponse.json({}, { status: 400 }); }
  return new MfResponse('bloqueado', { status: 500 });
};
const mf = new Miniflare({ outboundService: outside, bindings: { GOOGLE_CLIENT_ID: CLIENT, FIREBASE_KEY: 'k' }, compatibilityDate: '2026-01-01', d1Databases: { DB: 'test' }, port: 8799,
  modules: [{ type: 'ESModule', path: 'worker.js', contents: read('worker.js') }, { type: 'ESModule', path: 'login.js', contents: read('login.js') }, { type: 'Text', path: 'app.html', contents: read('app.html') }] });
await mf.ready;
const base = 'http://localhost:8799';
const db = await mf.getD1Database('DB');
for (const sql of read('schema.sql').split(';')) if (sql.trim()) await db.prepare(sql).run();
const call = async (path, token, data, status = 200) => {
  const r = await fetch(base + '/api' + path, { method: data ? 'POST' : 'GET', headers: { authorization: 'Bearer ' + token }, body: data && JSON.stringify(data) });
  assert.equal(r.status, status, path + ' ' + r.status); return r.json();
};
const pad = n => String(n).padStart(2, '0'), d = new Date(), day = `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;

// --- API: isolamento, papéis e validação
const A = (await call('/family', '', { child: 'Lia' })).token, B = (await call('/family', '', { child: 'Téo' })).token;
await call('/state', '', undefined, 401); await call('/state', 'x', undefined, 401);
const alarm = { task: 'sleep', time: '20:00', days: 127 };
await call('/alarm', A, alarm);
for (const bad of [{ time: '25:00' }, { task: 'x' }, { task: 'custom', label: ' ' }, { days: 128 }, { days: 0 }]) await call('/alarm', A, { ...alarm, ...bad }, 400);
const id = (await call('/state?day=' + day, A)).alarms[0].id;
assert.equal((await call('/state', B)).alarms.length, 0);
await call('/alarm', B, { ...alarm, id }, 404); await call('/alarm/delete', B, { id });
assert.equal((await call('/state', A)).alarms.length, 1, 'outra família não apaga');
const { code } = await call('/code', A, { role: 'child' });
await call('/join', '', { code, role: 'parent' }, 404); // código da criança não dá acesso de responsável
const both = await Promise.all([1, 2].map(() => fetch(base + '/api/join', { method: 'POST', body: JSON.stringify({ code: code.toLowerCase(), role: 'child' }) })));
assert.deepEqual(both.map(r => r.status).sort(), [200, 404], 'código de uso único');
const C = (await both.find(r => r.ok).json()).token;
await call('/state', C, undefined, 401); await call('/alarm', C, alarm, 401); await call('/sync', A, {}, 401);
const done = { id: 'e1', alarm: id, task: 'sleep', kind: 'done', day, at: Date.now() };
const sync = await call('/sync', C, { events: [done, done, { id: 'x', task: 'zz', kind: 'done', day }] });
assert.equal(sync.child, 'Lia'); assert.equal(sync.alarms.length, 1);
await call('/sync', C, { events: [done] });
assert.equal((await call('/state?day=' + day, A)).events.length, 1, 'reenvio não duplica');
await call('/alarm', A, { ...alarm, id, active: false }); assert.equal((await call('/sync', C, {})).alarms.length, 0);
await call('/device/delete', A, {}); await call('/sync', C, {}, 401);
await call('/family/delete', A, {}); await call('/state', A, undefined, 401);
for (const t of ['families', 'tokens', 'alarms', 'events', 'codes', 'accounts']) assert.equal((await db.prepare(`SELECT COUNT(*) n FROM ${t}`).first()).n, ['families', 'tokens'].includes(t) ? 1 : 0, t);
console.log('API OK');

// --- Login com Google: só aceita token assinado, do nosso cliente, com o nonce e o state deste navegador
const google = async (change = {}, key, state) => {
  const start = await fetch(base + '/login/google', { redirect: 'manual' }), to = new URL(start.headers.get('location')).searchParams;
  const claims = { email: 'mae@x.com', nonce: to.get('nonce'), ...change };
  const r = await fetch(base + '/login/google', { method: 'POST', redirect: 'manual', headers: { cookie: start.headers.get('set-cookie').split(';')[0] },
    body: new URLSearchParams({ state: state || to.get('state'), id_token: idToken(claims, key) }) });
  const ticket = r.headers.getSetCookie().find(c => c.startsWith('__Host-ticket=')), hash = new URL(r.headers.get('location')).hash.slice(1);
  if (ticket) { assert.equal(hash, 'login', 'ticket fora do endereço'); assert.match(ticket, /HttpOnly; SameSite=Strict/); }
  return ticket ? ticket.split(';')[0] : hash;
};
const fake = generateKeyPairSync('rsa', { modulusLength: 2048 }).privateKey;
for (const bad of [[{ aud: 'outro' }], [{ iss: 'https://mal.com' }], [{ exp: 1 }], [{ nonce: 'x' }], [{ email_verified: false }], [{}, fake], [{}, undefined, 'x']])
  assert.equal(await google(...bad), 'login-erro');
const ticketOf = async (...a) => (await google(...a)).replace('__Host-ticket=', '');
let t = await ticketOf();
assert.equal((await call('/login/finish', '', { ticket: t })).needsFamily, true);
const M = (await call('/family', '', { child: 'Bia', ticket: t })).token;
await call('/family', '', { child: 'Bia', ticket: t }, 422); // ticket usado
const M2 = (await call('/login/finish', '', { ticket: await ticketOf() })).token; // outro celular, mesma família
assert.equal((await call('/state', M2)).child, 'Bia'); assert.deepEqual((await call('/state', M)).emails, ['mae@x.com']);
await call('/login/finish', B, { ticket: await ticketOf() }, 409); // não troca de família em silêncio
await call('/login/email', '', { idToken: 'tok-novo' }, 403); await call('/login/email', '', { idToken: 'ruim' }, 422);
const pai = (await call('/login/email', '', { idToken: 'tok-ok' })).ticket;
assert.equal((await call('/login/finish', B, { ticket: pai })).confirm, true);
assert.deepEqual((await call('/state', B)).emails, [], 'nada é ligado sem confirmação');
assert.equal((await call('/login/finish', B, { ticket: pai, link: true })).linked, true);
const invite = (await call('/code', B, { role: 'parent' })).code;
await call('/join', '', { code: invite, role: 'parent', ticket: 'vencido' }, 422);
await call('/join', '', { code: invite, role: 'parent', ticket: await ticketOf() }, 409); // email de outra família
await call('/join', '', { code: invite, role: 'parent', ticket: await ticketOf({ email: 'tia@x.com' }) }); // o convite sobreviveu aos dois erros
assert.deepEqual((await call('/state', B)).emails, ['pai@x.com', 'tia@x.com']); // família criada por código foi mantida
await call('/logout', M2, {}); await call('/state', M2, undefined, 401); await call('/state', M);
await call('/family/delete', M, {});
assert.equal((await call('/login/finish', '', { ticket: await ticketOf() })).needsFamily, true, 'apagar a família solta o email');
console.log('Login OK');

// --- Tela
const browser = await chromium.launch(), page = await browser.newPage({ viewport: { width: 390, height: 844 }, locale: 'pt-BR' }), errors = [];
page.on('pageerror', e => errors.push(e.message)); page.on('console', m => m.type() === 'error' && !/40[014]|422/.test(m.text()) && errors.push(m.text()));
await page.route('https://pet-hour-studio.pages.dev/*', r => r.fulfill({ path: art + new URL(r.request().url()).pathname.slice(1), headers: { 'access-control-allow-origin': '*' } }));
const shot = n => page.waitForTimeout(400).then(() => page.screenshot({ path: `${shots}/${n}.png`, fullPage: !n.startsWith('editor') }));
// O navegador não deixa interceptar o destino de um redirecionamento: troca a ida ao Google por um formulário que já volta.
await page.route('**/login/google', async r => {
  if (r.request().method() === 'POST') return r.continue();
  const start = await r.fetch({ maxRedirects: 0 }), q = new URL(start.headers().location).searchParams;
  r.fulfill({ contentType: 'text/html', headers: { 'set-cookie': start.headers()['set-cookie'] }, body: `<form method="post" action="${q.get('redirect_uri')}"><input name="state" value="${q.get('state')}"><input name="id_token" value="${idToken({ email: 'lia.mae@x.com', nonce: q.get('nonce') })}"></form><script>document.forms[0].submit()</script>` });
});
page.setDefaultTimeout(8000);
let verified = false;
await page.route('https://identitytoolkit.googleapis.com/**', r => r.fulfill({ headers: { 'access-control-allow-origin': '*', 'access-control-allow-headers': '*' }, json: r.request().url().includes('lookup') ? { users: [{ emailVerified: verified }] } : { idToken: 'tok-vo' } }));
await page.goto(base); await page.waitForSelector('#google'); await shot('1-inicio');
await page.click('#google'); await page.waitForSelector('#create'); assert.match(await page.textContent('#who'), /lia\.mae@x\.com/); await shot('1b-apelido');
await page.fill('#child', '<b>Lia</b>'); await page.click('#create button'); await page.waitForSelector('#home:not([hidden])');
assert.equal(await page.textContent('#name'), '<b>Lia</b>');
await page.click('#getCode'); await page.waitForSelector('#childCode:not([hidden])'); await shot('2-parear');
const kid = (await call('/join', '', { code: await page.textContent('#childCode'), role: 'child' })).token;
const add = async (task, time, label) => {
  await page.click('#add'); await page.click(`#tasks [value=${task}]`); if (label) await page.fill('#label', label);
  await page.fill('#time', time); if (label) await shot('editor');
  await page.click('#save'); await page.waitForSelector('#editor', { state: 'hidden' });
};
await add('teeth', '00:01'); await add('custom', '23:58', 'Dar comida para o cachorro'); await add('sleep', '23:59');
const alarms = (await call('/sync', kid, {})).alarms; assert.equal(alarms.length, 3);
await call('/sync', kid, { events: [{ id: 'a', alarm: alarms[0].id, task: 'teeth', kind: 'shown', day, at: Date.now() }, { id: 'b', alarm: alarms[0].id, task: 'teeth', kind: 'done', day, at: Date.now() }, { id: 'c', task: 'reading', kind: 'done', day, at: Date.now() }] });
await page.reload(); await page.waitForSelector('.done'); assert.equal(await page.locator('#today .done').count(), 2);
await shot('3-hoje');
await page.locator('#all .switch').first().click(); await page.waitForSelector('#all [aria-checked=false]');
await page.locator('#all .open').first().click(); await page.click('#remove'); await page.waitForFunction(() => document.querySelectorAll('#all li').length === 2);
await page.click('#family'); await page.click('#invite'); await page.waitForSelector('#parentCode:not([hidden])'); await shot('editor-familia');
const other = await (await browser.newContext()).newPage(); await other.goto(base); users['tok-vo'] = { email: 'vo@x.com', emailVerified: true };
await other.route('https://identitytoolkit.googleapis.com/**', r => r.fulfill({ headers: { 'access-control-allow-origin': '*', 'access-control-allow-headers': '*' }, json: r.request().url().includes('lookup') ? { users: [{ emailVerified: verified }] } : { idToken: 'tok-vo' } }));
await other.click('#useEmail'); await other.fill('#email', 'vo@x.com'); await other.fill('#password', 'senha-de-teste');
await other.click('#emailForm [value=in]'); await other.waitForFunction(() => document.querySelector('#welcomeError').textContent.includes('Enviamos')); await other.screenshot({ path: shots + '/1c-email.png' });
verified = true; await other.click('#emailForm [value=in]'); await other.waitForSelector('#haveCode');
await other.click('#haveCode');
await other.fill('#code', await page.textContent('#parentCode')); await other.click('#join button'); await other.waitForSelector('#home:not([hidden])');
// Família só por código: link de atacante não liga nada, e o login de verdade pede confirmação.
const solo = await (await browser.newContext()).newPage(); solo.setDefaultTimeout(8000);
const S = (await call('/family', '', { child: 'Ana' })).token, evil = await ticketOf({ email: 'mal@x.com' });
await solo.goto(base); await solo.evaluate(t => localStorage.setItem('token', t), S);
for (const hash of ['#login=' + evil, '#login']) {
  await solo.goto('about:blank'); await solo.goto(base + '/' + hash); await solo.waitForSelector('#home:not([hidden])'); await solo.waitForTimeout(400);
  assert.equal(await solo.evaluate(() => localStorage.token), S, 'login vencido não desconecta'); assert.deepEqual((await call('/state', S)).emails, []);
}
const [name, value] = (await google({ email: 'ana.pai@x.com' })).split('=');
await solo.context().addCookies([{ name, value, url: 'https://localhost:8799', secure: true, httpOnly: true, sameSite: 'Strict' }]);
await solo.goto('about:blank'); await solo.goto(base + '/#login'); await solo.waitForSelector('#linkBox:not([hidden])');
assert.match(await solo.textContent('#linkText'), /ana\.pai@x\.com/); assert.deepEqual((await call('/state', S)).emails, []); await solo.setViewportSize({ width: 390, height: 844 }); await solo.screenshot({ path: shots + '/1d-ligar.png', fullPage: true });
await solo.click('#linkYes'); await solo.waitForSelector('#home:not([hidden])'); assert.deepEqual((await call('/state', S)).emails, ['ana.pai@x.com']);
assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true, 'sem rolagem lateral');
assert.deepEqual(errors, []); assert.equal((await call('/state', await page.evaluate(() => localStorage.token))).emails.join(), 'lia.mae@x.com,vo@x.com'); console.log('Tela OK');
await browser.close(); await mf.dispose();
