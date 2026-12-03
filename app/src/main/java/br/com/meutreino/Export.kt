package br.com.meutreino

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Exporta os dados em CSV para abrir em planilhas. Separador ";" e vírgula decimal, como no Excel em português. */
object Export {
    private val day = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val hour = DateTimeFormatter.ofPattern("HH:mm")

    private fun cell(value: Any?): String {
        val text = value?.toString().orEmpty()
        // aspas quando há separador, aspas ou quebra de linha; apóstrofo na frente de fórmulas
        val safe = if (text.firstOrNull() in setOf('=', '+', '@') ) "'$text" else text
        return if (safe.any { it == ';' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    private fun line(vararg cells: Any?) = cells.joinToString(";") { cell(it) }

    /** Uma linha por série (ou por atividade de cardio). Treinos sem séries saem em uma linha só. */
    fun workouts(sessions: List<Session>, zone: ZoneId = ZoneId.systemDefault()): String = buildString {
        append('\uFEFF')
        appendLine(line("data", "hora", "treino", "duracao_min", "avaliacao", "anotacao", "exercicio", "tipo", "serie",
            "carga", "unidade", "repeticoes", "minutos", "km", "velocidade_ou_nivel", "kcal", "tipo_serie", "esforco_rpe"))
        for (session in sessions.sortedBy { it.workout.date }) {
            val time = Instant.ofEpochMilli(session.workout.date).atZone(zone)
            val head = arrayOf<Any?>(day.format(time), hour.format(time), session.workout.name,
                if (session.workout.duration > 0) (session.workout.duration + 30) / 60 else "",
                session.workout.rating.takeIf { it > 0 } ?: "", session.workout.note)
            if (session.entries.isEmpty()) appendLine(line(*head, "", "", "", "", "", "", "", "", "", "", "", ""))
            for (entry in session.entries) {
                entry.sets.forEachIndexed { index, set ->
                    if (entry.exercise.cardio) appendLine(line(*head, entry.exercise.name, "cardio", index + 1, "", "", "",
                        set.first, set.second, set.speed, set.calories, "", ""))
                    else appendLine(line(*head, entry.exercise.name, "forca", index + 1, set.first, entry.exercise.unit,
                        set.second, "", "", "", "", SetKind.of(set.kind).label.lowercase(), set.effort))
                }
            }
        }
    }

    fun measures(entries: List<BodyEntry>): String = buildString {
        append('\uFEFF')
        appendLine(line("data", *BodyField.entries.map { "${it.key}_${it.unit.replace("%", "pct")}" }.toTypedArray()))
        for (entry in entries.sortedBy { it.day }) {
            appendLine(line(day.format(entry.day), *BodyField.entries.map { entry.values[it].orEmpty() }.toTypedArray()))
        }
    }
}
