package br.com.meutreino

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

/** Conta na nuvem: criar, entrar, sincronizar, perfil público, sair e excluir. */
@Composable
fun AccountScreen(model: TrainingModel) {
    val online = model.online
    BackHandler { model.page = null }
    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(title = { Text("Conta") },
                navigationIcon = { IconButton(onClick = { model.page = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") } })
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                !online.available -> Text("Esta versão do app não tem a parte online configurada.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                online.signedIn -> SignedIn(model)
                else -> SignedOut(model)
            }
        }
    }
}

@Composable
private fun PasswordField(label: String, value: String, onChange: (String) -> Unit, supporting: String? = null) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(value = value, onValueChange = { onChange(it.take(100)) }, label = { Text(label) }, singleLine = true,
        modifier = Modifier.fillMaxWidth(), supportingText = supporting?.let { { Text(it) } },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, if (visible) "Esconder senha" else "Mostrar senha")
            }
        })
}

@Composable
private fun SignedOut(model: TrainingModel) {
    val online = model.online
    val colors = MaterialTheme.colorScheme
    var name by rememberSaveable { mutableStateOf(model.profile.name) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    // a senha fica só na memória desta tela: não é salva nem restaurada
    var password by remember { mutableStateOf("") }
    var accepted by rememberSaveable { mutableStateOf(false) }
    var notice by remember { mutableStateOf(false) }
    val validEmail = email.trim().let { it.length in 6..120 && it.indexOf('@') in 1 until it.lastIndexOf('.') }
    val validPassword = if (creating) password.length >= 8 else password.isNotEmpty()

    Text("Com uma conta, seus treinos ficam guardados na nuvem e voltam quando você reinstala o app ou troca de celular. " +
        "Você também pode seguir outras pessoas.", color = colors.onSurfaceVariant)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !creating, onClick = { creating = false; online.error = "" }, label = { Text("Entrar") })
        FilterChip(selected = creating, onClick = { creating = true; online.error = "" }, label = { Text("Criar conta") })
    }
    OutlinedTextField(value = email, onValueChange = { email = it.take(120).trim() }, label = { Text("E-mail") }, singleLine = true,
        modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
    PasswordField("Senha", password, { password = it }, if (creating) "Pelo menos 8 caracteres. Não use a senha do seu e-mail." else null)

    if (creating) {
        Field("Seu nome", name, { name = it.take(60) }, supporting = "Aparece no seu perfil público. Você pode mudar depois.")
        Panel {
            Text("Antes de criar a conta", style = MaterialTheme.typography.titleMedium)
            PRIVACY_SUMMARY.forEach { line ->
                Text("• $line", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp))
            }
            TextButton(onClick = { notice = true }) { Text("Ler o Aviso de Privacidade completo") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = accepted, onCheckedChange = { accepted = it })
                Text("Li e aceito o Aviso de Privacidade e tenho 18 anos ou mais.", Modifier.weight(1f))
            }
        }
    }
    if (online.error.isNotEmpty()) Text(online.error, color = colors.error)
    Button(onClick = {
        if (creating) {
            if (name.isNotBlank() && name.trim() != model.profile.name) model.saveProfile(model.profile.copy(name = name))
            online.signUp(email, password)
        } else online.signIn(email, password)
    }, enabled = !online.busy && validEmail && validPassword && (!creating || (accepted && name.isNotBlank())),
        modifier = Modifier.fillMaxWidth()) {
        Text(when {
            online.busy -> "Aguarde…"
            creating -> "Criar conta"
            else -> "Entrar"
        })
    }
    if (!creating) {
        TextButton(onClick = { online.resetPassword(email) }, enabled = !online.busy && validEmail) { Text("Esqueci minha senha") }
        TextButton(onClick = { notice = true }) { Text("Aviso de Privacidade") }
    }
    if (notice) PrivacyNoticeSheet(onDismiss = { notice = false })
}

