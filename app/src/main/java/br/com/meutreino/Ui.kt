package br.com.meutreino

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Tema padrão: escuro com destaque verde. Os outros temas ficam em Theme.kt. */
val AppColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFD7EAAF),
    onPrimary = Color(0xFF1D2F1B),
    primaryContainer = Color(0xFF334A32),
    onPrimaryContainer = Color(0xFFE1EED4),
    secondary = Color(0xFFB5C9A8),
    onSecondary = Color(0xFF1D2F1B),
    secondaryContainer = Color(0xFF243B2F),
    onSecondaryContainer = Color(0xFFCDEBD8),
    tertiary = Color(0xFFFFD27A),
    onTertiary = Color(0xFF3B2A00),
    tertiaryContainer = Color(0xFF4A3A12),
    onTertiaryContainer = Color(0xFFFFE2A8),
    background = Color(0xFF0E1512),
    onBackground = Color(0xFFE4EDE7),
    surface = Color(0xFF0E1512),
    onSurface = Color(0xFFE4EDE7),
    surfaceVariant = Color(0xFF24332C),
    onSurfaceVariant = Color(0xFFA9B8AF),
    surfaceContainerLowest = Color(0xFF0A100D),
    surfaceContainerLow = Color(0xFF131B17),
    surfaceContainer = Color(0xFF17211C),
    surfaceContainerHigh = Color(0xFF1D2A24),
    surfaceContainerHighest = Color(0xFF24332C),
    outline = Color(0xFF6B7D73),
    outlineVariant = Color(0xFF2E3D36),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF5C1A16),
    onErrorContainer = Color(0xFFFFDAD6)
)

val PtBr: Locale = Locale.forLanguageTag("pt-BR")
private val dayFormat = DateTimeFormatter.ofPattern("EEE, d 'de' MMM", PtBr)
private val dayYearFormat = DateTimeFormatter.ofPattern("EEE, d 'de' MMM 'de' yyyy", PtBr)
private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", PtBr)

fun Long.localDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()

/** "sex., 21 de nov." no ano corrente; com o ano nos demais. */
fun Long.dayLabel(): String = localDate().let {
    (if (it.year == LocalDate.now().year) dayFormat else dayYearFormat).format(it)
}

fun Long.timeLabel(): String = timeFormat.format(Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()))

private val photos = LruCache<String, ImageBitmap>(120)

/** Foto do exercício da biblioteca. Sem foto, mostra a inicial do nome. */
@Composable
fun ExercisePhoto(ref: String, name: String, modifier: Modifier = Modifier, frame: Int = 0, thumb: Boolean = true) {
    val context = LocalContext.current
    // foto escolhida pelo usuário tem prioridade sobre a da biblioteca embutida
    val path = Photos.files[ref].orEmpty()
    val file = Photos.byRef[ref].orEmpty()
    val key = if (path.isNotEmpty()) "$path/$thumb" else "$file/$frame/$thumb"
    val known = path.isNotEmpty() || file.isNotEmpty()
    var bitmap by remember(key) { mutableStateOf(if (known) photos.get(key) else null) }
    if (bitmap == null && known) {
        LaunchedEffect(key) {
            bitmap = withContext(Dispatchers.IO) {
                runCatching {
                    val options = BitmapFactory.Options().apply {
                        inSampleSize = if (thumb) 2 else 1
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    (if (path.isNotEmpty()) BitmapFactory.decodeFile(path, options)
                    else context.assets.open("ex/${file}_$frame.jpg").use { BitmapFactory.decodeStream(it, null, options) })
                        ?.asImageBitmap()
                }.getOrNull()
            }?.also { photos.put(key, it) }
        }
    }
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center) {
        val image = bitmap
        if (image != null) {
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(name.trim().take(1).uppercase(), style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        }
    }
}

/** Campo numérico compacto. O valor sugerido aparece apagado enquanto o campo está vazio. */
@Composable
fun NumberBox(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    decimal: Boolean = false,
    highlighted: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        value = value,
        onValueChange = { text ->
            onChange(text.filter { it.isDigit() || (decimal && (it == ',' || it == '.')) }.take(7))
        },
        modifier = modifier.height(46.dp)
            .background(if (highlighted) colors.primaryContainer else colors.surfaceContainerHighest, RoundedCornerShape(12.dp)),
        singleLine = true,
        textStyle = MaterialTheme.typography.titleMedium.copy(
            color = if (highlighted) colors.onPrimaryContainer else colors.onSurface,
            textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number, imeAction = ImeAction.Next),
        cursorBrush = SolidColor(colors.primary),
        decorationBox = { field ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (value.isEmpty()) Text(hint, style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurfaceVariant.copy(alpha = 0.55f), textAlign = TextAlign.Center)
                field()
            }
        }
    )
}

@Composable
fun Field(
    label: String, value: String, update: (String) -> Unit, modifier: Modifier = Modifier.fillMaxWidth(),
    keyboard: KeyboardType = KeyboardType.Text, supporting: String? = null
) {
    OutlinedTextField(value = value, onValueChange = update, modifier = modifier, label = { Text(label) },
        singleLine = true, supportingText = supporting?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboard,
            capitalization = if (keyboard == KeyboardType.Text) KeyboardCapitalization.Sentences else KeyboardCapitalization.None))
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
fun Confirm(
    title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit,
    dismiss: String = "Cancelar", destructive: Boolean = true
) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirm, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismiss) } })
}

fun <T> List<T>.replacing(index: Int, value: T): List<T> = toMutableList().apply { set(index, value) }
fun <T> List<T>.removing(index: Int): List<T> = toMutableList().apply { removeAt(index) }
fun <T> List<T>.moving(from: Int, to: Int): List<T> =
    if (to !in indices || from !in indices) this else toMutableList().apply { add(to, removeAt(from)) }

/** Abre um endereço no navegador ou no app que souber lidar com ele. */
fun openLink(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Escolhe um dia no calendário do sistema de design. */
@Composable
fun DateDialog(initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = androidx.compose.material3.rememberDatePickerState(initialSelectedDateMillis = initial.toEpochDay() * 86_400_000L)
    androidx.compose.material3.DatePickerDialog(onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(LocalDate.ofEpochDay(Math.floorDiv(it, 86_400_000L))) }
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }) {
        androidx.compose.material3.DatePicker(state = state)
    }
}

private val longDate = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", PtBr)

/** "30 de novembro de 2026". */
fun LocalDate.longLabel(): String = longDate.format(this)

/** Mostra uma imagem guardada na área do app (foto de perfil ou de um exercício criado pelo usuário). */
@Composable
fun FilePhoto(path: String, modifier: Modifier = Modifier) {
    var bitmap by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(path) {
        bitmap = withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull() }
    }
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        bitmap?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}
