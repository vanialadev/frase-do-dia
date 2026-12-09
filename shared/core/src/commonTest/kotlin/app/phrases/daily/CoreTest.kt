package app.phrases.daily

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CoreTest {
    private fun message(time: String, id: Int, date: String = "2026-12-09") =
        Message(date, time, Quote(id, "frase $id", "CALMA"))

    private val plan = listOf(message("09:00", 1), message("15:00", 2), message("20:00", 3), message("09:00", 4, "2026-12-10"))

    @Test
    fun showsArrivedMessagesNewestFirst() {
        val today = Today.of(plan, Moment("2026-12-09", "16:00"))
        assertEquals(listOf(2, 1), today.messages.map { it.quote.id })
        assertEquals("20:00", today.nextTime)
    }

    @Test
    fun beforeTheFirstTimeShowsTheFirstOne() {
        val today = Today.of(plan, Moment("2026-12-09", "06:00"))
        assertEquals(listOf(1), today.messages.map { it.quote.id })
        assertEquals("15:00", today.nextTime)
    }

    @Test
    fun planNeverPassesSixtyNotifications() {
        for (perDay in 1..10) assertEquals(true, daysToPlan(perDay) * perDay <= 60)
    }

    @Test
    fun validatesRegistration() {
        assertNull(Validators.register("Ana", "ana@exemplo.com", "12345678"))
        assertNotNull(Validators.register("Ana", "ana", "12345678"))
        assertNotNull(Validators.register("Ana", "ana@exemplo.com", "123"))
    }
}
