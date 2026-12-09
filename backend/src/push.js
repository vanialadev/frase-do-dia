import { CATEGORIES } from './catalog.js';
import { buildSchedule, DEFAULTS, effective } from './schedule.js';

/** Data e hora de agora no fuso do aparelho. */
export function localMoment(timezone, at = new Date()) {
  const parts = Object.fromEntries(
    new Intl.DateTimeFormat('en-CA', { timeZone: timezone, hourCycle: 'h23', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit' })
      .formatToParts(at).map((p) => [p.type, p.value]),
  );
  return { date: `${parts.year}-${parts.month}-${parts.day}`, time: `${parts.hour}:${parts.minute}` };
}

/** Envia os avisos que estão no horário. Chamado uma vez por minuto. */
export async function sendDue({ db, send, at = new Date(), log = console }) {
  const { rows: devices } = await db.query(
    `SELECT d.token, d.user_id, d.timezone, p.per_day, p.periods, p.times, p.categories,
            EXISTS (SELECT 1 FROM subscriptions s WHERE s.user_id = d.user_id AND s.expires_at > now()) AS premium
     FROM devices d JOIN preferences p ON p.user_id = d.user_id`,
  );
  if (!devices.length) return 0;
  const { rows: all } = await db.query('SELECT id, text, category, period FROM quotes WHERE active');
  let sent = 0;
  for (const device of devices) {
    try {
      let moment;
      try { moment = localMoment(device.timezone, at); } catch { continue; }
      const open = CATEGORIES.filter((c) => device.premium || !c.premium).map((c) => c.id);
      const preferences = effective({
        ...DEFAULTS, perDay: device.per_day, periods: JSON.parse(device.periods),
        times: JSON.parse(device.times), categories: JSON.parse(device.categories),
      }, device.premium);
      const [message] = buildSchedule({
        userId: device.user_id, from: moment.date, days: 1, preferences, quotes: all.filter((q) => open.includes(q.category)),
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
