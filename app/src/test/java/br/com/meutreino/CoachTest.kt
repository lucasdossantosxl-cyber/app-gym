package br.com.meutreino

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoachTest {
    @Test
    fun everySuggestionUsesLibraryExercisesWithAValidPlan() {
        for (goal in Goal.entries) for (place in Place.entries) for (days in 2..6) for (beginner in listOf(true, false)) {
            val routines = Coach.build(CoachAnswers(goal, days, place, beginner), testCatalog)
            val label = "$goal/$place/$days/$beginner"
            assertEquals(label, days, routines.size)
            assertEquals(label, days, routines.map { it.name }.toSet().size)
            routines.forEach { routine ->
                assertTrue("$label ${routine.name}", routine.exercises.size >= 3)
                assertEquals(label, routine.exercises.size, routine.exercises.map { it.ref }.toSet().size)
                routine.exercises.forEach { exercise ->
                    assertTrue("$label ${exercise.name}", testCatalog[exercise.ref] != null)
                    assertTrue("$label ${exercise.name}", exercise.validPlan())
                }
            }
        }
    }

    @Test
    fun equipmentAndGoalChangeTheSuggestion() {
        val gym = Coach.build(CoachAnswers(Goal.Muscle, 3, Place.Gym, beginner = false), testCatalog)
        assertEquals(listOf("Corpo inteiro A", "Corpo inteiro B", "Corpo inteiro C"), gym.map { it.name })
        assertEquals("agachamento", gym.first().exercises.first().ref)
        assertEquals("12", gym.first().exercises.first().target)

        // em casa, só entram exercícios sem máquina, polia, barra ou Smith
        val home = Coach.build(CoachAnswers(Goal.Muscle, 4, Place.Body, beginner = false), testCatalog)
        assertTrue(home.flatMap { it.exercises }.all { testCatalog[it.ref]!!.equipment == "Peso corporal" })
        val dumbbells = Coach.build(CoachAnswers(Goal.Strength, 6, Place.Dumbbells, beginner = false), testCatalog)
        assertFalse(dumbbells.flatMap { it.exercises }.any { testCatalog[it.ref]!!.equipment in setOf("Máquina", "Polia", "Barra", "Smith") })
        assertEquals("6", dumbbells.first().exercises.first().target)
        assertEquals(180, dumbbells.first().exercises.first().rest)

        // condicionamento termina com cardio; iniciante recebe treinos mais curtos
        val fitness = Coach.build(CoachAnswers(Goal.Fitness, 2, Place.Gym, beginner = false), testCatalog)
        assertTrue(fitness.all { it.exercises.last().cardio })
        val beginner = Coach.build(CoachAnswers(Goal.Muscle, 3, Place.Gym, beginner = true), testCatalog)
        assertTrue(beginner.first().exercises.size < gym.first().exercises.size)
    }

    @Test
    fun userExercisesJoinTheLibrary() {
        val merged = testCatalog.with(listOf(
            UserExercise("u-1", "Tríceps na argola", "Tríceps", "Polia", how = "Meu jeito", video = "https://exemplo.com/v", photo = "/dados/foto.jpg"),
            UserExercise("supino-reto", video = "https://exemplo.com/supino", how = "Banco no furo 4"),
            UserExercise("u-2", "")))
        assertEquals(testCatalog.items.size + 1, merged.items.size)
        val own = merged["u-1"]!!
        assertTrue(own.custom)
        assertEquals("Tríceps", own.group)
        assertEquals("/dados/foto.jpg", merged.images["u-1"])
        assertEquals("u-1", merged.match("Tríceps na argola")?.id)
        assertEquals("u-1", own.toExercise().ref)
        assertEquals(listOf("u-1"), merged.search("argola", null).map { it.id })

        // em um exercício embutido só mudam o vídeo e as anotações
        val bench = merged["supino-reto"]!!
        assertFalse(bench.custom)
        assertEquals("https://exemplo.com/supino", bench.video)
        assertEquals("Banco no furo 4", bench.notes)
        assertEquals(testCatalog["supino-reto"]!!.how, bench.how)
        assertEquals("", testCatalog["supino-reto"]!!.video)
        assertTrue(testCatalog.with(emptyList()) === testCatalog)
    }

    @Test
    fun statisticsSplitThePeriodInWeeksOrMonths() {
        val zone = ZoneOffset.UTC
        var id = 1L
        fun session(date: String, minutes: Long, reps: String) = Entry(Exercise(name = "Supino"), listOf(SetEntry("50", reps))).let { entry ->
            Session(Workout(id++, null, "Treino", LocalDate.parse(date).atTime(18, 0).toInstant(zone).toEpochMilli(),
                listOf(entry).encodeEntries(), minutes * 60), listOf(entry))
        }
        val sessions = listOf(session("2026-11-27", 60, "10"), session("2026-11-24", 30, "8"), session("2026-11-10", 45, "12"),
            session("2026-06-02", 50, "5"))
        val today = LocalDate.of(2026, 11, 30)

        // 30 dias: semanas de segunda a domingo, incluindo as vazias
        val weeks = sessions.buckets(StatsPeriod.Month.from(today, null), today.plusDays(1), zone)
        assertEquals(listOf("26/10", "02/11", "09/11", "16/11", "23/11", "30/11"), weeks.map { it.label })
        assertEquals(listOf(0, 0, 1, 0, 2, 0), weeks.map { it.workouts })
        assertEquals(90.0, weeks[4].value(StatsMetric.Duration), 0.001)
        assertEquals(18.0, weeks[4].value(StatsMetric.Reps), 0.001)
        assertEquals(900.0, weeks[4].value(StatsMetric.Volume), 0.001)

        // um ano: um mês por barra
        val months = sessions.buckets(StatsPeriod.Year.from(today, null), today.plusDays(1), zone)
        assertEquals(12, months.size)
        assertEquals("06/26", months[6].label)
        assertEquals(listOf(1, 3), months.filter { it.workouts > 0 }.map { it.workouts })

        // "tudo" começa no treino mais antigo
        assertEquals(LocalDate.of(2026, 6, 2), StatsPeriod.All.from(today, LocalDate.of(2026, 6, 2)))
        val recap = sessions.recap(StatsPeriod.Month.from(today, null), today.plusDays(1), today.minusDays(60), zone)
        assertEquals(3, recap.workouts)
        assertEquals(30, recap.reps)
    }

    @Test
    fun exportsWorkoutsAsSpreadsheet() {
        val zone = ZoneOffset.UTC
        val strength = Entry(Exercise(name = "Supino; reto"), listOf(SetEntry("50", "10"), SetEntry("52,5", "8")))
        val cardio = Entry(Exercise(name = "Esteira", cardio = true, unit = "km"), listOf(SetEntry("20", "3", speed = "9", calories = "210")))
        val date = LocalDate.parse("2026-11-27").atTime(18, 30).toInstant(zone).toEpochMilli()
        val sessions = listOf(
            Session(Workout(2, null, "Treino A", date, "", 3600, 4, "=cuidado"), listOf(strength, cardio)),
            Session(Workout(1, null, "Só presença", date - 86_400_000, "[]", 0, 0, ""), emptyList()))
        val lines = Export.workouts(sessions, zone).removePrefix("\uFEFF").trim().lines()
        assertEquals(5, lines.size)
        assertTrue(lines[0].startsWith("data;hora;treino;"))
        assertEquals("2026-11-26;18:30;Só presença;;;;;;;;;;;;;;;", lines[1])
        // texto com ";" vai entre aspas e o que parece fórmula ganha apóstrofo
        assertEquals("2026-11-27;18:30;Treino A;60;4;'=cuidado;\"Supino; reto\";forca;1;50;kg;10;;;;;normal;", lines[2])
        assertEquals("2026-11-27;18:30;Treino A;60;4;'=cuidado;Esteira;cardio;1;;;;20;3;9;210;;", lines[4])
    }
}
