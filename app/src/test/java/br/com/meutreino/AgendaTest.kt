package br.com.meutreino

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgendaTest {
    private val zone = ZoneOffset.UTC
    private fun millis(text: String) = LocalDateTime.parse(text).toInstant(zone).toEpochMilli()
    private fun event(start: String, repeat: Int = 0) = CalendarEvent(1, "Treino de pernas", millis(start), repeat)

    @Test
    fun oneOffEventHappensOnce() {
        val event = event("2026-12-01T18:00")
        assertEquals(millis("2026-12-01T18:00"), event.next(millis("2026-11-30T09:00"), zone))
        assertNull(event.next(millis("2026-12-01T18:00"), zone))
        assertNull(event.next(millis("2026-12-05T00:00"), zone))
        assertTrue(event.occursOn(LocalDate.of(2026, 12, 1), zone))
        assertFalse(event.occursOn(LocalDate.of(2026, 12, 8), zone))
    }

    @Test
    fun weeklyEventRepeatsOnTheSameWeekdayAndHour() {
        val event = event("2026-12-01T18:00", repeat = 7)
        // antes do primeiro dia vale o primeiro dia
        assertEquals(millis("2026-12-01T18:00"), event.next(millis("2026-11-20T00:00"), zone))
        // no mesmo dia, depois da hora, vai para a semana seguinte
        assertEquals(millis("2026-12-08T18:00"), event.next(millis("2026-12-01T18:00"), zone))
        assertEquals(millis("2026-12-08T18:00"), event.next(millis("2026-12-08T17:59"), zone))
        assertEquals(millis("2027-01-05T18:00"), event.next(millis("2026-12-29T19:00"), zone))
        assertTrue(event.occursOn(LocalDate.of(2026, 12, 22), zone))
        assertFalse(event.occursOn(LocalDate.of(2026, 12, 23), zone))
        assertFalse(event.occursOn(LocalDate.of(2026, 11, 24), zone))
    }

    @Test
    fun dailyEventAlwaysHasANextTime() {
        val event = event("2026-01-01T07:30", repeat = 1)
        assertEquals(millis("2026-11-30T07:30"), event.next(millis("2026-11-29T08:00"), zone))
        assertEquals(millis("2026-12-01T07:30"), event.next(millis("2026-11-30T07:30"), zone))
        assertTrue(event.occursOn(LocalDate.of(2030, 6, 15), zone))
    }

    @Test
    fun updateCheckReadsTheVersionFromTheReleaseTag() {
        // a automação publica "android-<execução>-<tentativa>" e grava no APK o código "execução + 100"
        assertEquals(109, Updates.versionCode("android-9-1"))
        assertEquals(223, Updates.versionCode(" android-123-2 "))
        assertNull(Updates.versionCode("v2.1"))
        assertNull(Updates.versionCode("android-9-1/../x"))
        assertNull(Updates.versionCode(""))
    }
}
