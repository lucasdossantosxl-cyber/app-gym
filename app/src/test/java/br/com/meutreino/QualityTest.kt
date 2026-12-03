package br.com.meutreino

import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QualityTest {
    private val zone = ZoneId.of("America/Sao_Paulo")
    private val bench = Exercise(name = "Supino", ref = "supino", sets = "2", target = "8", increment = "2,5")
    private fun millis(day: String, hour: Int = 12) = LocalDate.parse(day).atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun session(day: String, vararg entries: Entry) = Session(Workout(1, null, "Treino", millis(day), "[]"), entries.toList())
    private fun warm(load: String, reps: String) = SetEntry(load, reps, kind = SetKind.Warmup.key)

    @Test
    fun warmupsStayOutOfVolumeRecordsAndProgression() {
        val entry = Entry(bench, listOf(warm("100", "5"), SetEntry("60", "8"), SetEntry("60", "8")))
        assertEquals("960", entry.volume().plain())
        assertEquals("60", entry.bestLoad()?.plain())
        assertEquals(16, entry.reps())
        assertTrue(entry.readyToIncrease())
        assertEquals("62,5", entry.nextLoad())
        assertEquals(Suggestion("62,5", "8", true), suggestion(bench, entry))
        assertEquals("100 kg × 5 A · 60 kg × 8 · 60 kg × 8", entry.summary())
    }

    @Test
    fun dropSetsCountForVolumeButNotForProgression() {
        val entry = Entry(bench, listOf(SetEntry("60", "8"), SetEntry("60", "8"), SetEntry("40", "6", kind = SetKind.Drop.key)))
        assertEquals("1200", entry.volume().plain())
        assertTrue(entry.readyToIncrease())
    }

    @Test
    fun setKindAndEffortSurviveEncoding() {
        val entries = listOf(Entry(bench, listOf(warm("20", "10"), SetEntry("60", "8", effort = "9"), SetEntry("60", "7", kind = "f"))))
        assertEquals(entries, entries.encodeEntries().decodeEntries())
        // registros antigos não têm tipo nem esforço; um tipo desconhecido vira série normal
        val old = """[{"exercise":{"id":"1","name":"Supino","cardio":false,"unit":"kg","sets":"1","target":""},
            "series":[{"first":"50","second":"5","kind":"zz"}]}]""".decodeEntries()
        assertEquals(SetEntry("50", "5"), old.single().sets.single())
    }

    @Test
    fun trendComparesLoadThenReps() {
        val before = SetEntry("60", "8")
        assertEquals(Trend.Up, trend(SetEntry("62,5", "5"), before))
        assertEquals(Trend.Up, trend(SetEntry("60", "9"), before))
        assertEquals(Trend.Same, trend(SetEntry("60,0", "8"), before))
        assertEquals(Trend.Down, trend(SetEntry("60", "7"), before))
        assertNull(trend(SetEntry("60", ""), before))
        assertNull(trend(SetEntry("60", "8"), null))
        assertNull(trend(warm("60", "8"), warm("50", "8")))
        assertNull(trend(SetEntry("60", "8", kind = "d"), before))
    }

    @Test
    fun recordsNeedHistoryAndCoverLoadOneRepMaxAndReps() {
        val history = listOf(session("2026-11-01", Entry(bench, listOf(SetEntry("60", "8"), SetEntry("50", "10")))))
        val bests = history.bestsBefore(millis("2026-11-10"))[bench.historyKey()]
        fun records(vararg sets: SetEntry) = Entry(bench, sets.toList()).records(bests).map { it.label }
        assertEquals(listOf("Carga", "1RM estimado"), records(SetEntry("65", "6")))
        assertEquals(listOf("1RM estimado", "Repetições"), records(SetEntry("60", "9")))
        assertEquals(listOf("Repetições"), records(SetEntry("50", "11")))
        assertEquals(emptyList<String>(), records(SetEntry("60", "8")))
        assertEquals(emptyList<String>(), records(warm("100", "5")))
        assertEquals(emptyList<String>(), Entry(bench, listOf(SetEntry("100", "5"))).records(null))
        assertEquals("11 com 50 kg", Entry(bench, listOf(SetEntry("50,0", "11"))).records(bests).single().value)
        // o próprio dia não entra na base de comparação
        assertNull(history.bestsBefore(millis("2026-11-01"))[bench.historyKey()])
    }

    @Test
    fun weekStreakToleratesAnEmptyCurrentWeek() {
        val today = LocalDate.parse("2026-12-03") // quinta-feira
        val entry = Entry(bench, listOf(SetEntry("60", "8")))
        val weeks = listOf("2026-11-24", "2026-11-18", "2026-11-16", "2026-11-10", "2026-10-20", "2026-10-13").map { session(it, entry) }
        assertEquals(Streak(3, 3, 0), weeks.weekStreak(today))
        assertEquals(Streak(4, 4, 1), (weeks + session("2026-11-30", entry)).weekStreak(today))
        assertEquals(Streak(0, 2, 0), weeks.drop(1).drop(3).weekStreak(today))
        assertEquals(Streak(0, 0, 0), emptyList<Session>().weekStreak(today))
    }

    @Test
    fun activityMapEndsInTheCurrentWeek() {
        val today = LocalDate.parse("2026-12-03")
        val heavy = session("2026-12-01", Entry(bench, listOf(SetEntry("100", "10"))))
        val light = session("2026-11-25", Entry(bench, listOf(SetEntry("10", "10"))))
        val empty = session("2026-11-24")
        val map = listOf(heavy, light, empty).activity(4, today)
        assertEquals(4, map.size)
        assertEquals(LocalDate.parse("2026-11-09"), map.first().first().day)
        assertEquals(LocalDate.parse("2026-12-06"), map.last().last().day)
        assertEquals(3, map.last()[1].level)
        assertEquals(1, map[2][2].level)
        assertEquals(1, map[2][1].level)
        assertEquals(0, map[2][0].level)
        assertTrue(map.last()[4].future)
        assertFalse(map.last()[3].future)
    }

    @Test
    fun platesFillEachSideFromTheHeaviest() {
        val load = plates(BigDecimal("82.5"), BigDecimal("20"))!!
        assertEquals(listOf("25", "5", "1,25"), load.perSide.map { it.plain() })
        assertTrue(load.exact)
        val rounded = plates(BigDecimal("63"), BigDecimal("20"))!!
        assertEquals("62,5", rounded.total.plain())
        assertFalse(rounded.exact)
        assertEquals(emptyList<BigDecimal>(), plates(BigDecimal("20"), BigDecimal("20"))!!.perSide)
        assertNull(plates(BigDecimal("15"), BigDecimal("20")))
    }

    private val catalog = Catalog(listOf(CatalogItem("supino-reto", "Supino reto", "Peito", "Barra", false, "2,5", listOf("bench press"), "")))

    @Test
    fun importsStrongExport() {
        val csv = """
            Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,Notes,Workout Notes,RPE
            2024-01-05 18:30:00,§Push, day§,1h 5m,Bench Press,W,40,10,0,0,,§Felt §§good§§§,
            2024-01-05 18:30:00,§Push, day§,1h 5m,Bench Press,1,80.5,8,0,0,,,8.5
            2024-01-05 18:30:00,§Push, day§,1h 5m,Bench Press,D,60,6,0,0,,,
            2024-01-05 18:30:00,§Push, day§,1h 5m,Running,1,0,0,5.2,1800,,,
            2024-01-07 09:00:00,Legs,45m,Odd Machine,1,100,12,0,0,,,
        """.trimIndent().replace('§', '"')
        assertTrue(HistoryImport.looksLikeHistory(csv))
        val preview = HistoryImport.parse(csv, "strong.csv", catalog, zone = zone)!!
        assertEquals(2, preview.workouts.size)
        assertEquals(5, preview.sets)
        val push = preview.workouts.first()
        assertEquals("Push, day", push.name)
        assertEquals(3900L, push.seconds)
        assertEquals("Felt \"good\"", push.note)
        assertEquals(LocalDate.parse("2024-01-05"), java.time.Instant.ofEpochMilli(push.date).atZone(zone).toLocalDate())
        val benchEntry = push.entries.first()
        assertEquals("supino-reto", benchEntry.exercise.ref)
        assertEquals("Supino reto", benchEntry.exercise.name)
        assertEquals(listOf(SetEntry("40", "10", kind = "w"), SetEntry("80,5", "8", effort = "8,5"), SetEntry("60", "6", kind = "d")),
            benchEntry.sets)
        val run = push.entries.last()
        assertTrue(run.exercise.cardio)
        assertEquals(SetEntry("30", "5,2"), run.sets.single())
        assertEquals("", preview.workouts.last().entries.single().exercise.ref)
        assertEquals("Odd Machine", preview.workouts.last().entries.single().exercise.name)
    }

    @Test
    fun importsHevyAndFitNotesAndSkipsTakenDays() {
        val hevy = """
            §title§,§start_time§,§end_time§,§description§,§exercise_title§,§superset_id§,§exercise_notes§,§set_index§,§set_type§,§weight_kg§,§reps§,§distance_km§,§duration_seconds§,§rpe§
            §Pull§,§5 Jan 2024, 18:30§,§5 Jan 2024, 19:15§,§§,§Deadlift§,§§,§§,0,§warmup§,60,5,,,
            §Pull§,§5 Jan 2024, 18:30§,§5 Jan 2024, 19:15§,§§,§Deadlift§,§§,§§,1,§failure§,140,3,,,10
        """.trimIndent().replace('§', '"')
        val pull = HistoryImport.parse(hevy, "hevy.csv", catalog, zone = zone)!!.workouts.single()
        assertEquals(2700L, pull.seconds)
        assertEquals(listOf(SetEntry("60", "5", kind = "w"), SetEntry("140", "3", kind = "f", effort = "10")), pull.entries.single().sets)

        val fitnotes = "Date;Exercise;Category;Weight;Weight Unit;Reps;Distance;Distance Unit;Time;Comment\n" +
            "2024-02-01;Bench Press;Chest;135;lbs;5;;;;\n2024-02-02;Bench Press;Chest;60;kg;5;;;;\n"
        val all = HistoryImport.parse(fitnotes, "fitnotes.csv", catalog, zone = zone)!!
        assertEquals(listOf("lb", "kg"), all.workouts.map { it.entries.single().exercise.unit })
        val some = HistoryImport.parse(fitnotes, "fitnotes.csv", catalog, setOf(LocalDate.parse("2024-02-01")), zone)!!
        assertEquals(1, some.workouts.size)
        assertEquals(1, some.skipped)
        assertNull(HistoryImport.parse("# Treino A\n- Supino 3x10", "ficha.md", catalog, zone = zone))
        assertFalse(HistoryImport.looksLikeHistory("Treino A, segunda\nSupino 3x10"))
    }
}
