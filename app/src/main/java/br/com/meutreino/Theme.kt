package br.com.meutreino

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class ThemeMode(val key: String, val label: String) { Dark("dark", "Escuro"), Black("black", "Preto"), Light("light", "Claro") }

/** Cor de destaque: [light] é o tom usado sobre fundo escuro e [deep] o tom usado sobre fundo claro. */
enum class Accent(val key: String, val label: String, val light: Long, val deep: Long, val container: Long, val pale: Long) {
    Green("green", "Lima", 0xFFC6F25A, 0xFF4A6A10, 0xFF2B3A12, 0xFFE4F5B8),
    Blue("blue", "Azul", 0xFFA9C7FF, 0xFF2B5CA8, 0xFF1D3F73, 0xFFD6E3FF),
    Purple("purple", "Roxo", 0xFFD3BBFF, 0xFF6A4BA8, 0xFF4A3478, 0xFFEBDDFF),
    Orange("orange", "Laranja", 0xFFFFB877, 0xFF8A5100, 0xFF5E3900, 0xFFFFDCBE),
    Pink("pink", "Rosa", 0xFFFFB1C8, 0xFF9B3F62, 0xFF6E2C46, 0xFFFFD9E3)
}

fun themeMode(key: String?) = ThemeMode.entries.firstOrNull { it.key == key } ?: ThemeMode.Dark
fun accent(key: String?) = Accent.entries.firstOrNull { it.key == key } ?: Accent.Green

/** Mistura duas cores: [amount] zero devolve a primeira. */
private fun mix(first: Color, second: Color, amount: Float) = Color(
    first.red + (second.red - first.red) * amount,
    first.green + (second.green - first.green) * amount,
    first.blue + (second.blue - first.blue) * amount)

/** Esquema de cores do app para o tema e a cor de destaque escolhidos. */
fun appColors(mode: ThemeMode, accent: Accent): ColorScheme {
    if (mode == ThemeMode.Dark && accent == Accent.Green) return AppColors
    val light = Color(accent.light)
    val deep = Color(accent.deep)
    val container = Color(accent.container)
    val pale = Color(accent.pale)
    if (mode == ThemeMode.Light) {
        val base = Color(0xFFF7F9F7)
        fun surface(amount: Float) = mix(base, deep, amount)
        return lightColorScheme(
            primary = deep, onPrimary = Color.White, primaryContainer = pale, onPrimaryContainer = mix(deep, Color.Black, 0.45f),
            secondary = mix(deep, Color(0xFF5B6B62), 0.5f), onSecondary = Color.White,
            secondaryContainer = mix(pale, Color.White, 0.4f), onSecondaryContainer = mix(deep, Color.Black, 0.5f),
            tertiary = Color(0xFF7A5900), onTertiary = Color.White,
            tertiaryContainer = Color(0xFFFFE2A8), onTertiaryContainer = Color(0xFF3B2A00),
            background = base, onBackground = Color(0xFF171D1A), surface = base, onSurface = Color(0xFF171D1A),
            surfaceVariant = surface(0.10f), onSurfaceVariant = Color(0xFF4A5650),
            surfaceContainerLowest = Color.White, surfaceContainerLow = surface(0.03f), surfaceContainer = surface(0.06f),
            surfaceContainerHigh = surface(0.09f), surfaceContainerHighest = surface(0.12f),
            outline = Color(0xFF75827B), outlineVariant = Color(0xFFC6D0CA),
            error = Color(0xFFB3261E), onError = Color.White, errorContainer = Color(0xFFF9DEDC), onErrorContainer = Color(0xFF410E0B))
    }
    // escuro: o fundo puxa de leve para a cor de destaque; preto: fundo preto de verdade, que poupa bateria em telas OLED
    val black = mode == ThemeMode.Black
    val base = if (black) Color.Black else mix(Color(0xFF0C0D0D), container, 0.05f)
    fun surface(amount: Float) = mix(base, mix(Color(0xFF2A2D2C), container, 0.18f), amount)
    return darkColorScheme(
        primary = light, onPrimary = mix(container, Color.Black, 0.45f), primaryContainer = container, onPrimaryContainer = pale,
        secondary = mix(light, Color(0xFF9FB0A8), 0.5f), onSecondary = mix(container, Color.Black, 0.45f),
        secondaryContainer = mix(container, Color(0xFF26302C), 0.6f), onSecondaryContainer = mix(pale, Color(0xFFD5DED8), 0.5f),
        tertiary = Color(0xFFFFD27A), onTertiary = Color(0xFF3B2A00),
        tertiaryContainer = Color(0xFF4A3A12), onTertiaryContainer = Color(0xFFFFE2A8),
        background = base, onBackground = Color(0xFFF1F4F2), surface = base, onSurface = Color(0xFFF1F4F2),
        surfaceVariant = surface(0.8f), onSurfaceVariant = Color(0xFFA9B8AF),
        surfaceContainerLowest = if (black) Color.Black else mix(base, Color.Black, 0.3f),
        surfaceContainerLow = surface(if (black) 0.28f else 0.25f), surfaceContainer = surface(if (black) 0.42f else 0.42f),
        surfaceContainerHigh = surface(0.62f), surfaceContainerHighest = surface(0.85f),
        outline = Color(0xFF6B7D73), outlineVariant = surface(1f),
        error = Color(0xFFFFB4AB), onError = Color(0xFF690005), errorContainer = Color(0xFF5C1A16), onErrorContainer = Color(0xFFFFDAD6))
}

/**
 * Tipografia do app: títulos em seminegrito com o espaçamento um pouco fechado e algarismos de largura
 * fixa em todo lugar, para cargas e tempos não dançarem enquanto mudam.
 */
val AppType: Typography = Typography().run {
    fun androidx.compose.ui.text.TextStyle.numbers() = copy(fontFeatureSettings = "tnum")
    copy(
        displaySmall = displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp).numbers(),
        headlineLarge = headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp).numbers(),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp).numbers(),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp).numbers(),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp).numbers(),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp).numbers(),
        titleSmall = titleSmall.copy(fontWeight = FontWeight.SemiBold).numbers(),
        bodyLarge = bodyLarge.copy(letterSpacing = 0.1.sp).numbers(),
        bodyMedium = bodyMedium.copy(letterSpacing = 0.1.sp).numbers(),
        bodySmall = bodySmall.copy(letterSpacing = 0.1.sp).numbers(),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold).numbers(),
        labelMedium = labelMedium.numbers(),
        labelSmall = labelSmall.numbers())
}

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(18.dp), extraLarge = RoundedCornerShape(26.dp))
