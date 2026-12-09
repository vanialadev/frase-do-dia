import { createHash } from 'node:crypto';
import { CATEGORIES, LIMITS, PERIODS } from './catalog.js';

// Janelas em minutos a partir da meia-noite.
const WINDOWS = { MORNING: [7 * 60, 11 * 60], AFTERNOON: [12 * 60, 17 * 60], NIGHT: [18 * 60, 22 * 60] };

export const DEFAULTS = { perDay: 1, periods: ['MORNING'], times: [], categories: [], customMode: 'MIXED' };

const clock = (minutes) => `${String(Math.floor(minutes / 60)).padStart(2, '0')}:${String(minutes % 60).padStart(2, '0')}`;

export const periodOf = (time) => (time < '12:00' ? 'MORNING' : time < '18:00' ? 'AFTERNOON' : 'NIGHT');

/** O que vale de verdade: quando o Premium acaba, os limites grátis voltam sem apagar a escolha salva. */
export function effective(preferences, premium) {
  const allowed = CATEGORIES.filter((c) => premium || !c.premium).map((c) => c.id);
  const chosen = preferences.categories.filter((id) => allowed.includes(id));
  return {
    perDay: Math.min(preferences.perDay, premium ? LIMITS.premium : LIMITS.free),
    periods: preferences.periods,
    times: premium ? preferences.times : [],
    categories: chosen.length ? chosen : allowed,
    customMode: preferences.customMode ?? 'MIXED',
  };
}

/** Horários do dia: os escolhidos à mão ou distribuídos pelos períodos marcados. */
export function timesFor({ perDay, periods, times }) {
  if (times.length) return [...times].sort().slice(0, perDay);
  const ordered = PERIODS.filter((p) => periods.includes(p));
  const result = [];
  ordered.forEach((period, index) => {
    const count = Math.floor(perDay / ordered.length) + (index < perDay % ordered.length ? 1 : 0);
    const [start, end] = WINDOWS[period];
    for (let i = 0; i < count; i++) {
      result.push(clock(start + Math.round(((end - start) * (i + 0.5)) / count / 5) * 5));
    }
  });
  return result;
}

const addDays = (date, days) => new Date(Date.parse(date) + days * 86_400_000).toISOString().slice(0, 10);

/**
 * Plano de mensagens de vários dias. É estável: pedir de novo devolve as mesmas frases,
 * e cada pessoa percorre o banco numa ordem própria, sem repetir até acabar.
 */
export function buildSchedule({ userId, from, days, preferences, quotes }) {
  const order = (q) => createHash('sha256').update(`${userId}:${q.id}`).digest('hex');
  const sorted = [...quotes].sort((a, b) => order(a).localeCompare(order(b)));
  // A categoria da frase própria é só um rótulo: ela entra sempre, mesmo fora das categorias marcadas.
  const chosen = sorted.filter((q) => q.custom || preferences.categories.includes(q.category));
  const times = timesFor(preferences);
  const periods = [...new Set(times.map(periodOf))];
  // Cada período do dia tem o seu próprio monte, para uma frase não sair de manhã e de novo à noite.
  const any = chosen.filter((q) => q.period === 'ANY');
  const pools = Object.fromEntries(periods.map((period, turn) => {
    const own = chosen.filter((q) => q.period === period);
    let pool = [...own, ...any.filter((_, i) => i % periods.length === turn)].sort((a, b) => order(a).localeCompare(order(b)));
    if (!pool.length) pool = chosen.length ? chosen : sorted;
    return [period, pool];
  }));
  const plan = [];
  for (let offset = 0; offset < days; offset++) {
    const date = addDays(from, offset);
    const day = Date.parse(date) / 86_400_000;
    times.forEach((time) => {
      const period = periodOf(time);
      const pool = pools[period];
      const samePeriod = times.filter((t) => periodOf(t) === period);
      const { id, text, category, custom } = pool[(day * samePeriod.length + samePeriod.indexOf(time)) % pool.length];
      plan.push({ date, time, quote: { id, text, category, custom: Boolean(custom) } });
    });
  }
  return plan;
}
