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

    @Test
    fun cloudBackupSurvivesPackingInParts() {
        // texto que não comprime bem, para o backup passar do tamanho de uma parte
        val random = java.util.Random(7)
        val json = buildString { repeat(900_000) { append(('a' + random.nextInt(26))) } } + "ação ✓"
        val parts = CloudCodec.pack(json)
        assertTrue(parts.size > 1)
        assertTrue(parts.all { it.length <= CloudCodec.PART })
        assertEquals(json, CloudCodec.unpack(parts))
        assertEquals("{}", CloudCodec.unpack(CloudCodec.pack("{}")))
        assertEquals(64, CloudCodec.mark(json).length)
        assertEquals(CloudCodec.mark("a"), CloudCodec.mark("a"))
        assertFalse(CloudCodec.mark("a") == CloudCodec.mark("b"))
    }

    @Test(expected = Exception::class)
    fun corruptedCloudBackupIsRejected() {
        CloudCodec.unpack(listOf("isto não é um backup"))
    }

    @Test
    fun publicProfileShowsOnlyGeneralNumbers() {
        var id = 1L
        fun session(date: String, minutes: Long) = Entry(Exercise(name = "Supino"), listOf(SetEntry("50", "10"))).let { entry ->
            Session(Workout(id++, null, "Treino", LocalDateTime.parse(date + "T18:00").toInstant(zone).toEpochMilli(),
                listOf(entry).encodeEntries(), minutes * 60), listOf(entry))
        }
        val sessions = listOf(session("2026-11-27", 60), session("2026-11-18", 30), session("2026-11-10", 45), session("2026-09-01", 50))
        val today = LocalDate.of(2026, 11, 30)
        val stats = sessions.publicStats(today, zone)
        assertEquals(4, stats.workouts)
        assertEquals(185L * 60, stats.seconds)
        assertEquals(2000.0, stats.volume, 0.001)
        assertEquals(3, stats.recent)
        // semana atual sem treino: a sequência conta as três semanas anteriores
        assertEquals(3, stats.streak)
        assertEquals(sessions.first().workout.date, stats.lastWorkout)
        assertEquals(PublicStats(), emptyList<Session>().publicStats(today, zone))
    }
}
