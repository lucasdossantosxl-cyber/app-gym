package br.com.meutreino

import java.math.BigDecimal
import java.time.YearMonth

/** Rotina com os exercícios já decodificados, para a interface não reprocessar JSON a cada desenho. */
data class RoutineItem(val routine: Routine, val exercises: List<Exercise>)

private val kgPerPound = BigDecimal("0.45359237")

fun List<Entry>.volumeKg(): BigDecimal = fold(BigDecimal.ZERO) { sum, entry ->
    when (entry.exercise.unit.lowercase()) {
        "kg" -> sum + entry.volume()
        "lb", "lbs" -> sum + entry.volume() * kgPerPound
        else -> sum
    }
}

/** Séries confirmadas no treino aberto. Uma série desmarcada ou incompleta sai da contagem. */
fun Entry.completedSets() = copy(sets = sets.filter { it.done && !it.empty() && it.valid(exercise.cardio) })

fun Entry.loadRecord(previousBest: BigDecimal?): BigDecimal? =
    previousBest?.let { best -> bestLoad()?.takeIf { it > best } }

fun List<Session>.bestLoadsBefore(date: Long): Map<String, BigDecimal> = buildMap {
    for (session in this@bestLoadsBefore) {
        if (session.workout.date >= date) continue
        for (entry in session.entries) {
            val load = entry.bestLoad() ?: continue
            val key = entry.exercise.historyKey()
            put(key, get(key)?.max(load) ?: load)
        }
    }
}

/** Melhores marcas de um exercício: maior carga, maior 1RM estimado e mais repetições com cada carga. */
data class Bests(val load: BigDecimal?, val oneRepMax: Double, val reps: Map<BigDecimal, Int>)

/** Recorde batido em um exercício durante o treino. */
data class Record(val exercise: String, val label: String, val value: String)

fun List<Session>.bestsBefore(date: Long): Map<String, Bests> {
    val result = HashMap<String, Bests>()
    for (session in this) {
        if (session.workout.date >= date) continue
        for (entry in session.entries) {
            if (entry.exercise.cardio) continue
            val load = entry.bestLoad() ?: continue
            val key = entry.exercise.historyKey()
            val old = result[key]
            val reps = HashMap(old?.reps ?: emptyMap())
            for ((weight, count) in entry.repsByLoad()) reps[weight] = maxOf(reps[weight] ?: 0, count)
            result[key] = Bests(old?.load?.max(load) ?: load, maxOf(old?.oneRepMax ?: 0.0, entry.oneRepMax() ?: 0.0), reps)
        }
    }
    return result
}

/**
 * Recordes desta entrada contra as marcas anteriores. Sem histórico do exercício não há recorde,
 * para o primeiro treino não virar uma lista de troféus.
 */
fun Entry.records(before: Bests?): List<Record> {
    if (before == null || exercise.cardio) return emptyList()
    val found = mutableListOf<Record>()
    val load = bestLoad()
    if (load != null && before.load != null && load > before.load) {
        found += Record(exercise.name, "Carga", "${load.plain()} ${exercise.unit}")
    }
    val max = oneRepMax()
    if (max != null && max > before.oneRepMax + 0.049) {
        found += Record(exercise.name, "1RM estimado", "${max.pretty()} ${exercise.unit}")
    }
    // repetições: só em cargas que já tinham sido usadas, e uma marca por exercício (a carga mais alta)
    repsByLoad().filter { (weight, count) -> before.reps[weight]?.let { count > it } == true }
        .maxByOrNull { it.key }?.let { (weight, count) ->
            found += Record(exercise.name, "Repetições", "$count com ${weight.plain()} ${exercise.unit}")
        }
    return found
}

fun List<Session>.muscleSets(month: YearMonth, catalog: Catalog): Map<String, Int> = buildMap {
    for (session in this@muscleSets) {
        if (YearMonth.from(session.workout.date.localDate()) != month) continue
        for (entry in session.entries) {
            if (entry.exercise.cardio) continue
            val count = entry.sets.count { !it.empty() && !it.warmup && it.valid(false) }
            if (count == 0) continue
            val group = catalog[entry.exercise.ref]?.group.orEmpty().ifBlank { "Sem grupo" }
            put(group, getOrDefault(group, 0) + count)
        }
    }
}

