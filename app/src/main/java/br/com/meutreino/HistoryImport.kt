package br.com.meutreino

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

/** Treino lido do arquivo exportado por outro app. */
data class ImportedWorkout(val name: String, val date: Long, val seconds: Long, val entries: List<Entry>, val note: String = "")

data class HistoryPreview(
    val source: String,
    val workouts: List<ImportedWorkout>,
    /** Dias do arquivo que ficaram de fora porque já têm treino no app. */
    val skipped: Int,
    val sets: Int
)

/**
 * Lê o histórico exportado em CSV por outros apps de treino (Strong, Hevy, FitNotes e parecidos).
 * Em vez de um leitor por app, as colunas são reconhecidas pelo nome do cabeçalho.
 */
object HistoryImport {
    private val COLUMNS: Map<String, List<String>> = mapOf(
        "date" to listOf("date", "start time", "data", "inicio"),
        "end" to listOf("end time", "fim"),
        "workout" to listOf("workout name", "title", "workout", "treino"),
        "duration" to listOf("duration", "workout duration", "duracao", "duracao min"),
        "exercise" to listOf("exercise name", "exercise title", "exercise", "exercicio"),
        "weight" to listOf("weight", "weight kg", "carga", "peso"),
        "pounds" to listOf("weight lbs", "weight lb"),
        "unit" to listOf("weight unit", "unidade"),
        "reps" to listOf("reps", "repeticoes"),
        "distance" to listOf("distance", "distance km", "km"),
        "seconds" to listOf("seconds", "duration seconds", "time"),
        "kind" to listOf("set type", "set order", "tipo serie"),
        "rpe" to listOf("rpe", "esforco rpe"),
        "note" to listOf("workout notes", "description", "anotacao")
    )

    private val english = Locale.ENGLISH
    private val formats = listOf(
        "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd HH:mm", "d MMM yyyy, HH:mm", "dd/MM/yyyy HH:mm:ss",
        "dd/MM/yyyy HH:mm", "MMM d, yyyy, h:mm a"
    ).map { DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(it).toFormatter(english) }
    private val dayFormats = listOf("yyyy-MM-dd", "dd/MM/yyyy").map { DateTimeFormatter.ofPattern(it, english) }

    fun looksLikeHistory(text: String): Boolean {
        val header = columns(text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().removePrefix("\uFEFF"))
        return "date" in header && "exercise" in header && ("reps" in header || "seconds" in header || "distance" in header)
    }

    /** Uma linha de CSV em células, respeitando aspas e aspas dobradas. */
    fun cells(line: String, separator: Char): List<String> {
        val cells = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var index = 0
        while (index < line.length) {
            val char = line[index]
            when {
                quoted && char == '"' && line.getOrNull(index + 1) == '"' -> { cell.append('"'); index++ }
                char == '"' -> quoted = !quoted
                char == separator && !quoted -> { cells += cell.toString(); cell.setLength(0) }
                else -> cell.append(char)
            }
            index++
        }
        cells += cell.toString()
        return cells.map { it.trim() }
    }

    private fun separator(header: String) = if (header.count { it == ';' } > header.count { it == ',' }) ';' else ','

    private fun columns(header: String): Map<String, Int> {
        val names = cells(header, separator(header)).map { it.normalized() }
        return buildMap {
            for ((field, aliases) in COLUMNS) {
                val index = aliases.firstNotNullOfOrNull { alias -> names.indexOf(alias).takeIf { it >= 0 } } ?: continue
                put(field, index)
            }
        }
    }

    /** Junta as linhas de um campo entre aspas que continua na linha seguinte. */
    private fun records(text: String): List<String> {
        val records = mutableListOf<String>()
        val pending = StringBuilder()
        for (line in text.removePrefix("\uFEFF").lineSequence()) {
            if (pending.isNotEmpty()) pending.append(' ')
            pending.append(line)
            if (pending.count { it == '"' } % 2 == 0) {
                if (pending.isNotBlank()) records += pending.toString()
                pending.setLength(0)
            }
        }
        return records
    }

    private fun time(text: String, zone: ZoneId): Long? {
        val clean = text.trim().removeSuffix("Z").substringBefore('+').trim()
        for (format in formats) {
            runCatching { LocalDateTime.parse(clean, format) }.getOrNull()
                ?.let { return it.atZone(zone).toInstant().toEpochMilli() }
        }
        for (format in dayFormats) {
            // sem horário no arquivo, o treino fica ao meio-dia
            runCatching { LocalDate.parse(clean, format) }.getOrNull()
                ?.let { return it.atTime(12, 0).atZone(zone).toInstant().toEpochMilli() }
        }
        return null
    }

