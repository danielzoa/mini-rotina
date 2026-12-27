// Teste do servidor e do app dos pais. Uso: node parents/test.mjs (requer miniflare@4 e playwright).
import { readFileSync, mkdirSync } from 'node:fs';
import { createRequire } from 'node:module';
import assert from 'node:assert/strict';
const require = createRequire((process.env.DEPS || process.cwd()) + '/');
const { Miniflare } = require('miniflare');
const { chromium } = createRequire(import.meta.url)('playwright');
const dir = new URL('.', import.meta.url), read = f => readFileSync(new URL(f, dir), 'utf8');
const art = process.env.ART || new URL('../showcase/', dir).pathname, shots = process.env.SHOTS || '/tmp/shots';
mkdirSync(shots, { recursive: true });

const mf = new Miniflare({ compatibilityDate: '2026-01-01', d1Databases: { DB: 'test' }, port: 8799,
  modules: [{ type: 'ESModule', path: 'worker.js', contents: read('worker.js') }, { type: 'Text', path: 'app.html', contents: read('app.html') }] });
const base = (await mf.ready).origin;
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
for (const t of ['families', 'tokens', 'alarms', 'events', 'codes']) assert.equal((await db.prepare(`SELECT COUNT(*) n FROM ${t}`).first()).n, ['families', 'tokens'].includes(t) ? 1 : 0, t);
console.log('API OK');

// --- Tela
const browser = await chromium.launch(), page = await browser.newPage({ viewport: { width: 390, height: 844 }, locale: 'pt-BR' }), errors = [];
page.on('pageerror', e => errors.push(e.message)); page.on('console', m => m.type() === 'error' && !/40[014]/.test(m.text()) && errors.push(m.text()));
await page.route('https://pet-hour-studio.pages.dev/*', r => r.fulfill({ path: art + new URL(r.request().url()).pathname.slice(1), headers: { 'access-control-allow-origin': '*' } }));
const shot = n => page.waitForTimeout(400).then(() => page.screenshot({ path: `${shots}/${n}.png`, fullPage: !n.startsWith('editor') }));
await page.goto(base); await shot('1-inicio');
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
const other = await (await browser.newContext()).newPage(); await other.goto(base); await other.click('#haveCode');
await other.fill('#code', await page.textContent('#parentCode')); await other.click('#join button'); await other.waitForSelector('#home:not([hidden])');
assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true, 'sem rolagem lateral');
assert.deepEqual(errors, []); console.log('Tela OK');
await browser.close(); await mf.dispose();
