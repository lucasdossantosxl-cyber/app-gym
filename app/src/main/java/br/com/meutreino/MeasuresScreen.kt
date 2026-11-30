package br.com.meutreino

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.ZoneId

/** Peso e medidas do corpo: último valor, evolução por registro, por mês ou por ano, e a lista de registros. */
@Composable
fun MeasuresScreen(model: TrainingModel) {
    val entries by model.measures.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    var field by rememberSaveable { mutableStateOf(BodyField.Weight) }
    var view by rememberSaveable { mutableStateOf(BodyView.Records) }
    var editing by remember { mutableStateOf<BodyEntry?>(null) }
    var picked by remember(field, view) { mutableStateOf<Int?>(null) }
    val used = remember(entries) { BodyField.entries.filter { it == BodyField.Weight || entries.any { entry -> entry.values[it] != null } } }
    val series = remember(entries, field, view) { entries.series(field, view) }
    val zone = remember { ZoneId.systemDefault() }

    BackHandler { model.page = null }
    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Medidas e peso") },
                navigationIcon = { IconButton(onClick = { model.page = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") } })
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { editing = BodyEntry(day = LocalDate.now()) },
                icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Registrar") })
        }
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (entries.isEmpty()) item(key = "vazio") {
                Panel {
                    Text("Nenhuma medida ainda", style = MaterialTheme.typography.titleMedium)
                    Text("Toque em Registrar para anotar o peso e, se quiser, medidas como cintura, braço e coxa. Com dois " +
                        "registros o app já mostra a evolução.", color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                }
            } else {
                item(key = "resumo") {
                    val records = remember(entries, field) { entries.series(field, BodyView.Records) }
                    Panel {
                        Text(field.label, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                        if (records.isEmpty()) Text("Sem registro", style = MaterialTheme.typography.headlineMedium)
                        else {
                            val last = records.last()
                            Text("${last.value.pretty()} ${field.unit}", style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold, color = colors.primary)
                            Text("em ${last.day.longLabel()}", color = colors.onSurfaceVariant)
                            if (records.size > 1) {
                                val change = last.value - records.first().value
                                Text(when {
                                    change > 0.049 -> "+${change.pretty()} ${field.unit} desde ${records.first().day.longLabel()}"
                                    change < -0.049 -> "−${(-change).pretty()} ${field.unit} desde ${records.first().day.longLabel()}"
                                    else -> "Sem mudança desde ${records.first().day.longLabel()}"
                                }, color = colors.tertiary, modifier = Modifier.padding(top = 4.dp))
                            }
                            if (field == BodyField.Weight) model.profile.bmi(last.value)?.let {
                                Text("IMC ${"%.1f".format(PtBr, it)}, com a altura do perfil", style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
                item(key = "campos") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(used) { option ->
                            FilterChip(selected = field == option, onClick = { field = option }, label = { Text(option.label) })
                        }
                    }
                }
                item(key = "grafico") {
                    Panel {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(BodyView.entries) { option ->
                                FilterChip(selected = view == option, onClick = { view = option }, label = { Text(option.label) })
                            }
                        }
                        if (series.size < 2) {
                            Text(when (view) {
                                BodyView.Records -> "O gráfico aparece a partir do segundo registro de ${field.label.lowercase()}."
                                BodyView.Monthly -> "A evolução mês a mês aparece quando houver registros em dois meses."
                                BodyView.Yearly -> "A evolução ano a ano aparece quando houver registros em dois anos."
                            }, color = colors.onSurfaceVariant, modifier = Modifier.padding(vertical = 20.dp))
                        } else {
                            val points = remember(series) {
                                series.map { Point(it.day.atStartOfDay(zone).toInstant().toEpochMilli(), 0, it.value, it.value, it.value, it.label) }
                            }
                            ProgressChart(points, Metric.Load, picked, onPick = { picked = it },
                                modifier = Modifier.fillMaxWidth().height(190.dp).padding(top = 12.dp),
                                count = when (view) {
                                    BodyView.Records -> "${series.size} registros"
                                    BodyView.Monthly -> "média de ${series.size} meses"
                                    BodyView.Yearly -> "média de ${series.size} anos"
                                })
                            val point = picked?.let { series.getOrNull(it) } ?: series.last()
                            Text("${point.label.ifEmpty { point.day.longLabel() }}: ${point.value.pretty()} ${field.unit}",
                                color = colors.primary, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
                item(key = "titulo") { Text("Registros", style = MaterialTheme.typography.titleLarge) }
                items(entries, key = { it.id }) { entry ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { editing = entry }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.day.longLabel(), style = MaterialTheme.typography.titleMedium)
                            Text(BodyField.entries.mapNotNull { option -> entry.values[option]?.let { "${option.label} $it ${option.unit}" } }
                                .joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Text("Editar", color = colors.primary, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
    editing?.let { entry ->
        MeasureSheet(entry, onSave = { model.saveMeasure(it) }, onDelete = { model.deleteMeasure(entry) }, onDismiss = { editing = null })
    }
}

@Composable
private fun MeasureSheet(entry: BodyEntry, onSave: (BodyEntry) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var draft by remember { mutableStateOf(entry) }
    var pickingDay by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (entry.id == 0L) "Registrar medidas" else "Editar registro", style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = { pickingDay = true }) { Text(draft.day.longLabel()) }
            Text("Preencha só o que você mediu.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            BodyField.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { field ->
                        Field("${field.label} (${field.unit})", draft.values[field].orEmpty(), { text ->
                            val clean = text.filter { it.isDigit() || it == ',' || it == '.' }.take(6)
                            draft = draft.copy(values = if (clean.isEmpty()) draft.values - field else draft.values + (field to clean))
                        }, Modifier.weight(1f), KeyboardType.Decimal)
                    }
                }
            }
            Button(onClick = { onSave(draft); onDismiss() }, enabled = draft.valid(), modifier = Modifier.fillMaxWidth()) { Text("Salvar") }
            if (entry.id != 0L) TextButton(onClick = { onDelete(); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
                Text("Excluir registro", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (pickingDay) DateDialog(draft.day, onPick = { day -> if (!day.isAfter(LocalDate.now())) draft = draft.copy(day = day) },
        onDismiss = { pickingDay = false })
}
