package br.com.meutreino

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.time.LocalDate

private const val WEEKS = 26

/** Sequência de semanas com treino e o mapa de atividade dos últimos seis meses. */
@Composable
fun ActivityPanel(sessions: List<Session>, today: LocalDate) {
    val colors = MaterialTheme.colorScheme
    val streak = remember(sessions, today) { sessions.weekStreak(today) }
    val map = remember(sessions, today) { sessions.activity(WEEKS, today) }
    val days = remember(map) { map.sumOf { week -> week.count { it.workouts > 0 } } }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.LocalFireDepartment, null, Modifier.size(28.dp),
                tint = if (streak.current > 0) colors.tertiary else colors.onSurfaceVariant)
            Column(Modifier.padding(start = 10.dp).weight(1f)) {
                Text(when (streak.current) {
                    0 -> "Sem sequência no momento"
                    1 -> "1 semana seguida"
                    else -> "${streak.current} semanas seguidas"
                }, style = MaterialTheme.typography.titleMedium)
                Text(when {
                    streak.best == 0 -> "Treine pelo menos uma vez por semana para começar uma sequência."
                    streak.thisWeek == 0 && streak.current > 0 -> "Falta um treino nesta semana para manter. Recorde: ${weeks(streak.best)}."
                    else -> "Recorde: ${weeks(streak.best)}."
                }, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
        val levels = listOf(colors.surfaceContainerHighest, colors.primary.copy(alpha = 0.35f), colors.primary.copy(alpha = 0.65f), colors.primary)
        val outline = colors.outlineVariant
        Canvas(Modifier.fillMaxWidth().padding(top = 14.dp).aspectRatio(WEEKS / 7f).semantics {
            contentDescription = "Mapa de atividade: $days dias com treino nas últimas $WEEKS semanas"
        }) {
            val step = size.width / WEEKS
            val gap = step * 0.16f
            val cell = step - gap
            map.forEachIndexed { week, column ->
                column.forEachIndexed { index, day ->
                    if (day.future) return@forEachIndexed
                    drawRoundRect(if (day.level == 0) outline.copy(alpha = 0.55f) else levels[day.level],
                        topLeft = Offset(week * step + gap / 2, index * step + gap / 2), size = Size(cell, cell),
                        cornerRadius = CornerRadius(cell * 0.28f))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (days == 1) "1 dia com treino em 6 meses" else "$days dias com treino em 6 meses", Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            Text("menos", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            Canvas(Modifier.padding(horizontal = 6.dp).size(width = 52.dp, height = 10.dp)) {
                levels.forEachIndexed { index, color ->
                    drawRoundRect(color, topLeft = Offset(index * 14.dp.toPx(), 0f), size = Size(10.dp.toPx(), 10.dp.toPx()),
                        cornerRadius = CornerRadius(3.dp.toPx()))
                }
            }
            Text("mais", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
    }
}

private fun weeks(count: Int) = if (count == 1) "1 semana" else "$count semanas"

/** Calculadora de anilhas: quanto colocar de cada lado da barra para chegar à carga. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlateSheet(initial: String, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var load by remember { mutableStateOf(initial) }
    var bar by remember { mutableStateOf(BAR_WEIGHTS.first()) }
    val result = load.decimal()?.let { plates(it, bar) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Anilhas na barra", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Carga total (kg)", Modifier.weight(1f), color = colors.onSurfaceVariant)
                NumberBox(load, { load = it }, "0", Modifier.width(120.dp), decimal = true)
            }
            Text("Barra", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BAR_WEIGHTS.forEach { option ->
                    FilterChip(selected = bar.compareTo(option) == 0, onClick = { bar = option },
                        label = { Text(if (option.signum() == 0) "Sem barra" else "${option.plain()} kg") })
                }
            }
            Panel {
                when {
                    load.decimal() == null -> Text("Digite a carga para ver as anilhas.", color = colors.onSurfaceVariant)
                    result == null -> Text("A carga é menor que o peso da barra.", color = colors.onSurfaceVariant)
                    result.perSide.isEmpty() -> Text("Só a barra, sem anilhas.", style = MaterialTheme.typography.titleMedium)
                    else -> {
                        Text("De cada lado", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                        Text(result.perSide.groupingBy { it }.eachCount().entries.joinToString("  +  ") { (plate, count) ->
                            if (count == 1) plate.plain() else "$count × ${plate.plain()}"
                        }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 2.dp))
                    }
                }
                if (result != null && !result.exact) {
                    Spacer(Modifier.size(6.dp))
                    Text("Com anilhas a partir de 1,25 kg, o mais perto sem passar é ${result.total.plain()} kg.",
                        style = MaterialTheme.typography.bodySmall, color = colors.tertiary)
                }
            }
        }
    }
}
