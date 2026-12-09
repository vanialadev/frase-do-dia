package app.phrases.daily

import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Data "AAAA-MM-DD" e hora "HH:MM" no fuso do aparelho. */
data class Moment(val date: String, val time: String) {
    companion object {
        fun now(): Moment {
            val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
            val time = "${now.hour.toString().padStart(2, '0')}:${now.minute.toString().padStart(2, '0')}"
            return Moment(now.date.toString(), time)
        }
    }
}

/** O que a tela "Hoje" mostra: as mensagens que já chegaram e a hora da próxima. */
data class Today(val messages: List<Message>, val nextTime: String?) {
    companion object {
        fun of(plan: List<Message>, moment: Moment): Today {
            val day = plan.filter { it.date == moment.date }
            // Antes do primeiro horário já mostramos a primeira, para a tela não ficar vazia.
            val arrived = day.filter { it.time <= moment.time }.ifEmpty { day.take(1) }
            return Today(arrived.reversed(), day.getOrNull(arrived.size)?.time)
        }
    }
}

/** O iOS aceita no máximo 64 avisos agendados: por isso o plano cobre no máximo 60. */
fun daysToPlan(perDay: Int): Int = (60 / perDay.coerceAtLeast(1)).coerceIn(1, 30)
