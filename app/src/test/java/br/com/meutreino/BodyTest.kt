package br.com.meutreino

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyTest {
    private fun entry(day: String, weight: String, waist: String? = null) = BodyEntry(day = LocalDate.parse(day),
        values = listOfNotNull(BodyField.Weight to weight, waist?.let { BodyField.Waist to it }).toMap())

    // como no app: do registro mais recente para o mais antigo
    private val entries = listOf(
        entry("2026-11-20", "79,5", "88"), entry("2026-11-05", "80,5"), entry("2026-10-10", "82"),
        entry("2025-12-01", "85", "95"))

    @Test
    fun measuresSurviveTheDatabaseFormat() {
        val saved = entries.first().copy(id = 7).toMeasure()
        assertEquals(7L, saved.id)
        assertEquals(entries.first().copy(id = 7), saved.toEntry())
        // um registro corrompido não derruba a tela
        assertEquals(emptyMap<BodyField, String>(), Measure(1, 100, "não é JSON").toEntry().values)
    }

    @Test
    fun validationNeedsAtLeastOneNumber() {
        assertTrue(entry("2026-11-20", "79,5").valid())
        assertFalse(BodyEntry(day = LocalDate.now()).valid())
        assertFalse(entry("2026-11-20", "pesado").valid())
        assertNull(entry("2026-11-20", "0").value(BodyField.Weight))
    }

    @Test
    fun evolutionByRecordMonthAndYear() {
        val records = entries.series(BodyField.Weight, BodyView.Records)
        assertEquals(listOf(85.0, 82.0, 80.5, 79.5), records.map { it.value })

        val monthly = entries.series(BodyField.Weight, BodyView.Monthly)
        assertEquals(listOf(85.0, 82.0, 80.0), monthly.map { it.value })
        assertEquals(LocalDate.of(2026, 11, 1), monthly.last().day)

        val yearly = entries.series(BodyField.Weight, BodyView.Yearly)
        assertEquals(listOf("2025", "2026"), yearly.map { it.label })
        assertEquals(80.666, yearly.last().value, 0.01)

        // só os registros que têm a medida entram na série dela
        assertEquals(listOf(95.0, 88.0), entries.series(BodyField.Waist, BodyView.Records).map { it.value })
        assertTrue(entries.series(BodyField.Arm, BodyView.Records).isEmpty())
    }

    @Test
    fun profileKeepsOptionalData() {
        val profile = Profile("Lucas", "Treino de manhã", "M", LocalDate.of(1998, 5, 20).toEpochDay(), "178")
        assertEquals(profile, profile.encode().decodeProfile())
        assertEquals(28, profile.age(LocalDate.of(2026, 11, 30)))
        assertEquals(27, profile.age(LocalDate.of(2026, 5, 19)))
        assertEquals(25.2, profile.bmi(80.0)!!, 0.1)
        assertNull(Profile().bmi(80.0))
        assertNull(Profile().age())
        assertTrue(Profile().empty)
        assertEquals(Profile(), "isto não é JSON".decodeProfile())
    }

    @Test
    fun exportsMeasuresAsSpreadsheet() {
        val lines = Export.measures(entries).removePrefix("\uFEFF").trim().lines()
        assertEquals(5, lines.size)
        assertTrue(lines.first().startsWith("data;weight_kg;fat_pct;"))
        assertTrue(lines[1].startsWith("2025-12-01;85;"))
        assertTrue(lines.last().startsWith("2026-11-20;79,5;"))
    }
}
