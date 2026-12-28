// O Worker recebe a conta de serviço pelo armazenamento de segredos do Cloudflare.
let cached;
const encode = value => btoa(String.fromCharCode(...value)).replaceAll('+','-').replaceAll('/','_').replace(/=+$/,'');
const part = value => encode(new TextEncoder().encode(JSON.stringify(value)));

async function accessToken(credentials) {
  if (cached?.email === credentials.client_email && cached.until > Date.now()) return cached.token;
  const now = Math.floor(Date.now()/1000);
  const endpoint = 'https://oauth2.googleapis.com/token';
  const assertion = part({alg:'RS256',typ:'JWT'}) + '.' + part({
    iss:credentials.client_email, aud:endpoint, iat:now, exp:now+3600,
    scope:'https://www.googleapis.com/auth/firebase.messaging'
  });
  const bytes = Uint8Array.from(atob(credentials.private_key.replace(/-----[^-]+-----|\s/g,'')), c => c.charCodeAt(0));
  const algorithm = {name:'RSASSA-PKCS1-v1_5',hash:'SHA-256'};
  const key = await crypto.subtle.importKey('pkcs8',bytes,algorithm,false,['sign']);
  const signature = encode(new Uint8Array(await crypto.subtle.sign(algorithm,key,new TextEncoder().encode(assertion))));
  const answer = await fetch(endpoint,{method:'POST',body:new URLSearchParams({
    grant_type:'urn:ietf:params:oauth:grant-type:jwt-bearer', assertion:assertion+'.'+signature
  })});
  if (!answer.ok) throw new Error('Firebase OAuth '+answer.status);
  const result = await answer.json();
  cached = {email:credentials.client_email,token:result.access_token,until:Date.now()+(result.expires_in-60)*1000};
  return cached.token;
}

export async function notifyFamily(env, family, sender, childDevice) {
  if (!env.FCM_CREDENTIALS) return;
  const role = sender === 'parent' ? 'child' : 'parent';
  const result = await env.DB.prepare('SELECT p.device,p.registration FROM push_devices p JOIN tokens t ON t.hash=p.device WHERE p.family=? AND t.role=? AND (? IS NULL OR p.device=?) ORDER BY t.seen DESC LIMIT 12')
    .bind(family,role,sender==='parent'?childDevice:null,sender==='parent'?childDevice:null).all();
  if (!result.results.length) return;
  const credentials = JSON.parse(env.FCM_CREDENTIALS);
  const access = await accessToken(credentials);
  await Promise.all(result.results.map(async ({device,registration}) => {
    const message = {token:registration};
    // A tela bloqueada recebe somente um aviso genérico.
    if (role === 'child') {
      message.data={petHour:'family'};
      message.android={priority:'HIGH',ttl:'600s',collapse_key:'family'};
    } else {
      message.notification={title:'Pet Hour Parents',body:'Você tem um novo recado da família.'};
      message.webpush={headers:{TTL:'600'},notification:{tag:'pet-hour-family'},fcm_options:{link:env.PARENTS_ORIGIN||'https://pet-hour-parents.danielzoa3.workers.dev/'}};
    }
    const response = await fetch('https://fcm.googleapis.com/v1/projects/'+encodeURIComponent(credentials.project_id)+'/messages:send',{
      method:'POST',headers:{authorization:'Bearer '+access,'content-type':'application/json'},body:JSON.stringify({message})
    });
    if (response.status===404) {
      await env.DB.prepare('DELETE FROM push_devices WHERE device=? AND registration=?').bind(device,registration).run();
      console.info('Registro de aviso expirado',role);
    } else if (!response.ok) {
      console.warn('Firebase recusou aviso',role,response.status);
    } else {
      console.info('Firebase aceitou aviso',role);
    }
  }));
}
export const webConfig = {"apiKey":"AIzaSyAE0HGjEG6W6e7NX-L9dkqBCB8SaZccq0g","projectId":"pet-hour","messagingSenderId":"439894114512","appId":"1:439894114512:web:6dd9fb4e984b154eb19ed5"};
export const pushWorker = `
importScripts('https://www.gstatic.com/firebasejs/12.7.0/firebase-app-compat.js',
              'https://www.gstatic.com/firebasejs/12.7.0/firebase-messaging-compat.js');
firebase.initializeApp(${JSON.stringify(webConfig)});
firebase.messaging();
`;
