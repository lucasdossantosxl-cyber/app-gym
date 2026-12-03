package br.com.meutreino

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab { Train, History, Stopwatch, Library, Profile }

/** Telas abertas a partir do perfil. */
enum class Page { Measures, Calendar, Privacy, Account, People }

/** O que será gravado ao concluir o treino em andamento. */
data class FinishPreview(val entries: List<Entry>, val sets: Int, val dropped: Int, val seconds: Long)

data class ImportState(
    val source: String,
    val loading: Boolean = false,
    val error: String = "",
    val routines: List<RoutineDraft> = emptyList(),
    val skipped: Set<Int> = emptySet(),
    val ignored: List<String> = emptyList()
)

class TrainingModel(application: Application) : AndroidViewModel(application) {
    private val app get() = getApplication<Application>()
    private val database = TrainingDatabase.get(application)
    private val dao = database.trainingDao()
    private val prefs = application.getSharedPreferences("meutreino", Context.MODE_PRIVATE)

    /** Biblioteca embutida no app, sem o que o usuário criou. */
    private val bundled: Catalog = Catalog.parse(application.assets.open("exercises.json").bufferedReader().use { it.readText() })
        .also { Photos.byRef = it.photos }
    /** Biblioteca embutida somada aos exercícios e ajustes do usuário. */
    var catalog by mutableStateOf(bundled)
        private set
    private var userExercises = emptyList<UserExercise>()

    val measures: StateFlow<List<BodyEntry>> = dao.measures().map { list -> list.map { it.toEntry() } }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val events: StateFlow<List<CalendarEvent>> = dao.events().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    var profile by mutableStateOf(prefs.getString("profile", null)?.decodeProfile() ?: Profile())
        private set
    /** Muda a cada troca da foto de perfil, para a tela recarregar o arquivo. */
    var photoVersion by mutableIntStateOf(0)
        private set
    var themeMode by mutableStateOf(themeMode(prefs.getString("theme", null)))
        private set
    var accent by mutableStateOf(accent(prefs.getString("accent", null)))
        private set
    /** O guia de introdução aparece sozinho só na primeira vez. */
    var guideOpen by mutableStateOf(!prefs.getBoolean("guideSeen", false))
        private set
    /** Avisar quando sair uma versão nova do app. */
    var updateAlerts by mutableStateOf(prefs.getBoolean("updateAlerts", true))
        private set
    /** Código de uma versão mais nova que a instalada, quando o app já descobriu que ela existe. */
    var updateAvailable by mutableStateOf<Int?>(null)
        private set
    /** Resultado da última busca manual por atualização, para mostrar na tela. */
    var updateStatus by mutableStateOf("")
        private set
    var page by mutableStateOf<Page?>(null)
    /** Conta na nuvem: login, sincronização e perfil público. */
    val online = Online(application, viewModelScope, prefs,
        snapshot = { fullBackup(pretty = false) },
        merge = { json -> restoreBackup(json) },
        person = { profile }, sessions = { sessions.value },
        version = runCatching { application.packageManager.getPackageInfo(application.packageName, 0).versionName }.getOrNull().orEmpty(),
        say = { message = it })
    /** Posição da lista do perfil, para voltar ao mesmo ponto depois de abrir medidas ou calendário. */
    val profileList = androidx.compose.foundation.lazy.LazyListState()
    /** Exercício do usuário em edição (novo, criado por ele ou ajustes em um da biblioteca). */
    var exerciseDraft by mutableStateOf<UserExercise?>(null)

