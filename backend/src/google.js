// Token de acesso das APIs do Google (Play e Firebase) a partir de uma conta de serviço.
import { createSign } from 'node:crypto';

const cache = new Map();

export async function serviceAccountToken({ serviceAccount, scope, fetch = globalThis.fetch }) {
  const key = `${scope}:${serviceAccount.length}`;
  const hit = cache.get(key);
  if (hit && hit.expires > Date.now() + 60_000) return hit.token;
  const { client_email: email, private_key: privateKey } = JSON.parse(serviceAccount);
  const now = Math.floor(Date.now() / 1000);
  const encode = (value) => Buffer.from(JSON.stringify(value)).toString('base64url');
  const unsigned = `${encode({ alg: 'RS256', typ: 'JWT' })}.${encode({ iss: email, scope, aud: 'https://oauth2.googleapis.com/token', iat: now, exp: now + 3600 })}`;
  const assertion = `${unsigned}.${createSign('RSA-SHA256').update(unsigned).sign(privateKey, 'base64url')}`;
  const response = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST',
    body: new URLSearchParams({ grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer', assertion }),
  });
  if (!response.ok) throw new Error(`Google recusou a conta de serviço (${response.status})`);
  const { access_token: token, expires_in: seconds } = await response.json();
  cache.set(key, { token, expires: Date.now() + seconds * 1000 });
  return token;
}
