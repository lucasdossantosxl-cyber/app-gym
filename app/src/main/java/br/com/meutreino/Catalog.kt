package br.com.meutreino

import org.json.JSONArray

/** Exercício da biblioteca embutida no app (assets/exercises.json, fotos em assets/ex/). */
data class CatalogItem(
    val id: String,
    val name: String,
    val group: String,
    val equipment: String,
    val cardio: Boolean,
    val increment: String,
    val aliases: List<String>,
    val how: String,
    /** Id cujas fotos ilustram este exercício: o próprio, o de um exercício parecido ou vazio quando não há foto. */
    val photo: String = id,
    /** Vídeo escolhido pelo usuário: um link ou um arquivo do aparelho. */
    val video: String = "",
    /** Criado pelo usuário, e não parte da biblioteca embutida. */
    val custom: Boolean = false,
    /** Caminho da foto que o usuário escolheu para um exercício criado por ele. */
    val image: String = "",
    /** Anotações do usuário sobre um exercício da biblioteca. */
    val notes: String = ""
) {
    fun toExercise() = Exercise(name = name, cardio = cardio, unit = if (cardio) "km" else "kg",
        sets = if (cardio) "1" else "3", target = if (cardio) "" else "12", increment = increment, ref = id)
}

class Catalog(val items: List<CatalogItem>, groupOrder: List<String> = emptyList()) {
    private val byId = items.associateBy { it.id }
    private val keys: List<Pair<Set<String>, CatalogItem>> = items.flatMap { item ->
        (item.aliases + item.name).map { it.tokens() to item }
    }
    private val exact: Map<String, CatalogItem> = buildMap {
        // o nome completo tem prioridade sobre apelidos iguais de outro exercício
        items.forEach { item -> item.aliases.forEach { putIfAbsent(it.normalized(), item) } }
        items.forEach { put(it.name.normalized(), it) }
    }
    /** Grupos musculares na ordem da biblioteca embutida; os que só o usuário usa vêm depois. */
    val groups: List<String> = (groupOrder + items.map { it.group }).distinct()
    val equipmentOptions = items.sortedBy { it.custom }.map { it.equipment.trim() }.filter { it.isNotEmpty() }
        .distinctBy { it.normalized() }.sortedBy { it.normalized() }

    /** Fotos escolhidas pelo usuário: id do exercício → caminho do arquivo. */
    val images: Map<String, String> = items.filter { it.image.isNotEmpty() }.associate { it.id to it.image }

    /**
     * Biblioteca embutida somada ao que o usuário criou. Uma linha com o id de um exercício embutido só troca
     * o vídeo e as anotações dele; as outras viram exercícios novos, listados primeiro.
     */
    fun with(user: List<UserExercise>): Catalog {
        if (user.isEmpty()) return this
        val changes = user.associateBy { it.id }
        val own = user.filter { it.id !in byId && it.name.isNotBlank() }.map { row ->
            CatalogItem(row.id, row.name, row.muscle.ifBlank { if (row.cardio) "Cardio" else "Outros" },
                row.equipment.ifBlank { if (row.cardio) "Cardio" else "Livre" }, row.cardio,
                if (row.cardio) "" else "2,5", emptyList(), row.how, photo = "", video = row.video, custom = true,
                image = row.photo)
        }
        return Catalog(own + items.map { item ->
            changes[item.id]?.let { item.copy(video = it.video, notes = it.how) } ?: item
        }, groups)
    }

    /** Para cada exercício com foto, o id usado no nome dos arquivos em assets/ex/. */
    val photos: Map<String, String> = items.filter { it.photo.isNotEmpty() }.associate { it.id to it.photo }

    operator fun get(id: String): CatalogItem? = byId[id]

    /**
     * Como [match], mas separa as palavras que indicam uma variação ("unilateral", "alternado") quando o
     * exercício encontrado não as tem no nome: "Tríceps corda unilateral" vira tríceps na corda + "unilateral".
     */
    fun matchVariant(name: String): Pair<CatalogItem, String>? {
        val words = name.replace(Regex("\\(.*?\\)"), " ").normalized().split(' ').filter { it.isNotEmpty() }
        val extra = words.filter { it in VARIANT_WORDS }
        if (extra.isEmpty()) return match(name)?.let { it to "" }
        exact[name.normalized()]?.let { return it to "" }
        val stripped = words.filterNot { it in VARIANT_WORDS }.joinToString(" ")
        fun CatalogItem.has(word: String) = word in this.name.normalized() || aliases.any { word in it }
        exact[stripped]?.let { item -> return item to extra.filterNot { item.has(it) }.joinToString(" ") }
        // um exercício da biblioteca que já é a própria variação ("Rosca alternada") fica como está
        val full = match(name)
        if (full != null && extra.all { full.has(it) }) return full to ""
        return (match(stripped) ?: full)?.let { item -> item to extra.filterNot { item.has(it) }.joinToString(" ") }
    }