    val routines: StateFlow<List<RoutineItem>> = dao.routines()
        .map { list -> list.map { RoutineItem(it, runCatching { it.exercises.decodeExercises() }.getOrDefault(emptyList())) } }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val sessions: StateFlow<List<Session>> = dao.workouts()
        .map { list -> list.map { Session(it, runCatching { it.entries.decodeEntries() }.getOrDefault(emptyList())) } }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    var tab by mutableStateOf(Tab.Train)
    var routineDraft by mutableStateOf<RoutineDraft?>(null)
    /** Treino em andamento. Fica guardado mesmo se o app for fechado. */
    var activeWorkout by mutableStateOf<WorkoutDraft?>(restoreDraft())
    /** O treino em andamento está aberto em tela cheia (ou recolhido atrás das abas). */
    var workoutOpen by mutableStateOf(false)
    /** Registro do histórico em edição. */
    var recordDraft by mutableStateOf<WorkoutDraft?>(null)
    var importState by mutableStateOf<ImportState?>(null)
    /** Histórico de outro app lido de um CSV, esperando a confirmação para entrar no app. */
    var historyImport by mutableStateOf<HistoryPreview?>(null)
    var message by mutableStateOf("")
    var defaultRest by mutableIntStateOf(prefs.getInt("rest", 90).coerceIn(5, RestTimer.MAX_SECONDS))
        private set
    val timer = RestTimer()
    val stopwatch = Stopwatch().apply {
        prefs.getString("stopwatch", null)?.let { restore(it, System.currentTimeMillis()) }
    }
    /** Cópia automática em Downloads/MeuTreino a cada alteração. */
    var autoBackup by mutableStateOf(prefs.getBoolean("autoBackup", true))
        private set
    var lastBackup by mutableLongStateOf(prefs.getLong("lastBackup", 0))
        private set
    /** A permissão de notificação é pedida uma única vez, no primeiro treino. */
    var askedNotifications: Boolean
        get() = prefs.getBoolean("askedNotifications", false)
        set(value) = prefs.edit().putBoolean("askedNotifications", value).apply()
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf("")

    init {
        viewModelScope.launch {
            snapshotFlow { activeWorkout }.collectLatest { draft ->
                if (draft != null) {
                    delay(300)
                    val json = withContext(Dispatchers.Default) { draft.encodeDraft() }
                    prefs.edit().putString("draft", json).apply()
                }
            }
        }
        // verificação de versão nova: uma vez ao abrir o app e todo dia em segundo plano
        runCatching { Updates.schedule(app, updateAlerts) }
        if (updateAlerts) viewModelScope.launch { findUpdate(manual = false) }
        viewModelScope.launch {
            dao.userExercises().collectLatest { rows ->
                userExercises = rows
                val merged = withContext(Dispatchers.Default) { bundled.with(rows) }
                Photos.files = merged.images
                catalog = merged
            }
        }
        // os alarmes dos lembretes acompanham o que está no calendário
        viewModelScope.launch {
            dao.events().collectLatest { list -> withContext(Dispatchers.IO) { runCatching { Reminders.sync(app, list) } } }
        }
        // cópia automática: espera as alterações assentarem e só grava quando o conteúdo mudou
        viewModelScope.launch {
            val extras = combine(dao.measures(), dao.events(), dao.userExercises(), snapshotFlow { profile }) { measures, events, exercises, person ->
                Backup.Data(emptyList(), emptyList(), measures.sortedWith(compareBy({ it.day }, { it.id })), events, exercises,
                    if (person.empty) "" else person.encode())
            }
            combine(dao.routines(), dao.workouts(), extras, snapshotFlow { autoBackup }) { routines, workouts, extra, enabled ->
                enabled to Backup.Data(routines.sortedBy { it.id }, workouts.sortedWith(compareBy({ it.date }, { it.id })),
                    extra.measures, extra.events, extra.exercises, extra.profile)
            }.collectLatest { (enabled, data) ->
                if (data.routines.isEmpty() && data.workouts.isEmpty() && data.measures.isEmpty()) return@collectLatest
                delay(1500)
                if (enabled && AutoBackup.supported) withContext(Dispatchers.IO) {
                    val json = Backup.encode(data)
                    val mark = json.hashCode().toString() + ":" + json.length
                    if (mark == prefs.getString("backupMark", null)) return@withContext
                    val saved = AutoBackup.write(app, json, prefs.getString("backupUri", null)) ?: return@withContext
                    val now = System.currentTimeMillis()
                    prefs.edit().putString("backupUri", saved).putString("backupMark", mark).putLong("lastBackup", now).apply()
                    lastBackup = now
                }
                // a nuvem recebe a alteração um pouco depois, para juntar edições seguidas em um envio só
                delay(2500)
                online.changed()
            }
        }
    }

    fun changeUpdateAlerts(enabled: Boolean) {
        updateAlerts = enabled
        prefs.edit().putBoolean("updateAlerts", enabled).apply()
        runCatching { Updates.schedule(app, enabled) }
        if (!enabled) updateAvailable = null
    }

