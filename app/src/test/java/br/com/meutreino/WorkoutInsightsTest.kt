package br.com.meutreino

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutInsightsTest {
    private val bench = Exercise(name = "Supino", ref = "supino")
    private val cardio = Exercise(name = "Corrida", cardio = true)
    private fun session(date: Long, vararg entries: Entry) =
        Session(Workout(1, null, "Treino", date, "[]"), entries.toList())

    @Test
    fun liveTotalsOnlyIncludeValidConfirmedSets() {
        val sets = listOf(SetEntry("10", "2", true), SetEntry("80", "1"), SetEntry("5", "", true), SetEntry(done = true))
        val entries = listOf(bench, bench.copy(unit = "lb"), bench.copy(unit = "placas"))
            .map { Entry(it, sets).completedSets() } +
            Entry(cardio, listOf(SetEntry("15", done = true))).completedSets()
        assertEquals(4, entries.sumOf { it.sets.size })
        assertEquals(0, entries.volumeKg().compareTo("29.07184740".toBigDecimal()))
    }

    @Test
    fun recordUsesAllEarlierSessionsAndMatchesVariantAndUnit() {
        fun strength(load: String, exercise: Exercise = bench) = Entry(exercise, listOf(SetEntry(load, "8")))
        val history = listOf(session(3, strength("99")), session(1, strength("40"), strength("70", bench.copy(unit = "lb"))),
            session(2, strength("32"), strength("80", bench.copy(variant = "unilateral"))))
        val best = history.bestLoadsBefore(3)[bench.historyKey()]
        fun record(load: String, done: Boolean = true) =
            Entry(bench, listOf(SetEntry(load, "5", done))).completedSets().loadRecord(best)
        assertEquals("40", best?.plain())
        assertEquals("40,25", record("40,25")?.plain())
        assertNull(record("40,0"))
        assertNull(record("50", done = false))
        assertNull(strength("50").loadRecord(null))
    }

    @Test
    fun monthlyGroupsIncludeOldRecordsAndKeepUnclassifiedStrengthSets() {
        val catalog = Catalog(listOf(CatalogItem("supino", "Supino", "Peito", "Barra", false, "", emptyList(), "")))
        fun day(date: String) = LocalDate.parse(date).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val recorded = listOf(SetEntry("0", "8"), SetEntry("20", "5", true), SetEntry("5", ""), SetEntry())
        val entry = Entry(bench.copy(variant = "unilateral"), recorded)
        val history = listOf(session(day("2026-12-01"), entry), session(day("2026-11-30"), entry,
            entry.copy(exercise = Exercise(name = "Exercício meu")), entry.copy(exercise = cardio)),
            session(day("2026-11-01"), entry))
        assertEquals(mapOf("Peito" to 4, "Sem grupo" to 2), history.muscleSets(YearMonth.of(2026, 11), catalog))
        assertEquals(emptyMap<String, Int>(), history.muscleSets(YearMonth.of(2026, 10), catalog))
    }
}
