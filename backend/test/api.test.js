import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { randomBytes, sign, X509Certificate } from 'node:crypto';
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { after, before, test } from 'node:test';
import { buildApp } from '../src/app.js';
import { openDb } from '../src/db.js';
import { idTokenVerifier } from '../src/firebase.js';
import { localMoment, sendDue } from '../src/push.js';
import { buildSchedule, timesFor } from '../src/schedule.js';
import { verifyAppleTransaction } from '../src/stores.js';

let db, app;
const adminPassword = 'senha-de-admin-teste';

before(async () => {
  db = await openDb({ url: process.env.TEST_DATABASE_URL });
  app = await buildApp({
    db,
    adminPassword,
    allowTestPurchases: true,
    // Firebase de mentira: o token é "uid:e-mail".
    verifyIdToken: async (token) => {
      const [uid, email] = token.split(':');
      if (!uid || !email) throw new Error('inválido');
      return { uid, email, name: '' };
    },
  });
});
after(async () => {
  await app.close();
  await db.close();
});

const call = (method, url, payload, token, headers = {}) =>
  app.inject({ method, url, payload, headers: token ? { authorization: `Bearer ${token}`, ...headers } : headers });

let counter = 0;
async function newUser() {
  return `usuario${Date.now()}${counter++}:ana@exemplo.com`;
}

const preferences = { perDay: 3, periods: ['MORNING', 'NIGHT'], times: [], categories: [] };
const premiumPreferences = { perDay: 5, periods: ['MORNING'], times: ['06:00', '09:00', '12:30', '18:00', '23:00'], categories: ['CALMA'] };
const buy = (token, purchaseToken) => call('POST', '/subscription/google', { productId: 'premium_monthly', purchaseToken }, token);

test('sem login do Firebase não há acesso', async () => {
  assert.equal((await call('GET', '/schedule?from=2026-12-09')).statusCode, 401);
  assert.equal((await call('GET', '/schedule?from=2026-12-09', null, 'lixo')).statusCode, 401);
});

test('o primeiro acesso cria o usuário com o e-mail do Firebase', async () => {
  const token = await newUser();
  assert.equal((await call('GET', '/me', null, token)).json().email, 'ana@exemplo.com');
});

test('começa sem configuração e salva a escolha', async () => {
  const token = await newUser();
  assert.equal((await call('GET', '/preferences', null, token)).json().configured, false);
  const saved = (await call('PUT', '/preferences', preferences, token)).json();
  assert.equal(saved.configured, true);
  assert.equal(saved.perDay, 3);
  const plan = (await call('GET', '/schedule?from=2026-12-09&days=7', null, token)).json();
  assert.equal(plan.length, 21);
  assert.equal(new Set(plan.map((m) => m.quote.id)).size, 21);
  assert.deepEqual(plan, (await call('GET', '/schedule?from=2026-12-09&days=7', null, token)).json());
});

test('grátis não passa dos limites; Premium libera e volta ao grátis quando vence', async () => {
  const token = await newUser();
  assert.equal((await call('PUT', '/preferences', premiumPreferences, token)).statusCode, 402);
  assert.equal((await buy(token, `test:${randomBytes(8).toString('hex')}`)).json().premium, true);
  assert.equal((await call('PUT', '/preferences', premiumPreferences, token)).statusCode, 200);
  const premium = (await call('GET', '/schedule?from=2026-12-09', null, token)).json();
  assert.deepEqual(premium.map((m) => m.time), premiumPreferences.times);
  assert.ok(premium.every((m) => m.quote.category === 'CALMA'));

  await db.query(`UPDATE subscriptions SET expires_at = now() - interval '1 day'`);
  const free = (await call('GET', '/schedule?from=2026-12-09', null, token)).json();
  assert.equal(free.length, 3);
  assert.ok(free.every((m) => !['FOCO', 'AUTOESTIMA', 'CALMA'].includes(m.quote.category)));
});

test('uma compra vale para uma conta por vez', async () => {
  const [first, second] = [await newUser(), await newUser()];
  await call('GET', '/me', null, second);
  await buy(first, 'test:mesma-compra');
  await buy(second, 'test:mesma-compra');
  assert.equal((await call('GET', '/me', null, first)).json().premium, false);
  assert.equal((await call('GET', '/me', null, second)).json().premium, true);
});

