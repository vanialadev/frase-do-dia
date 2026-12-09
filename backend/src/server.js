import { buildApp } from './app.js';
import { openDb } from './db.js';
import { pushSender } from './firebase.js';
import { startPushLoop } from './push.js';

const env = process.env;
const production = env.NODE_ENV === 'production';
if (production && !env.DATABASE_URL) throw new Error('Defina DATABASE_URL em produção.');
if (production && env.ALLOW_TEST_PURCHASES === 'true') throw new Error('ALLOW_TEST_PURCHASES não pode ser usada em produção.');
if (!env.FIREBASE_PROJECT_ID) console.warn('FIREBASE_PROJECT_ID não definido: ninguém consegue entrar até o Firebase ser configurado.');

const db = await openDb({ url: env.DATABASE_URL, dataDir: env.DATA_DIR || './.data' });
const app = await buildApp({
  db,
  firebaseProjectId: env.FIREBASE_PROJECT_ID,
  adminPassword: env.ADMIN_PASSWORD,
  trustProxy: env.TRUST_PROXY === 'true',
  allowTestPurchases: env.ALLOW_TEST_PURCHASES === 'true',
  googleServiceAccount: env.GOOGLE_SERVICE_ACCOUNT,
  logger: true,
});
app.addHook('onClose', () => db.close());

// Os avisos só saem com a conta de serviço do Firebase configurada.
if (env.FIREBASE_PROJECT_ID && env.FIREBASE_SERVICE_ACCOUNT) {
  const stop = startPushLoop({
    db,
    send: pushSender({ projectId: env.FIREBASE_PROJECT_ID, serviceAccount: env.FIREBASE_SERVICE_ACCOUNT }),
    log: app.log,
  });
  app.addHook('onClose', async () => stop());
} else {
  app.log.warn('FIREBASE_SERVICE_ACCOUNT não definido: os avisos pelo Firebase estão desligados.');
}

for (const signal of ['SIGINT', 'SIGTERM']) process.once(signal, () => app.close().then(() => process.exit(0)));
await app.listen({ port: Number(env.PORT || 3100), host: env.HOST || '127.0.0.1' });
