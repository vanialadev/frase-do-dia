// Cria o .env com chaves aleatórias, sem sobrescrever um que já exista.
import { randomBytes } from 'node:crypto';
import { readFileSync, writeFileSync } from 'node:fs';

const example = readFileSync(new URL('../.env.example', import.meta.url), 'utf8');
const env = example
  .replace('ADMIN_PASSWORD=', `ADMIN_PASSWORD=${randomBytes(12).toString('base64url')}`);
try {
  writeFileSync(new URL('../.env', import.meta.url), env, { flag: 'wx', mode: 0o600 });
  console.log('.env criado. A senha do /admin está em ADMIN_PASSWORD.');
} catch (error) {
  if (error.code !== 'EEXIST') throw error;
  console.log('.env já existe, nada mudou.');
}
