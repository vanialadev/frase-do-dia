// Firebase sem o pacote firebase-admin: confere o login e envia avisos só com o que o Node já traz.
import { verify, X509Certificate } from 'node:crypto';
import { serviceAccountToken } from './google.js';

const CERTS_URL = 'https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com';

const decode = (part) => JSON.parse(Buffer.from(part, 'base64url').toString('utf8'));

/** Confere o ID token que o app recebe do Firebase Authentication. Devolve { uid, email, name } ou lança erro. */
export function idTokenVerifier({ projectId, fetch = globalThis.fetch, now = () => Date.now() }) {
  let certs = { keys: {}, expires: 0 };

  async function load() {
    const response = await fetch(CERTS_URL);
    if (!response.ok) throw new Error(`Certificados do Firebase indisponíveis (${response.status})`);
    const maxAge = /max-age=(\d+)/.exec(response.headers.get('cache-control') ?? '')?.[1] ?? 3600;
    certs = { keys: await response.json(), expires: now() + Number(maxAge) * 1000 };
  }

  return async function verifyIdToken(token) {
    if (!projectId) throw new Error('FIREBASE_PROJECT_ID não configurado.');
    const [head, body, signature] = token.split('.');
    const header = decode(head);
    const claims = decode(body);
    if (header.alg !== 'RS256' || !header.kid) throw new Error('Algoritmo inválido.');
    if (now() > certs.expires || !certs.keys[header.kid]) await load();
    const pem = certs.keys[header.kid];
    if (!pem) throw new Error('Chave desconhecida.');
    const valid = verify('RSA-SHA256', Buffer.from(`${head}.${body}`), new X509Certificate(pem).publicKey, Buffer.from(signature, 'base64url'));
    const seconds = Math.floor(now() / 1000);
    if (!valid
      || claims.aud !== projectId
      || claims.iss !== `https://securetoken.google.com/${projectId}`
      || !claims.sub || claims.sub.length > 128
      || claims.exp <= seconds || claims.iat > seconds + 60) {
      throw new Error('Token inválido.');
    }
    return { uid: claims.sub, email: claims.email ?? '', name: claims.name ?? '' };
  };
}

/** Envia um aviso pelo Firebase Cloud Messaging. Devolve false quando o aparelho não existe mais. */
export function pushSender({ projectId, serviceAccount, fetch = globalThis.fetch }) {
  return async function send({ token, title, body }) {
    const access = await serviceAccountToken({ serviceAccount, scope: 'https://www.googleapis.com/auth/firebase.messaging', fetch });
    const response = await fetch(`https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`, {
      method: 'POST',
      headers: { authorization: `Bearer ${access}`, 'content-type': 'application/json' },
      body: JSON.stringify({
        message: {
          token,
          notification: { title, body },
          android: { notification: { channel_id: 'frases' } },
          apns: { payload: { aps: { sound: 'default' } } },
        },
      }),
    });
    if (response.ok) return true;
    if (response.status === 404 || response.status === 400) return false;
    throw new Error(`FCM respondeu ${response.status}`);
  };
}
