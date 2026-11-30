package br.com.meutreino

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

/** Calendário com os dias treinados e os compromissos marcados, que podem avisar no celular. */
@Composable
fun CalendarScreen(model: TrainingModel, sessions: List<Session>) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val events by model.events.collectAsStateWithLifecycle()
    val today = remember { LocalDate.now() }
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var selected by remember { mutableStateOf(today) }
    var editing by remember { mutableStateOf<CalendarEvent?>(null) }
    val trained = remember(sessions) { sessions.groupBy { it.workout.date.localDate() } }
    val zone = remember { ZoneId.systemDefault() }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    BackHandler { model.page = null }
    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Calendário") },
                navigationIcon = { IconButton(onClick = { model.page = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") } })
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = {
                // sugere a próxima hora cheia do dia escolhido
                val time = selected.atTime(LocalTime.now().plusHours(1).withMinute(0).withSecond(0).withNano(0))
                editing = CalendarEvent(title = "", time = time.atZone(zone).toInstant().toEpochMilli())
            }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Marcar") })
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Mês anterior") }
                    Text(monthFormat.format(month).replaceFirstChar { it.uppercase() }, Modifier.weight(1f),
                        textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Próximo mês") }
                }
                Row(Modifier.fillMaxWidth()) {
                    listOf("S", "T", "Q", "Q", "S", "S", "D").forEach {
                        Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant)
                    }
                }
                val offset = month.atDay(1).dayOfWeek.value - 1
                val cells = offset + month.lengthOfMonth()
                for (week in 0 until (cells + 6) / 7) {
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        for (column in 0..6) {
                            val day = week * 7 + column - offset + 1
                            Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp), contentAlignment = Alignment.Center) {
                                if (day in 1..month.lengthOfMonth()) {
                                    val date = month.atDay(day)
                                    val done = date in trained
                                    val marked = events.any { it.occursOn(date, zone) }
                                    Box(Modifier.fillMaxSize().clip(CircleShape)
                                        .background(if (done) colors.primary else colors.surfaceContainerHigh)
                                        .then(when {
                                            date == selected -> Modifier.border(2.dp, colors.onSurface, CircleShape)
                                            date == today -> Modifier.border(2.dp, colors.tertiary, CircleShape)
                                            else -> Modifier
                                        })
                                        .clickable { selected = date }, contentAlignment = Alignment.Center) {
                                        Text("$day", style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (done) FontWeight.Bold else FontWeight.Normal,
                                            color = if (done) colors.onPrimary else colors.onSurfaceVariant)
                                        if (marked) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(6.dp)
                                            .clip(CircleShape).background(if (done) colors.onPrimary else colors.tertiary))
                                    }
                                }
                            }
                        }
                    }
                }
                Text("Dia preenchido: você treinou. Ponto: há compromisso marcado.", style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
            }

            Text(if (selected == today) "Hoje, ${selected.longLabel()}" else selected.longLabel(), style = MaterialTheme.typography.titleLarge)
            val dayEvents = events.filter { it.occursOn(selected, zone) }.sortedBy { it.start(zone).toLocalTime() }
            val dayWorkouts = trained[selected].orEmpty()
            if (dayEvents.isEmpty() && dayWorkouts.isEmpty()) {
                Text("Nada neste dia. Toque em Marcar para agendar um treino, uma avaliação física ou qualquer lembrete.",
                    color = colors.onSurfaceVariant)
            }
            dayWorkouts.forEach { session ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.FitnessCenter, null, tint = colors.primary)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(session.workout.name, style = MaterialTheme.typography.titleMedium)
                        Text(listOfNotNull("treino às ${session.workout.date.timeLabel()}",
                            durationLabel(session.workout.duration).takeIf { it.isNotEmpty() }).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
            }
            dayEvents.forEach { event -> EventRow(event, zone, showDay = false) { editing = event } }

            val upcoming = remember(events) {
                val now = System.currentTimeMillis()
                events.mapNotNull { event -> event.next(now)?.let { event to it } }.sortedBy { it.second }.take(6)
            }
            if (upcoming.isNotEmpty()) {
                Text("Próximos", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp))
                upcoming.forEach { (event, at) -> EventRow(event.copy(time = at), zone, showDay = true) { editing = event } }
            }
        }
    }

    editing?.let { event ->
        EventSheet(event, zone,
            onSave = { changed ->
                if (changed.notify && Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                model.saveEvent(changed)
                selected = changed.start(zone).toLocalDate()
                month = YearMonth.from(selected)
            },
            onDelete = { model.deleteEvent(event) }, onDismiss = { editing = null })
    }
}

@Composable
private fun EventRow(event: CalendarEvent, zone: ZoneId, showDay: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(if (event.notify) Icons.Filled.Notifications else Icons.Filled.NotificationsOff,
            if (event.notify) "Com aviso" else "Sem aviso", tint = if (event.notify) colors.tertiary else colors.onSurfaceVariant)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(event.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(
                (if (showDay) "${event.time.dayLabel()} às " else "às ") + event.time.timeLabel(),
                REPEAT_LABELS.firstOrNull { it.first == event.repeat && it.first != 0 }?.second?.lowercase(),
                event.note.takeIf { it.isNotBlank() }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EventSheet(event: CalendarEvent, zone: ZoneId, onSave: (CalendarEvent) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var draft by remember { mutableStateOf(event) }
    var pickingDay by remember { mutableStateOf(false) }
    var pickingTime by remember { mutableStateOf(false) }
    val start = draft.start(zone)
    fun at(day: LocalDate, time: LocalTime) = day.atTime(time).atZone(zone).toInstant().toEpochMilli()
    val past = draft.repeat == 0 && draft.time <= System.currentTimeMillis()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (event.id == 0L) "Marcar no calendário" else "Editar compromisso", style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold)
            Field("O que é", draft.title, { draft = draft.copy(title = it.take(120)) })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pickingDay = true }, modifier = Modifier.weight(1f)) { Text(start.toLocalDate().longLabel(), maxLines = 1) }
                OutlinedButton(onClick = { pickingTime = true }) { Text("%02d:%02d".format(start.hour, start.minute)) }
            }
            Text("Repetir", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                REPEAT_LABELS.forEach { (days, label) ->
                    FilterChip(selected = draft.repeat == days, onClick = { draft = draft.copy(repeat = days) }, label = { Text(label) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Avisar no celular", style = MaterialTheme.typography.titleMedium)
                    Text(if (past) "A data já passou, então não haverá aviso." else "Uma notificação aparece na hora marcada.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = draft.notify, onCheckedChange = { draft = draft.copy(notify = it) })
            }
            OutlinedTextField(value = draft.note, onValueChange = { draft = draft.copy(note = it.take(300)) },
                label = { Text("Anotação (opcional)") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
            Button(onClick = { onSave(draft); onDismiss() }, enabled = draft.title.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Salvar") }
            if (event.id != 0L) TextButton(onClick = { onDelete(); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
                Text("Excluir compromisso", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (pickingDay) DateDialog(start.toLocalDate(), onPick = { draft = draft.copy(time = at(it, start.toLocalTime())) },
        onDismiss = { pickingDay = false })
    if (pickingTime) {
        val state = rememberTimePickerState(initialHour = start.hour, initialMinute = start.minute, is24Hour = true)
        AlertDialog(onDismissRequest = { pickingTime = false },
            confirmButton = {
                TextButton(onClick = {
                    draft = draft.copy(time = at(start.toLocalDate(), LocalTime.of(state.hour, state.minute)))
                    pickingTime = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingTime = false }) { Text("Cancelar") } },
            text = { TimePicker(state = state) })
    }
}