    /** Procura uma versão nova agora. Em busca manual, a tela mostra também quando não há novidade. */
    fun checkUpdate() {
        updateStatus = "Procurando…"
        viewModelScope.launch { findUpdate(manual = true) }
    }

    private suspend fun findUpdate(manual: Boolean) {
        val newer = runCatching { Updates.newer(app) }.getOrNull()
        val dismissed = prefs.getInt("updateDismissed", 0)
        if (newer != null && (manual || newer > dismissed)) updateAvailable = newer
        if (manual) updateStatus = if (newer != null) "Há uma versão nova para baixar."
            else "Nenhuma versão nova encontrada. Sem internet, a busca não funciona."
    }

    /** Esconde o aviso desta versão. Ele volta quando sair uma versão ainda mais nova. */
    fun dismissUpdate() {
        updateAvailable?.let { prefs.edit().putInt("updateDismissed", it).apply() }
        updateAvailable = null
    }

    fun changeAutoBackup(enabled: Boolean) {
        autoBackup = enabled
        prefs.edit().putBoolean("autoBackup", enabled).remove("backupMark").apply()
    }

    /** Altera o cronômetro e guarda o estado, para ele continuar contando com o app fechado. */
    fun stopwatch(action: Stopwatch.() -> Unit) {
        stopwatch.action()
        prefs.edit().putString("stopwatch", stopwatch.snapshot(System.currentTimeMillis())).apply()
    }

    private fun restoreDraft(): WorkoutDraft? =
        prefs.getString("draft", null)?.let { runCatching { it.decodeDraft() }.getOrNull() }

    private fun clearDraft() {
        activeWorkout = null
        workoutOpen = false
        prefs.edit().remove("draft").apply()
    }

    // ------------------------------------------------------------------ rotinas

    fun editRoutine(item: RoutineItem? = null) {
        error = ""
        routineDraft = item?.let { RoutineDraft(it.routine.id, it.routine.name, it.exercises) } ?: RoutineDraft()
    }

    fun closeRoutine() {
        if (busy) return
        routineDraft = null
        error = ""
    }

    fun saveRoutine() {
        val draft = routineDraft ?: return
        if (draft.name.isBlank()) return fail("Dê um nome para a rotina.")
        if (draft.exercises.isEmpty()) return fail("Adicione pelo menos um exercício.")
        if (draft.exercises.any { !it.validPlan() }) {
            return fail("Confira as séries (1 a 100), a meta de repetições e o incremento de carga.")
        }
        persist {
            dao.save(Routine(draft.id, draft.name.trim(), draft.exercises.map(::trimmed).encodeExercises()))
            routineDraft = null
        }
    }

    fun duplicate(item: RoutineItem) = persist {
        dao.save(Routine(0, item.routine.name + " (cópia)",
            item.exercises.map { it.copy(id = java.util.UUID.randomUUID().toString()) }.encodeExercises()))
    }

    fun delete(routine: Routine) = persist {
        dao.delete(routine)
        if (routineDraft?.id == routine.id) routineDraft = null
        message = "Rotina excluída. O histórico foi mantido."
    }

    // ------------------------------------------------------------------- treino

    fun start(item: RoutineItem? = null) {
        error = ""
        if (activeWorkout != null) {
            workoutOpen = true
            message = "Conclua ou descarte o treino em andamento antes de começar outro."
            return
        }
        val draft = WorkoutDraft(routineId = item?.routine?.id, name = item?.routine?.name ?: "Treino avulso")
        val history = sessions.value
        // quem aqueceu neste exercício da última vez já encontra as séries de aquecimento prontas
        activeWorkout = draft.copy(entries = item?.exercises.orEmpty().map { exercise ->
            blankEntry(exercise, history.previous(exercise, draft)?.sets?.takeWhile { it.warmup }?.size ?: 0)
        })
        workoutOpen = true
    }

    fun discardWorkout() {
        clearDraft()
        stopRest()
        error = ""
    }

