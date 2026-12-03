package br.com.meutreino

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val IDEAS = "https://github.com/lucasdossantosxl-cyber/app-gym/issues/new"

/** Foto de perfil em círculo. Sem foto, mostra a inicial do nome ou um ícone. */
@Composable
fun Avatar(model: TrainingModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val version = model.photoVersion
    var bitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(version) {
        bitmap = withContext(Dispatchers.IO) {
            Media.profilePhoto(context).takeIf { it.exists() }
                ?.let { runCatching { BitmapFactory.decodeFile(it.path)?.asImageBitmap() }.getOrNull() }
        }
    }
    Box(modifier.clip(CircleShape).background(colors.primaryContainer), contentAlignment = Alignment.Center) {
        val image = bitmap
        when {
            image != null -> Image(image, contentDescription = "Foto de perfil", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            model.profile.name.isNotBlank() -> Text(model.profile.name.trim().take(1).uppercase(),
                style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = colors.onPrimaryContainer)
            else -> Icon(Icons.Filled.Person, null, Modifier.fillMaxSize(0.55f), tint = colors.onPrimaryContainer)
        }
    }
}

/** Aba Perfil: dados pessoais, painel de estatísticas com filtro de período e os atalhos de configuração. */
@Composable
fun ProfileScreen(model: TrainingModel, sessions: List<Session>, onExport: () -> Unit, onRestore: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val measures by model.measures.collectAsStateWithLifecycle()
    val events by model.events.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf(false) }
    var theme by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var backup by remember { mutableStateOf(false) }
    var coach by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf(false) }
    var period by rememberSaveable { mutableStateOf(StatsPeriod.Quarter) }
    var metric by rememberSaveable { mutableStateOf(StatsMetric.Workouts) }
    var picked by remember(period, metric) { mutableStateOf<Int?>(null) }

    val today = remember { LocalDate.now() }
    val oldest = remember(sessions) { sessions.minOfOrNull { it.workout.date }?.localDate() }
    val from = period.from(today, oldest)
    val to = today.plusDays(1)
    val stats = remember(sessions, from) { sessions.recap(from, to, from.minusDays(ChronoUnit.DAYS.between(from, to))) }
    val bars = remember(sessions, from) { sessions.buckets(from, to) }
    val profile = model.profile
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }

    LazyColumn(modifier.fillMaxSize(), state = model.profileList, contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "cabecalho") {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable { editing = true }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Avatar(model, Modifier.size(84.dp))
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    Text(profile.name.ifBlank { "Seu perfil" }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(profile.bio.ifBlank { "Toque para adicionar nome, foto e uma frase sobre você." },
                        color = colors.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    val details = listOfNotNull(profile.age()?.let { "$it anos" },
                        profile.height.takeIf { it.isNotBlank() }?.let { "$it cm" },
                        measures.firstNotNullOfOrNull { it.values[BodyField.Weight] }?.let { "$it kg" })
                    if (details.isNotEmpty()) Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                        color = colors.primary, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }

        if (model.online.available) item(key = "conta") {
            val online = model.online
            Panel {
                if (!online.signedIn) {
                    Text("Guarde seus treinos na nuvem", style = MaterialTheme.typography.titleMedium)
                    Text("Com uma conta, seus dados voltam quando você reinstala o app ou troca de celular, e você pode seguir outras pessoas.",
                        color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                    Button(onClick = { model.page = Page.Account }, modifier = Modifier.padding(top = 10.dp)) { Text("Entrar ou criar conta") }
                } else {
                    Text(online.email.orEmpty(), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(when {
                        !online.verified -> "Confirme seu e-mail para publicar o perfil e seguir pessoas."
                        else -> people(online.followers, "seguidor", "seguidores") + " · ${online.following} seguindo · perfil " +
                            if (online.public) "público" else "privado"
                    }, color = if (online.verified) colors.onSurfaceVariant else colors.tertiary, modifier = Modifier.padding(top = 2.dp))
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { model.page = Page.People }) { Text("Pessoas") }
                        FilledTonalButton(onClick = { model.page = Page.Account }) { Text("Conta") }
                    }
                }
            }
        }
        if (sessions.isNotEmpty()) item(key = "sequencia") { ActivityPanel(sessions, today) }
        item(key = "periodo") {
            Text("Estatísticas", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 4.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                items(StatsPeriod.entries) { option ->
                    FilterChip(selected = period == option, onClick = { period = option }, label = { Text(option.label) })
                }
            }
        }
        item(key = "numeros") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("Treinos", "${stats.workouts}", when {
                        stats.previousWorkouts == 0 -> if (stats.days == 1) "em 1 dia" else "em ${stats.days} dias"
                        stats.workouts > stats.previousWorkouts -> "${stats.workouts - stats.previousWorkouts} a mais que no período anterior"
                        stats.workouts < stats.previousWorkouts -> "${stats.previousWorkouts - stats.workouts} a menos que no período anterior"
                        else -> "igual ao período anterior"
                    }, Modifier.weight(1f))
                    StatTile("Duração", durationLabel(stats.seconds).ifEmpty { "–" },
                        if (stats.workouts > 0 && stats.seconds > 0) "média de ${durationLabel(stats.seconds / stats.workouts)} por treino" else "tempo treinando",
                        Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("Volume", "${stats.volume.pretty()} kg", "carga × repetições", Modifier.weight(1f))
                    StatTile("Repetições", stats.reps.toDouble().pretty(), if (stats.sets == 1) "em 1 série" else "em ${stats.sets.toDouble().pretty()} séries",
                        Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("Exercícios", "${stats.exerciseCount}", when (stats.newExercises) {
                        0 -> "diferentes no período"
                        1 -> "1 novo no período"
                        else -> "${stats.newExercises} novos no período"
                    }, Modifier.weight(1f))
                    StatTile("Cardio", if (stats.cardioMinutes > 0) "${stats.cardioMinutes.pretty()} min" else "–",
                        listOfNotNull(stats.cardioDistance.takeIf { it > 0 }?.let { "${it.pretty()} km" },
                            stats.calories.takeIf { it > 0 }?.let { "${it.pretty()} kcal" }).joinToString(" · ").ifEmpty { "minutos de cardio" },
                        Modifier.weight(1f))
                }
            }
        }
        item(key = "grafico") {
            Panel {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(StatsMetric.entries) { option ->
                        FilterChip(selected = metric == option, onClick = { metric = option }, label = { Text(option.label) })
                    }
                }
                if (bars.isEmpty() || bars.all { it.workouts == 0 }) {
                    Text("Nenhum treino neste período.", color = colors.onSurfaceVariant, modifier = Modifier.padding(vertical = 24.dp))
                } else {
                    BarChart(bars, metric, picked, onPick = { picked = it }, modifier = Modifier.fillMaxWidth().height(140.dp).padding(top = 12.dp))
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(bars.first().label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        Text(bars.last().label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                    val monthly = ChronoUnit.DAYS.between(from, to) > 125
                    val bar = picked?.let { bars.getOrNull(it) }
                    Text(if (bar == null) "Cada barra é ${if (monthly) "um mês" else "uma semana"}. Toque em uma para ver o valor."
                        else "${if (monthly) "Mês" else "Semana de"} ${bar.label}: ${barValue(bar, metric)}",
                        style = MaterialTheme.typography.bodySmall, color = if (bar == null) colors.onSurfaceVariant else colors.primary,
                        modifier = Modifier.padding(top = 8.dp))
                }
            }
        }

        item(key = "atalhos") {
            Panel {
                val weight = measures.firstOrNull { it.values[BodyField.Weight] != null }
                RowItem(Icons.Filled.MonitorWeight, "Medidas e peso",
                    weight?.let { "${it.values[BodyField.Weight]} kg em ${it.day.longLabel()}" } ?: "Registre peso e medidas para ver a evolução") {
                    model.page = Page.Measures
                }
                val next = remember(events) {
                    val now = System.currentTimeMillis()
                    events.mapNotNull { event -> event.next(now)?.let { event to it } }.minByOrNull { it.second }
                }
                RowItem(Icons.Filled.CalendarMonth, "Calendário e lembretes",
                    next?.let { "Próximo: ${it.first.title} · ${it.second.dayLabel()} às ${it.second.timeLabel()}" }
                        ?: "Marque treinos e compromissos com aviso no celular") { model.page = Page.Calendar }
                RowItem(Icons.Filled.AutoAwesome, "Sugerir rotina para mim", "Responda quatro perguntas e receba uma divisão de treino") { coach = true }
                RowItem(Icons.Filled.Download, "Baixar meus dados", "Planilhas de treinos e medidas, ou o backup completo") { exporting = true }
            }
        }
        item(key = "ajustes") {
            Panel {
                RowItem(Icons.Filled.Palette, "Tema", "${model.themeMode.label} · ${model.accent.label.lowercase()}") { theme = true }
                RowItem(Icons.Filled.CloudDone, "Backup e atualização", "Cópia automática, restauração e versão do app") { backup = true }
                RowItem(Icons.Filled.Lock, "Privacidade", "O que o app guarda e como apagar") { model.page = Page.Privacy }
                RowItem(Icons.AutoMirrored.Filled.HelpOutline, "Primeiros passos", "Rever a tela de boas-vindas") { model.openGuide() }
                val direct = model.online.signedIn && model.online.verified
                RowItem(Icons.Filled.Lightbulb, "Enviar ideia ou problema",
                    if (direct) "Sua mensagem vai direto para o desenvolvedor" else "Abre a página do projeto no GitHub") {
                    if (direct) feedback = true else openLink(context, IDEAS)
                }
            }
        }
        item(key = "versao") {
            Text("Repique $version", Modifier.fillMaxWidth().padding(vertical = 8.dp), color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }

    if (feedback) {
        var text by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { if (!model.online.busy) feedback = false },
            title = { Text("Enviar ideia ou problema") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = text, onValueChange = { text = it.take(2000) }, minLines = 4, maxLines = 8,
                        placeholder = { Text("O que você gostaria de ver no app, ou o que não funcionou?") }, modifier = Modifier.fillMaxWidth())
                    Text("A mensagem vai com a versão do app e fica ligada à sua conta, para o desenvolvedor poder responder.",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    if (model.online.error.isNotEmpty()) Text(model.online.error, color = colors.error)
                }
            },
            confirmButton = {
                TextButton(onClick = { model.online.sendFeedback(text) { feedback = false } }, enabled = !model.online.busy && text.isNotBlank()) {
                    Text(if (model.online.busy) "Enviando…" else "Enviar")
                }
            },
            dismissButton = { TextButton(onClick = { feedback = false }, enabled = !model.online.busy) { Text("Cancelar") } })
    }
    if (editing) EditProfileSheet(model, onDismiss = { editing = false })
    if (theme) ThemeSheet(model, onDismiss = { theme = false })
    if (coach) CoachSheet(model, onDismiss = { coach = false })
    if (exporting) ExportSheet(model, onBackup = { exporting = false; onExport() }, onDismiss = { exporting = false })
    if (backup) BackupSheet(model, onExport = { backup = false; onExport() }, onRestore = { backup = false; onRestore() },
        onDismiss = { backup = false })
}

