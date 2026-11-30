package br.com.meutreino

import android.app.Application
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.ByteArrayOutputStream
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Conta do usuário e sincronização com a nuvem.
 *
 * A nuvem guarda uma cópia inteira do backup. Ao entrar, o app junta o que está na nuvem ao que está no
 * aparelho (sem duplicar) e envia o resultado. Depois disso, cada alteração local é enviada.
 * O perfil público, com nome, foto, frase e números gerais, é publicado à parte e pode ser desligado.
 */
class Online(
    private val app: Application,
    private val scope: CoroutineScope,
    private val prefs: SharedPreferences,
    /** Backup completo do aparelho, sem quebras de linha. */
    private val snapshot: suspend () -> String,
    /** Junta um backup ao que já existe no aparelho. */
    private val merge: suspend (String) -> Unit,
    private val person: () -> Profile,
    private val sessions: () -> List<Session>,
    private val version: String,
    private val say: (String) -> Unit
) {
    /** Falso quando o Firebase não está configurado neste build; a parte online fica escondida. */
    val available = Cloud.init(app)

    var email by mutableStateOf(Cloud.user?.email)
        private set
    var uid by mutableStateOf(Cloud.user?.uid)
        private set
    var verified by mutableStateOf(Cloud.user?.isEmailVerified == true)
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf("")
    var syncing by mutableStateOf(false)
        private set
    var lastSync by mutableLongStateOf(prefs.getLong("cloudSync", 0))
        private set
    /** O usuário quer o perfil público. É o padrão; o perfil só vai ao ar depois de confirmar o e-mail. */
    var public by mutableStateOf(prefs.getBoolean("publicProfile", true))
        private set
    var followers by mutableIntStateOf(0)
        private set
    var following by mutableIntStateOf(0)
        private set
    val signedIn get() = uid != null

    private val lock = Mutex()

    init {
        Cloud.listen { user ->
            email = user?.email
            uid = user?.uid
            verified = user?.isEmailVerified == true
        }
        if (signedIn) scope.launch { quietly { sync() } }
    }

    /** Roda uma ação da tela de conta, mostrando o erro em português se ela falhar. */
    private fun act(done: String = "", block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = ""
        scope.launch {
            try {
                block()
                if (done.isNotEmpty()) say(done)
            } catch (cancelled: CancellationException) {
                if (cancelled is kotlinx.coroutines.TimeoutCancellationException) error = Cloud.message(cancelled) else throw cancelled
            } catch (failure: Exception) {
                error = Cloud.message(failure)
            } finally {
                busy = false
            }
        }
    }

    /** Roda em segundo plano sem incomodar: sem internet, a sincronização fica para a próxima vez. */
    private suspend fun quietly(block: suspend () -> Unit) {
        try {
            block()
        } catch (cancelled: CancellationException) {
            if (cancelled !is kotlinx.coroutines.TimeoutCancellationException) throw cancelled
        } catch (_: Exception) {
        }
    }

    fun signUp(email: String, password: String) = act("Conta criada. Enviamos um e-mail para você confirmar o endereço.") {
        Cloud.signUp(email, password)
        sync()
    }

    fun signIn(email: String, password: String) = act("Você entrou. Seus dados foram sincronizados.") {
        Cloud.signIn(email, password)
        verified = Cloud.refresh()
        sync()
    }

    fun resetPassword(email: String) = act("Se existir uma conta com esse e-mail, enviamos um link para criar outra senha.") {
        Cloud.resetPassword(email)
    }

    fun resendVerification() = act("E-mail de confirmação enviado. Veja também a caixa de spam.") { Cloud.sendVerification() }

    /** O usuário diz que já clicou no link do e-mail: confere e, se confirmou, publica o perfil. */
    fun checkVerified() = act {
        verified = Cloud.refresh()
        if (verified) {
            say("E-mail confirmado.")
            sync()
        } else error = "Ainda não confirmado. Abra o link que enviamos para o seu e-mail e toque aqui de novo."
    }

    fun signOut(quiet: Boolean = false) {
        Cloud.signOut()
        prefs.edit().remove("cloudMark").remove("profileMark").remove("published").apply()
        followers = 0
        following = 0
        error = ""
        if (!quiet) say("Você saiu da conta. Os dados continuam neste aparelho.")
    }

    fun deleteAccount(password: String, done: () -> Unit) = act("Conta excluída. Os dados da nuvem foram apagados; os deste aparelho continuam aqui.") {
        Cloud.deleteAccount(password)
        prefs.edit().remove("cloudMark").remove("profileMark").remove("published").remove("cloudSync").apply()
        lastSync = 0
        done()
    }

    fun changePublic(enabled: Boolean) {
        public = enabled
        prefs.edit().putBoolean("publicProfile", enabled).apply()
        act(if (enabled) "Perfil público." else "Perfil privado: ninguém mais consegue vê-lo.") { publish() }
    }

    fun syncNow() = act("Sincronizado.") { sync() }

    /** Atualiza os números de seguidores e seguindo depois de seguir ou deixar de seguir alguém. */
    fun refreshCounts() {
        val me = uid ?: return
        scope.launch {
            quietly {
                val (first, second) = Cloud.counts(me)
                followers = first
                following = second
            }
        }
    }

    /** Chamado quando os dados do aparelho mudam. */
    fun changed() {
        if (signedIn) scope.launch { quietly { sync() } }
    }

    fun sendFeedback(text: String, done: () -> Unit) = act("Obrigado! Sua mensagem foi enviada.") {
        Cloud.feedback(text, version)
        done()
    }

    /** Traz o que mudou na nuvem, envia o que mudou aqui e atualiza o perfil público. */
    private suspend fun sync() = lock.withLock {
        if (!signedIn) return@withLock
        syncing = true
        try {
            val known = prefs.getString("cloudMark", null)
            val remote = Cloud.remoteMark()
            // a nuvem tem algo que este aparelho ainda não viu: login novo, reinstalação ou outro aparelho
            if (remote != null && remote != known) Cloud.download()?.let { merge(it) }
            val json = snapshot()
            val mark = CloudCodec.mark(json)
            if (mark != remote) Cloud.upload(json, mark, version)
            lastSync = System.currentTimeMillis()
            prefs.edit().putString("cloudMark", mark).putLong("cloudSync", lastSync).apply()
            publish()
            val me = uid
            if (me != null) runCatching { Cloud.counts(me) }.getOrNull()?.let { (first, second) ->
                followers = first
                following = second
            }
        } finally {
            syncing = false
        }
    }

    /** Publica, atualiza ou tira do ar o perfil público, conforme a escolha do usuário. */
    private suspend fun publish() {
        if (!signedIn || !verified) return
        if (!public) {
            if (prefs.getBoolean("published", false)) {
                Cloud.unpublish()
                prefs.edit().putBoolean("published", false).remove("profileMark").apply()
            }
            return
        }
        val profile = withContext(Dispatchers.Default) {
            PublicProfile(uid.orEmpty(), person().name.trim().ifBlank { "Atleta" }, person().bio.trim(), photo(), sessions().publicStats())
        }
        val mark = CloudCodec.mark(profile.toString())
        if (mark == prefs.getString("profileMark", null)) return
        Cloud.publish(profile)
        prefs.edit().putBoolean("published", true).putString("profileMark", mark).apply()
    }

    /** Foto de perfil reduzida para caber no documento do perfil público. */
    private suspend fun photo(): String = withContext(Dispatchers.IO) {
        runCatching {
            val file = Media.profilePhoto(app).takeIf { it.exists() } ?: return@runCatching ""
            val original = BitmapFactory.decodeFile(file.path) ?: return@runCatching ""
            val scale = 160f / maxOf(original.width, original.height)
            val small = if (scale < 1) Bitmap.createScaledBitmap(original, (original.width * scale).toInt().coerceAtLeast(1),
                (original.height * scale).toInt().coerceAtLeast(1), true) else original
            val bytes = ByteArrayOutputStream()
            small.compress(Bitmap.CompressFormat.JPEG, 70, bytes)
            Base64.getEncoder().encodeToString(bytes.toByteArray()).takeIf { it.length <= 60_000 }.orEmpty()
        }.getOrDefault("")
    }
}
