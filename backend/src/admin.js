// Página para cadastrar frases novas sem publicar o servidor de novo.
import { createHash, timingSafeEqual } from 'node:crypto';
import { readFile } from 'node:fs/promises';
import { CATEGORIES } from './catalog.js';

export async function adminRoutes(app, { db, adminPassword }) {
  // Sem senha configurada, o admin não existe.
  if (!adminPassword) return;
  if (adminPassword.length < 12) throw new Error('ADMIN_PASSWORD precisa ter pelo menos 12 caracteres.');
  const page = await readFile(new URL('./admin.html', import.meta.url), 'utf8');
  app.get('/admin', async (request, reply) => reply.type('text/html; charset=utf-8').send(page));

  const sha256 = (value) => createHash('sha256').update(value).digest('hex');
  const expected = Buffer.from(sha256(adminPassword));
  const guarded = (schema = {}) => ({
    schema,
    config: { rateLimit: { max: 30, timeWindow: '1 minute' } },
    preHandler: async (request, reply) => {
      const given = Buffer.from(sha256(String(request.headers['x-admin-password'] ?? '')));
      if (!timingSafeEqual(given, expected)) return reply.code(401).send({ error: 'Senha incorreta.' });
    },
  });
  const category = { enum: CATEGORIES.map((c) => c.id) };
  const period = { enum: ['ANY', 'MORNING', 'AFTERNOON', 'NIGHT'] };

  app.get('/admin/quotes', guarded(), async () => {
    const { rows } = await db.query('SELECT id, text, category, period, active FROM quotes ORDER BY id DESC');
    return { categories: CATEGORIES, quotes: rows };
  });

  const create = { body: { type: 'object', required: ['text', 'category', 'period'], properties: { text: { type: 'string', maxLength: 20000 }, category, period } } };

  // Uma frase por linha. Repetidas são ignoradas.
  app.post('/admin/quotes', guarded(create), async (request, reply) => {
    const lines = request.body.text.split('\n').map((line) => line.trim()).filter(Boolean);
    if (!lines.length || lines.some((line) => line.length > 280)) {
      return reply.code(400).send({ error: 'Escreva frases de até 280 caracteres, uma por linha.' });
    }
    let added = 0;
    for (const line of lines) {
      const { rows } = await db.query(
        'INSERT INTO quotes (text, category, period) VALUES ($1, $2, $3) ON CONFLICT (text) DO NOTHING RETURNING id',
        [line, request.body.category, request.body.period],
      );
      added += rows.length;
    }
    return reply.code(201).send({ added, ignored: lines.length - added });
  });

  const toggle = {
    params: { type: 'object', properties: { id: { type: 'integer', minimum: 1, maximum: 2147483647 } } },
    body: { type: 'object', required: ['active'], properties: { active: { type: 'boolean' } } },
  };

  app.put('/admin/quotes/:id', guarded(toggle), async (request, reply) => {
    await db.query('UPDATE quotes SET active = $1 WHERE id = $2', [request.body.active, request.params.id]);
    return reply.code(204).send();
  });
}
