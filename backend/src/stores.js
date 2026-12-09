// Confere com a Apple e o Google se a assinatura existe mesmo. O app nunca decide sozinho que é Premium.
import { verify, X509Certificate } from 'node:crypto';
import { APP_ID, PRODUCTS } from './catalog.js';
import { serviceAccountToken } from './google.js';

export class PurchaseError extends Error {}

// Impressão digital SHA-256 do certificado "Apple Root CA - G3".
const APPLE_ROOT = '63:34:3A:BF:B8:9A:6A:03:EB:B5:7E:9B:3F:5F:A7:BE:7C:4F:5C:75:6F:30:17:B3:A8:C4:88:C3:65:3E:91:79';
// Marcas que a Apple põe nos certificados usados para assinar compras (OIDs 1.2.840.113635.100.6.11.1 e .6.2.1).
const LEAF_MARK = Buffer.from('060a2a864886f76364060b01', 'hex');
const INTERMEDIATE_MARK = Buffer.from('060a2a864886f76364060201', 'hex');

const decode = (part) => JSON.parse(Buffer.from(part, 'base64url').toString('utf8'));

export function verifyAppleTransaction(jws, { allowTest = false, rootFingerprint = APPLE_ROOT, now = Date.now() } = {}) {
  let header, payload, parts;
  try {
    parts = jws.split('.');
    [header, payload] = [decode(parts[0]), decode(parts[1])];
  } catch {
    throw new PurchaseError('Compra ilegível.');
  }
  // O StoreKit local do Xcode não é assinado pela Apple: só vale em desenvolvimento.
  if (!(allowTest && payload.environment === 'Xcode')) {
    let valid = false;
    try {
      const [leaf, intermediate, root] = header.x5c.map((c) => new X509Certificate(Buffer.from(c, 'base64')));
      const current = (c) => Date.parse(c.validFrom) <= now && now <= Date.parse(c.validTo);
      valid = header.alg === 'ES256'
        && root.fingerprint256 === rootFingerprint
        && [leaf, intermediate, root].every(current)
        && intermediate.ca && intermediate.verify(root.publicKey)
        && leaf.verify(intermediate.publicKey)
        && leaf.raw.includes(LEAF_MARK) && intermediate.raw.includes(INTERMEDIATE_MARK)
        && verify('sha256', Buffer.from(`${parts[0]}.${parts[1]}`), { key: leaf.publicKey, dsaEncoding: 'ieee-p1363' }, Buffer.from(parts[2], 'base64url'));
    } catch {
      valid = false;
    }
    if (!valid) throw new PurchaseError('A Apple não reconhece essa compra.');
  }
  if (payload.bundleId !== APP_ID || !PRODUCTS.includes(payload.productId)) throw new PurchaseError('Essa compra é de outro app.');
  if (!payload.originalTransactionId || !payload.expiresDate) throw new PurchaseError('Compra incompleta.');
  return {
    productId: payload.productId,
    originalId: `apple:${payload.originalTransactionId}`,
    // Reembolso encerra na hora.
    expiresAt: new Date(payload.revocationDate ?? payload.expiresDate),
  };
}

export function googleVerifier({ serviceAccount, allowTest = false, fetch = globalThis.fetch }) {
  return async function verifyGooglePurchase({ productId, purchaseToken }) {
    if (!PRODUCTS.includes(productId)) throw new PurchaseError('Plano desconhecido.');
    if (allowTest && purchaseToken.startsWith('test:')) {
      return { productId, originalId: `google:${purchaseToken}`, expiresAt: new Date(Date.now() + 7 * 86_400_000) };
    }
    if (!serviceAccount) throw new PurchaseError('O servidor ainda não está ligado ao Google Play.');
    const url = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${APP_ID}/purchases/subscriptionsv2/tokens/${encodeURIComponent(purchaseToken)}`;
    const response = await fetch(url, { headers: { authorization: `Bearer ${await serviceAccountToken({ serviceAccount, scope: 'https://www.googleapis.com/auth/androidpublisher', fetch })}` } });
    if (response.status === 400 || response.status === 404 || response.status === 410) throw new PurchaseError('O Google não reconhece essa compra.');
    if (!response.ok) throw new Error(`Google Play respondeu ${response.status}`);
    const data = await response.json();
    const item = data.lineItems?.find((line) => line.productId === productId);
    // Cancelada continua valendo até o fim do período já pago.
    const active = ['SUBSCRIPTION_STATE_ACTIVE', 'SUBSCRIPTION_STATE_IN_GRACE_PERIOD', 'SUBSCRIPTION_STATE_CANCELED'];
    if (!item || !active.includes(data.subscriptionState)) throw new PurchaseError('Essa assinatura não está ativa.');
    return { productId, originalId: `google:${purchaseToken}`, expiresAt: new Date(item.expiryTime) };
  };
}
