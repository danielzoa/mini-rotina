// Pet Hour Parents: serve o app dos pais e guarda alarmes e tarefas feitas de cada família.
// O responsável entra com Google ou email; cada celular recebe um token. O da criança entra só com um código curto.
import page from './app.html';
import { createLogin } from './login.js';

const TASKS = ['teeth', 'school', 'room', 'homework', 'reading', 'sleep', 'custom'];
const ALPHABET = 'ABCDEFGHJKMNPQRSTUVWXYZ23456789'; // 31 símbolos, sem 0/O nem 1/I/L
const CODE_MINUTES = 30;
const KEEP_DAYS = 30;

class Fail extends Error { constructor(status, message) { super(message); this.status = status; } }
const json = (data, status = 200) => Response.json(data, { status, headers: { 'cache-control': 'no-store' } });
const hex = bytes => [...new Uint8Array(bytes)].map(b => b.toString(16).padStart(2, '0')).join('');
const secret = () => hex(crypto.getRandomValues(new Uint8Array(32)));
const digest = async text => hex(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text)));
const text = (value, max) => String(value ?? '').replace(/\s+/g, ' ').trim().slice(0, max);

const login = createLogin({ secret, digest, Fail });

function newCode() {
  let code = '';
  while (code.length < 8) {
    const byte = crypto.getRandomValues(new Uint8Array(1))[0];
    if (byte < 248) code += ALPHABET[byte % 31]; // descarta o resto para não viciar o sorteio
  }
  return code;
}

async function body(request) {
  const raw = await request.text();
  if (raw.length > 60000) throw new Fail(413, 'Pedido grande demais.');
  let data;
  try { data = JSON.parse(raw || '{}'); } catch { throw new Fail(400, 'Pedido inválido.'); }
  if (!data || typeof data !== 'object') throw new Fail(400, 'Pedido inválido.');
  return data;
}

async function addToken(db, family, role) {
  const token = secret();
  await db.prepare('INSERT INTO tokens VALUES (?,?,?,?)').bind(await digest(token), family, role, Date.now()).run();
  return token;
}

// Liga o email à família para o responsável recuperar tudo em outro celular.
async function linkAccount(db, ticket, family) {
  const email = await login.emailOf(db, ticket, true);
  const row = await db.prepare('INSERT INTO accounts VALUES (?,?) ON CONFLICT(email) DO UPDATE SET email=email RETURNING family').bind(email, family).first();
  if (row.family !== family) throw new Fail(409, 'Esse email já está em outra família.');
}

// Família em que o email já entra, se houver.
const familyOf = async (db, email) => (await db.prepare('SELECT family FROM accounts WHERE email=?').bind(email).first())?.family;

async function session(request, db, role) {
  const token = (request.headers.get('authorization') || '').replace(/^Bearer /, '');
  const hash = await digest(token);
  const row = token && await db.prepare('SELECT family, role FROM tokens WHERE hash=?').bind(hash).first();
  if (!row || row.role !== role) throw new Fail(401, 'Este celular não está conectado.');
  await db.prepare('UPDATE tokens SET seen=? WHERE hash=?').bind(Date.now(), hash).run();
  return row.family;
}

const listAlarms = async (db, family) =>
  (await db.prepare('SELECT id,task,label,time,days,date,active,updated FROM alarms WHERE family=? ORDER BY time').bind(family).all()).results;

function checkAlarm(data) {
  const alarm = {
    task: data.task, label: text(data.label, 40), time: data.time,
    days: Number(data.days), date: data.date || null, active: data.active === false ? 0 : 1,
  };
  if (!TASKS.includes(alarm.task)) throw new Fail(400, 'Escolha uma tarefa.');
  if (alarm.task === 'custom' && !alarm.label) throw new Fail(400, 'Escreva o nome da tarefa.');
  if (!/^([01]\d|2[0-3]):[0-5]\d$/.test(alarm.time)) throw new Fail(400, 'Escolha um horário.');
  if (!Number.isInteger(alarm.days) || alarm.days < 0 || alarm.days > 127) throw new Fail(400, 'Dias inválidos.');
  if (alarm.days) alarm.date = null;
  else if (!/^\d{4}-\d\d-\d\d$/.test(alarm.date || '')) throw new Fail(400, 'Escolha o dia do alarme.');
  return alarm;
}