private fun barValue(bar: StatsBucket, metric: StatsMetric): String = when (metric) {
    StatsMetric.Workouts -> if (bar.workouts == 1) "1 treino" else "${bar.workouts} treinos"
    StatsMetric.Duration -> durationLabel(bar.seconds).ifEmpty { "sem duração registrada" }
    StatsMetric.Volume -> "${bar.volume.pretty()} kg"
    StatsMetric.Reps -> "${bar.reps} repetições"
}

@Composable
private fun StatTile(label: String, value: String, caption: String, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(18.dp), modifier = modifier) {
        Column(Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Gráfico de barras: uma barra por semana ou por mês. Toque em uma barra para destacar. */
@Composable
private fun BarChart(bars: List<StatsBucket>, metric: StatsMetric, picked: Int?, onPick: (Int?) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val values = remember(bars, metric) { bars.map { it.value(metric) } }
    val top = (values.maxOrNull() ?: 0.0).takeIf { it > 0 } ?: 1.0
    Canvas(modifier.pointerInput(bars.size, picked) {
        detectTapGestures { tap ->
            val index = (tap.x / (size.width.toFloat() / bars.size)).toInt().coerceIn(0, bars.size - 1)
            onPick(if (picked == index) null else index)
        }
    }) {
        val slot = size.width / values.size
        val gap = (slot * 0.24f).coerceAtMost(8.dp.toPx())
        values.forEachIndexed { index, value ->
            val height = if (value > 0) (size.height * (value / top)).toFloat().coerceAtLeast(4.dp.toPx()) else 2.dp.toPx()
            drawRoundRect(
                color = when {
                    index == picked -> colors.tertiary
                    value > 0 -> colors.primary
                    else -> colors.surfaceContainerHighest
                },
                topLeft = Offset(index * slot + gap / 2, size.height - height), size = Size(slot - gap, height),
                cornerRadius = CornerRadius(3.dp.toPx()))
        }
    }
}

@Composable
private fun RowItem(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle.isNotEmpty()) Text(subtitle, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditProfileSheet(model: TrainingModel, onDismiss: () -> Unit) {
    var draft by remember { mutableStateOf(model.profile) }
    var pickingBirth by remember { mutableStateOf(false) }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(model::changeProfilePhoto) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Editar perfil", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(model, Modifier.size(76.dp))
                Column(Modifier.padding(start = 16.dp)) {
                    FilledTonalButton(onClick = {
                        pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text("Escolher foto") }
                    TextButton(onClick = { model.changeProfilePhoto(null) }) { Text("Remover foto") }
                }
            }
            Field("Nome", draft.name, { draft = draft.copy(name = it.take(60)) })
            OutlinedTextField(value = draft.bio, onValueChange = { draft = draft.copy(bio = it.take(200)) }, label = { Text("Sobre você") },
                maxLines = 4, modifier = Modifier.fillMaxWidth())
            Text("Sexo", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SEX_LABELS.forEach { (key, label) ->
                    FilterChip(selected = draft.sex == key, onClick = { draft = draft.copy(sex = key) }, label = { Text(label) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pickingBirth = true }, modifier = Modifier.weight(1f)) {
                    Text(draft.birth?.let { "Nascimento: " + LocalDate.ofEpochDay(it).longLabel() } ?: "Data de nascimento")
                }
                if (draft.birth != null) TextButton(onClick = { draft = draft.copy(birth = null) }) { Text("Limpar") }
            }
            Field("Altura (cm)", draft.height, { text -> draft = draft.copy(height = text.filter { it.isDigit() || it == ',' || it == '.' }.take(5)) },
                keyboard = androidx.compose.ui.text.input.KeyboardType.Decimal)
            Text("Tudo aqui é opcional e fica guardado só neste aparelho.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = { model.saveProfile(draft); onDismiss() }, modifier = Modifier.fillMaxWidth()) { Text("Salvar") }
        }
    }
    if (pickingBirth) {
        DateDialog(draft.birth?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now().minusYears(25),
            onPick = { day -> if (!day.isAfter(LocalDate.now())) draft = draft.copy(birth = day.toEpochDay()) },
            onDismiss = { pickingBirth = false })
    }
}

@Composable
private fun ThemeSheet(model: TrainingModel, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Tema", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(selected = model.themeMode == mode, onClick = { model.changeTheme(mode, model.accent) }, label = { Text(mode.label) })
                }
            }
            Text("O tema preto usa fundo preto de verdade, que gasta menos bateria em telas OLED.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Cor de destaque", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Accent.entries.forEach { option ->
                    val selected = model.accent == option
                    Box(Modifier.size(48.dp).clip(CircleShape)
                        .background(Color(if (model.themeMode == ThemeMode.Light) option.deep else option.light))
                        .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                        .clickable { model.changeTheme(model.themeMode, option) }
                        .semantics { contentDescription = option.label + if (selected) ", selecionada" else "" },
                        contentAlignment = Alignment.Center) {
                        if (selected) Icon(Icons.Filled.Check, null,
                            tint = if (model.themeMode == ThemeMode.Light) Color.White else Color(0xFF10201A))
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportSheet(model: TrainingModel, onBackup: () -> Unit, onDismiss: () -> Unit) {
    val saveWorkouts = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        it?.let { uri -> model.exportCsv(uri, measuresOnly = false) }
    }
    val saveMeasures = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        it?.let { uri -> model.exportCsv(uri, measuresOnly = true) }
    }
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Baixar meus dados", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("As planilhas abrem no Excel ou no Google Planilhas. O backup completo é o arquivo que o app sabe restaurar.",
                color = colors.onSurfaceVariant)
            FilledTonalButton(onClick = { saveWorkouts.launch("meu-treino-treinos-${LocalDate.now()}.csv") }, modifier = Modifier.fillMaxWidth()) {
                Text("Treinos em planilha (.csv)")
            }
            Text("Uma linha por série, com data, exercício, carga, repetições, cardio, avaliação e anotação.",
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            FilledTonalButton(onClick = { saveMeasures.launch("meu-treino-medidas-${LocalDate.now()}.csv") }, modifier = Modifier.fillMaxWidth()) {
                Text("Medidas e peso em planilha (.csv)")
            }
            FilledTonalButton(onClick = onBackup, modifier = Modifier.fillMaxWidth()) { Text("Backup completo (.json)") }
            Text("Inclui rotinas, treinos, medidas, calendário, exercícios criados e perfil. As fotos não entram no arquivo.",
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

/** Quatro perguntas para o app montar uma divisão de treino com exercícios da biblioteca. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoachSheet(model: TrainingModel, onDismiss: () -> Unit) {
    var answers by remember { mutableStateOf(CoachAnswers()) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Sugerir rotina", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("O app monta uma divisão de treino conhecida com exercícios da biblioteca. Você confere e ajusta antes de salvar.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Objetivo", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Goal.entries.forEach { goal ->
                    FilterChip(selected = answers.goal == goal, onClick = { answers = answers.copy(goal = goal) }, label = { Text(goal.label) })
                }
            }
            Text("Dias por semana", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (2..6).forEach { days ->
                    FilterChip(selected = answers.days == days, onClick = { answers = answers.copy(days = days) }, label = { Text("$days") })
                }
            }
            Text("Onde você treina", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Place.entries.forEach { place ->
                    FilterChip(selected = answers.place == place, onClick = { answers = answers.copy(place = place) }, label = { Text(place.label) })
                }
            }
            Text("Experiência", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = answers.beginner, onClick = { answers = answers.copy(beginner = true) }, label = { Text("Estou começando") })
                FilterChip(selected = !answers.beginner, onClick = { answers = answers.copy(beginner = false) }, label = { Text("Já treino há um tempo") })
            }
            Text("É uma sugestão geral, não uma prescrição. Se você tem lesão ou problema de saúde, procure um profissional de educação física.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = { onDismiss(); model.suggestRoutines(answers) }, modifier = Modifier.fillMaxWidth()) { Text("Ver sugestão") }
        }
    }
}

/** O que o app guarda, onde, e como apagar tudo. */
@Composable
fun PrivacyScreen(model: TrainingModel, onExport: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var confirm by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf(false) }
    if (notice) PrivacyNoticeSheet(onDismiss = { notice = false })
    BackHandler { model.page = null }
    Scaffold(topBar = {
        TopAppBar(title = { Text("Privacidade") },
            navigationIcon = { IconButton(onClick = { model.page = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") } })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Panel {
                Text("O que o app guarda", style = MaterialTheme.typography.titleMedium)
                Text("Rotinas, treinos, medidas do corpo, compromissos do calendário, exercícios que você criou e o perfil " +
                    "(nome, foto, sexo, nascimento e altura, se você preencher).", color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp))
            }
            Panel {
                Text("Onde isso fica", style = MaterialTheme.typography.titleMedium)
                Text("Neste aparelho. Sem conta, o app não envia seus dados para ninguém: ele usa a internet só para " +
                    "perguntar ao GitHub se há versão nova, o que pode ser desligado em Backup e atualização. " +
                    "Abrir um vídeo ou a página de ideias abre outro app (YouTube ou navegador), que tem as regras dele.",
                    color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
            Panel {
                Text("Conta e nuvem", style = MaterialTheme.typography.titleMedium)
                Text(if (model.online.signedIn) "Você tem uma conta. Uma cópia dos seus dados fica no Firebase, do Google, e só a " +
                    "sua conta acessa. O perfil público mostra nome, foto, frase e números gerais, e pode ser desligado em Conta."
                    else "Criar conta é opcional. Com ela, uma cópia dos seus dados vai para o Firebase, do Google, e um perfil " +
                    "público com nome, foto, frase e números gerais fica visível para quem tem conta no app.",
                    color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                TextButton(onClick = { notice = true }) { Text("Ler o Aviso de Privacidade") }
            }
            Panel {
                Text("Cópias de segurança", style = MaterialTheme.typography.titleMedium)
                if (AutoBackup.supported) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Cópia automática em Downloads/MeuTreino. É um arquivo comum: outros apps com acesso aos seus arquivos conseguem ler.",
                        Modifier.weight(1f).padding(end = 12.dp), color = colors.onSurfaceVariant)
                    Switch(checked = model.autoBackup, onCheckedChange = model::changeAutoBackup)
                }
                Text("Com o backup do Android ligado (Configurações > Google > Backup), os dados do app também vão para a sua " +
                    "conta Google. Para evitar, desligue o backup do Android para este app.", color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp))
            }
            FilledTonalButton(onClick = onExport, modifier = Modifier.fillMaxWidth()) { Text("Baixar uma cópia dos meus dados") }
            TextButton(onClick = { confirm = true }, enabled = !model.busy, modifier = Modifier.fillMaxWidth()) {
                Text("Apagar todos os dados deste aparelho", color = colors.error)
            }
        }
    }
    if (confirm) {
        Confirm("Apagar tudo?", "Rotinas, treinos, medidas, calendário, exercícios criados, perfil e fotos serão apagados deste " +
            "aparelho. Não dá para desfazer. O arquivo em Downloads/MeuTreino, o backup na conta Google e a cópia na nuvem do app " +
            "não são apagados por aqui. Se você tem conta, o app sai dela e a cópia na nuvem continua lá; para apagá-la, use " +
            "Conta > Excluir conta antes.",
            confirm = "Apagar tudo", onConfirm = { confirm = false; model.wipeEverything() }, onDismiss = { confirm = false })
    }
}
