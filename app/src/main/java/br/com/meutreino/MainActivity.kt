package br.com.meutreino

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private lateinit var model: TrainingModel

    override fun onCreate(savedInstanceState: Bundle?) {
        // barras do sistema transparentes com ícones claros, porque o app é sempre escuro
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        model = ViewModelProvider(this)[TrainingModel::class.java]
        if (savedInstanceState == null) receive(intent)
        setContent {
            val light = model.themeMode == ThemeMode.Light
            // os ícones das barras do sistema acompanham o tema: claros no escuro, escuros no claro
            LaunchedEffect(light) {
                val style = if (light) SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT) else SystemBarStyle.dark(Color.TRANSPARENT)
                enableEdgeToEdge(style, style)
            }
            MaterialTheme(colorScheme = remember(model.themeMode, model.accent) { appColors(model.themeMode, model.accent) },
                typography = AppType, shapes = AppShapes) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { TrainingApp(model) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    override fun onStart() {
        super.onStart()
        AppState.visible = true
        RestAlarm.clearDone(this)
    }

    override fun onStop() {
        AppState.visible = false
        super.onStop()
    }

    /** Arquivo ou texto enviado por "Abrir com" ou "Compartilhar" de outro app. */
    private fun receive(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data?.takeIf { it.scheme == "content" }?.let(model::importFile)
            Intent.ACTION_SEND -> {
                val stream = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
                when {
                    stream != null && stream.scheme == "content" -> model.importFile(stream)
                    else -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let { model.importText(it, "Texto compartilhado") }
                }
            }
        }
    }
}

private val planTypes = arrayOf("text/*", "application/pdf", "application/octet-stream")
private val backupTypes = arrayOf("application/json", "text/*", "application/octet-stream")

@Composable
private fun TrainingApp(model: TrainingModel) {
    val routines by model.routines.collectAsStateWithLifecycle()
    val sessions by model.sessions.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var welcomeCoach by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val pickPlan = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            if (model.guideOpen) model.closeGuide()
            model.importFile(uri)
        }
    }
    val pickBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(model::importBackup) }
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        it?.let(model::exportBackup)
    }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    // o descanso continua contando em qualquer tela
    LaunchedEffect(model.timer.running) {
        while (model.timer.running) {
            model.tickRest()
            delay(200)
        }
    }
    // a notificação de fim de descanso precisa de permissão a partir do Android 13
    LaunchedEffect(model.activeWorkout != null) {
        if (model.activeWorkout != null && Build.VERSION.SDK_INT >= 33 && !model.askedNotifications &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            model.askedNotifications = true
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(model.message) {
        if (model.message.isNotEmpty()) {
            val text = model.message
            model.message = ""
            snackbar.showSnackbar(text)
        }
    }

    val importing = model.importState
    val routine = model.routineDraft
    val record = model.recordDraft
    val active = model.activeWorkout

    Box(Modifier.fillMaxSize()) {
        val editor = model.exerciseDraft
        when {
            model.guideOpen && importing == null -> WelcomeScreen(
                onPlan = { model.closeGuide(); welcomeCoach = true },
                onImport = { pickPlan.launch(planTypes) },
                onClose = model::closeGuide
            )
            editor != null -> ExerciseEditor(model, editor)
            importing != null -> ImportScreen(model, importing, onPickFile = { pickPlan.launch(planTypes) })
            routine != null -> RoutineScreen(model, routine, sessions)
            record != null -> WorkoutScreen(model, record, live = false, sessions = sessions)
            active != null && model.workoutOpen -> WorkoutScreen(model, active, live = true, sessions = sessions)
            model.page == Page.Account -> AccountScreen(model)
            model.page == Page.People -> PeopleScreen(model)
            model.page == Page.Measures -> MeasuresScreen(model)
            model.page == Page.Calendar -> CalendarScreen(model, sessions)
            model.page == Page.Privacy -> PrivacyScreen(model, onExport = { saveBackup.launch("meu-treino-backup-${LocalDate.now()}.json") })
            else -> Tabs(model, routines, sessions, active,
                onPickPlan = { pickPlan.launch(planTypes) },
                onExport = { saveBackup.launch("meu-treino-backup-${LocalDate.now()}.json") },
                onRestore = { pickBackup.launch(backupTypes) })
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))
        model.historyImport?.let { preview ->
            val days = if (preview.skipped == 1) "1 dia do arquivo já tem treino no app e fica de fora."
                else "${preview.skipped} dias do arquivo já têm treino no app e ficam de fora."
            if (preview.workouts.isEmpty()) Confirm("Nada novo para importar", days, confirm = "Fechar",
                onConfirm = { model.historyImport = null }, onDismiss = { model.historyImport = null }, dismiss = "Cancelar",
                destructive = false)
            else Confirm("Importar histórico?",
                (if (preview.workouts.size == 1) "1 treino" else "${preview.workouts.size} treinos") +
                    " com ${preview.sets} séries, de ${preview.workouts.first().date.localDate().longLabel()} a " +
                    "${preview.workouts.last().date.localDate().longLabel()}." + (if (preview.skipped > 0) " $days" else "") +
                    " Exercícios que não existem na biblioteca entram com o nome do arquivo.",
                confirm = "Importar", onConfirm = { model.saveHistory() }, onDismiss = { model.historyImport = null },
                destructive = false)
        }
        if (welcomeCoach) CoachSheet(model, onDismiss = { welcomeCoach = false })
    }
}

