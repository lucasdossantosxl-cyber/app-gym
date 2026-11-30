package br.com.meutreino

import java.time.LocalDate
import java.time.Period
import java.time.YearMonth
import org.json.JSONObject

/** Medidas que o usuário pode acompanhar. O peso vem primeiro por ser a mais usada. */
enum class BodyField(val key: String, val label: String, val unit: String) {
    Weight("weight", "Peso", "kg"),
    Fat("fat", "Gordura", "%"),
    Chest("chest", "Peito", "cm"),
    Shoulders("shoulders", "Ombros", "cm"),
    Waist("waist", "Cintura", "cm"),
    Hips("hips", "Quadril", "cm"),
    Arm("arm", "Braço", "cm"),
    Forearm("forearm", "Antebraço", "cm"),
    Thigh("thigh", "Coxa", "cm"),
    Calf("calf", "Panturrilha", "cm")
}

/** Medidas de um dia, já decodificadas. Os valores ficam como o usuário digitou ("80,5"). */
data class BodyEntry(val id: Long = 0, val day: LocalDate, val values: Map<BodyField, String> = emptyMap()) {
    fun value(field: BodyField): Double? = values[field]?.decimal()?.toDouble()?.takeIf { it > 0 }
    fun valid() = values.values.any { it.isNotBlank() } && values.values.all { it.isBlank() || it.decimal() != null }

    fun toMeasure() = Measure(id, day.toEpochDay(), JSONObject().apply {
        BodyField.entries.forEach { field -> values[field]?.trim()?.takeIf { it.isNotEmpty() }?.let { put(field.key, it) } }
    }.toString())
}

fun Measure.toEntry(): BodyEntry {
    val json = runCatching { JSONObject(data) }.getOrDefault(JSONObject())
    return BodyEntry(id, LocalDate.ofEpochDay(day), BodyField.entries.mapNotNull { field ->
        json.optString(field.key).takeIf { it.isNotBlank() }?.let { field to it }
    }.toMap())
}

/** Um ponto da evolução de uma medida. */
data class BodyPoint(val day: LocalDate, val value: Double, val label: String)

enum class BodyView(val label: String) { Records("Registros"), Monthly("Mês a mês"), Yearly("Ano a ano") }

private val monthLabel = java.time.format.DateTimeFormatter.ofPattern("MMM 'de' yyyy", java.util.Locale.forLanguageTag("pt-BR"))

/**
 * Evolução de uma medida, do registro mais antigo para o mais recente. Em "mês a mês" e "ano a ano" cada
 * ponto é a média dos registros do período.
 */
fun List<BodyEntry>.series(field: BodyField, view: BodyView): List<BodyPoint> {
    // no mesmo dia, o registro feito por último vale como o mais recente
    val records = filter { it.value(field) != null }.sortedWith(compareBy({ it.day }, { it.id })).map { it.day to it.value(field)!! }
    return when (view) {
        BodyView.Records -> records.map { (day, value) -> BodyPoint(day, value, "") }
        BodyView.Monthly -> records.groupBy { YearMonth.from(it.first) }.map { (month, list) ->
            BodyPoint(month.atDay(1), list.map { it.second }.average(), monthLabel.format(month))
        }
        BodyView.Yearly -> records.groupBy { it.first.year }.map { (year, list) ->
            BodyPoint(LocalDate.of(year, 1, 1), list.map { it.second }.average(), "$year")
        }
    }
}

/** Dados pessoais opcionais. Ficam no aparelho. */
data class Profile(
    val name: String = "",
    val bio: String = "",
    /** "F", "M", "O" (outro) ou vazio quando o usuário prefere não informar. */
    val sex: String = "",
    /** Data de nascimento em LocalDate.toEpochDay. */
    val birth: Long? = null,
    /** Altura em centímetros. */
    val height: String = ""
) {
    val empty get() = name.isBlank() && bio.isBlank() && sex.isBlank() && birth == null && height.isBlank()

    fun age(today: LocalDate = LocalDate.now()): Int? =
        birth?.let { Period.between(LocalDate.ofEpochDay(it), today).years }?.takeIf { it in 0..120 }

    /** Índice de massa corporal a partir da altura do perfil e de um peso em kg. */
    fun bmi(weight: Double?): Double? {
        val meters = (height.decimal()?.toDouble() ?: return null) / 100
        if (weight == null || meters !in 0.5..2.6) return null
        return weight / (meters * meters)
    }

    fun encode(): String = JSONObject().put("name", name).put("bio", bio).put("sex", sex)
        .put("birth", birth ?: JSONObject.NULL).put("height", height).toString()
}

fun String.decodeProfile(): Profile = runCatching {
    val json = JSONObject(this)
    Profile(json.optString("name").take(60), json.optString("bio").take(200), json.optString("sex").take(1),
        if (json.isNull("birth")) null else json.optLong("birth"), json.optString("height").take(5))
}.getOrDefault(Profile())

val SEX_LABELS = listOf("F" to "Feminino", "M" to "Masculino", "O" to "Outro", "" to "Prefiro não dizer")
