import { readFile } from 'node:fs/promises';
import rateLimit from '@fastify/rate-limit';
import Fastify from 'fastify';
import { accountRoutes } from './account.js';
import { adminRoutes } from './admin.js';
import { idTokenVerifier } from './firebase.js';
import { googleVerifier, verifyAppleTransaction } from './stores.js';

export async function buildApp({
  db, mailer, jwtSecret, adminPassword = '', appUrl = 'http://localhost:3100', authLimit = 10, logger = false,
  trustProxy = false, allowTestPurchases = false, googleServiceAccount = '',
  verifyIdToken = idTokenVerifier({ projectId: firebaseProjectId }),
  verifyApple = (jws) => verifyAppleTransaction(jws, { allowTest: allowTestPurchases }),
  verifyGoogle = googleVerifier({ serviceAccount: googleServiceAccount, allowTest: allowTestPurchases }),
}) {
  const app = Fastify({ logger, trustProxy, bodyLimit: 64 * 1024 });

  app.setErrorHandler((error, request, reply) => {
    if (error.validation) return reply.code(400).send({ error: 'Confira os dados enviados.' });
    if (error.statusCode === 429) return reply.code(429).send({ error: 'Muitas tentativas. Espere um minuto.' });
    if (error.statusCode < 500) return reply.code(error.statusCode).send({ error: 'Requisição inválida.' });
    request.log.error(error);
    return reply.code(500).send({ error: 'Algo deu errado. Tente de novo.' });
  });

  await app.register(rateLimit, { global: false });
  const privacy = await readFile(new URL('./privacy.html', import.meta.url), 'utf8');
  app.get('/privacidade', async (request, reply) => reply.type('text/html; charset=utf-8').send(privacy));
  app.get('/health', async () => ({ ok: true }));
  await app.register(adminRoutes, { db, adminPassword });
  await app.register(accountRoutes, { db, verifyIdToken, verifyApple, verifyGoogle });
  return app;
}