test('favoritos e exclusão da conta', async () => {
  const token = await newUser();
  const [message] = (await call('GET', '/schedule?from=2026-12-09', null, token)).json();
  await call('PUT', `/favorites/${message.quote.id}`, null, token);
  assert.equal((await call('GET', '/favorites', null, token)).json().length, 1);
  await call('DELETE', `/favorites/${message.quote.id}`, null, token);
  assert.equal((await call('GET', '/favorites', null, token)).json().length, 0);
  assert.equal((await call('DELETE', '/me', null, token)).statusCode, 204);
  assert.equal((await call('GET', '/favorites', null, token)).json().length, 0);
});

test('admin publica frases só com a senha', async () => {
  const body = { text: 'Frase nova de teste.\nOutra frase de teste.\nFrase nova de teste.', category: 'MOTIVACAO', period: 'ANY' };
  assert.equal((await call('POST', '/admin/quotes', body, null, { 'x-admin-password': 'errada' })).statusCode, 401);
  const response = await call('POST', '/admin/quotes', body, null, { 'x-admin-password': adminPassword });
  assert.deepEqual(response.json(), { added: 2, ignored: 1 });
});

test('horários são distribuídos pelos períodos', () => {
  assert.deepEqual(timesFor({ perDay: 1, periods: ['MORNING'], times: [] }), ['09:00']);
  const times = timesFor({ perDay: 10, periods: ['NIGHT', 'MORNING', 'AFTERNOON'], times: [] });
  assert.equal(new Set(times).size, 10);
  assert.deepEqual(times, [...times].sort());
});

test('com poucas frases o plano repete em vez de quebrar', () => {
  const quotes = [{ id: 1, text: 'a', category: 'CALMA', period: 'ANY' }];
  const plan = buildSchedule({ userId: 1, from: '2026-12-09', days: 2, preferences: { perDay: 3, periods: ['MORNING'], times: [], categories: ['CALMA'] }, quotes });
  assert.equal(plan.length, 6);
});

// Monta uma "Apple" de mentira para conferir a validação da assinatura de ponta a ponta.
function fakeApple() {
  const dir = mkdtempSync(join(tmpdir(), 'apple-'));
  const openssl = (...args) => execFileSync('openssl', args, { cwd: dir, stdio: 'pipe' });
  const key = (name) => openssl('ecparam', '-name', 'prime256v1', '-genkey', '-noout', '-out', `${name}.key`);
  ['root', 'mid', 'leaf'].forEach(key);
  openssl('req', '-x509', '-new', '-key', 'root.key', '-subj', '/CN=Raiz', '-days', '2', '-out', 'root.pem');
  const issue = (name, issuer, extensions) => {
    writeFileSync(join(dir, `${name}.ext`), extensions);
    openssl('req', '-new', '-key', `${name}.key`, '-subj', `/CN=${name}`, '-out', `${name}.csr`);
    openssl('x509', '-req', '-in', `${name}.csr`, '-CA', `${issuer}.pem`, '-CAkey', `${issuer}.key`, '-CAcreateserial', '-days', '1', '-extfile', `${name}.ext`, '-out', `${name}.pem`);
  };
  issue('mid', 'root', 'basicConstraints=critical,CA:TRUE\n1.2.840.113635.100.6.2.1=DER:0500\n');
  issue('leaf', 'mid', '1.2.840.113635.100.6.11.1=DER:0500\n');
  const certificates = ['leaf', 'mid', 'root'].map((n) => new X509Certificate(readFileSync(join(dir, `${n}.pem`))));
  const privateKey = readFileSync(join(dir, 'leaf.key'), 'utf8');
  rmSync(dir, { recursive: true });
  const encode = (value) => Buffer.from(JSON.stringify(value)).toString('base64url');
  const make = (payload) => {
    const unsigned = `${encode({ alg: 'ES256', x5c: certificates.map((c) => c.raw.toString('base64')) })}.${encode(payload)}`;
    return `${unsigned}.${sign('sha256', Buffer.from(unsigned), { key: privateKey, dsaEncoding: 'ieee-p1363' }).toString('base64url')}`;
  };
  return { make, rootFingerprint: certificates[2].fingerprint256 };
}