async function api(request, env, url) {
  const db = env.DB;
  const route = `${request.method} ${url.pathname.slice(4)}`;

  if (['POST /family', 'POST /join', 'POST /login/email'].includes(route)) {
    const ip = request.headers.get('cf-connecting-ip') || 'local';
    if (env.LIMIT && !(await env.LIMIT.limit({ key: ip })).success) throw new Fail(429, 'Muitas tentativas. Espere um minuto.');
  }
  if (route === 'POST /family') {
    const data = await body(request);
    const child = text(data.child, 24);
    if (!child) throw new Fail(400, 'Escreva um apelido.');
    const id = crypto.randomUUID();
    if (data.ticket) await linkAccount(db, data.ticket, id);
    await db.prepare('INSERT INTO families VALUES (?,?,?)').bind(id, child, Date.now()).run();
    return json({ token: await addToken(db, id, 'parent') });
  }
  if (route === 'POST /join') {
    const data = await body(request);
    const code = text(data.code, 20).toUpperCase().replace(/[^A-Z0-9]/g, '');
    const role = data.role === 'child' ? 'child' : 'parent';
    if (role === 'parent' && data.ticket) { // confere o login antes de gastar o código
      const email = await login.emailOf(db, data.ticket), used = await familyOf(db, email);
      const target = await db.prepare('SELECT family FROM codes WHERE code=? AND role=? AND expires>?').bind(code, role, Date.now()).first();
      if (target && used && used !== target.family) throw new Fail(409, 'Esse email já está em outra família.');
    }
    // DELETE ... RETURNING garante uso único mesmo com dois pedidos ao mesmo tempo.
    const row = await db.prepare('DELETE FROM codes WHERE code=? AND role=? AND expires>? RETURNING family').bind(code, role, Date.now()).first();
    if (!row) throw new Fail(404, 'Código errado ou vencido. Peça outro.');
    if (role === 'parent' && data.ticket) await linkAccount(db, data.ticket, row.family);
    if (role === 'child') await db.prepare("DELETE FROM tokens WHERE family=? AND role='child'").bind(row.family).run();
    return json({ token: await addToken(db, row.family, role) });
  }

  if (route === 'POST /login/email') return json({ ticket: await login.emailTicket(env, text((await body(request)).idToken, 4000)) });
  if (route === 'POST /login/finish') {
    const data = await body(request);
    const ticket = data.ticket || login.googleTicket(request);
    const email = await login.emailOf(db, ticket), account = await familyOf(db, email);
    const reply = answer => { const r = json(answer); r.headers.append('set-cookie', login.dropGoogleTicket); return r; };
    // Quem já usava só por código mantém a família, mas só ligamos o email depois de a pessoa confirmar na tela.
    const current = request.headers.get('authorization') ? await session(request, db, 'parent').catch(() => null) : null;
    if (current) {
      if (account && account !== current) throw new Fail(409, 'Esse email já está em outra família.');
      if (!account && data.link !== true) return reply({ email, ticket, confirm: true });
      await linkAccount(db, ticket, current);
      return reply({ linked: true });
    }
    if (!account) return reply({ email, ticket, needsFamily: true });
    await login.emailOf(db, ticket, true);
    return reply({ token: await addToken(db, account, 'parent') });
  }

  if (route === 'POST /sync') { // celular da criança
    const family = await session(request, db, 'child');
    const data = await body(request);
    const events = Array.isArray(data.events) ? data.events.slice(0, 100) : [];
    const insert = db.prepare('INSERT OR IGNORE INTO events (id,family,alarm,task,label,kind,day,at) VALUES (?,?,?,?,?,?,?,?)');
    const writes = events
      .filter(e => e && TASKS.includes(e.task) && ['shown', 'done'].includes(e.kind) && /^\d{4}-\d\d-\d\d$/.test(e.day) && e.id)
      .map(e => insert.bind(text(e.id, 60), family, e.alarm ? text(e.alarm, 60) : null, e.task, text(e.label, 40), e.kind, e.day, Number(e.at) || Date.now()));
    writes.push(db.prepare('DELETE FROM events WHERE family=? AND at<?').bind(family, Date.now() - KEEP_DAYS * 864e5));
    await db.batch(writes);
    const { child } = await db.prepare('SELECT child FROM families WHERE id=?').bind(family).first();
    return json({ child, alarms: (await listAlarms(db, family)).filter(a => a.active) });
  }

  const family = await session(request, db, 'parent');
  if (route === 'GET /state') {
    const day = url.searchParams.get('day') || '';
    const { child } = await db.prepare('SELECT child FROM families WHERE id=?').bind(family).first();
    const device = await db.prepare("SELECT seen FROM tokens WHERE family=? AND role='child'").bind(family).first();
    const events = (await db.prepare('SELECT alarm,task,label,kind,at FROM events WHERE family=? AND day=? ORDER BY at').bind(family, day).all()).results;
    const emails = (await db.prepare('SELECT email FROM accounts WHERE family=? ORDER BY email').bind(family).all()).results.map(r => r.email);
    return json({ child, device, events, emails, alarms: await listAlarms(db, family), now: Date.now() });
  }
  if (route === 'POST /alarm') {
    const data = await body(request);
    const a = checkAlarm(data);
    if (data.id) {
      const done = await db.prepare('UPDATE alarms SET task=?,label=?,time=?,days=?,date=?,active=?,updated=? WHERE id=? AND family=?')
        .bind(a.task, a.label, a.time, a.days, a.date, a.active, Date.now(), text(data.id, 60), family).run();
      if (!done.meta.changes) throw new Fail(404, 'Esse alarme já foi apagado.');
    } else {
      const { total } = await db.prepare('SELECT COUNT(*) total FROM alarms WHERE family=?').bind(family).first();
      if (total >= 40) throw new Fail(400, 'Limite de 40 alarmes. Apague algum antes.');
      await db.prepare('INSERT INTO alarms (id,family,task,label,time,days,date,active,updated) VALUES (?,?,?,?,?,?,?,?,?)')
        .bind(crypto.randomUUID(), family, a.task, a.label, a.time, a.days, a.date, a.active, Date.now()).run();
    }
    return json({ ok: true });
  }
  if (route === 'POST /alarm/delete') {
    await db.prepare('DELETE FROM alarms WHERE id=? AND family=?').bind(text((await body(request)).id, 60), family).run();
    return json({ ok: true });
  }
  if (route === 'POST /code') {
    const role = (await body(request)).role === 'child' ? 'child' : 'parent';
    const code = newCode();
    await db.batch([
      db.prepare('DELETE FROM codes WHERE expires<? OR (family=? AND role=?)').bind(Date.now(), family, role),
      db.prepare('INSERT INTO codes VALUES (?,?,?,?)').bind(code, family, role, Date.now() + CODE_MINUTES * 6e4),
    ]);
    return json({ code, minutes: CODE_MINUTES });
  }
  if (route === 'POST /device/delete') {
    await db.prepare("DELETE FROM tokens WHERE family=? AND role='child'").bind(family).run();
    return json({ ok: true });
  }
  if (route === 'POST /logout') {
    await db.prepare('DELETE FROM tokens WHERE hash=?').bind(await digest(request.headers.get('authorization').slice(7))).run();
    return json({ ok: true });
  }
  if (route === 'POST /family/delete') {
    await db.batch([...['tokens', 'codes', 'alarms', 'events', 'accounts'].map(t => db.prepare(`DELETE FROM ${t} WHERE family=?`).bind(family)),
      db.prepare('DELETE FROM families WHERE id=?').bind(family)]);
    return json({ ok: true });
  }
  throw new Fail(404, 'Endereço não encontrado.');
}

