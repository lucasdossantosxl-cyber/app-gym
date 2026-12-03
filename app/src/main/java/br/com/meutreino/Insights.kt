package br.com.meutreino

import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Sequência de semanas com treino. [current] conta até esta semana (ou a passada, se esta ainda está vazia). */
data class Streak(val current: Int, val best: Int, val thisWeek: Int)

private fun LocalDate.weekStart(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/**
 * Semanas seguidas com pelo menos um treino. A semana corrente sem treino ainda não quebra a
 * sequência: ela só zera quando uma semana inteira passa em branco.
 */
fun List<Session>.weekStreak(today: LocalDate = LocalDate.now()): Streak {
    val perWeek = groupingBy { it.workout.date.localDate().weekStart() }.eachCount()
    if (perWeek.isEmpty()) return Streak(0, 0, 0)
    val thisWeek = today.weekStart()
    var cursor = if (thisWeek in perWeek) thisWeek else thisWeek.minusWeeks(1)
    var current = 0
    while (cursor in perWeek) {
        current++
        cursor = cursor.minusWeeks(1)
    }
    var best = 0
    var run = 0
    var previous: LocalDate? = null
    for (week in perWeek.keys.sorted()) {
        run = if (previous != null && previous.plusWeeks(1) == week) run + 1 else 1
        best = maxOf(best, run)
        previous = week
    }
    return Streak(current, best, perWeek[thisWeek] ?: 0)
}

/** Um dia no mapa de atividade. [level] vai de 0 (sem treino) a 3, conforme o volume em relação ao maior dia. */
data class ActivityDay(val day: LocalDate, val workouts: Int, val level: Int, val future: Boolean)

/**
 * Mapa de atividade das últimas [weeks] semanas, uma lista por semana, de segunda a domingo.
 * Dias com treino mas sem volume (cardio, treino sem séries) ficam no nível 1.
 */
fun List<Session>.activity(weeks: Int, today: LocalDate = LocalDate.now()): List<List<ActivityDay>> {
    val first = today.weekStart().minusWeeks((weeks - 1).toLong())
    val count = HashMap<LocalDate, Int>()
    val volume = HashMap<LocalDate, Double>()
    for (session in this) {
        val day = session.workout.date.localDate()
        if (day < first || day > today) continue
        count[day] = (count[day] ?: 0) + 1
        volume[day] = (volume[day] ?: 0.0) + session.volume.toDouble()
    }
    val top = volume.values.maxOrNull() ?: 0.0
    return List(weeks) { week ->
        List(7) { index ->
            val day = first.plusDays(week * 7L + index)
            val workouts = count[day] ?: 0
            val share = if (top > 0) (volume[day] ?: 0.0) / top else 0.0
            val level = when {
                workouts == 0 -> 0
                share >= 0.66 -> 3
                share >= 0.33 -> 2
                else -> 1
            }
            ActivityDay(day, workouts, level, day > today)
        }
    }
}

/** Anilhas para montar uma carga na barra. [perSide] vem da mais pesada para a mais leve. */
data class PlateLoad(val perSide: List<BigDecimal>, val total: BigDecimal, val exact: Boolean)

val DEFAULT_PLATES: List<BigDecimal> = listOf("25", "20", "15", "10", "5", "2.5", "1.25").map(::BigDecimal)
val BAR_WEIGHTS: List<BigDecimal> = listOf("20", "15", "10", "7", "0").map(::BigDecimal)

/**
 * Anilhas de cada lado para chegar o mais perto possível de [target] sem passar, usando quantas
 * quiser de cada peso de [plates]. Abaixo do peso da barra devolve null.
 */
fun plates(target: BigDecimal, bar: BigDecimal, plates: List<BigDecimal> = DEFAULT_PLATES): PlateLoad? {
    if (target < bar) return null
    var left = (target - bar).divide(BigDecimal(2))
    val used = mutableListOf<BigDecimal>()
    for (plate in plates.sortedDescending()) {
        while (plate.signum() > 0 && left >= plate && used.size < 40) {
            used += plate
            left -= plate
        }
    }
    val total = bar + used.fold(BigDecimal.ZERO, BigDecimal::add) * BigDecimal(2)
    return PlateLoad(used, total, left.signum() == 0)
}
