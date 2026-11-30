package br.com.meutreino

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Foto pequena de um perfil público, que chega codificada em texto. Sem foto, mostra a inicial do nome. */
@Composable
fun PublicPhoto(profile: PublicProfile, modifier: Modifier = Modifier) {
    val image: ImageBitmap? = remember(profile.photo) {
        runCatching {
            val bytes = Base64.getDecoder().decode(profile.photo)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
    Box(modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        if (image != null) Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Text(profile.name.trim().take(1).uppercase(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

/** Buscar perfis públicos e ver quem você segue e quem segue você. */
@Composable
fun PeopleScreen(model: TrainingModel) {
    val online = model.online
    val colors = MaterialTheme.colorScheme
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var people by remember { mutableStateOf<List<PublicProfile>?>(null) }
    var failure by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<PublicProfile?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val me = online.uid

    BackHandler { model.page = Page.Account }
    LaunchedEffect(tab, query, reload, me) {
        people = null
        failure = ""
        if (me == null) return@LaunchedEffect
        // espera a pessoa parar de digitar antes de buscar
        if (tab == 0 && query.isNotEmpty()) delay(400)
        try {
            people = when (tab) {
                0 -> Cloud.search(query).filter { it.uid != me }
                1 -> Cloud.people(me, followers = false)
                else -> Cloud.people(me, followers = true)
            }
        } catch (cancelled: CancellationException) {
            if (cancelled !is TimeoutCancellationException) throw cancelled
            failure = Cloud.message(cancelled)
            people = emptyList()
        } catch (error: Exception) {
            failure = Cloud.message(error)
            people = emptyList()
        }
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(title = { Text("Pessoas") },
                navigationIcon = { IconButton(onClick = { model.page = Page.Account }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") } })
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            PrimaryTabRow(selectedTabIndex = tab, containerColor = colors.background) {
                listOf("Buscar", "Seguindo", "Seguidores").forEachIndexed { index, title ->
                    Tab(selected = tab == index, onClick = { tab = index }, text = { Text(title) })
                }
            }
            if (tab == 0) OutlinedTextField(value = query, onValueChange = { query = it.take(40) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                placeholder = { Text("Buscar pelo nome") }, leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true,
                shape = RoundedCornerShape(16.dp))
            val list = people
            when {
                me == null -> Text("Entre na sua conta para ver outras pessoas.", Modifier.padding(16.dp), color = colors.onSurfaceVariant)
                list == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                failure.isNotEmpty() -> Text(failure, Modifier.padding(16.dp), color = colors.error)
                list.isEmpty() -> Text(when (tab) {
                    0 -> if (query.isBlank()) "Ainda não há outros perfis públicos." else "Ninguém encontrado com esse nome."
                    1 -> "Você ainda não segue ninguém. Use a busca para encontrar pessoas."
                    else -> "Ninguém segue você ainda, ou seus seguidores têm perfil privado."
                }, Modifier.padding(16.dp), color = colors.onSurfaceVariant)
                else -> LazyColumn(contentPadding = PaddingValues(vertical = 4.dp)) {
                    if (tab == 0 && query.isBlank()) item(key = "titulo") {
                        Text("Atualizados recentemente", Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                    }
                    items(list, key = { it.uid }) { profile ->
                        Row(Modifier.fillMaxWidth().clickable { open = profile }.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            PublicPhoto(profile, Modifier.size(52.dp))
                            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                Text(profile.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(profile.bio.ifBlank { people(profile.stats.workouts, "treino", "treinos") },
                                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
    open?.let { profile ->
        PersonSheet(profile, online, onChanged = { online.refreshCounts(); if (tab != 0) reload++ }, onDismiss = { open = null })
    }
}

/** Perfil público de outra pessoa: números gerais e o botão de seguir. */
@Composable
private fun PersonSheet(profile: PublicProfile, online: Online, onChanged: () -> Unit, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var following by remember { mutableStateOf<Boolean?>(null) }
    var counts by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var working by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf("") }

    LaunchedEffect(profile.uid) {
        following = runCatching { Cloud.isFollowing(profile.uid) }.getOrNull()
        counts = runCatching { Cloud.counts(profile.uid) }.getOrNull()
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PublicPhoto(profile, Modifier.size(84.dp))
                Column(Modifier.padding(start = 16.dp)) {
                    Text(profile.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                    Text(counts?.let { people(it.first, "seguidor", "seguidores") + " · ${it.second} seguindo" } ?: " ",
                        color = colors.onSurfaceVariant)
                }
            }
            if (profile.bio.isNotBlank()) Text(profile.bio)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PersonStat("Treinos", "${profile.stats.workouts}", Modifier.weight(1f))
                PersonStat("Últimos 30 dias", "${profile.stats.recent}", Modifier.weight(1f))
                PersonStat("Semanas seguidas", "${profile.stats.streak}", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PersonStat("Tempo treinando", durationLabel(profile.stats.seconds).ifEmpty { "–" }, Modifier.weight(1f))
                PersonStat("Carga somada", "${profile.stats.volume.pretty()} kg", Modifier.weight(1f))
            }
            if (profile.stats.lastWorkout > 0) Text("Último treino: ${profile.stats.lastWorkout.dayLabel()}",
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            if (failure.isNotEmpty()) Text(failure, color = colors.error)
            when {
                !online.verified -> Text("Confirme seu e-mail em Conta para poder seguir pessoas.", color = colors.tertiary)
                following == null -> Text("Carregando…", color = colors.onSurfaceVariant)
                else -> {
                    val change: () -> Unit = {
                        val follow = following != true
                        working = true
                        failure = ""
                        scope.launch {
                            try {
                                if (follow) Cloud.follow(profile.uid) else Cloud.unfollow(profile.uid)
                                following = follow
                                counts = runCatching { Cloud.counts(profile.uid) }.getOrNull() ?: counts
                                onChanged()
                            } catch (cancelled: CancellationException) {
                                if (cancelled !is TimeoutCancellationException) throw cancelled
                                failure = Cloud.message(cancelled)
                            } catch (error: Exception) {
                                failure = Cloud.message(error)
                            } finally {
                                working = false
                            }
                        }
                    }
                    if (following == true) OutlinedButton(onClick = change, enabled = !working, modifier = Modifier.fillMaxWidth()) { Text("Deixar de seguir") }
                    else Button(onClick = change, enabled = !working, modifier = Modifier.fillMaxWidth()) { Text("Seguir") }
                }
            }
        }
    }
}

@Composable
private fun PersonStat(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = RoundedCornerShape(14.dp), modifier = modifier) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}