    /** Encontra o exercício da biblioteca que corresponde a um nome escrito livremente. */
    fun match(name: String): CatalogItem? {
        val plain = name.replace(Regex("\\(.*?\\)"), " ").normalized()
        exact[name.normalized()]?.let { return it }
        exact[plain]?.let { return it }
        val wanted = plain.tokens()
        if (wanted.isEmpty()) return null
        var best: CatalogItem? = null
        var bestScore = 0.0
        for ((tokens, item) in keys) {
            val common = tokens.count { it in wanted }
            if (common == 0) continue
            val score = common.toDouble() / (tokens.size + wanted.size - common)
            if (score > bestScore) {
                bestScore = score
                best = item
            }
        }
        return best.takeIf { bestScore >= 0.6 }
    }

    fun search(query: String, group: String?, equipment: String? = null): List<CatalogItem> {
        val words = query.normalized().split(' ').filter { it.isNotEmpty() }
        val wantedEquipment = equipment?.normalized()
        return items.filter { item ->
            if (group != null && item.group != group) return@filter false
            if (wantedEquipment != null && item.equipment.normalized() != wantedEquipment) return@filter false
            words.all { word ->
                item.name.normalized().contains(word) || item.aliases.any { it.contains(word) } ||
                    item.equipment.normalized().contains(word) || item.group.normalized().contains(word)
            }
        }
    }

    companion object {
        fun parse(json: String): Catalog = JSONArray(json).let { array ->
            Catalog(List(array.length()) { index ->
                val item = array.getJSONObject(index)
                val aliases = item.getJSONArray("aliases")
                CatalogItem(item.getString("id"), item.getString("name"), item.getString("group"),
                    item.getString("equipment"), item.getBoolean("cardio"), item.getString("increment"),
                    List(aliases.length()) { aliases.getString(it) }, item.getString("how"),
                    if (item.has("photo")) item.getString("photo") else item.getString("id"))
            })
        }

        private val VARIANT_WORDS = setOf("unilateral", "alternado", "alternada", "isometrico", "isometrica")

        private val FILLER = setOf("com", "na", "no", "nas", "nos", "de", "da", "do", "em", "a", "o", "e", "para", "ao")

        /** Palavras relevantes do nome, sem preposições e sem plural: "com halteres" vira {halter}. */
        private fun String.tokens(): Set<String> = normalized().split(' ')
            .filter { it.isNotEmpty() && it !in FILLER }
            .map { word ->
                when {
                    word.length > 4 && word.endsWith("es") -> word.dropLast(2)
                    word.length > 3 && word.endsWith("s") -> word.dropLast(1)
                    else -> word
                }
            }.toSet()
    }
}

fun Exercise.acceptsAlternative(item: CatalogItem) = item.cardio == cardio && item.id != ref &&
    (ref.isNotEmpty() || item.name.normalized() != name.normalized())

/** A troca pertence ao treino em andamento. Uma série já preenchida continua ligada ao exercício original. */
fun Entry.useAlternative(catalog: Catalog): Entry? {
    val alternative = catalog[exercise.alternativeRef] ?: return null
    if (!exercise.acceptsAlternative(alternative) || sets.any { it.done || !it.empty() || it.effort.isNotBlank() }) return null
    val replacement = alternative.toExercise()
    val unit = if (!exercise.cardio && exercise.unit.lowercase() in setOf("kg", "lb", "lbs")) exercise.unit else replacement.unit
    return copy(exercise = replacement.copy(id = exercise.id, sets = exercise.sets, target = exercise.target,
        rest = exercise.rest, unit = unit))
}

/** Onde a interface encontra as fotos da biblioteca. Preenchido quando o catálogo é carregado. */
object Photos {
    @Volatile var byRef: Map<String, String> = emptyMap()
    /** Fotos escolhidas pelo usuário, por id do exercício. */
    @Volatile var files: Map<String, String> = emptyMap()
}

/** Sugestões mostradas ao escolher a variação de um exercício. */
val VARIANTS = listOf("Unilateral", "Alternado", "Pegada neutra", "Pegada supinada", "Pegada pronada", "Pegada aberta",
    "Pegada fechada", "Sentado", "Em pé", "Inclinado", "Com pausa", "Com elástico")

/** Aplica (ou tira, com texto vazio) uma variação. O nome mostrado passa a ser "Exercício · variação". */
fun Exercise.withVariant(text: String, catalog: Catalog): Exercise {
    val base = catalog[ref]?.name ?: name.removeSuffix(" · $variant").ifBlank { name }
    val clean = text.trim().take(40).replaceFirstChar { it.lowercase() }
    return copy(variant = clean, name = if (clean.isEmpty()) base else "$base · $clean")
}