    /** "1h 5m", "45m", "3600" (segundos) ou "01:05:00". */
    private fun duration(text: String): Long {
        val clean = text.trim().lowercase()
        if (clean.isEmpty()) return 0
        clean.toLongOrNull()?.let { return it }
        Regex("""^(\d+):(\d{2}):(\d{2})$""").find(clean)?.let { match ->
            val (hours, minutes, seconds) = match.destructured
            return hours.toLong() * 3600 + minutes.toLong() * 60 + seconds.toLong()
        }
        val hours = Regex("""(\d+)\s*h""").find(clean)?.groupValues?.get(1)?.toLongOrNull() ?: 0
        val minutes = Regex("""(\d+)\s*m""").find(clean)?.groupValues?.get(1)?.toLongOrNull() ?: 0
        val seconds = Regex("""(\d+)\s*s""").find(clean)?.groupValues?.get(1)?.toLongOrNull() ?: 0
        return hours * 3600 + minutes * 60 + seconds
    }

    private fun kind(text: String): String = when (text.trim().lowercase()) {
        "w", "warmup", "warm up", "warm-up", "aquecimento" -> SetKind.Warmup.key
        "d", "dropset", "drop set", "drop" -> SetKind.Drop.key
        "f", "failure", "ate a falha", "até a falha" -> SetKind.Failure.key
        else -> ""
    }

    private fun number(text: String): BigDecimal? = text.trim().replace(',', '.').toBigDecimalOrNull()?.takeIf { it.signum() >= 0 }

    private fun BigDecimal.short(): String = setScale(2, RoundingMode.HALF_UP).plain()

    /**
     * Converte o texto do arquivo em treinos. [taken] são os dias que já têm treino no app e por isso
     * ficam de fora. Devolve null quando o cabeçalho não é de um histórico de treinos.
     */
    fun parse(
        text: String, source: String, catalog: Catalog, taken: Set<LocalDate> = emptySet(),
        zone: ZoneId = ZoneId.systemDefault()
    ): HistoryPreview? {
        val lines = records(text)
        val header = lines.firstOrNull() ?: return null
        val column = columns(header)
        if (!looksLikeHistory(header)) return null
        val separator = separator(header)

        class Draft(val name: String, val date: Long, var seconds: Long, var note: String) {
            val entries = mutableListOf<Pair<Exercise, MutableList<SetEntry>>>()
            /** Nome do exercício no arquivo, que pode ser diferente do nome na biblioteca. */
            var title = ""
        }
        val drafts = LinkedHashMap<String, Draft>()
        for (line in lines.drop(1)) {
            val row = cells(line, separator)
            fun at(field: String) = column[field]?.let { row.getOrNull(it) }.orEmpty()
            val date = time(at("date"), zone) ?: continue
            val title = at("exercise").take(80)
            if (title.isBlank()) continue
            val name = at("workout").ifBlank { "Treino importado" }.take(60)
            val draft = drafts.getOrPut("${at("date")}|$name") {
                val end = time(at("end"), zone)
                val seconds = if (end != null && end > date) (end - date) / 1000 else duration(at("duration"))
                Draft(name, date, seconds.coerceIn(0, 12 * 3600), at("note").take(500))
            }
            val reps = at("reps").trim().substringBefore('.').toIntOrNull()?.takeIf { it > 0 }
            val pounds = "weight" !in column && "pounds" in column
            val weight = number(at(if (pounds) "pounds" else "weight"))
            val distance = number(at("distance"))?.takeIf { it.signum() > 0 }
            val seconds = duration(at("seconds"))
            val cardio = reps == null && (distance != null || seconds > 0)
            if (reps == null && !cardio) continue
            val unit = when {
                cardio -> "km"
                pounds || at("unit").lowercase().startsWith("lb") -> "lb"
                else -> "kg"
            }
            val set = if (cardio) {
                val minutes = BigDecimal(seconds).divide(BigDecimal(60), 1, RoundingMode.HALF_UP)
                if (minutes.signum() == 0) continue
                SetEntry(minutes.plain(), distance?.short().orEmpty())
            } else {
                val rpe = number(at("rpe"))?.takeIf { it >= BigDecimal(6) && it <= BigDecimal.TEN }
                SetEntry((weight ?: BigDecimal.ZERO).short(), reps.toString(), kind = kind(at("kind")), effort = rpe?.plain().orEmpty())
            }
            val last = draft.entries.lastOrNull()
            if (last != null && draft.title == title && last.first.cardio == cardio && last.first.unit == unit) last.second += set
            else {
                val item = catalog.match(title)?.takeIf { it.cardio == cardio }
                val exercise = (item?.toExercise() ?: Exercise(name = title, cardio = cardio)).copy(
                    name = item?.name ?: title, unit = unit, sets = "1", target = "")
                draft.entries += exercise to mutableListOf(set)
                draft.title = title
            }
        }
        val all = drafts.values.filter { it.entries.isNotEmpty() }.map { draft ->
            ImportedWorkout(draft.name, draft.date, draft.seconds,
                draft.entries.map { (exercise, sets) -> Entry(exercise.copy(sets = sets.size.toString()), sets) }, draft.note)
        }.sortedBy { it.date }
        val kept = all.filter { day(it.date, zone) !in taken }
        return HistoryPreview(source, kept, all.map { day(it.date, zone) }.toSet().count { it in taken },
            kept.sumOf { workout -> workout.entries.sumOf { it.sets.size } })
    }

    private fun day(millis: Long, zone: ZoneId): LocalDate = java.time.Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
}