    /**
     * Mostra o que entra no registro ao concluir. Séries vazias ou incompletas ficam de fora, e o treino
     * pode ser concluído mesmo sem nenhuma série: fica a data, a duração e a avaliação.
     */
    fun finishPreview(): FinishPreview? {
        val draft = activeWorkout ?: return null
        var dropped = 0
        val entries = draft.entries.map { entry ->
            val kept = entry.sets.filter { set ->
                val ok = !set.empty() && entry.exercise.name.isNotBlank() && set.valid(entry.exercise.cardio)
                if (!ok && !set.empty()) dropped++
                ok
            }
            entry.copy(exercise = trimmed(entry.exercise), sets = kept)
        }.filter { it.sets.isNotEmpty() }
        val seconds = ((System.currentTimeMillis() - draft.date) / 1000).coerceIn(0, 12 * 3600)
        return FinishPreview(entries, entries.sumOf { it.sets.size }, dropped, seconds)
    }

    fun finishWorkout(rating: Int, note: String) {
        val draft = activeWorkout ?: return
        val preview = finishPreview() ?: return
        persist {
            dao.save(Workout(0, draft.routineId, draft.name.trim().ifEmpty { "Treino" }, draft.date,
                preview.entries.encodeEntries(), preview.seconds, rating.coerceIn(0, 5), note.trim().take(500)))
            clearDraft()
            stopRest()
            tab = Tab.History
            message = "Treino salvo."
        }
    }

    fun edit(session: Session) {
        error = ""
        recordDraft = WorkoutDraft(session.workout.id, session.workout.routineId, session.workout.name,
            session.workout.date, session.entries, session.workout.duration, session.workout.rating, session.workout.note)
    }

    fun closeRecord() {
        if (busy) return
        recordDraft = null
        error = ""
    }

    fun saveRecord() {
        val draft = recordDraft ?: return
        val entries = cleaned(draft.entries) ?: return
        if (draft.name.isBlank()) return fail("Dê um nome para o treino.")
        persist {
            dao.save(Workout(draft.id, draft.routineId, draft.name.trim(), draft.date, entries.encodeEntries(),
                draft.duration, draft.rating.coerceIn(0, 5), draft.note.trim().take(500)))
            recordDraft = null
        }
    }

    fun delete(workout: Workout) = persist {
        dao.delete(workout)
        if (recordDraft?.id == workout.id) recordDraft = null
        message = "Registro excluído."
    }

    /** Tira séries vazias e exercícios sem série. Devolve null (com mensagem de erro) se alguma série estiver incompleta. */
    private fun cleaned(entries: List<Entry>): List<Entry>? {
        val kept = entries.map { entry ->
            entry.copy(exercise = trimmed(entry.exercise), sets = entry.sets.filterNot(SetEntry::empty))
        }.filter { it.sets.isNotEmpty() }
        val broken = kept.firstOrNull { entry ->
            entry.exercise.name.isBlank() || entry.sets.any { !it.valid(entry.exercise.cardio) }
        }
        if (broken != null) {
            fail(if (broken.exercise.cardio) "Confira o tempo em ${broken.exercise.name.ifBlank { "cardio" }}."
                else "Confira carga e repetições em ${broken.exercise.name.ifBlank { "um exercício sem nome" }}.")
            return null
        }
        return kept
    }

    // ----------------------------------------------------------------- descanso

    fun restFor(exercise: Exercise) = exercise.rest.takeIf { it > 0 } ?: defaultRest

    fun changeDefaultRest(seconds: Int) {
        defaultRest = seconds.coerceIn(5, RestTimer.MAX_SECONDS)
        prefs.edit().putInt("rest", defaultRest).apply()
    }

    fun startRest(seconds: Int, label: String = "") {
        timer.start(seconds, label)
        RestAlarm.schedule(app, timer.remaining, label)
    }

    fun adjustRest(seconds: Int) {
        timer.add(seconds)
        syncRest()
    }

    fun toggleRest() {
        timer.toggle()
        syncRest()
    }

    fun stopRest() {
        timer.stop()
        RestAlarm.cancel(app)
    }

    /** Chamado várias vezes por segundo enquanto o descanso corre com o app aberto. */
    fun tickRest() {
        if (timer.tick() && AppState.visible) {
            RestAlarm.cancel(app)
            RestAlarm.signal(app)
        }
    }

    private fun syncRest() {
        when {
            timer.running -> RestAlarm.schedule(app, timer.remaining, timer.label)
            timer.finished -> {
                RestAlarm.cancel(app)
                RestAlarm.signal(app)
            }
            else -> RestAlarm.cancel(app)
        }
    }