const SITE = 'https://pet-hour-studio.pages.dev';
const manifest = {
  name: 'Pet Hour Parents', short_name: 'PH Parents', lang: 'pt-BR', start_url: '/', display: 'standalone',
  background_color: '#fff8e9', theme_color: '#fff8e9',
  icons: [{ src: '/icon.svg', sizes: 'any', type: 'image/svg+xml', purpose: 'any' }],
};
// Relógio nas cores do site; vetorial para servir em qualquer tamanho.
const icon = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512"><rect width="512" height="512" rx="112" fill="#095d56"/><circle cx="150" cy="150" r="52" fill="#ffce63"/><circle cx="362" cy="150" r="52" fill="#ffce63"/><circle cx="256" cy="276" r="156" fill="#fff8e9" stroke="#ffce63" stroke-width="22"/><path d="M256 186v94l62 40" fill="none" stroke="#173550" stroke-width="24" stroke-linecap="round" stroke-linejoin="round"/></svg>';

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname.startsWith('/api/')) {
      try { return await api(request, env, url); } catch (error) {
        if (error instanceof Fail) return json({ error: error.message }, error.status);
        console.error(error);
        return json({ error: 'O servidor falhou. Tente de novo.' }, 500);
      }
    }
    if (url.pathname === '/login/google' && env.GOOGLE_CLIENT_ID) return request.method === 'POST' ? login.googleFinish(request, env, url) : login.googleStart(env, url);
    if (url.pathname === '/manifest.webmanifest') return Response.json(manifest, { headers: { 'content-type': 'application/manifest+json' } });
    if (url.pathname === '/icon.svg') return new Response(icon, { headers: { 'content-type': 'image/svg+xml' } });
    if (url.pathname !== '/') return Response.redirect(url.origin + '/', 302);
    const nonce = secret().slice(0, 32);
    return new Response(page.replaceAll('%NONCE%', nonce).replace('%GOOGLE%', env.GOOGLE_CLIENT_ID ? '1' : '').replace('%FIREBASE%', env.FIREBASE_KEY || ''), { headers: {
      'content-type': 'text/html; charset=utf-8', 'cache-control': 'no-cache', 'referrer-policy': 'no-referrer', 'x-content-type-options': 'nosniff',
      'content-security-policy': `default-src 'none'; script-src 'nonce-${nonce}'; style-src 'nonce-${nonce}'; font-src ${SITE}; img-src 'self' ${SITE}; connect-src 'self' https://identitytoolkit.googleapis.com; manifest-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'`,
    } });
  },
};
