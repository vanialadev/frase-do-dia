import { quotesFor } from './quotes.js';
import { buildSchedule, DEFAULTS, effective } from './schedule.js';

/** Data e hora de agora no fuso do aparelho. */
export function localMoment(timezone, at = new Date()) {
  const parts = Object.fromEntries(
    new Intl.DateTimeFormat('en-CA', { timeZone: timezone, hourCycle: 'h23', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit' })
      .formatToParts(at).map((p) => [p.type, p.value]),
  );
  return { date: `${parts.year}-${parts.month}-${parts.day}`, time: `${parts.hour}:${parts.minute}` };
}

const STREAK_REMINDER = '20:00';

/** Envia os avisos que estão no horário. Chamado uma vez por minuto. */
export async function sendDue({ db, send, at = new Date(), log = console }) {
  const { rows: devices } = await db.query(
    `SELECT d.token, d.user_id, d.timezone, p.per_day, p.periods, p.times, p.categories, p.custom_mode,
            EXISTS (SELECT 1 FROM subscriptions s WHERE s.user_id = d.user_id AND s.expires_at > now()) AS premium
     FROM devices d JOIN preferences p ON p.user_id = d.user_id`,
  );
  if (!devices.length) return 0;
  let sent = 0;
  for (const device of devices) {
    try {
      let moment;
      try { moment = localMoment(device.timezone, at); } catch { continue; }
      const preferences = effective({
        ...DEFAULTS, perDay: device.per_day, periods: JSON.parse(device.periods),
        times: JSON.parse(device.times), categories: JSON.parse(device.categories), customMode: device.custom_mode,
      }, device.premium);
      const quotes = await quotesFor({ db, userId: device.user_id, premium: device.premium, customMode: preferences.customMode });
      // Perto das 20h: se a sequência está para quebrar, um aviso gentil (e só um por dia).
      if (moment.time === STREAK_REMINDER) {
        const { rows: streak } = await db.query(
          `SELECT current FROM streaks WHERE user_id = $1 AND current > 0 AND last_day < $2::date`, [device.user_id, moment.date],
        );
        if (streak.length) {
          const { rows: fresh } = await db.query(
            "INSERT INTO push_log (token, day, time) VALUES ($1, $2, 'streak') ON CONFLICT DO NOTHING RETURNING 1", [device.token, moment.date],
          );
          if (fresh.length) {
            const days = streak[0].current;
            const body = `Sua sequência de ${days} ${days === 1 ? 'dia' : 'dias'} está esperando. Abra a frase de hoje para mantê-la.`;
            if (await send({ token: device.token, title: 'Frase do Dia', body })) sent++;
            else await db.query('DELETE FROM devices WHERE token = $1', [device.token]);
          }
        }
      }
      const [message] = buildSchedule({
        userId: device.user_id, from: moment.date, days: 1, preferences, quotes,
      }).filter((m) => m.time === moment.time);
      if (!message) continue;
      // O registro é gravado antes: se o envio falhar, melhor perder um aviso do que mandar dois.
      const { rows } = await db.query(
        'INSERT INTO push_log (token, day, time) VALUES ($1, $2, $3) ON CONFLICT DO NOTHING RETURNING 1',
        [device.token, moment.date, moment.time],
      );
      if (!rows.length) continue;
      if (await send({ token: device.token, title: 'Frase do Dia', body: message.quote.text })) sent++;
      else await db.query('DELETE FROM devices WHERE token = $1', [device.token]);
    } catch (error) {
      log.error(error);
    }
  }
  await db.query(`DELETE FROM push_log WHERE day < current_date - 2`);
  return sent;
}

export function startPushLoop({ db, send, log = console }) {
  const timer = setInterval(() => sendDue({ db, send, log }).catch((error) => log.error(error)), 60_000);
  timer.unref();
  return () => clearInterval(timer);
}