    // --------------------------------------------------------------- importação

    fun importFile(uri: Uri) {
        importState = ImportState(source = "Lendo arquivo…", loading = true)
        viewModelScope.launch {
            var history: HistoryPreview? = null
            importState = withContext(Dispatchers.IO) {
                val name = PlanFile.name(app, uri)
                try {
                    val text = PlanFile.read(app, uri)
                    if (Backup.looksLikeBackup(text)) ImportState(name, error = restoreBackup(text))
                    else if (HistoryImport.looksLikeHistory(text)) {
                        val taken = dao.allWorkouts().map { it.date.localDate() }.toSet()
                        val preview = HistoryImport.parse(text, name, catalog, taken)
                        if (preview == null || (preview.workouts.isEmpty() && preview.skipped == 0)) {
                            ImportState(name, error = "Não encontrei treinos neste arquivo.")
                        } else {
                            history = preview
                            ImportState(name, loading = true)
                        }
                    }
                    else parsed(name, text)
                } catch (error: PlanFileException) {
                    ImportState(name, error = error.message.orEmpty())
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    ImportState(name, error = "Não foi possível ler o arquivo.")
                }
            }
            // o histórico de outro app é confirmado em um diálogo, sem passar pela tela de fichas
            history?.let {
                historyImport = it
                importState = null
            }
            // um backup restaurado não tem prévia para mostrar
            importState?.takeIf { it.error.startsWith("Backup") }?.let {
                message = it.error
                importState = null
            }
        }
    }

    fun importText(text: String, source: String = "Texto colado") {
        if (text.isBlank()) return
        importState = ImportState(source, loading = true)
        viewModelScope.launch {
            importState = withContext(Dispatchers.Default) { parsed(source, text.take(400_000)) }
        }
    }

    private fun parsed(source: String, text: String): ImportState {
        val plan = PlanParser.parse(text, catalog)
        return ImportState(source, routines = plan.routines, ignored = plan.ignored,
            error = if (plan.routines.isEmpty()) "Não encontrei exercícios nesse conteúdo." else "")
    }

    /** Grava os treinos do histórico importado. Dias que já tinham treino ficaram de fora na leitura. */
    fun saveHistory() {
        val preview = historyImport ?: return
        persist {
            for (workout in preview.workouts) {
                dao.add(Workout(0, null, workout.name, workout.date, workout.entries.encodeEntries(), workout.seconds, 0, workout.note))
            }
            historyImport = null
            tab = Tab.History
            message = if (preview.workouts.size == 1) "1 treino importado." else "${preview.workouts.size} treinos importados."
        }
    }

    fun saveImport() {
        val state = importState ?: return
        val chosen = state.routines.filterIndexed { index, routine ->
            index !in state.skipped && routine.exercises.isNotEmpty()
        }
        if (chosen.isEmpty()) return
        persist {
            chosen.forEach { dao.save(Routine(0, it.name.trim().ifEmpty { "Treino importado" },
                it.exercises.map(::trimmed).encodeExercises())) }
            importState = null
            tab = Tab.Train
            message = if (chosen.size == 1) "Rotina importada." else "${chosen.size} rotinas importadas."
        }
    }

