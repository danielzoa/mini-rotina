// Teste do servidor e do app dos pais. Uso: node parents/test.mjs (requer miniflare@4 e playwright).
import { readFileSync, mkdirSync } from 'node:fs';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { generateKeyPairSync, sign } from 'node:crypto';
import assert from 'node:assert/strict';
const require = createRequire((process.env.DEPS || process.cwd()) + '/');
const { Miniflare, Response: MfResponse } = require('miniflare');
const { chromium } = require('playwright');
const dir = new URL('.', import.meta.url), read = f => readFileSync(new URL(f, dir), 'utf8');
const art = process.env.ART || fileURLToPath(new URL('../showcase/', dir)), shots = process.env.SHOTS || join(tmpdir(),'pet-hour-shots');
mkdirSync(shots, { recursive: true });

// Google e Firebase falsos: chave própria para assinar tokens e uma lista de usuários de email.
const { publicKey, privateKey } = generateKeyPairSync('rsa', { modulusLength: 2048 });
const CLIENT = 'cliente-teste', users = { 'tok-ok': { email: 'Pai@x.com', emailVerified: true }, 'tok-novo': { email: 'novo@x.com', emailVerified: false } };
const b64 = data => Buffer.from(JSON.stringify(data)).toString('base64url');
const idToken = (claims, key = privateKey) => {
  const text = b64({ alg: 'RS256', kid: 'k1' }) + '.' + b64({ iss: 'https://accounts.google.com', aud: CLIENT, exp: Date.now() / 1000 + 600, email_verified: true, ...claims });
  return text + '.' + sign('RSA-SHA256', Buffer.from(text), key).toString('base64url');
};
const deliveries = [];
const outside = async request => {
  if (request.url==='https://oauth2.googleapis.com/token') {
    const requestBody=await request.text();
    assert.match(requestBody,/assertion=/);
    return MfResponse.json({access_token:'test-only',expires_in:3600});
  }
  if (request.url==='https://fcm.googleapis.com/v1/projects/test/messages:send') {
    assert.equal(request.headers.get('authorization'),'Bearer test-only');
    deliveries.push((await request.json()).message);
    return MfResponse.json({name:'test'});
  }
  if (request.url.includes('oauth2/v3/certs')) return MfResponse.json({ keys: [{ ...publicKey.export({ format: 'jwk' }), kid: 'k1' }] });
  if (request.url.includes(':lookup')) { const user = users[(await request.json()).idToken]; return user ? MfResponse.json({ users: [user] }) : MfResponse.json({}, { status: 400 }); }
  return new MfResponse('bloqueado', { status: 500 });
};
const mf = new Miniflare({ host: '127.0.0.1', outboundService: outside, bindings: { GOOGLE_CLIENT_ID: CLIENT, FIREBASE_KEY: 'k',
    ...(process.argv.includes('--serve') ? {} : {FCM_CREDENTIALS:JSON.stringify({client_email:'test@example.com',project_id:'test',private_key:privateKey.export({format:'pem',type:'pkcs8'})})}) }, compatibilityDate: '2026-01-01', d1Databases: { DB: 'test' }, port: 8799,
  modules: [{ type: 'ESModule', path: 'worker.js', contents: read('worker.js') }, { type: 'ESModule', path: 'login.js', contents: read('login.js') }, { type: 'ESModule', path: 'push.js', contents: read('push.js') }, { type: 'Text', path: 'app.html', contents: read('app.html') }] });
