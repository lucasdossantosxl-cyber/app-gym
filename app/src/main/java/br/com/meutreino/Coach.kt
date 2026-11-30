package br.com.meutreino

/** O que o usuário responde para o app sugerir uma divisão de treino. */
data class CoachAnswers(val goal: Goal = Goal.Muscle, val days: Int = 3, val place: Place = Place.Gym, val beginner: Boolean = true)

enum class Goal(val label: String, val sets: Int, val reps: Int, val rest: Int) {
    Muscle("Ganhar massa", 3, 12, 90),
    Strength("Ganhar força", 4, 6, 180),
    Fitness("Condicionamento e definição", 3, 15, 60)
}

enum class Place(val label: String) { Gym("Academia"), Dumbbells("Casa com halteres"), Body("Só peso do corpo") }

/**
 * Monta rotinas a partir de modelos conhecidos (corpo inteiro, superior/inferior, empurrar/puxar/pernas),
 * escolhendo na biblioteca um exercício por padrão de movimento conforme o equipamento disponível.
 * São regras fixas, sem inteligência artificial e sem internet.
 */
object Coach {
    // padrão de movimento → exercício na academia, em casa com halteres e só com o peso do corpo
    private val SLOTS: Map<String, List<String>> = mapOf(
        "peito" to listOf("supino-reto", "supino-halteres", "flexao"),
        "peito-alto" to listOf("supino-inclinado-halteres", "supino-inclinado-halteres", "flexao-declinada"),
        "peito-abre" to listOf("peck-deck", "crucifixo", "flexao-aberta"),
        "costas-puxa" to listOf("puxada-frente", "pullover", "barra-fixa"),
        "costas-rema" to listOf("remada-baixa", "remada-unilateral", "remada-invertida"),
        "costas-rema2" to listOf("remada-curvada", "remada-halteres", "barra-fixa-supinada"),
        "ombro" to listOf("desenvolvimento-halteres", "desenvolvimento-halteres", "flexao-inclinada"),
        "ombro-lado" to listOf("elevacao-lateral", "elevacao-lateral", ""),
        "ombro-tras" to listOf("crucifixo-inverso-maquina", "crucifixo-inverso", ""),
        "biceps" to listOf("rosca-direta", "rosca-alternada", "barra-fixa-supinada"),
        "biceps2" to listOf("rosca-martelo", "rosca-martelo", ""),
        "triceps" to listOf("triceps-corda", "triceps-frances", "flexao-diamante"),
        "triceps2" to listOf("triceps-testa", "triceps-coice", "triceps-banco"),
        "agacha" to listOf("agachamento", "agachamento-goblet", "agachamento-corporal"),
        "perna-empurra" to listOf("leg-press", "bulgaro", "passada-sem-peso"),
        "quadriceps" to listOf("cadeira-extensora", "afundo", "agachamento-salto"),
        "posterior" to listOf("mesa-flexora", "stiff-halteres", "flexao-nordica"),
        "posterior2" to listOf("stiff", "stiff-halteres", "hiperextensao"),
        "gluteo" to listOf("elevacao-pelvica", "ponte-unilateral", "ponte-solo"),
        "panturrilha" to listOf("panturrilha-em-pe", "panturrilha-halteres", ""),
        "abdomen" to listOf("abdominal-polia", "abdominal", "abdominal"),
        "abdomen2" to listOf("prancha", "prancha", "prancha"),
        "cardio" to listOf("esteira-corrida", "corda", "polichinelo")
    )

    private val UPPER = listOf("peito", "costas-puxa", "ombro", "costas-rema", "peito-alto", "biceps", "triceps")
    private val LOWER = listOf("agacha", "posterior", "perna-empurra", "gluteo", "quadriceps", "panturrilha", "abdomen")
    private val PUSH = listOf("peito", "peito-alto", "ombro", "ombro-lado", "peito-abre", "triceps", "triceps2")
    private val PULL = listOf("costas-puxa", "costas-rema", "costas-rema2", "ombro-tras", "biceps", "biceps2", "abdomen")
    private val LEGS = listOf("agacha", "perna-empurra", "posterior", "quadriceps", "gluteo", "panturrilha", "abdomen2")
    private val FULL_A = listOf("agacha", "peito", "costas-rema", "ombro", "posterior", "abdomen")
    private val FULL_B = listOf("perna-empurra", "costas-puxa", "peito-alto", "gluteo", "biceps", "triceps")
    private val FULL_C = listOf("agacha", "costas-rema2", "peito-abre", "ombro-lado", "posterior2", "abdomen2")

    /** Divisão sugerida para a quantidade de dias por semana: nome de cada treino e os padrões de movimento. */
    private fun split(days: Int): List<Pair<String, List<String>>> = when (days.coerceIn(2, 6)) {
        2 -> listOf("Corpo inteiro A" to FULL_A, "Corpo inteiro B" to FULL_B)
        3 -> listOf("Corpo inteiro A" to FULL_A, "Corpo inteiro B" to FULL_B, "Corpo inteiro C" to FULL_C)
        4 -> listOf("Superior A" to UPPER, "Inferior A" to LOWER, "Superior B" to UPPER.rotated(), "Inferior B" to LOWER.rotated())
        5 -> listOf("Empurrar" to PUSH, "Puxar" to PULL, "Pernas" to LEGS, "Superior" to UPPER, "Inferior" to LOWER)
        else -> listOf("Empurrar A" to PUSH, "Puxar A" to PULL, "Pernas A" to LEGS,
            "Empurrar B" to PUSH.rotated(), "Puxar B" to PULL.rotated(), "Pernas B" to LEGS.rotated())
    }

    /** No treino B, os exercícios aparecem em outra ordem para variar a ênfase. */
    private fun List<String>.rotated() = drop(2) + take(2)

    fun build(answers: CoachAnswers, catalog: Catalog): List<RoutineDraft> = split(answers.days).map { (name, slots) ->
        // iniciantes fazem menos exercícios por treino e uma série a menos no trabalho de força
        val chosen = if (answers.beginner) slots.take(if (answers.days <= 3) 5 else 6) else slots
        val sets = if (answers.beginner && answers.goal == Goal.Strength) answers.goal.sets - 1 else answers.goal.sets
        val exercises = chosen.mapNotNull { slot -> SLOTS[slot]?.getOrNull(answers.place.ordinal)?.let { catalog[it] } }
            .distinctBy { it.id }
            .map { item ->
                val isolated = item.group in setOf("Abdômen", "Panturrilha") || item.id == "prancha"
                item.toExercise().copy(id = java.util.UUID.randomUUID().toString(),
                    sets = if (item.id == "prancha") "3" else sets.toString(),
                    target = when {
                        item.id == "prancha" -> ""
                        isolated -> "15"
                        else -> answers.goal.reps.toString()
                    },
                    note = if (item.id == "prancha") "Segure de 30 a 60 segundos" else "",
                    rest = if (isolated) 60 else answers.goal.rest)
            }
        val cardio = if (answers.goal == Goal.Fitness) SLOTS["cardio"]?.getOrNull(answers.place.ordinal)?.let { catalog[it] }
            ?.toExercise()?.copy(id = java.util.UUID.randomUUID().toString(), note = "15 a 20 minutos no fim do treino") else null
        RoutineDraft(name = name, exercises = exercises + listOfNotNull(cardio))
    }
}