/** Treino salvo com as séries já decodificadas. */
data class Session(val workout: Workout, val entries: List<Entry>) {
    val volume: BigDecimal = entries.volumeKg()
    val setCount: Int = entries.sumOf { it.sets.size }
    val reps: Int = entries.sumOf { it.reps() }
    private val cardioSets = entries.filter { it.exercise.cardio }.flatMap { it.sets }
    val cardioMinutes: Double = cardioSets.sumOf { it.first.decimal()?.toDouble() ?: 0.0 }
    val cardioDistance: Double = cardioSets.sumOf { it.second.decimal()?.toDouble() ?: 0.0 }
    val calories: Double = cardioSets.sumOf { it.calories.decimal()?.toDouble() ?: 0.0 }
}

/** Um treino na linha do tempo de um exercício. */
data class Point(
    val date: Long,
    val workoutId: Long,
    val best: Double,
    val oneRepMax: Double,
    val volume: Double,
    val summary: String,
    /** Calorias registradas (só em cardio). */
    val calories: Double = 0.0
)

data class ExerciseStats(
    val key: String,
    val name: String,
    val ref: String,
    val cardio: Boolean,
    val unit: String,
    /** Do treino mais antigo para o mais recente. */
    val points: List<Point>
) {
    val bestLoad get() = points.maxOfOrNull { it.best } ?: 0.0
    val bestOneRepMax get() = points.maxOfOrNull { it.oneRepMax } ?: 0.0
    val bestVolume get() = points.maxOfOrNull { it.volume } ?: 0.0
    val totalCalories get() = points.sumOf { it.calories }
}

enum class Metric(val label: String) {
    Load("Carga máxima"), OneRepMax("1RM estimado"), Volume("Volume");

    fun of(point: Point) = when (this) {
        Load -> point.best
        OneRepMax -> point.oneRepMax
        Volume -> point.volume
    }
}

/** Agrupa o histórico por exercício. O exercício usado mais recentemente vem primeiro. */
fun List<Session>.exerciseStats(): List<ExerciseStats> {
    class Group(val exercise: Exercise) {
        val points = mutableListOf<Point>()
    }
    val groups = LinkedHashMap<String, Group>()
    // as sessões chegam da mais recente para a mais antiga
    for (session in this) {
        for (entry in session.entries) {
            if (entry.sets.isEmpty() || entry.exercise.name.isBlank()) continue
            val key = entry.exercise.historyKey()
            val group = groups.getOrPut(key) { Group(entry.exercise) }
            group.points += if (entry.exercise.cardio) {
                val minutes = entry.sets.sumOf { it.first.decimal()?.toDouble() ?: 0.0 }
                val distance = entry.sets.sumOf { it.second.decimal()?.toDouble() ?: 0.0 }
                Point(session.workout.date, session.workout.id, minutes, distance, distance, entry.summary(),
                    entry.sets.sumOf { it.calories.decimal()?.toDouble() ?: 0.0 })
            } else {
                Point(session.workout.date, session.workout.id, entry.bestLoad()?.toDouble() ?: 0.0,
                    entry.oneRepMax() ?: 0.0, entry.volume().toDouble(), entry.summary())
            }
        }
    }
    return groups.map { (key, group) ->
        ExerciseStats(key, group.exercise.name, group.exercise.ref, group.exercise.cardio, group.exercise.unit,
            group.points.reversed())
    }
}

/** Último registro do mesmo exercício antes do treino que está sendo preenchido. */
fun List<Session>.previous(exercise: Exercise, draft: WorkoutDraft): Entry? {
    val key = exercise.key()
    if (key.isEmpty()) return null
    return asSequence()
        .filter { it.workout.id != draft.id && (draft.id == 0L || it.workout.date < draft.date) }
        .flatMap { it.entries.asSequence() }
        .firstOrNull {
            it.exercise.cardio == exercise.cardio && it.exercise.key() == key &&
                (exercise.cardio || it.exercise.unit.equals(exercise.unit.trim(), true))
        }
}

/** 1234.5 vira "1.234,5"; valores inteiros saem sem casas decimais. */
fun Double.pretty(): String {
    val rounded = Math.round(this * 10) / 10.0
    val whole = rounded.toLong()
    val text = "%,d".format(java.util.Locale.ROOT, whole).replace(',', '.')
    val tenth = Math.round((rounded - whole) * 10).toInt()
    return if (tenth == 0) text else "$text,$tenth"
}

fun BigDecimal.pretty(): String = toDouble().pretty()