@Composable
private fun Tabs(
    model: TrainingModel, routines: List<RoutineItem>, sessions: List<Session>, active: WorkoutDraft?,
    onPickPlan: () -> Unit, onExport: () -> Unit, onRestore: () -> Unit
) {
    var info by remember { mutableStateOf<Exercise?>(null) }
    BackHandler(model.tab != Tab.Train) { model.tab = Tab.Train }
    Scaffold(
        bottomBar = {
            Column {
                RestBar(model)
                if (active != null) ActiveBanner(active) { model.workoutOpen = true }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
                    val items = listOf(
                        Triple(Tab.Train, Icons.Filled.FitnessCenter, "Treinar"),
                        Triple(Tab.History, Icons.Filled.History, "Histórico"),
                        Triple(Tab.Stopwatch, Icons.Filled.Timer, "Cronômetro"),
                        Triple(Tab.Library, Icons.AutoMirrored.Filled.MenuBook, "Exercícios"),
                        Triple(Tab.Profile, Icons.Filled.Person, "Perfil"))
                    val colors = MaterialTheme.colorScheme
                    items.forEach { (tab, icon, label) ->
                        NavigationBarItem(selected = model.tab == tab, onClick = { model.tab = tab },
                            icon = { Icon(icon, null) },
                            label = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = colors.onPrimary, indicatorColor = colors.primary,
                                selectedTextColor = colors.onSurface, unselectedIconColor = colors.onSurfaceVariant,
                                unselectedTextColor = colors.onSurfaceVariant))
                    }
                }
            }
        }
    ) { padding ->
        when (model.tab) {
            Tab.Train -> HomeScreen(model, routines, sessions, onPickPlan, onExport, onRestore, Modifier.padding(padding))
            Tab.History -> HistoryScreen(model, sessions, Modifier.padding(padding))
            Tab.Stopwatch -> StopwatchScreen(model, Modifier.padding(padding))
            Tab.Profile -> ProfileScreen(model, sessions, onExport, onRestore, Modifier.padding(padding))
            Tab.Library -> Column(Modifier.padding(padding).fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Exercícios", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    FilledTonalButton(onClick = { model.editExercise() }) {
                        Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                        Text("Novo", Modifier.padding(start = 6.dp))
                    }
                }
                val custom = remember(sessions) { sessions.customExercises() }
                ExerciseList(model.catalog, custom, selected = null, onToggle = {}, onInfo = { info = it },
                    modifier = Modifier.weight(1f))
            }
        }
    }
    info?.let { exercise ->
        val stats = remember(sessions, exercise.key()) {
            sessions.exerciseStats().firstOrNull { it.cardio == exercise.cardio && it.key.endsWith(":" + exercise.key()) }
        }
        ExerciseSheet(exercise, model.catalog, stats, onDismiss = { info = null }, onEdit = { model.editExercise(it) })
    }
}

/** Faixa que leva de volta ao treino em andamento enquanto o usuário consulta outras abas. */
@Composable
private fun ActiveBanner(draft: WorkoutDraft, onOpen: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(draft.date) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val done = draft.entries.sumOf { entry -> entry.sets.count { it.done } }
    Surface(color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Treino em andamento · ${clock(((now - draft.date) / 1000).coerceAtLeast(0))}",
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                Text("${draft.name} · ${if (done == 1) "1 série concluída" else "$done séries concluídas"}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimary, maxLines = 1)
            }
            Text("Abrir", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
        }
    }
}
