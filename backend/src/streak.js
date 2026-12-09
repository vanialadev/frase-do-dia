// Sequência de leitura: toda a regra mora aqui, para valer igual em qualquer aparelho.
export const MILESTONES = [7, 30, 100, 365];
export const FORGIVES = { free: 1, premium: 2 };

const dayNumber = (date) => Date.parse(date) / 86_400_000;

/**
 * Registra que a pessoa abriu a frase em `day` (data local do aparelho).
 * Abrir duas vezes no mesmo dia não muda nada. Perder um único dia gasta um perdão do mês, se houver.
 */
export function openDay(state, day, premium) {
  const month = day.slice(0, 7);
  const used = state.forgiveMonth === month ? state.forgivesUsed : 0;
  const base = { ...state, forgiveMonth: month, forgivesUsed: used };
  if (state.lastDay && dayNumber(day) <= dayNumber(state.lastDay)) return { state, openedToday: false, milestone: null, forgiven: false };

  let current = 1;
  let forgiven = false;
  let forgivesUsed = used;
  if (state.lastDay) {
    const missed = dayNumber(day) - dayNumber(state.lastDay) - 1;
    if (missed === 0) current = state.current + 1;
    else if (missed === 1 && used < (premium ? FORGIVES.premium : FORGIVES.free)) {
      current = state.current + 1;
      forgiven = true;
      forgivesUsed = used + 1;
    }
  }
  const next = { ...base, current, best: Math.max(state.best, current), lastDay: day, forgivesUsed };
  return { state: next, openedToday: true, milestone: MILESTONES.includes(current) ? current : null, forgiven };
}

export const EMPTY = { current: 0, best: 0, lastDay: null, forgiveMonth: null, forgivesUsed: 0 };
