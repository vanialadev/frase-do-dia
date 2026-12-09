import { CATEGORIES } from './catalog.js';

/**
 * As frases de um usuário: catálogo (só categorias liberadas) e as próprias.
 * Frase própria tem id negativo (o id dela com o sinal trocado) para nunca bater com o catálogo.
 */
export async function quotesFor({ db, userId, premium, customMode }) {
  const own = (await db.query('SELECT id, text, category FROM custom_quotes WHERE user_id = $1 ORDER BY id', [userId])).rows
    .map((q) => ({ id: -q.id, text: q.text, category: q.category, period: 'ANY', custom: true }));
  // "Só as minhas" sem nenhuma frase própria volta ao catálogo, em vez de ficar sem nada.
  if (customMode === 'ONLY_MINE' && own.length) return own;
  const open = CATEGORIES.filter((c) => premium || !c.premium).map((c) => c.id);
  const { rows } = await db.query('SELECT id, text, category, period FROM quotes WHERE active');
  return [...rows.filter((q) => open.includes(q.category)), ...own];
}
