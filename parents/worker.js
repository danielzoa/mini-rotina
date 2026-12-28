// Pet Hour Parents: serve o app dos pais e guarda alarmes e tarefas feitas de cada família.
// O responsável entra com Google ou email; cada celular recebe um token. O da criança entra só com um código curto.
import page from './app.html';
import { createLogin } from './login.js';
import { notifyFamily, webConfig, pushWorker } from './push.js';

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

// Guarda qual email abriu cada acesso, para remover a pessoa certa depois.
async function addParent(db, family, email, owner) {
  const token = secret(), hash = await digest(token);
  const writes = [
    db.prepare("INSERT INTO tokens VALUES (?,?,'parent',?)").bind(hash, family, Date.now()),
    db.prepare('INSERT INTO parent_devices VALUES (?,?,?)').bind(hash, family, email || null),
  ];
  if (owner) writes.push(db.prepare('INSERT INTO owners VALUES (?,?,?)').bind(family, hash, email || null));
  await db.batch(writes);
  return token;
}

// Só quem criou a família remove outro responsável. Vale o email do criador ou, sem email, o aparelho dele.
async function parentsOf(db, family, device) {
  const owner = await db.prepare('SELECT device,email FROM owners WHERE family=?').bind(family).first();
  const { results } = await db.prepare("SELECT t.hash,t.seen AS since,p.email FROM tokens t LEFT JOIN parent_devices p ON p.device=t.hash WHERE t.family=? AND t.role='parent' ORDER BY t.seen").bind(family).all();
  const accounts = (await db.prepare('SELECT email FROM accounts WHERE family=? ORDER BY email').bind(family).all()).results.map(r => r.email);
  const mine = results.find(r => r.hash === device);
  const isOwner = r => !!owner && (r.hash === owner.device || !!owner.email && r.email === owner.email);
  const people = accounts.map(email => ({ id: email, email, me: mine?.email === email, owner: owner?.email === email }));
  for (const r of results) if (!accounts.includes(r.email)) people.push({ id: r.hash, since: r.since, me: r.hash === device, owner: isOwner(r) });
  return { people, owner: !!mine && isOwner(mine) };
}

// Liga o email à família para o responsável recuperar tudo em outro celular.
async function linkAccount(db, ticket, family) {
  const email = await login.emailOf(db, ticket, true);
  const row = await db.prepare('INSERT INTO accounts VALUES (?,?) ON CONFLICT(email) DO UPDATE SET email=email RETURNING family').bind(email, family).first();
  if (row.family !== family) throw new Fail(409, 'Esse email já está em outra família.');
  return email;
}

// Família em que o email já entra, se houver.
const familyOf = async (db, email) => (await db.prepare('SELECT family FROM accounts WHERE email=?').bind(email).first())?.family;