await mf.ready;
const base = 'http://localhost:8799';
const db = await mf.getD1Database('DB');
for (const sql of read('schema.sql').split(';')) if (sql.trim()) await db.prepare(sql).run();
// O emulador alcança este servidor com adb reverse. Não usa dados de produção.
if (process.argv.includes('--serve')) {
  console.log('Pet Hour local em http://127.0.0.1:8799. Encerre com Ctrl+C.');
  process.once('SIGINT', async () => { await mf.dispose(); process.exit(0); });
  await new Promise(() => {});
}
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
const unlock = (await call('/settings/code', A, {})).code;
await call('/settings/code', C, {}, 401);
await call('/child/settings', C, {code:'WRONG'}, 404);
await call('/child/settings', C, {code:unlock});
await call('/child/settings', C, {code:unlock}, 404);
const expiredUnlock = (await call('/settings/code', A, {})).code;
await db.prepare('UPDATE settings_codes SET expires=0 WHERE code=?').bind(expiredUnlock).run();
await call('/child/settings', C, {code:expiredUnlock}, 404);
await call('/push', C, {registration:'test-registration-for-push'}, 401);
await call('/child/push', C, {registration:'test-registration-for-push'});
assert.equal((await db.prepare('SELECT COUNT(*) n FROM push_devices').first()).n,1);
const done = { id: 'e1', alarm: id, task: 'sleep', kind: 'done', day, at: Date.now() };
const sync = await call('/sync', C, { events: [done, done, { id: 'x', task: 'zz', kind: 'done', day }] });
assert.equal(sync.child, 'Lia'); assert.equal(sync.alarms.length, 1);
await call('/sync', C, { events: [done] });
assert.equal((await call('/state?day=' + day, A)).events.length, 1, 'reenvio não duplica');
await call('/alarm', A, { ...alarm, id, active: false }); assert.equal((await call('/sync', C, {})).alarms.length, 0);
await call('/device/delete', A, {}); await call('/sync', C, {}, 401);
assert.equal((await db.prepare('SELECT COUNT(*) n FROM push_devices').first()).n,0);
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
// Remoção: só o criador, derruba acessos e convites, e não atinge o próprio criador
const T = (await call('/login/finish', '', { ticket: await ticketOf({ email: 'tia@x.com' }) })).token, B2 = (await call('/join', '', { code: (await call('/code', B, { role: 'parent' })).code, role: 'parent' })).token;
await call('/push', T, { registration: 'navegador-da-tia-registrado' });
await call('/parent/remove', T, { id: 'pai@x.com' }, 403); await call('/family/delete', T, {}, 403);
assert.equal((await call('/state', T)).owner, false); assert.equal((await call('/state', B)).owner, true);
await call('/parent/remove', B, { id: 'pai@x.com' }, 400); await call('/parent/remove', M, { id: 'tia@x.com' }, 404);
const back = (await call('/code', T, { role: 'parent' })).code;
await call('/parent/remove', B, { id: 'tia@x.com' });
await call('/state', T, undefined, 401); await call('/join', '', { code: back, role: 'parent' }, 404);
assert.equal((await call('/login/finish', '', { ticket: await ticketOf({ email: 'tia@x.com' }) })).needsFamily, true, 'email removido não volta');
assert.equal((await db.prepare("SELECT COUNT(*) n FROM push_devices WHERE registration='navegador-da-tia-registrado'").first()).n, 0);
const byCode = (await call('/state', B)).people.find(p => !p.email); await call('/state', B2);
await call('/parent/remove', B, { id: byCode.id }); await call('/state', B2, undefined, 401);
const PB = (await call('/login/finish', '', { ticket: (await call('/login/email', '', { idToken: 'tok-ok' })).ticket })).token;
assert.equal((await call('/state', PB)).owner, true, 'o criador recupera o poder entrando com o email');
await call('/logout', M2, {}); await call('/state', M2, undefined, 401); await call('/state', M);
await call('/family/delete', M, {});
assert.equal((await call('/login/finish', '', { ticket: await ticketOf() })).needsFamily, true, 'apagar a família solta o email');
console.log('Login OK');

