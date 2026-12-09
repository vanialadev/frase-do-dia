// Com DATABASE_URL usa um PostgreSQL de verdade. Sem ela, usa o PGlite (Postgres embutido) para desenvolver e testar.
import { SEED } from './seed.js';

const SCHEMA = `
-- id é o uid do Firebase Authentication: senha e e-mail de recuperação ficam com o Firebase.
CREATE TABLE IF NOT EXISTS users (
  id         text PRIMARY KEY,
  name       text NOT NULL,
  email      text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS quotes (
  id         integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  text       text NOT NULL UNIQUE,
  category   text NOT NULL,
  period     text NOT NULL DEFAULT 'ANY',
  active     boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS preferences (
  user_id    text PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  per_day    integer NOT NULL,
  periods    text NOT NULL,
  times      text NOT NULL,
  categories text NOT NULL
);
-- Frases escritas pelo próprio usuário: só ele vê, e somem junto com a conta.
CREATE TABLE IF NOT EXISTS custom_quotes (
  id         integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id    text NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  text       text NOT NULL,
  category   text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS custom_quotes_user ON custom_quotes (user_id);
ALTER TABLE preferences ADD COLUMN IF NOT EXISTS custom_mode text NOT NULL DEFAULT 'MIXED';
CREATE TABLE IF NOT EXISTS favorites (
  user_id    text NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  quote_id   integer NOT NULL REFERENCES quotes(id) ON DELETE CASCADE,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (user_id, quote_id)
);
-- Sequência de leitura: um registro por usuário.
CREATE TABLE IF NOT EXISTS streaks (
  user_id       text PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  current       integer NOT NULL DEFAULT 0,
  best          integer NOT NULL DEFAULT 0,
  last_day      date,
  forgive_month text,
  forgives_used integer NOT NULL DEFAULT 0
);
-- Aparelhos que recebem avisos pelo Firebase Cloud Messaging.
CREATE TABLE IF NOT EXISTS devices (
  token      text PRIMARY KEY,
  user_id    text NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  timezone   text NOT NULL,
  platform   text NOT NULL,
  updated_at timestamptz NOT NULL DEFAULT now()
);
-- O que já foi enviado, para não repetir um aviso.
CREATE TABLE IF NOT EXISTS push_log (
  token text NOT NULL REFERENCES devices(token) ON DELETE CASCADE,
  day   date NOT NULL,
  time  text NOT NULL,
  PRIMARY KEY (token, day, time)
);
-- original_id é a identidade da compra na loja: uma assinatura vale para uma conta por vez.
CREATE TABLE IF NOT EXISTS subscriptions (
  user_id     text PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  platform    text NOT NULL,
  product_id  text NOT NULL,
  original_id text NOT NULL UNIQUE,
  expires_at  timestamptz NOT NULL
);
`;

export async function openDb({ url, dataDir } = {}) {
  const db = url ? await postgres(url) : await embedded(dataDir);
  await db.exec(SCHEMA);
  await seed(db);
  return db;
}

// Só na primeira vez: depois disso quem manda nas frases é a página /admin.
async function seed(db) {
  const { rows } = await db.query('SELECT 1 FROM quotes LIMIT 1');
  if (rows.length) return;
  await db.tx(async (tx) => {
    for (const { text, category, period } of SEED) {
      await tx.query('INSERT INTO quotes (text, category, period) VALUES ($1, $2, $3) ON CONFLICT (text) DO NOTHING', [text, category, period]);
    }
  });
}

async function postgres(url) {
  const { default: pg } = await import('pg');
  const pool = new pg.Pool({ connectionString: url });
  return {
    query: (text, params) => pool.query(text, params),
    exec: (text) => pool.query(text),
    async tx(fn) {
      const client = await pool.connect();
      try {
        await client.query('BEGIN');
        const result = await fn(client);
        await client.query('COMMIT');
        return result;
      } catch (error) {
        await client.query('ROLLBACK');
        throw error;
      } finally {
        client.release();
      }
    },
    close: () => pool.end(),
  };
}

async function embedded(dataDir) {
  const { PGlite } = await import('@electric-sql/pglite');
  const lite = await PGlite.create(dataDir);
  return {
    query: (text, params) => lite.query(text, params),
    exec: (text) => lite.exec(text),
    tx: (fn) => lite.transaction(fn),
    close: () => lite.close(),
  };
}
