package br.com.meutreino

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

private val EQUIPMENT = listOf("Barra", "Halteres", "Máquina", "Polia", "Smith", "Kettlebell", "Elástico", "Peso corporal", "Outros")

/**
 * Cria ou edita um exercício do usuário. Para um exercício da biblioteca embutida, edita só o vídeo que o
 * botão de vídeo abre e as anotações pessoais.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseEditor(model: TrainingModel, draft: UserExercise) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val own = model.isOwn(draft)
    val base = if (own) null else model.catalog[draft.id]
    val saved = remember(draft.id) { model.catalog[draft.id] }
    val change: (UserExercise) -> Unit = { model.exerciseDraft = it }
    var confirmDelete by remember { mutableStateOf(false) }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(model::pickExercisePhoto) }
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(model::pickExerciseVideo) }
    val local = draft.video.startsWith("content://")

    BackHandler { model.closeExercise() }
    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(title = { Text(if (own) (if (saved == null) "Novo exercício" else "Editar exercício") else "Vídeo e anotações", maxLines = 1) },
                navigationIcon = { IconButton(onClick = { model.closeExercise() }) { Icon(Icons.Filled.Close, "Fechar") } },
                actions = {
                    Button(onClick = { model.saveExercise() }, enabled = !model.busy, modifier = Modifier.padding(end = 8.dp)) { Text("Salvar") }
                })
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (model.error.isNotEmpty()) Text(model.error, color = colors.error)

            if (own) {
                if (draft.photo.isNotEmpty()) {
                    // a foto do rascunho ainda não está na biblioteca, então é mostrada direto do arquivo
                    FilePhoto(draft.photo, Modifier.fillMaxWidth().aspectRatio(1.6f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = {
                        pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text(if (draft.photo.isEmpty()) "Escolher foto" else "Trocar foto") }
                    if (draft.photo.isNotEmpty()) TextButton(onClick = { change(draft.copy(photo = "")) }) { Text("Tirar foto") }
                }
                Field("Nome do exercício", draft.name, { change(draft.copy(name = it.take(60))) })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !draft.cardio, onClick = { change(draft.copy(cardio = false)) }, label = { Text("Força") })
                    FilterChip(selected = draft.cardio, onClick = { change(draft.copy(cardio = true, muscle = "Cardio", equipment = "Cardio")) },
                        label = { Text("Cardio") })
                }
                if (!draft.cardio) {
                    Text("Grupo muscular", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (model.catalog.groups.filter { it != "Cardio" && it != "Outros" } + "Outros").distinct().forEach { group ->
                            FilterChip(selected = draft.muscle == group, onClick = { change(draft.copy(muscle = group)) }, label = { Text(group) })
                        }
                    }
                    Text("Equipamento", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EQUIPMENT.forEach { name ->
                            FilterChip(selected = draft.equipment == name, onClick = { change(draft.copy(equipment = name)) }, label = { Text(name) })
                        }
                    }
                }
                OutlinedTextField(value = draft.how, onValueChange = { change(draft.copy(how = it.take(2000))) },
                    label = { Text("Como fazer (opcional)") }, minLines = 3, maxLines = 8, modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp))
            } else {
                Text(base?.name.orEmpty(), style = MaterialTheme.typography.headlineSmall)
                Text("O nome, as fotos e o passo a passo deste exercício vêm da biblioteca do app. Aqui você escolhe o " +
                    "vídeo que o botão de vídeo abre e guarda anotações suas.", color = colors.onSurfaceVariant)
                OutlinedTextField(value = draft.how, onValueChange = { change(draft.copy(how = it.take(2000))) },
                    label = { Text("Minhas anotações") }, placeholder = { Text("Ex.: banco no furo 4, pegada na marca da barra") },
                    minLines = 3, maxLines = 8, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
            }

            Text("Vídeo de execução", style = MaterialTheme.typography.titleSmall)
            if (local) {
                Text("Vídeo do aparelho selecionado.", color = colors.primary)
            } else {
                Field("Link do vídeo (YouTube, Instagram…)", draft.video, { change(draft.copy(video = it.take(300))) },
                    keyboard = KeyboardType.Uri, supporting = "Sem link, o botão de vídeo busca o exercício no YouTube.")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { pickVideo.launch(arrayOf("video/*")) }) {
                    Text(if (local) "Trocar vídeo" else "Usar vídeo do celular")
                }
                if (draft.video.isNotBlank()) {
                    TextButton(onClick = { openVideo(context, draft.name.ifBlank { base?.name.orEmpty() }, draft.video) }) { Text("Testar") }
                    TextButton(onClick = { change(draft.copy(video = "")) }) { Text("Remover") }
                }
            }
            if (local) Text("O vídeo continua onde está no celular. Se o arquivo for apagado ou movido, o botão deixa de abri-lo.",
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)

            if (model.isSaved(draft)) {
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (own) "Excluir exercício" else "Remover vídeo e anotações", color = colors.error)
                }
            }
        }
    }
    if (confirmDelete) {
        Confirm(if (own) "Excluir exercício?" else "Remover vídeo e anotações?",
            if (own) "Ele sai da biblioteca. Os treinos já registrados com ele continuam no histórico."
            else "O exercício volta a ser como veio na biblioteca.",
            confirm = if (own) "Excluir" else "Remover",
            onConfirm = { confirmDelete = false; model.deleteExercise() }, onDismiss = { confirmDelete = false })
    }
}
