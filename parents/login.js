// Login dos responsáveis: Google (OpenID Connect direto) ou email e senha (Firebase Auth).
// Os dois terminam em um "ticket" curto que prova um email confirmado; a API troca o ticket por um token do aparelho.
const LOGIN_MINUTES = 20;
const COOKIE = '__Host-login';
const TICKET = '__Host-ticket';
const IDENTITY = 'https://identitytoolkit.googleapis.com/v1/accounts';

const decode = part => Uint8Array.from(atob(part.replace(/-/g, '+').replace(/_/g, '/')), c => c.charCodeAt(0));
const parse = part => JSON.parse(new TextDecoder().decode(decode(part)));

export const createLogin = ({ secret, digest, Fail }) => {
  async function ticket(db, email) {
    const value = secret();
    await db.batch([
      db.prepare('DELETE FROM logins WHERE expires<?').bind(Date.now()),
      db.prepare('INSERT INTO logins VALUES (?,?,?)').bind(await digest(value), email.toLowerCase(), Date.now() + LOGIN_MINUTES * 6e4),
    ]);
    return value;
  }

  // Email provado pelo ticket. Com use, o ticket deixa de valer.
  async function emailOf(db, value, use) {
    const sql = use ? 'DELETE FROM logins WHERE hash=? AND expires>? RETURNING email' : 'SELECT email FROM logins WHERE hash=? AND expires>?';
    const row = value && await db.prepare(sql).bind(await digest(String(value)), Date.now()).first();
    if (!row) throw new Fail(422, 'O login venceu. Entre de novo.');
    return row.email;
  }

  function googleStart(env, url) {
    const state = secret(), nonce = secret();
    const target = new URL('https://accounts.google.com/o/oauth2/v2/auth');
    target.search = new URLSearchParams({ client_id: env.GOOGLE_CLIENT_ID, redirect_uri: url.origin + '/login/google', response_type: 'id_token',
      response_mode: 'form_post', scope: 'openid email', state, nonce, prompt: 'select_account' });
    // SameSite=None: o Google volta com um POST vindo de outro site.
    return new Response(null, { status: 302, headers: { location: target.href, 'cache-control': 'no-store',
      'set-cookie': `${COOKIE}=${state}.${nonce}; Path=/; Max-Age=600; Secure; HttpOnly; SameSite=None` } });
  }

  async function verifyGoogle(env, token, nonce) {
    const [head, payload, signature] = token.split('.');
    const { kid, alg } = parse(head), claims = parse(payload);
    const keys = await (await fetch('https://www.googleapis.com/oauth2/v3/certs')).json();
    const jwk = keys.keys.find(k => k.kid === kid);
    if (!jwk || alg !== 'RS256') throw Error('chave desconhecida');
    const rsa = { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' };
    const key = await crypto.subtle.importKey('jwk', { kty: jwk.kty, n: jwk.n, e: jwk.e }, rsa, false, ['verify']);
    if (!await crypto.subtle.verify(rsa, key, decode(signature), new TextEncoder().encode(head + '.' + payload))) throw Error('assinatura inválida');
    if (!['accounts.google.com', 'https://accounts.google.com'].includes(claims.iss) || claims.aud !== env.GOOGLE_CLIENT_ID
      || claims.exp * 1000 < Date.now() || claims.nonce !== nonce || claims.email_verified !== true) throw Error('dados do token não conferem');
    return claims.email;
  }

  const cookieOf = (request, name) => ((request.headers.get('cookie') || '').split(';').map(c => c.trim()).find(c => c.startsWith(name + '=')) || '').slice(name.length + 1);
  // O ticket do Google volta em cookie, nunca no endereço: um link de outra pessoa não consegue trazer o ticket dela.
  const googleTicket = request => cookieOf(request, TICKET);
  const ticketCookie = (value, age) => `${TICKET}=${value}; Path=/; Max-Age=${age}; Secure; HttpOnly; SameSite=Strict`;

  async function googleFinish(request, env, url) {
    const back = (hash, value) => {
      const headers = new Headers({ location: url.origin + '/#' + hash, 'cache-control': 'no-store' });
      headers.append('set-cookie', `${COOKIE}=; Path=/; Max-Age=0; Secure; HttpOnly; SameSite=None`);
      if (value) headers.append('set-cookie', ticketCookie(value, LOGIN_MINUTES * 60));
      return new Response(null, { status: 303, headers });
    };
    try {
      const form = await request.formData();
      const [state, nonce] = cookieOf(request, COOKIE).split('.');
      if (!state || form.get('state') !== state || !form.get('id_token')) return back('login-erro');
      return back('login', await ticket(env.DB, await verifyGoogle(env, String(form.get('id_token')), nonce)));
    } catch (error) {
      console.warn('Login com Google recusado:', error.message);
      return back('login-erro');
    }
  }

  // Confere com o Firebase o token de quem entrou com email e senha. A senha nunca passa por este servidor.
  async function emailTicket(env, idToken) {
    const answer = await fetch(`${IDENTITY}:lookup?key=${env.FIREBASE_KEY}`, { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ idToken }) });
    const user = answer.ok && (await answer.json()).users?.[0];
    if (!user) throw new Fail(422, 'Não foi possível confirmar o login. Tente de novo.');
    if (!user.emailVerified) throw new Fail(403, 'Falta confirmar o email. Abra o link que enviamos e entre de novo.');
    return ticket(env.DB, user.email);
  }

  return { emailOf, googleStart, googleFinish, googleTicket, dropGoogleTicket: ticketCookie('', 0), emailTicket };
};