test('compra da Apple: aceita a assinada e recusa falsificação', () => {
  const { make, rootFingerprint } = fakeApple();
  const payload = { bundleId: 'app.phrases.daily', productId: 'premium_yearly', originalTransactionId: '1', expiresDate: Date.now() + 1000, environment: 'Production' };
  const jws = make(payload);
  assert.equal(verifyAppleTransaction(jws, { rootFingerprint }).productId, 'premium_yearly');
  // Raiz que não é a da Apple.
  assert.throws(() => verifyAppleTransaction(jws));
  // Conteúdo adulterado depois de assinado.
  const [header, , signature] = jws.split('.');
  const forged = Buffer.from(JSON.stringify({ ...payload, expiresDate: Date.now() + 9e10 })).toString('base64url');
  assert.throws(() => verifyAppleTransaction(`${header}.${forged}.${signature}`, { rootFingerprint }));
  assert.throws(() => verifyAppleTransaction(make({ ...payload, bundleId: 'outro.app' }), { rootFingerprint }));
  // Compra local do Xcode só vale em desenvolvimento.
  const local = make({ ...payload, environment: 'Xcode' });
  assert.throws(() => verifyAppleTransaction(local));
  assert.equal(verifyAppleTransaction(local, { allowTest: true }).productId, 'premium_yearly');
});

test('avisos pelo Firebase: só no horário, uma vez, e aparelho morto é esquecido', async () => {
  const token = await newUser();
  await call('PUT', '/preferences', { perDay: 1, periods: ['MORNING'], times: [], categories: [] }, token);
  const fcm = 'fcm-token-de-teste-' + randomBytes(8).toString('hex');
  assert.equal((await call('PUT', '/devices', { token: fcm, timezone: 'America/Sao_Paulo', platform: 'ANDROID' }, token)).statusCode, 204);
  assert.equal((await call('PUT', '/devices', { token: fcm, timezone: 'Mundo/Nada', platform: 'ANDROID' }, token)).statusCode, 400);

  // 09:00 em São Paulo (UTC-3) são 12:00 UTC.
  const sent = [];
  const send = async (message) => { sent.push(message); return true; };
  const at = new Date('2026-12-09T12:00:00Z');
  assert.equal(localMoment('America/Sao_Paulo', at).time, '09:00');
  const before = sent.length;
  await sendDue({ db, send, at: new Date('2026-12-09T12:01:00Z'), log: console });
  assert.equal(sent.filter((m) => m.token === fcm).length, 0);
  await sendDue({ db, send, at, log: console });
  await sendDue({ db, send, at, log: console });
  const mine = sent.filter((m) => m.token === fcm);
  assert.equal(mine.length, 1);
  assert.equal(mine[0].title, 'Frase do Dia');
  assert.ok(mine[0].body.length > 5 && sent.length >= before + 1);

  await sendDue({ db, send: async () => false, at: new Date('2026-12-10T12:00:00Z'), log: console });
  const { rows } = await db.query('SELECT 1 FROM devices WHERE token = $1', [fcm]);
  assert.equal(rows.length, 0);
});

