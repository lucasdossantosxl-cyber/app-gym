package br.com.meutreino

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Abertura do app: o logo sobre preto, o nome surgindo embaixo e a saída em fade. Dura pouco mais de um
 * segundo e continua a tela de abertura do sistema, que já mostra o mesmo logo no mesmo lugar.
 */
@Composable
fun IntroOverlay(onDone: () -> Unit) {
    val logo = remember { Animatable(0.86f) }
    val name = remember { Animatable(0f) }
    val whole = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        launch { logo.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
        delay(180)
        name.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        delay(520)
        whole.animateTo(0f, tween(260))
        onDone()
    }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = whole.value }.background(Color.Black)
        // toques não atravessam a abertura
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.ic_logo), contentDescription = null,
            modifier = Modifier.size(168.dp).graphicsLayer { scaleX = logo.value; scaleY = logo.value })
        Column(Modifier.padding(top = 196.dp).graphicsLayer { alpha = name.value; translationY = (1f - name.value) * 24f },
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Meu Treino", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
            Text("Seu treino, no seu ritmo", color = Color(0xFFA9B8AF), fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

private class GuidePage(val icon: ImageVector, val title: String, val text: String)

private val GUIDE = listOf(
    GuidePage(Icons.Filled.FitnessCenter, "Monte ou importe sua rotina",
        "Escolha exercícios na biblioteca com fotos, peça uma sugestão de rotina ou importe a ficha que você já tem em " +
            "Markdown, texto ou PDF."),
    GuidePage(Icons.Filled.Timer, "Treine com um toque por série",
        "Toque em ✓ para concluir a série com a carga sugerida. O descanso começa sozinho e avisa quando termina, mesmo " +
            "com a tela apagada."),
    GuidePage(Icons.AutoMirrored.Filled.TrendingUp, "Veja sua evolução",
        "O app sugere quando subir a carga e guarda histórico, gráficos, retrospectiva do mês, medidas do corpo e um " +
            "painel de estatísticas no seu perfil."),
    GuidePage(Icons.Filled.CloudDone, "Seus dados ficam com você",
        "Tudo fica no aparelho, com cópia automática em Downloads. Se quiser, crie uma conta no Perfil para guardar também " +
            "na nuvem e seguir outras pessoas. Atualizar o app não apaga nada.")
)

/** Guia de introdução em quatro telas. Aparece sozinho na primeira abertura e fica disponível no perfil. */
@Composable
fun GuideScreen(onClose: () -> Unit) {
    val pager = rememberPagerState { GUIDE.size }
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val last = pager.currentPage == GUIDE.lastIndex
    BackHandler(onBack = onClose)
    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onClose) { Text(if (last) "Fechar" else "Pular") }
            }
            HorizontalPager(pager, Modifier.weight(1f)) { index ->
                val page = GUIDE[index]
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Box(Modifier.size(132.dp).clip(CircleShape).background(colors.primaryContainer), contentAlignment = Alignment.Center) {
                        Icon(page.icon, null, Modifier.size(64.dp), tint = colors.onPrimaryContainer)
                    }
                    Spacer(Modifier.height(32.dp))
                    Text(page.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text(page.text, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.Center) {
                GUIDE.indices.forEach { index ->
                    Box(Modifier.padding(horizontal = 4.dp).height(8.dp).width(if (index == pager.currentPage) 24.dp else 8.dp)
                        .clip(CircleShape).background(if (index == pager.currentPage) colors.primary else colors.surfaceContainerHighest))
                }
            }
            Button(onClick = {
                if (last) onClose() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
            }, modifier = Modifier.fillMaxWidth()) { Text(if (last) "Começar" else "Próximo") }
        }
    }
}
