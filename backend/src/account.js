import { CATEGORIES, CUSTOM, CUSTOM_MODES, LIMITS, PERIODS } from './catalog.js';
import { quotesFor } from './quotes.js';
import { EMPTY, FORGIVES, openDay } from './streak.js';
import { buildSchedule, DEFAULTS, effective } from './schedule.js';
import { PurchaseError } from './stores.js';

/** Rotas que exigem login: conta, preferências, mensagens, favoritos e assinatura. */
export async function accountRoutes(app, { db, verifyIdToken, verifyApple, verifyGoogle }) {
  // O login é do Firebase: o app manda o ID token e aqui só conferimos a assinatura dele.
  app.addHook('onRequest', async (request, reply) => {
    const token = /^Bearer (.+)$/.exec(request.headers.authorization ?? '')?.[1];
    let claims = null;
    try {
      claims = token ? await verifyIdToken(token) : null;
    } catch (error) {
      request.log.debug(error);
    }
    if (!claims) return reply.code(401).send({ error: 'Entre na sua conta de novo.' });
    const { rows } = await db.query(
      `INSERT INTO users (id, name, email) VALUES ($1, $2, $3)
       ON CONFLICT (id) DO UPDATE SET email = $3, name = CASE WHEN $4 THEN $2 ELSE users.name END
       RETURNING id, name, email`,
      [claims.uid, claims.name || claims.email.split('@')[0] || 'Você', claims.email, Boolean(claims.name)],
    );
    request.account = rows[0];
  });

  async function subscription(userId) {
    const { rows } = await db.query('SELECT expires_at FROM subscriptions WHERE user_id = $1 AND expires_at > now()', [userId]);
    return { premium: rows.length > 0, expiresAt: rows[0]?.expires_at.toISOString() ?? null };
  }

  async function savedPreferences(userId) {
    const { rows } = await db.query('SELECT * FROM preferences WHERE user_id = $1', [userId]);
    if (!rows.length) return { ...DEFAULTS, configured: false };
    const row = rows[0];
    return {
      perDay: row.per_day,
      periods: JSON.parse(row.periods),
      times: JSON.parse(row.times),
      categories: JSON.parse(row.categories),
      customMode: row.custom_mode,
      configured: true,
    };
  }

  async function preferencesView(userId) {
    const saved = await savedPreferences(userId);
    const { premium } = await subscription(userId);
    const { perDay, periods, times, categories, customMode } = effective(saved, premium);
    return {
      configured: saved.configured,
      customMode,
      perDay,
      periods,
      times,
      // Vazio = todas as liberadas.
      categories: saved.categories.filter((id) => categories.includes(id)),
      premium,
      limit: premium ? LIMITS.premium : LIMITS.free,
      options: CATEGORIES.map((c) => ({ ...c, locked: c.premium && !premium })),
    };
  }

  app.get('/me', async (request) => {
    const { id, name, email } = request.account;
    return { name, email, ...(await subscription(id)) };
  });

  const device = {
    schema: {
      body: {
        type: 'object',
        required: ['token', 'timezone', 'platform'],
        properties: {
          token: { type: 'string', minLength: 20, maxLength: 4096 },
          timezone: { type: 'string', maxLength: 64 },
          platform: { enum: ['ANDROID', 'IOS'] },
        },
      },
    },
  };

  app.put('/devices', device, async (request, reply) => {
    try {
      new Intl.DateTimeFormat('en', { timeZone: request.body.timezone });
    } catch {
      return reply.code(400).send({ error: 'Fuso horário inválido.' });
    }
    await db.query(
      `INSERT INTO devices (token, user_id, timezone, platform) VALUES ($1, $2, $3, $4)
       ON CONFLICT (token) DO UPDATE SET user_id = $2, timezone = $3, platform = $4, updated_at = now()`,
      [request.body.token, request.account.id, request.body.timezone, request.body.platform],
    );
    return reply.code(204).send();
  });

  app.delete('/devices', { schema: { body: { type: 'object', required: ['token'], properties: { token: { type: 'string', maxLength: 4096 } } } } }, async (request, reply) => {
    await db.query('DELETE FROM devices WHERE token = $1 AND user_id = $2', [request.body.token, request.account.id]);
    return reply.code(204).send();
  });

  app.delete('/me', async (request, reply) => {
    await db.query('DELETE FROM users WHERE id = $1', [request.account.id]);
    return reply.code(204).send();
  });

  app.get('/preferences', async (request) => preferencesView(request.account.id));

  const preferencesSchema = {
    body: {
      type: 'object',
      required: ['perDay', 'periods', 'times', 'categories'],
      properties: {
        perDay: { type: 'integer', minimum: 1, maximum: LIMITS.premium },
        periods: { type: 'array', minItems: 1, uniqueItems: true, items: { enum: PERIODS } },
        times: { type: 'array', maxItems: LIMITS.premium, uniqueItems: true, items: { type: 'string', pattern: '^([01]\\d|2[0-3]):[0-5]\\d$' } },
        categories: { type: 'array', uniqueItems: true, items: { enum: CATEGORIES.map((c) => c.id) } },
        customMode: { enum: CUSTOM_MODES },
      },
    },
  };

  app.put('/preferences', { schema: preferencesSchema }, async (request, reply) => {
    const { perDay, periods, times, categories, customMode = 'MIXED' } = request.body;
    const { premium } = await subscription(request.account.id);
    const locked = categories.some((id) => CATEGORIES.find((c) => c.id === id).premium);
    if (!premium && (perDay > LIMITS.free || times.length || locked)) {
      return reply.code(402).send({ error: 'Isso faz parte do Premium.' });
    }
    if (times.length && times.length !== perDay) {
      return reply.code(400).send({ error: 'Escolha um horário para cada mensagem.' });
    }
    await db.query(
      `INSERT INTO preferences (user_id, per_day, periods, times, categories, custom_mode) VALUES ($1, $2, $3, $4, $5, $6)
       ON CONFLICT (user_id) DO UPDATE SET per_day = $2, periods = $3, times = $4, categories = $5, custom_mode = $6`,
      [request.account.id, perDay, JSON.stringify(periods), JSON.stringify(times), JSON.stringify(categories), customMode],
    );
    return preferencesView(request.account.id);
  });

  // A data vem do aparelho, para o dia virar no fuso de quem usa.
  const scheduleSchema = {
    querystring: {
      type: 'object',
      required: ['from'],
      properties: {
        from: { type: 'string', pattern: '^\\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\\d|3[01])$' },
        days: { type: 'integer', minimum: 1, maximum: 30, default: 1 },
      },
    },
  };

  app.get('/schedule', { schema: scheduleSchema }, async (request) => {
    const { id } = request.account;
    const { premium } = await subscription(id);
    const preferences = effective(await savedPreferences(id), premium);
    // Frases exclusivas nunca saem para quem não é Premium, nem como reserva.
    const quotes = await quotesFor({ db, userId: id, premium, customMode: preferences.customMode });
    return buildSchedule({ userId: id, from: request.query.from, days: request.query.days, preferences, quotes });
  });

  // --- Sequência ---
  async function savedStreak(tx, userId) {
    const { rows } = await tx.query(
      `SELECT current, best, to_char(last_day, 'YYYY-MM-DD') AS last_day, forgive_month, forgives_used FROM streaks WHERE user_id = $1`,
      [userId],
    );
    const r = rows[0];
    return r ? { current: r.current, best: r.best, lastDay: r.last_day, forgiveMonth: r.forgive_month, forgivesUsed: r.forgives_used } : { ...EMPTY };
  }

  const streakView = (state, premium, day, extra = {}) => ({
    current: state.current,
    best: state.best,
    lastDay: state.lastDay,
    forgivesLeft: Math.max(0, (premium ? FORGIVES.premium : FORGIVES.free) - (state.forgiveMonth === day.slice(0, 7) ? state.forgivesUsed : 0)),
    ...extra,
  });

  // O dia vem do aparelho, mas precisa ser "hoje" em algum fuso do mundo: não dá para adiantar a sequência.
  const streakSchema = {
    body: {
      type: 'object',
      required: ['day'],
      properties: { day: { type: 'string', pattern: '^\\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\\d|3[01])$' } },
    },
  };

  app.post('/streak/open', { schema: streakSchema }, async (request, reply) => {
    const { day } = request.body;
    const gap = Math.abs(Date.parse(day) - Date.parse(new Date().toISOString().slice(0, 10))) / 86_400_000;
    if (!(gap <= 1)) return reply.code(400).send({ error: 'A data do aparelho está errada.' });
    const { premium } = await subscription(request.account.id);
    return db.tx(async (tx) => {
      const before = await savedStreak(tx, request.account.id);
      const result = openDay(before, day, premium);
      await tx.query(
        `INSERT INTO streaks (user_id, current, best, last_day, forgive_month, forgives_used) VALUES ($1, $2, $3, $4, $5, $6)
         ON CONFLICT (user_id) DO UPDATE SET current = $2, best = $3, last_day = $4, forgive_month = $5, forgives_used = $6`,
        [request.account.id, result.state.current, result.state.best, result.state.lastDay, result.state.forgiveMonth, result.state.forgivesUsed],
      );
      return streakView(result.state, premium, day, { openedToday: result.openedToday, milestone: result.milestone, forgiven: result.forgiven });
    });
  });

  // --- Frases próprias ---
  const customBody = {
    type: 'object',
    required: ['text', 'category'],
    properties: {
      text: { type: 'string', minLength: 1, maxLength: CUSTOM.maxLength },
      category: { enum: CATEGORIES.map((c) => c.id) },
    },
  };
  const customId = { type: 'object', properties: { id: { type: 'integer', minimum: 1, maximum: 2147483647 } } };

  const customLimit = (premium) => (premium ? CUSTOM.premium : CUSTOM.free);

  /** Confere texto e categoria; devolve a mensagem de erro ou null. */
  function customProblem(text, category, premium) {
    if (!text.trim()) return { code: 400, error: 'Escreva alguma coisa.' };
    if (!premium && CATEGORIES.find((c) => c.id === category).premium) return { code: 402, error: 'Essa categoria faz parte do Premium.' };
    return null;
  }

  app.get('/custom-quotes', async (request) => {
    const { premium } = await subscription(request.account.id);
    const { rows } = await db.query('SELECT id, text, category FROM custom_quotes WHERE user_id = $1 ORDER BY id DESC', [request.account.id]);
    return { items: rows, limit: customLimit(premium), maxLength: CUSTOM.maxLength, premium };
  });

  app.post('/custom-quotes', { schema: { body: customBody } }, async (request, reply) => {
    const { premium } = await subscription(request.account.id);
    const text = request.body.text.trim();
    const problem = customProblem(text, request.body.category, premium);
    if (problem) return reply.code(problem.code).send({ error: problem.error });
    const created = await db.tx(async (tx) => {
      const { rows: count } = await tx.query('SELECT count(*)::int AS n FROM custom_quotes WHERE user_id = $1', [request.account.id]);
      if (count[0].n >= customLimit(premium)) return null;
      const { rows } = await tx.query(
        'INSERT INTO custom_quotes (user_id, text, category) VALUES ($1, $2, $3) RETURNING id, text, category',
        [request.account.id, text, request.body.category],
      );
      return rows[0];
    });
    if (!created) return reply.code(402).send({ error: 'Você chegou ao limite de frases. O Premium libera mais.' });
    return reply.code(201).send(created);
  });

  app.put('/custom-quotes/:id', { schema: { params: customId, body: customBody } }, async (request, reply) => {
    const { premium } = await subscription(request.account.id);
    const text = request.body.text.trim();
    const problem = customProblem(text, request.body.category, premium);
    if (problem) return reply.code(problem.code).send({ error: problem.error });
    const { rows } = await db.query(
      'UPDATE custom_quotes SET text = $3, category = $4 WHERE id = $1 AND user_id = $2 RETURNING id, text, category',
      [request.params.id, request.account.id, text, request.body.category],
    );
    return rows[0] ?? reply.code(404).send({ error: 'Frase não encontrada.' });
  });

  app.delete('/custom-quotes/:id', { schema: { params: customId } }, async (request, reply) => {
    await db.query('DELETE FROM custom_quotes WHERE id = $1 AND user_id = $2', [request.params.id, request.account.id]);
    return reply.code(204).send();
  });

  app.get('/favorites', async (request) => {
    const { rows } = await db.query(
      `SELECT q.id, q.text, q.category FROM favorites f JOIN quotes q ON q.id = f.quote_id
       WHERE f.user_id = $1 ORDER BY f.created_at DESC, q.id DESC`,
      [request.account.id],
    );
    return rows;
  });

  const quoteId = { params: { type: 'object', properties: { id: { type: 'integer', minimum: 1, maximum: 2147483647 } } } };

  app.put('/favorites/:id', { schema: quoteId }, async (request, reply) => {
    await db.query(
      'INSERT INTO favorites (user_id, quote_id) SELECT $1, id FROM quotes WHERE id = $2 ON CONFLICT DO NOTHING',
      [request.account.id, request.params.id],
    );
    return reply.code(204).send();
  });

  app.delete('/favorites/:id', { schema: quoteId }, async (request, reply) => {
    await db.query('DELETE FROM favorites WHERE user_id = $1 AND quote_id = $2', [request.account.id, request.params.id]);
    return reply.code(204).send();
  });

  async function activate(request, reply, platform, check) {
    let purchase;
    try {
      purchase = await check();
    } catch (error) {
      if (error instanceof PurchaseError) return reply.code(400).send({ error: error.message });
      throw error;
    }
    await db.tx(async (tx) => {
      // "Restaurar compras" numa conta nova leva a assinatura para ela.
      await tx.query('DELETE FROM subscriptions WHERE original_id = $1 AND user_id <> $2', [purchase.originalId, request.account.id]);
      await tx.query(
        `INSERT INTO subscriptions (user_id, platform, product_id, original_id, expires_at) VALUES ($1, $2, $3, $4, $5)
         ON CONFLICT (user_id) DO UPDATE SET platform = $2, product_id = $3, original_id = $4, expires_at = $5
         WHERE subscriptions.original_id = $4 OR subscriptions.expires_at < $5`,
        [request.account.id, platform, purchase.productId, purchase.originalId, purchase.expiresAt],
      );
    });
    return subscription(request.account.id);
  }

  const strings = (...names) => ({
    schema: { body: { type: 'object', required: names, properties: Object.fromEntries(names.map((n) => [n, { type: 'string', maxLength: 16000 }])) } },
  });

  app.post('/subscription/apple', strings('transaction'), (request, reply) =>
    activate(request, reply, 'APPLE', async () => verifyApple(request.body.transaction)));

  app.post('/subscription/google', strings('productId', 'purchaseToken'), (request, reply) =>
    activate(request, reply, 'GOOGLE', () => verifyGoogle(request.body)));
}
