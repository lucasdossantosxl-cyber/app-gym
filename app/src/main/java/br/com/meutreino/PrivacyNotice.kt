package br.com.meutreino

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Resumo mostrado na criação da conta, antes do aceite. */
val PRIVACY_SUMMARY = listOf(
    "Seu e-mail e uma cópia dos seus treinos, medidas e perfil ficam guardados no Firebase, do Google. Só você acessa essa cópia.",
    "Depois que você confirma o e-mail, seu perfil fica público para quem tem conta no app: nome, foto, frase e números " +
        "gerais de treino. Você pode deixá-lo privado quando quiser.",
    "Peso, medidas, cargas e anotações nunca aparecem no perfil público.",
    "Não há anúncios nem venda de dados. Você pode baixar seus dados e excluir a conta pelo próprio app.")

/**
 * Aviso de Privacidade completo. O mesmo texto está em PRIVACY.md, na raiz do projeto: ao mudar um,
 * mude o outro e troque Cloud.CONSENT_VERSION.
 */
val PRIVACY_NOTICE = listOf(
    "Quem cuida dos seus dados" to "O Série Feita é um projeto de código aberto mantido pelo desenvolvedor do repositório " +
        "github.com/lucasdossantosxl-cyber/app-gym. Dúvidas e pedidos sobre seus dados podem ser enviados pela página do " +
        "projeto no GitHub ou por Perfil > Enviar ideia ou problema.",
    "Se você não cria conta" to "Tudo fica no seu aparelho: rotinas, treinos, medidas, calendário, exercícios criados e " +
        "perfil. O app usa a internet só para perguntar ao GitHub se há versão nova.",
    "O que guardamos quando você cria conta" to "Seu e-mail e sua senha, que ficam no serviço de login do Firebase (Google). " +
        "O app e o desenvolvedor não têm acesso à sua senha. Uma cópia das rotinas, treinos, medidas do corpo, compromissos, " +
        "exercícios criados e dados do perfil, incluindo sexo, data de nascimento e altura se você tiver preenchido. " +
        "Essa cópia é privada: as regras do banco só deixam a sua conta ler e gravar.",
    "Perfil público" to "Depois que você confirma o e-mail, seu perfil fica visível para qualquer pessoa com conta no app. " +
        "Ele mostra nome, foto, frase, total de treinos, tempo e carga somados, treinos nos últimos 30 dias, semanas seguidas " +
        "e a data do último treino. Quem você segue e quem segue você também fica visível. Peso, medidas, cargas por " +
        "exercício, anotações e calendário nunca vão para o perfil público. Em Conta, você pode deixar o perfil privado a " +
        "qualquer momento; ele sai do ar na hora.",
    "Para que usamos" to "Para guardar seu backup, devolver seus dados quando você reinstala o app ou troca de celular e " +
        "mostrar perfis e seguidores. Não há anúncios, venda de dados nem análise do seu comportamento. A base legal é o seu " +
        "consentimento, dado ao criar a conta.",
    "Onde os dados ficam" to "Em servidores do Google (Firebase), que presta o serviço em nome do projeto e pode manter " +
        "dados fora do Brasil. Mensagens enviadas por Enviar ideia ficam no mesmo banco e só o desenvolvedor as lê.",
    "Por quanto tempo" to "Até você excluir a conta. Conta > Excluir conta apaga o backup, o perfil público, as listas de " +
        "seguidores e a própria conta. Os dados que estão no seu aparelho continuam nele até você apagá-los em Privacidade.",
    "Seus direitos" to "Você pode ver e baixar seus dados (Perfil > Baixar meus dados), corrigi-los (editar perfil e " +
        "registros), deixar o perfil privado, retirar o consentimento e apagar tudo (Excluir conta). Também pode reclamar à " +
        "Autoridade Nacional de Proteção de Dados (ANPD).",
    "Idade" to "A conta é para maiores de 18 anos.",
    "Mudanças neste aviso" to "Se o aviso mudar de forma relevante, o app mostra a nova versão e pede seu aceite de novo. " +
        "Versão deste aviso: novembro de 2026.")

@Composable
fun PrivacyNoticeSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Aviso de Privacidade", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            PRIVACY_NOTICE.forEach { (title, text) ->
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
                Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Fechar") }
        }
    }
}