// --- Tela
const browser = await chromium.launch();
try {
const page = await browser.newPage({ viewport: { width: 390, height: 844 }, locale: 'pt-BR' }), errors = [];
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
await page.evaluate(() => load(true)); await page.waitForFunction(() => document.querySelectorAll('#people li').length === 2);
assert.equal(await other.evaluate(() => document.querySelectorAll('#people button').length), 0, 'convidado não vê Remover'); assert.equal(await other.evaluate(() => document.querySelector('#wipe').hidden), true);
await shot('editor-responsaveis');
assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true, 'sem rolagem lateral');
assert.deepEqual(errors, []); assert.equal((await call('/state', await page.evaluate(() => localStorage.token))).emails.join(), 'lia.mae@x.com,vo@x.com');
await page.click('#people button'); await page.click('#people button'); await page.waitForFunction(() => document.querySelectorAll('#people li').length === 1);
await other.evaluate(() => load(true)); await other.waitForSelector('#welcome:not([hidden])'); console.log('Tela OK');
// O painel não pode confundir contato, entrega e conclusão.
{
  const parent = (await call('/family', '', { child: 'Lia',ticket:await ticketOf({email:'lia.test@example.com'}) })).token;
  await call('/push',parent,{registration:'web-browser-registration'});
  const alarm = { task: 'reading', time: '20:00', days: 127 };
  await call('/alarm', parent, alarm);
  const id = (await call('/state', parent)).alarms[0].id;
  const { code } = await call('/code', parent, { role: 'child' });
  const kid = (await call('/join', '', { role: 'child', code })).token;
  const tab = await browser.newPage({ locale: 'pt-BR' });
  try {
    // O relógio do navegador fica no mesmo dia dos eventos.
    const noon = new Date();
    noon.setHours(12, 0, 0, 0);
    await tab.clock.setFixedTime(noon);
    await tab.route('https://pet-hour-studio.pages.dev/*',r=>r.fulfill({path:art+new URL(r.request().url()).pathname.slice(1),headers:{'access-control-allow-origin':'*'}}));
    await tab.addInitScript(t => localStorage.setItem('token', t), parent);
    await tab.goto(base);
    await tab.waitForSelector('#today li', { timeout: 8000 });
    const today = () => tab.innerText('#today');
    const refresh = () => tab.evaluate(() => load(true));
    const first = await today();
    await tab.context().setOffline(true);
    await tab.clock.setFixedTime(new Date(+noon + 45 * 60000));
    await refresh();
    const offline = await tab.innerText('#home');
    await tab.context().setOffline(false);
    const event = { id: 'avulsa', task: 'reading', kind: 'done', day, at: +noon - 3 * 3600000 };
    await call('/sync', kid, { events: [event] });
    await refresh();
    const morning = await today();
    await call('/sync', kid, { events: [{ ...event, id: 'vinculada', alarm: id, at: +noon }] });
    await call('/alarm', parent, { ...alarm, id, task: 'sleep', time: '21:30' });
    await refresh();
    const evening = await today();
    const results = {
      P1: /aguardando|sem confirmação|pendente/i.test(first) && !/vai avisar/i.test(first),
      P2: /sem conexão|desatualizad|não foi possível atualizar/i.test(offline) && !/conectado agora/i.test(offline),
      P3: /por conta própria/i.test(morning) && (morning.match(/Leitura/g) || []).length === 2,
      P4: /Dormir/.test(evening) && !/Dormir\s+Feito/i.test(evening) && /Leitura\s+Feito às 12:00/i.test(evening)
    };
    console.log('Painel', results);
    assert.deepEqual(results, { P1: true, P2: true, P3: true, P4: true });

    // Dois responsáveis. Pausar numa tela desatualizada não desfaz a edição do outro.
    const invite = await call('/code',parent,{role:'parent'});
    const otherParent = (await call('/join','',{role:'parent',code:invite.code})).token;
    const stale = (await call('/state',parent)).alarms[0];
    await call('/alarm',otherParent,{...stale,time:'22:00'});
    await tab.click('#all .switch');
    await tab.waitForSelector('#all [aria-checked=false]');
    const paused = (await call('/state',parent)).alarms[0];
    assert.equal(paused.time,'22:00');
    assert.equal(paused.active,0);
    await call('/alarm',parent,stale,409);
    await call('/alarm/delete',parent,stale,409);
    await tab.click('#all .open');
    await tab.fill('#time','22:30');
    await tab.click('#save');
    await tab.waitForSelector('#editor',{state:'hidden'});
    assert.equal((await call('/state',parent)).alarms[0].active,0);
    await call('/alarm',parent,{task:'school',time:'08:00',date:'2025-10-10',days:0});
    await refresh();
    assert.match(await tab.innerText('#all'),/Encerrado/);
    assert.equal(await tab.locator('#all .switch').first().isDisabled(),true);
    console.log('P5/P6 OK');

    // O aparelho declara o que realmente conseguiu agendar.
    await call('/alarm/toggle',parent,{id,active:true});
    const live=(await call('/state',parent)).alarms.find(a=>a.id===id);
    const settings={chat:true,notify:false,zone:Intl.DateTimeFormat().resolvedOptions().timeZone,
      receipts:[{id,revision:live.updated,status:'scheduled'}]};
    const {pairing}=await call('/sync',kid,settings);
    await call('/child/push',kid,{registration:'android-phone-registration'});
    await refresh();
    assert.match(await today(),/Avisos bloqueados/);
    settings.notify=true;
    await call('/sync',kid,settings);
    await refresh();
    assert.match(await today(),/Agendado no celular/);
    const tied={...event,id:'linked-start',task:'sleep',alarm:id,revision:live.updated,occurrence:day,kind:'started'};
    await call('/sync',kid,{...settings,events:[tied]});
    await refresh();
    assert.match(await today(),/Iniciou/);
    await call('/sync',kid,{...settings,events:[{...tied,id:'linked-done',kind:'done'}]});
    await refresh();
    assert.match(await today(),/Confirmou/);
    await tab.click('#historyBox summary');
    await tab.fill('#historyDay',day);
    await tab.dispatchEvent('#historyDay','change');
    await tab.waitForFunction(()=>document.querySelector('#historyList').textContent.includes('Confirmou'));
    assert.match(await tab.innerText('#historyList'),/Iniciou/);
    await tab.click('#historyBox summary');

    await tab.click('#compose summary');
    await tab.locator('#phrases button').first().click();
    await tab.waitForFunction(()=>document.querySelector('#messages').textContent.includes('Tudo bem?'));
    const inbox=await call('/sync',kid,settings);
    assert.equal(inbox.messages[0].phrase,'check');
    await call('/sync',kid,{...settings,received:[inbox.messages[0].id]});
    await refresh();
    assert.match(await tab.innerText('#messages'),/recebido pelo celular/);
    const reply={id:'child-test-message',phrase:'help',pairing};
    await call('/child/message',kid,{...reply,phrase:'texto livre'},400);
    await call('/child/message',kid,{...reply,pairing:'different'},409);
    await call('/child/message',kid,reply);
    await call('/child/message',kid,reply);
    await refresh();
    assert.match(await tab.innerText('#requestText'),/Preciso de ajuda/);
    assert.equal((await call('/state',otherParent)).messages.length,2);
    for(let tries=0;tries<20&&deliveries.length<2;tries++)await new Promise(resolve=>setTimeout(resolve,100));
    assert.equal(deliveries.length,2);
    assert.deepEqual(deliveries[0].data,{petHour:'family'});
    assert.equal(deliveries[0].token,'android-phone-registration');
    assert.equal(deliveries[1].token,'web-browser-registration');
    assert.equal(JSON.stringify(deliveries).includes('Preciso de ajuda'),false);
    await tab.setViewportSize({width:360,height:800});
    assert.equal(await tab.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true);
    await tab.waitForSelector('#toast',{state:'hidden',timeout:6000});
    await tab.clock.setFixedTime(new Date());
    await refresh();
    await tab.evaluate(()=>window.scrollTo(0,0));
    await tab.screenshot({path:shots+'/recados.png'});
    await tab.click('#respond');
    await tab.waitForSelector('#callRequest',{state:'hidden',timeout:5000});
    const copy=(await call('/state',otherParent)).messages[0];
    assert.equal(copy.phrase,'calling');
    assert.equal(copy.mine,0);
    assert.equal((await call('/state',parent)).messages[0].mine,1);
    assert.equal((await call('/sync',kid,settings)).messages[0].phrase,'calling');
    // Cem registros offline e uma repetição do lote não duplicam o histórico.
    const backlog=Array.from({length:100},(_,i)=>({...tied,id:'queued-'+i}));
    const previousCount=(await call('/state?day='+day,parent)).events.length;
    for(let n=0;n<2;n++)await call('/sync',kid,{...settings,events:backlog});
    assert.equal((await call('/state?day='+day,parent)).events.length,previousCount+100);
    // Horário da criança pode pertencer a outro dia em relação ao navegador.
    const across=await tab.evaluate(()=>dayKey(childClock(Date.UTC(2026,11,27,23,55),'Asia/Tokyo')));
    assert.equal(across,'2026-12-28');
    await db.prepare('UPDATE messages SET expires=? WHERE id=?').bind(Date.now()-1,reply.id).run();
    assert.equal((await call('/state',parent)).messages.some(m=>m.id===reply.id),false);
    await call('/child/disconnect',kid,{});
    assert.equal((await call('/state',parent)).device,null);
    assert.equal((await call('/state',parent)).messages.length,0);
    await call('/message',parent,{...reply,phrase:'check'},409);
    const replacement=(await call('/code',parent,{role:'child'})).code;
    const nextKid=(await call('/join','',{role:'child',code:replacement})).token;
    const nextSync=await call('/sync',nextKid,settings);
    assert.notEqual(nextSync.pairing,pairing);
    assert.equal(nextSync.messages.length,0);
    await call('/child/disconnect',kid,{},401);
    await call('/message',parent,{...reply,phrase:'check'},409);
    assert.ok((await call('/state',parent)).device);
    console.log('Lote offline, fuso, validade e troca do aparelho OK');
    console.log('Agenda, permissões, recados e desconexão OK');

    // Envelhece só a família isolada. A consulta filtra antes mesmo da limpeza.
    const family=(await db.prepare('SELECT family FROM alarms WHERE id=?').bind(id).first()).family;
    await db.prepare('UPDATE events SET at=? WHERE family=?').bind(Date.now()-35*864e5,family).run();
    assert.equal((await call('/state?day='+day,parent)).events.length,0);
    await (await mf.getWorker()).scheduled({cron:'17 * * * *'});
    assert.equal((await db.prepare('SELECT COUNT(*) n FROM events WHERE family=?').bind(family).first()).n,0);
    assert.equal((await call('/state',parent)).alarms.length,2);
    console.log('P7 OK');
  } finally {
    await tab.close();
    await call('/family/delete', parent, {});
  }
}
} finally { await browser.close(); await mf.dispose(); }