@Composable
private fun SignedIn(model: TrainingModel) {
    val online = model.online
    val colors = MaterialTheme.colorScheme
    var notice by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    Panel {
        Text("Você entrou como", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
        Text(online.email.orEmpty(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (!online.verified) {
            Text("Confirme seu e-mail: enviamos um link para esse endereço. Até lá, o backup na nuvem funciona, mas o perfil " +
                "público e seguir pessoas ficam desligados.", color = colors.tertiary, modifier = Modifier.padding(top = 8.dp))
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { online.checkVerified() }, enabled = !online.busy) { Text("Já confirmei") }
                TextButton(onClick = { online.resendVerification() }, enabled = !online.busy) { Text("Reenviar e-mail") }
            }
        } else Text("E-mail confirmado.", color = colors.primary, modifier = Modifier.padding(top = 4.dp))
    }
    if (online.error.isNotEmpty()) Text(online.error, color = colors.error)

    Panel {
        Text("Backup na nuvem", style = MaterialTheme.typography.titleMedium)
        Text(when {
            online.syncing -> "Sincronizando…"
            online.lastSync == 0L -> "Ainda não sincronizado."
            else -> "Última sincronização: ${online.lastSync.dayLabel()} às ${online.lastSync.timeLabel()}."
        }, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        Text("Rotinas, treinos, medidas, calendário, exercícios criados e perfil são enviados a cada alteração. Fotos de " +
            "exercícios criados por você não vão para a nuvem.", style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        FilledTonalButton(onClick = { online.syncNow() }, enabled = !online.busy && !online.syncing, modifier = Modifier.padding(top = 8.dp)) {
            Text("Sincronizar agora")
        }
    }

    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Perfil público", style = MaterialTheme.typography.titleMedium)
                Text(when {
                    !online.public -> "Privado. Ninguém vê seu perfil nem encontra você na busca."
                    !online.verified -> "Vai ao ar quando você confirmar o e-mail."
                    else -> "Quem tem conta no app vê seu nome, foto, frase e números gerais de treino."
                }, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            Switch(checked = online.public, onCheckedChange = { online.changePublic(it) }, enabled = !online.busy)
        }
        Text("Peso, medidas, cargas e anotações nunca aparecem no perfil público.", style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(people(online.followers, "seguidor", "seguidores") + " · ${online.following} seguindo", Modifier.weight(1f))
            FilledTonalButton(onClick = { model.page = Page.People }) { Text("Pessoas") }
        }
    }

    TextButton(onClick = { notice = true }) { Text("Aviso de Privacidade") }
    OutlinedButton(onClick = { leaving = true }, modifier = Modifier.fillMaxWidth()) { Text("Sair da conta") }
    TextButton(onClick = { deleting = true }, modifier = Modifier.fillMaxWidth()) { Text("Excluir conta", color = colors.error) }

    if (notice) PrivacyNoticeSheet(onDismiss = { notice = false })
    if (leaving) Confirm("Sair da conta?", "Os dados continuam neste aparelho e na nuvem. O que você registrar depois de sair " +
        "só vai para a nuvem quando entrar de novo.", confirm = "Sair", destructive = false,
        onConfirm = { leaving = false; online.signOut() }, onDismiss = { leaving = false })
    if (deleting) {
        var password by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { if (!online.busy) deleting = false },
            title = { Text("Excluir conta?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("O backup na nuvem, o perfil público, as listas de seguidores e a conta serão apagados. Não dá para " +
                        "desfazer. Os dados deste aparelho continuam aqui.")
                    PasswordField("Digite sua senha para confirmar", password, { password = it })
                    if (online.error.isNotEmpty()) Text(online.error, color = colors.error)
                }
            },
            confirmButton = {
                TextButton(onClick = { online.deleteAccount(password) { deleting = false } }, enabled = !online.busy && password.isNotEmpty()) {
                    Text(if (online.busy) "Excluindo…" else "Excluir conta", color = colors.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = false }, enabled = !online.busy) { Text("Cancelar") } })
    }
}

/** "1 seguidor", "3 seguidores". */
fun people(count: Int, one: String, many: String) = if (count == 1) "1 $one" else "$count $many"