// Um "Google" de mentira: chave RSA e certificado gerados na hora.
function fakeGoogle(projectId) {
  const dir = mkdtempSync(join(tmpdir(), 'google-'));
  const run = (...args) => execFileSync('openssl', args, { cwd: dir, stdio: 'pipe' });
  run('req', '-x509', '-newkey', 'rsa:2048', '-nodes', '-keyout', 'k.pem', '-out', 'c.pem', '-subj', '/CN=teste', '-days', '2');
  const pem = readFileSync(join(dir, 'c.pem'), 'utf8');
  const privateKey = readFileSync(join(dir, 'k.pem'), 'utf8');
  rmSync(dir, { recursive: true });
  const encode = (value) => Buffer.from(JSON.stringify(value)).toString('base64url');
  const make = (overrides = {}, kid = 'k1') => {
    const now = Math.floor(Date.now() / 1000);
    const unsigned = `${encode({ alg: 'RS256', kid })}.${encode({
      aud: projectId, iss: `https://securetoken.google.com/${projectId}`, sub: 'uid-1', email: 'a@b.com',
      iat: now, exp: now + 3600, ...overrides,
    })}`;
    return `${unsigned}.${sign('RSA-SHA256', Buffer.from(unsigned), privateKey).toString('base64url')}`;
  };
  const fetch = async () => ({ ok: true, headers: new Headers({ 'cache-control': 'max-age=3600' }), json: async () => ({ k1: pem }) });
  return { make, fetch };
}

test('ID token do Firebase: aceita o certo e recusa o resto', async () => {
  const { make, fetch } = fakeGoogle('meu-projeto');
  const verify = idTokenVerifier({ projectId: 'meu-projeto', fetch });
  assert.deepEqual(await verify(make()), { uid: 'uid-1', email: 'a@b.com', name: '' });
  await assert.rejects(verify(make({ aud: 'outro-projeto' })));
  await assert.rejects(verify(make({ iss: 'https://securetoken.google.com/outro' })));
  await assert.rejects(verify(make({ exp: Math.floor(Date.now() / 1000) - 10 })));
  await assert.rejects(verify(make({}, 'kid-desconhecido')));
  // Conteúdo trocado depois de assinado.
  const [head, , signature] = make().split('.');
  const forged = Buffer.from(JSON.stringify({ aud: 'meu-projeto', iss: 'https://securetoken.google.com/meu-projeto', sub: 'admin', exp: 9e9, iat: 1 })).toString('base64url');
  await assert.rejects(verify(`${head}.${forged}.${signature}`));
});

test('o servidor sobe só com as configurações básicas (sem injetar verificadores)', async () => {
  const bare = await buildApp({ db, adminPassword: 'x'.repeat(12) });
  assert.equal((await bare.inject({ method: 'GET', url: '/health' })).statusCode, 200);
  // Sem FIREBASE_PROJECT_ID ninguém entra, mas o servidor não cai.
  assert.equal((await bare.inject({ method: 'GET', url: '/me', headers: { authorization: 'Bearer a.b.c' } })).statusCode, 401);
  await bare.close();
});

test('frases próprias: limite grátis, só o dono vê e entram no plano e nos avisos', async () => {
  const token = await newUser();
  const other = await newUser();
  await call('GET', '/me', null, other);
  const made = await call('POST', '/custom-quotes', { text: '  Eu consigo.  ', category: 'MOTIVACAO' }, token);
  assert.equal(made.statusCode, 201);
  assert.equal(made.json().text, 'Eu consigo.');
  assert.equal((await call('POST', '/custom-quotes', { text: '   ', category: 'MOTIVACAO' }, token)).statusCode, 400);
  assert.equal((await call('POST', '/custom-quotes', { text: 'x'.repeat(281), category: 'MOTIVACAO' }, token)).statusCode, 400);
  assert.equal((await call('POST', '/custom-quotes', { text: 'Foco', category: 'FOCO' }, token)).statusCode, 402);

  // Outra conta não vê, não edita e não apaga.
  assert.equal((await call('GET', '/custom-quotes', null, other)).json().items.length, 0);
  assert.equal((await call('PUT', `/custom-quotes/${made.json().id}`, { text: 'roubada', category: 'MOTIVACAO' }, other)).statusCode, 404);
  await call('DELETE', `/custom-quotes/${made.json().id}`, null, other);
  assert.equal((await call('GET', '/custom-quotes', null, token)).json().items.length, 1);

  // Chega ao limite grátis.
  for (let i = 1; i < 10; i++) await call('POST', '/custom-quotes', { text: `Minha frase ${i}`, category: 'REFLEXAO' }, token);
  assert.equal((await call('POST', '/custom-quotes', { text: 'a 11ª', category: 'REFLEXAO' }, token)).statusCode, 402);
  assert.equal((await call('GET', '/custom-quotes', null, token)).json().limit, 10);

  // "Só as minhas": todas as mensagens do plano são próprias.
  await call('PUT', '/preferences', { perDay: 3, periods: ['MORNING', 'AFTERNOON', 'NIGHT'], times: [], categories: [], customMode: 'ONLY_MINE' }, token);
  const plan = (await call('GET', '/schedule?from=2026-12-09&days=3', null, token)).json();
  assert.equal(plan.length, 9);
  assert.ok(plan.every((m) => m.quote.custom && m.quote.id < 0));
  assert.equal((await call('GET', '/preferences', null, token)).json().customMode, 'ONLY_MINE');

  // Misturadas: aparecem frases do catálogo e próprias.
  await call('PUT', '/preferences', { perDay: 3, periods: ['MORNING', 'AFTERNOON', 'NIGHT'], times: [], categories: [], customMode: 'MIXED' }, token);
  const mixed = (await call('GET', '/schedule?from=2026-12-09&days=10', null, token)).json();
  assert.ok(mixed.some((m) => m.quote.custom) && mixed.some((m) => !m.quote.custom));

  // Favoritar frase própria não existe.
  assert.equal((await call('PUT', `/favorites/${plan[0].quote.id}`, null, token)).statusCode, 400);

  // Avisos pelo Firebase também usam as frases próprias.
  await call('PUT', '/preferences', { perDay: 1, periods: ['MORNING'], times: [], categories: [], customMode: 'ONLY_MINE' }, token);
  const fcm = 'fcm-proprias-' + randomBytes(10).toString('hex');
  await call('PUT', '/devices', { token: fcm, timezone: 'America/Sao_Paulo', platform: 'ANDROID' }, token);
  const sent = [];
  await sendDue({ db, send: async (m) => { sent.push(m); return true; }, at: new Date('2026-12-09T12:00:00Z'), log: console });
  const mine = sent.find((m) => m.token === fcm);
  const own = (await call('GET', '/custom-quotes', null, token)).json().items.map((q) => q.text);
  assert.ok(mine && own.includes(mine.body));

  // Excluir a conta apaga as frases.
  await call('DELETE', '/me', null, token);
  const { rows } = await db.query("SELECT count(*)::int AS n FROM custom_quotes WHERE text LIKE 'Minha frase%'");
  assert.equal(rows[0].n, 0);
});

test('sequência: conta dias, perdoa um dia perdido, ignora repetição e nunca deixa adiantar', async () => {
  const { openDay, EMPTY } = await import('../src/streak.js');
  let r = openDay(EMPTY, '2026-12-01', false);
  assert.equal(r.state.current, 1);
  assert.equal(openDay(r.state, '2026-12-01', false).openedToday, false);
  r = openDay(r.state, '2026-12-02', false);
  assert.equal(r.state.current, 2);
  // Perde 1 dia: perdão grátis do mês.
  r = openDay(r.state, '2026-12-04', false);
  assert.deepEqual([r.state.current, r.forgiven], [3, true]);
  // Perde outro dia no mesmo mês: sem perdão grátis, recomeça; o recorde fica.
  r = openDay(r.state, '2026-12-06', false);
  assert.deepEqual([r.state.current, r.state.best], [1, 3]);
  // Premium tem 2 perdões; mês novo zera o uso.
  let p = openDay(EMPTY, '2026-12-01', true);
  p = openDay(p.state, '2026-12-03', true);
  p = openDay(p.state, '2026-12-05', true);
  assert.equal(p.state.current, 3);
  p = openDay(p.state, '2026-12-07', true);
  assert.equal(p.state.current, 1);
  let m = openDay({ ...EMPTY, current: 6, best: 6, lastDay: '2026-12-30', forgiveMonth: '2026-12', forgivesUsed: 1 }, '2027-01-01', false);
  assert.deepEqual([m.state.current, m.forgiven, m.milestone], [7, true, 7]);

  const token = await newUser();
  const today = new Date().toISOString().slice(0, 10);
  const first = (await call('POST', '/streak/open', { day: today }, token)).json();
  assert.deepEqual([first.current, first.best, first.openedToday], [1, 1, true]);
  assert.equal((await call('POST', '/streak/open', { day: today }, token)).json().openedToday, false);
  assert.equal((await call('POST', '/streak/open', { day: '2030-01-01' }, token)).statusCode, 400);
  assert.equal((await call('POST', '/streak/open', { day: 'ontem' }, token)).statusCode, 400);
});

test('aviso de sequência às 20h só para quem ainda não abriu hoje, uma vez', async () => {
  const token = await newUser();
  await call('PUT', '/preferences', preferences, token);
  const uid = token.split(':')[0];
  await db.query("INSERT INTO streaks (user_id, current, best, last_day) VALUES ($1, 5, 5, '2026-12-08')", [uid]);
  const fcm = 'fcm-streak-' + randomBytes(10).toString('hex');
  await call('PUT', '/devices', { token: fcm, timezone: 'America/Sao_Paulo', platform: 'ANDROID' }, token);
  const sent = [];
  const run = () => sendDue({ db, send: async (m) => { sent.push(m); return true; }, at: new Date('2026-12-09T23:00:00Z'), log: console });
  await run();
  await run();
  const mine = sent.filter((m) => m.token === fcm && m.body.includes('sequência'));
  assert.equal(mine.length, 1);
  assert.match(mine[0].body, /5 dias/);
  // Quem já abriu hoje não recebe.
  await db.query("UPDATE streaks SET last_day = '2026-12-09' WHERE user_id = $1", [uid]);
  await db.query('DELETE FROM push_log WHERE token = $1', [fcm]);
  sent.length = 0;
  await run();
  assert.equal(sent.filter((m) => m.token === fcm && m.body.includes('sequência')).length, 0);
});