    // ------------------------------------------------------------------- backup

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            message = try {
                withContext(Dispatchers.IO) {
                    app.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(fullBackup().toByteArray()) }
                }
                "Backup salvo."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                "Não foi possível salvar o backup."
            }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            message = withContext(Dispatchers.IO) {
                try {
                    restoreBackup(PlanFile.read(app, uri))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    "Não foi possível ler o arquivo."
                }
            }
        }
    }

    private suspend fun fullBackup(pretty: Boolean = true): String = Backup.encode(Backup.Data(dao.allRoutines(), dao.allWorkouts(),
        dao.allMeasures(), dao.allEvents(), dao.allUserExercises(), if (profile.empty) "" else profile.encode()), pretty)

    private suspend fun restoreBackup(text: String): String = try {
        val data = Backup.decode(text)
        val (routines, workouts) = Backup.restore(dao, data)
        // o perfil do arquivo só entra quando ainda não há um perfil preenchido neste aparelho
        if (profile.empty && data.profile.isNotBlank()) saveProfile(data.profile.decodeProfile())
        "Backup restaurado: $routines rotinas e $workouts treinos acrescentados."
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        "Esse arquivo não é um backup válido do Repique."
    }

    // -------------------------------------------------------------------- apoio

    private fun fail(text: String) {
        error = text
    }

    private fun persist(write: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = ""
        viewModelScope.launch {
            try {
                write()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = "Não foi possível salvar. Tente novamente."
            } finally {
                busy = false
            }
        }
    }

    // ------------------------------------------------------------------- perfil

    fun saveProfile(changed: Profile) {
        profile = changed.copy(name = changed.name.trim().take(60), bio = changed.bio.trim().take(200))
        prefs.edit().putString("profile", profile.encode()).apply()
    }

    fun changeProfilePhoto(uri: Uri?) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                if (uri == null) Media.profilePhoto(app).delete().let { true }
                else Media.save(app, uri, "perfil", 512) != null
            }
            if (saved) {
                photoVersion++
                online.changed()
            } else message = "Não foi possível abrir a foto."
        }
    }

    fun changeTheme(mode: ThemeMode, color: Accent) {
        themeMode = mode
        accent = color
        prefs.edit().putString("theme", mode.key).putString("accent", color.key).apply()
    }

    fun openGuide() {
        guideOpen = true
    }

    fun closeGuide() {
        guideOpen = false
        prefs.edit().putBoolean("guideSeen", true).apply()
    }

    // ------------------------------------------------------------------ medidas

    fun saveMeasure(entry: BodyEntry) = persist { dao.save(entry.toMeasure()) }

    fun deleteMeasure(entry: BodyEntry) = persist { dao.delete(entry.toMeasure()) }

    // --------------------------------------------------------------- calendário

    fun saveEvent(event: CalendarEvent) = persist {
        dao.save(event.copy(title = event.title.trim().take(120), note = event.note.trim().take(300)))
    }

    fun deleteEvent(event: CalendarEvent) = persist { dao.delete(event) }

    // -------------------------------------------------------- exercícios do usuário

    /** Abre o editor: sem argumento cria um exercício; com um da biblioteca, edita o vídeo e as anotações dele. */
    fun editExercise(item: CatalogItem? = null) {
        error = ""
        exerciseDraft = when {
            item == null -> UserExercise(id = "u-" + java.util.UUID.randomUUID())
            else -> userExercises.firstOrNull { it.id == item.id }
                ?: UserExercise(id = item.id, video = item.video, how = item.notes)
        }
    }

    /** O rascunho já existe no banco (edição), e não é um exercício novo. */
    fun isSaved(draft: UserExercise) = userExercises.any { it.id == draft.id }

    /** Verdadeiro quando o rascunho é de um exercício criado pelo usuário, e não ajustes em um embutido. */
    fun isOwn(draft: UserExercise) = bundled[draft.id] == null

    fun closeExercise() {
        if (busy) return
        val draft = exerciseDraft ?: return
        // uma foto escolhida e não salva não fica ocupando espaço
        val saved = userExercises.firstOrNull { it.id == draft.id }?.photo.orEmpty()
        if (draft.photo != saved) Media.delete(app, draft.photo)
        exerciseDraft = null
        error = ""
    }

    fun pickExercisePhoto(uri: Uri) {
        val draft = exerciseDraft ?: return
        viewModelScope.launch {
            val path = withContext(Dispatchers.IO) { Media.save(app, uri, "ex-${System.currentTimeMillis()}", 900) }
            val current = exerciseDraft?.takeIf { it.id == draft.id }
            when {
                path == null -> message = "Não foi possível abrir a foto."
                // o editor foi fechado enquanto a foto era copiada
                current == null -> Media.delete(app, path)
                else -> {
                    // a foto anterior do rascunho só é apagada se ainda não estava salva no exercício
                    val saved = userExercises.firstOrNull { it.id == draft.id }?.photo.orEmpty()
                    if (current.photo != saved) Media.delete(app, current.photo)
                    exerciseDraft = current.copy(photo = path)
                }
            }
        }
    }

    /** Guarda a permissão de leitura de um vídeo escolhido no aparelho, para abri-lo de novo depois. */
    fun pickExerciseVideo(uri: Uri) {
        runCatching { app.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        exerciseDraft = exerciseDraft?.copy(video = uri.toString())
    }

    fun saveExercise() {
        val draft = exerciseDraft ?: return
        val own = isOwn(draft)
        val video = draft.video.trim()
        if (own && draft.name.isBlank()) return fail("Dê um nome para o exercício.")
        if (video.isNotEmpty() && !video.startsWith("https://", true) && !video.startsWith("http://", true) &&
            !video.startsWith("content://")) return fail("O link do vídeo precisa começar com https://")
        val before = userExercises.firstOrNull { it.id == draft.id }
        val row = draft.copy(name = draft.name.trim().take(60), muscle = draft.muscle.trim().take(40),
            equipment = draft.equipment.trim().take(40), how = draft.how.trim().take(2000), video = video.take(300))
        persist {
            // ajustes vazios em um exercício embutido não precisam de linha no banco
            if (!own && row.video.isEmpty() && row.how.isEmpty()) dao.delete(row) else dao.save(row)
            if (before != null && before.photo != row.photo) Media.delete(app, before.photo)
            exerciseDraft = null
            message = if (own) "Exercício salvo." else "Alterações salvas."
        }
    }

    fun deleteExercise() {
        val draft = exerciseDraft ?: return
        persist {
            dao.delete(draft)
            Media.delete(app, draft.photo)
            exerciseDraft = null
            message = if (isOwn(draft)) "Exercício excluído. O histórico foi mantido." else "Vídeo e anotações removidos."
        }
    }

    // --------------------------------------------------------- rotinas sugeridas

    /** Mostra, na mesma prévia da importação, as rotinas montadas pelo assistente. */
    fun suggestRoutines(answers: CoachAnswers) {
        val routines = Coach.build(answers, catalog)
        importState = ImportState("Sugestão do app · ${answers.goal.label.lowercase()}", routines = routines)
    }

    // ----------------------------------------------------------------- exportar

    fun exportCsv(uri: Uri, measuresOnly: Boolean) {
        val text = if (measuresOnly) Export.measures(measures.value) else Export.workouts(sessions.value)
        viewModelScope.launch {
            message = try {
                withContext(Dispatchers.IO) { app.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }
                "Arquivo salvo."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                "Não foi possível salvar o arquivo."
            }
        }
    }

    // ------------------------------------------------------------- privacidade

    /** Apaga rotinas, treinos, medidas, compromissos, exercícios criados, perfil e fotos deste aparelho. */
    fun wipeEverything() {
        if (busy) return
        busy = true
        // sai da conta antes: sem isso, a próxima sincronização enviaria o aparelho vazio por cima da cópia da nuvem
        if (online.signedIn) online.signOut(quiet = true)
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    database.clearAllTables()
                    java.io.File(app.filesDir, "media").deleteRecursively()
                }
                clearDraft()
                stopRest()
                stopwatch { reset() }
                profile = Profile()
                photoVersion++
                prefs.edit().remove("profile").remove("backupMark").remove("draft").apply()
                page = null
                tab = Tab.Train
                message = "Todos os dados deste aparelho foram apagados."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message = "Não foi possível apagar os dados."
            } finally {
                busy = false
            }
        }
    }
}

fun blankEntry(exercise: Exercise, warmups: Int = 0) = Entry(exercise,
    List(if (exercise.cardio) 0 else warmups.coerceIn(0, 5)) { SetEntry(kind = SetKind.Warmup.key) } +
        List(if (exercise.cardio) 1 else exercise.sets.toIntOrNull()?.coerceIn(1, 100) ?: 1) { SetEntry() })

private fun trimmed(exercise: Exercise) = exercise.copy(name = exercise.name.trim(),
    unit = exercise.unit.trim().ifEmpty { if (exercise.cardio) "km" else "kg" }, note = exercise.note.trim(),
    video = exercise.video.trim())

fun Exercise.validPlan(): Boolean = name.isNotBlank() && (cardio || (
    (sets.toIntOrNull() ?: 0) in 1..100 &&
        (target.isBlank() || (target.toIntOrNull() ?: 0) >= 1) &&
        (increment.isBlank() || increment.decimal()?.let { it.signum() > 0 } == true) &&
        (load.isBlank() || load.decimal() != null)))