async function session(request, db, role) {
  const token = (request.headers.get('authorization') || '').replace(/^Bearer /, '');
  const hash = await digest(token);
  const row = token && await db.prepare('SELECT family, role FROM tokens WHERE hash=?').bind(hash).first();
  if (!row || row.role !== role) throw new Fail(401, 'Este celular não está conectado.');
  // A criação do vínculo não confirma a primeira sincronização.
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

// A tabela de recados só aceita frases conhecidas e nunca guarda texto livre.
const PHRASES = { parent: ['check', 'call', 'coming', 'love', 'calling'], child: ['ok', 'callme', 'help', 'love'] };
const deviceHash = request => digest((request.headers.get('authorization') || '').replace(/^Bearer /, ''));
const recent = (db, family, device, viewer = "") => db.prepare(
  'SELECT id,sender,phrase,at,expires,received,author=? AS mine FROM messages WHERE family=? AND device=? AND expires>? ORDER BY at DESC LIMIT 20'
).bind(viewer, family, device, Date.now()).all().then(r => r.results);
const cutoff = () => Date.now() - KEEP_DAYS * 864e5;

// Agrupa filas offline sem ultrapassar 80 parâmetros por instrução.
function inserts(db, writes, sql, rows) {
  for (let offset=0;offset<rows.length;offset+=10) {
    const chunk=rows.slice(offset,offset+10);
    const values=chunk.map(row=>'('+row.map(()=>'?').join(',')+')').join(',');
    writes.push(db.prepare(sql+' VALUES '+values).bind(...chunk.flat()));
  }
}

// Limpeza independente de a criança ainda usar o aparelho.
async function cleanup(db) {
  await db.batch([
    db.prepare('DELETE FROM events WHERE at<?').bind(cutoff()),
    db.prepare('DELETE FROM event_context WHERE at<?').bind(cutoff()),
    db.prepare('DELETE FROM messages WHERE expires<=?').bind(Date.now()),
    db.prepare('DELETE FROM codes WHERE expires<=?').bind(Date.now()),
    db.prepare('DELETE FROM logins WHERE expires<=?').bind(Date.now()),
    db.prepare('DELETE FROM settings_codes WHERE expires<=?').bind(Date.now())
  ]);
}

function forgetDevice(db, family, hash) {
  // Uma desconexão atrasada só pode remover o próprio aparelho.
  return ['messages', 'device_state', 'settings_codes', 'push_devices', 'tokens'].map(table => {
    const key = table === 'tokens' ? 'hash' : 'device';
    const role = table === 'tokens' ? " AND role='child'" :
      table === 'push_devices' ? " AND device IN (SELECT hash FROM tokens WHERE family=push_devices.family AND role='child')" : '';
    const sql = db.prepare('DELETE FROM ' + table + ' WHERE family=?' + role + (hash ? ' AND ' + key + '=?' : ''));
    return hash ? sql.bind(family,hash) : sql.bind(family);
  });
}

async function message(request, env, ctx, role) {
  const db=env.DB;
  const family = await session(request, db, role);
  const data = await body(request);
  if (!PHRASES[role].includes(data.phrase) || !/^[a-z0-9-]{12,60}$/i.test(data.id || '')) throw new Fail(400, 'Recado inválido.');
  const phone = await db.prepare("SELECT d.device,d.pairing FROM device_state d JOIN tokens t ON t.hash=d.device WHERE t.family=? AND t.role='child' AND d.chat=1").bind(family).first();
  if (!phone || phone.pairing !== data.pairing || (role === 'child' && phone.device !== await deviceHash(request))) {
    throw new Fail(409, 'O aparelho mudou. Atualize antes de enviar.');
  }
  const now = Date.now(), author = await deviceHash(request);
  const last = await db.prepare('SELECT id,at FROM messages WHERE family=? AND device=? AND sender=? ORDER BY at DESC LIMIT 1').bind(family,phone.device,role).first();
  if (last && last.id !== data.id && now-last.at < 2000) throw new Fail(429,'Espere dois segundos para enviar outro recado.');
  const inserted=await db.prepare('INSERT OR IGNORE INTO messages (family,device,id,sender,author,phrase,at,expires) SELECT ?,?,?,?,?,?,?,? WHERE EXISTS (SELECT 1 FROM tokens WHERE hash=? AND family=?)')
    .bind(family,phone.device,data.id,role,author,data.phrase,now,now+3600000,phone.device,family).run();
  const messages = await recent(db,family,phone.device,author);
  if (!messages.some(m=>m.id===data.id && m.mine && m.phrase===data.phrase)) throw new Fail(409,'Não foi possível confirmar o envio. Atualize a tela.');
  if (inserted.meta.changes && env.FCM_CREDENTIALS) ctx.waitUntil(notifyFamily(env,family,role,phone.device)
    .catch(error => console.warn('Notificação adiada:',error.name)));
  return json({ok:true,messages});
}

async function api(request, env, url, ctx) {
  const db = env.DB;
  const route = `${request.method} ${url.pathname.slice(4)}`;

  if (['POST /family', 'POST /join', 'POST /login/email', 'POST /child/settings'].includes(route)) {
    const ip = request.headers.get('cf-connecting-ip') || 'local';
    if (env.LIMIT && !(await env.LIMIT.limit({ key: ip })).success) throw new Fail(429, 'Muitas tentativas. Espere um minuto.');
  }
  if (route === 'POST /family') {
    const data = await body(request);
    const child = text(data.child, 24);
    if (!child) throw new Fail(400, 'Escreva um apelido.');
    const id = crypto.randomUUID();
    const email = data.ticket && await linkAccount(db, data.ticket, id);
    await db.prepare('INSERT INTO families VALUES (?,?,?)').bind(id, child, Date.now()).run();
    return json({ token: await addParent(db, id, email, true) });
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
    const email = role === 'parent' && data.ticket && await linkAccount(db, data.ticket, row.family);
    if (role === 'child') {
      const token = secret();
      await db.batch([...forgetDevice(db,row.family),
        db.prepare("INSERT INTO tokens VALUES (?,?,'child',?)").bind(await digest(token),row.family,Date.now())]);
      return json({ token });
    }
    return json({ token: await addParent(db, row.family, email) });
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
      const device = await deviceHash(request);
      await db.batch([
        db.prepare('INSERT INTO parent_devices VALUES (?,?,?) ON CONFLICT(device) DO UPDATE SET email=excluded.email').bind(device, current, email),
        db.prepare('UPDATE owners SET email=? WHERE family=? AND device=? AND email IS NULL').bind(email, current, device),
      ]);
      return reply({ linked: true });
    }
    if (!account) return reply({ email, ticket, needsFamily: true });
    await login.emailOf(db, ticket, true);
    return reply({ token: await addParent(db, account, email) });
  }

  if (route === 'POST /message') return message(request,env,ctx,'parent');
  if (route === 'POST /child/message') return message(request,env,ctx,'child');
  if (route === 'POST /push' || route === 'POST /child/push') {
    const role = route === 'POST /push' ? 'parent' : 'child';
    const family = await session(request,db,role), device = await deviceHash(request);
    const {registration} = await body(request);
    if (registration === null) {
      await db.prepare('DELETE FROM push_devices WHERE device=?').bind(device).run();
    } else {
      if (typeof registration !== 'string' || !/^[A-Za-z0-9_:\-]{20,4096}$/.test(registration)) throw new Fail(400,'Registro inválido.');
      await db.prepare('INSERT INTO push_devices SELECT ?,?,? WHERE EXISTS (SELECT 1 FROM tokens WHERE hash=? AND family=?) ON CONFLICT(device) DO UPDATE SET registration=excluded.registration')
        .bind(device,family,registration,device,family).run();
    }
    return json({ok:true});
  }
  if (route === 'POST /child/settings') {
    const family = await session(request,db,'child');
    const code = text((await body(request)).code,20).toUpperCase().replace(/[^A-Z0-9]/g,'');
    const consumed = await db.prepare('DELETE FROM settings_codes WHERE code=? AND family=? AND device=? AND expires>? RETURNING code')
      .bind(code,family,await deviceHash(request),Date.now()).first();
    if (!consumed) throw new Fail(404,'Código errado, vencido ou de outro aparelho.');
    return json({ok:true});
  }
  if (route === 'POST /child/disconnect') {
    const family = await session(request,db,'child');
    await db.batch(forgetDevice(db,family,await deviceHash(request)));
    return json({ok:true});
  }

  if (route === 'POST /sync') { // celular da criança
    const family = await session(request, db, 'child');
    const data = await body(request);
    const events = Array.isArray(data.events) ? data.events.slice(0, 100) : [];
    const eventRows=[],contextRows=[];
    const writes = [], device = await deviceHash(request);
    for (const e of events) {
      if (!e || !TASKS.includes(e.task) || !['shown','started','done'].includes(e.kind) || !/^\d{4}-\d\d-\d\d$/.test(e.day) || !e.id) continue;
      const at = Math.min(Number(e.at) || Date.now(), Date.now()), id = text(e.id,60);
      if (at < cutoff()) continue;
      eventRows.push([id,family,e.alarm ? text(e.alarm,60) : null,e.task,text(e.label,40),e.kind,e.day,at]);
      if (e.alarm && Number.isSafeInteger(e.revision) && /^\d{4}-\d\d-\d\d$/.test(e.occurrence)) {
        contextRows.push([family,id,e.revision,e.occurrence,at]);
      }
    }
    inserts(db,writes,'INSERT OR IGNORE INTO events (id,family,alarm,task,label,kind,day,at)',eventRows);
    inserts(db,writes,'INSERT OR IGNORE INTO event_context (family,id,revision,occurrence,at)',contextRows);
    // Os recibos descrevem a agenda já aplicada antes deste pedido.
    const receipts = Array.isArray(data.receipts) ? data.receipts.slice(0,40).filter(r => r && typeof r.id === 'string' &&
      Number.isSafeInteger(r.revision) && ['scheduled','approximate','expired','error'].includes(r.status)) : [];
    writes.push(db.prepare('DELETE FROM events WHERE family=? AND at<?').bind(family,cutoff()));
    writes.push(db.prepare('INSERT INTO device_state (device,pairing,family,synced,receipts,notify,zone,chat) SELECT ?,?,?,?,?,?,?,? WHERE EXISTS (SELECT 1 FROM tokens WHERE hash=? AND family=?) ON CONFLICT(device) DO UPDATE SET synced=excluded.synced,receipts=excluded.receipts,notify=excluded.notify,zone=excluded.zone,chat=excluded.chat')
      .bind(device,crypto.randomUUID(),family,Date.now(),JSON.stringify(receipts),typeof data.notify==='boolean'?Number(data.notify):null,text(data.zone,60),Number(data.chat===true),device,family));
    if (Array.isArray(data.received) && data.received.length) {
      const ids=data.received.slice(0,20).map(id=>text(id,60));
      const marks=ids.map(()=>'?').join(',');
      writes.push(db.prepare("UPDATE messages SET received=? WHERE family=? AND device=? AND id IN ("+marks+") AND sender='parent' AND received IS NULL")
        .bind(Date.now(),family,device,...ids));
    }
    await db.batch(writes);
    const current = await db.prepare('SELECT pairing FROM device_state WHERE family=? AND device=?').bind(family,device).first();
    if (!current) throw new Fail(401,'Aparelho desconectado.');
    const { child } = await db.prepare('SELECT child FROM families WHERE id=?').bind(family).first();
    return json({ child, alarms: (await listAlarms(db, family)).filter(a => a.active),
      pairing:current.pairing, messages:data.chat===true ? await recent(db,family,device,device) : [] });
  }

  const family = await session(request, db, 'parent');
  if (route === 'POST /settings/code') {
    const phone = await db.prepare("SELECT hash FROM tokens WHERE family=? AND role='child'").bind(family).first();
    if (!phone) throw new Fail(409,'Conecte o celular da criança primeiro.');
    const code = newCode(), minutes = 5;
    await db.batch([
      db.prepare('DELETE FROM settings_codes WHERE family=? OR expires<=?').bind(family,Date.now()),
      db.prepare('INSERT INTO settings_codes SELECT ?,?,?,? WHERE EXISTS (SELECT 1 FROM tokens WHERE hash=? AND family=?)')
        .bind(code,family,phone.hash,Date.now()+minutes*60000,phone.hash,family)
    ]);
    return json({code,minutes});
  }
  if (route === 'GET /state') {
    const day = url.searchParams.get('day') || '';
    const { child } = await db.prepare('SELECT child FROM families WHERE id=?').bind(family).first();
    const device = await db.prepare("SELECT t.hash,d.synced AS seen,d.notify,d.receipts,d.zone,d.chat,d.pairing FROM tokens t LEFT JOIN device_state d ON t.hash=d.device WHERE t.family=? AND t.role='child'").bind(family).first();
    const messages = device?.chat ? await recent(db,family,device.hash,await deviceHash(request)) : [];
    if (device) { delete device.hash; device.receipts = JSON.parse(device.receipts || '[]'); }
    const events = (await db.prepare('SELECT e.alarm,e.task,e.label,e.kind,e.at,c.revision,c.occurrence FROM events e LEFT JOIN event_context c ON c.family=e.family AND c.id=e.id WHERE e.family=? AND e.day=? AND e.at>=? ORDER BY e.at').bind(family,day,cutoff()).all()).results;
    const { people, owner } = await parentsOf(db, family, await deviceHash(request));
    return json({ child, device, events, emails: people.filter(p => p.email).map(p => p.email), people, owner, messages, alarms: await listAlarms(db, family), now: Date.now() });
  }
  if (route === 'POST /alarm/toggle') {
    const data = await body(request);
    if (typeof data.active !== 'boolean') throw new Fail(400,'Estado inválido.');
    const result = await db.prepare('UPDATE alarms SET active=?,updated=MAX(updated+1,?) WHERE id=? AND family=?')
      .bind(Number(data.active),Date.now(),text(data.id,60),family).run();
    if (!result.meta.changes) throw new Fail(404,'Esse alarme já foi apagado.');
    return json({ok:true});
  }
  if (route === 'POST /alarm') {
    const data = await body(request);
    const a = checkAlarm(data);
    if (data.id) {
      const version = Number.isSafeInteger(data.updated) ? data.updated : null;
      const done = await db.prepare('UPDATE alarms SET task=?,label=?,time=?,days=?,date=?,active=?,updated=MAX(updated+1,?) WHERE id=? AND family=? AND (? IS NULL OR updated=?)')
        .bind(a.task,a.label,a.time,a.days,a.date,a.active,Date.now(),text(data.id,60),family,version,version).run();
      if (!done.meta.changes) {
        if (version !== null) throw new Fail(409,'O alarme mudou ou foi apagado. Confira os dados atuais antes de editar novamente.');
        throw new Fail(404,'Esse alarme já foi apagado.');
      }
    } else {
      const { total } = await db.prepare('SELECT COUNT(*) total FROM alarms WHERE family=?').bind(family).first();
      if (total >= 40) throw new Fail(400, 'Limite de 40 alarmes. Apague algum antes.');
      await db.prepare('INSERT INTO alarms (id,family,task,label,time,days,date,active,updated) VALUES (?,?,?,?,?,?,?,?,?)')
        .bind(crypto.randomUUID(), family, a.task, a.label, a.time, a.days, a.date, a.active, Date.now()).run();
    }
    return json({ ok: true });
  }
  if (route === 'POST /alarm/delete') {
    const data = await body(request), version = Number.isSafeInteger(data.updated) ? data.updated : null;
    const result = await db.prepare('DELETE FROM alarms WHERE id=? AND family=? AND (? IS NULL OR updated=?)')
      .bind(text(data.id,60),family,version,version).run();
    if (version !== null && !result.meta.changes) throw new Fail(409, 'Este alarme já mudou. Confira a nova versão antes de apagar.');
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
    await db.batch(forgetDevice(db,family));
    return json({ ok: true });
  }
  if (route === 'POST /parent/remove') {
    const id = text((await body(request)).id, 254), { people, owner } = await parentsOf(db, family, await deviceHash(request));
    if (!owner) throw new Fail(403, 'Só quem criou a família pode remover um responsável.');
    const person = people.find(p => p.id === id);
    if (!person) throw new Fail(404, 'Essa pessoa já saiu da família.');
    if (person.owner || person.me) throw new Fail(400, 'Quem criou a família não pode ser removido.');
    // Convites e códigos pendentes também caem: a pessoa removida pode ter gerado um para voltar.
    const devices = person.email ? 'SELECT device FROM parent_devices WHERE family=? AND email=?' : 'SELECT hash FROM tokens WHERE family=? AND hash=?';
    await db.batch([
      db.prepare("DELETE FROM codes WHERE family=?").bind(family),
      db.prepare('DELETE FROM settings_codes WHERE family=?').bind(family),
      db.prepare('DELETE FROM accounts WHERE family=? AND email=?').bind(family, person.email || ''),
      db.prepare(`DELETE FROM push_devices WHERE device IN (${devices})`).bind(family, id),
      db.prepare(`DELETE FROM tokens WHERE role='parent' AND hash IN (${devices})`).bind(family, id),
      db.prepare('DELETE FROM parent_devices WHERE family=? AND (email=? OR device=?)').bind(family, id, id),
    ]);
    return json({ ok: true });
  }
  if (route === 'POST /logout') {
    const device = await deviceHash(request);
    await db.batch(['push_devices','parent_devices','tokens'].map(table => db.prepare('DELETE FROM '+table+' WHERE '+(table==='tokens'?'hash':'device')+'=?').bind(device)));
    return json({ ok: true });
  }
  if (route === 'POST /family/delete') {
    // Sem isto, um convidado contornaria a regra apagando a família inteira.
    if (!(await parentsOf(db, family, await deviceHash(request))).owner) throw new Fail(403, 'Só quem criou a família pode apagar tudo.');
    await db.batch([...['tokens', 'codes', 'alarms', 'events', 'accounts', 'event_context', 'device_state', 'messages', 'settings_codes', 'push_devices', 'parent_devices', 'owners'].map(t => db.prepare(`DELETE FROM ${t} WHERE family=?`).bind(family)),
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
  async scheduled(controller, env) { await cleanup(env.DB); },
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    if (url.pathname.startsWith('/api/')) {
      try { return await api(request, env, url, ctx); } catch (error) {
        if (error instanceof Fail) return json({ error: error.message }, error.status);
        console.error(error);
        return json({ error: 'O servidor falhou. Tente de novo.' }, 500);
      }
    }
    if (url.pathname === '/login/google' && env.GOOGLE_CLIENT_ID) return request.method === 'POST' ? login.googleFinish(request, env, url) : login.googleStart(env, url);
    if (url.pathname === '/push-config') return json(!env.FCM_CREDENTIALS ? null : {...webConfig,vapid:env.FCM_WEB_VAPID||''});
    if (url.pathname === '/family-push.js') return new Response(pushWorker, {headers:{
      'content-type':'text/javascript; charset=utf-8','cache-control':'no-cache',
      'content-security-policy':"script-src 'self' https://www.gstatic.com; connect-src 'self' https://firebaseinstallations.googleapis.com https://fcmregistrations.googleapis.com"
    }});
    if (url.pathname === '/manifest.webmanifest') return Response.json(manifest, { headers: { 'content-type': 'application/manifest+json' } });
    if (url.pathname === '/icon.svg') return new Response(icon, { headers: { 'content-type': 'image/svg+xml' } });
    if (url.pathname !== '/') return Response.redirect(url.origin + '/', 302);
    const nonce = secret().slice(0, 32);
    return new Response(page.replaceAll('%NONCE%', nonce).replace('%GOOGLE%', env.GOOGLE_CLIENT_ID ? '1' : '').replace('%FIREBASE%', env.FIREBASE_KEY || ''), { headers: {
      'content-type': 'text/html; charset=utf-8', 'cache-control': 'no-cache', 'referrer-policy': 'no-referrer', 'x-content-type-options': 'nosniff',
      'content-security-policy': `default-src 'none'; script-src 'nonce-${nonce}' https://www.gstatic.com; worker-src 'self'; style-src 'nonce-${nonce}'; font-src ${SITE}; img-src 'self' ${SITE}; connect-src 'self' https://identitytoolkit.googleapis.com https://firebaseinstallations.googleapis.com https://fcmregistrations.googleapis.com; manifest-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'`,
    } });
  },
};
