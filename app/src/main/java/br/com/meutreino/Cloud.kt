package br.com.meutreino

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout

/** Espera uma operação do Firebase terminar, sem travar a tela. */
suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        val error = task.exception
        when {
            error != null -> continuation.resumeWithException(error)
            task.isCanceled -> continuation.cancel()
            else -> continuation.resume(task.result)
        }
    }
}

/** O backup compactado passou do limite de partes que a conta pode guardar. */
class BackupTooLarge : Exception()

/** Empacota o backup para a nuvem: compacta, codifica em texto e divide em partes que cabem em um documento. */
object CloudCodec {
    /** Um documento do Firestore aceita pouco mais de 1 MB; as partes ficam bem abaixo disso. */
    const val PART = 700_000
    private const val MAX_BYTES = 64 * 1024 * 1024

    fun pack(json: String): List<String> {
        val bytes = ByteArrayOutputStream()
        GZIPOutputStream(bytes).use { it.write(json.toByteArray()) }
        return Base64.getEncoder().encodeToString(bytes.toByteArray()).chunked(PART)
    }

    fun unpack(parts: List<String>): String {
        val compressed = Base64.getDecoder().decode(parts.joinToString(""))
        val output = ByteArrayOutputStream()
        GZIPInputStream(ByteArrayInputStream(compressed)).use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                output.write(buffer, 0, read)
                // um arquivo malicioso pequeno pode expandir para gigabytes
                require(output.size() <= MAX_BYTES) { "Backup grande demais" }
            }
        }
        return output.toString(Charsets.UTF_8.name())
    }

    /** Impressão digital do conteúdo, para só enviar quando algo mudou. */
    fun mark(text: String): String = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        .joinToString("") { "%02x".format(it) }
}

/** Números que aparecem no perfil público. Não incluem medidas, cargas por exercício nem anotações. */
data class PublicStats(
    val workouts: Int = 0,
    val seconds: Long = 0,
    val volume: Double = 0.0,
    /** Treinos nos últimos 30 dias. */
    val recent: Int = 0,
    /** Semanas seguidas com pelo menos um treino. */
    val streak: Int = 0,
    val lastWorkout: Long = 0
)

data class PublicProfile(
    val uid: String,
    val name: String,
    val bio: String = "",
    /** Foto pequena em JPEG, codificada em base64. Vazia quando não há foto. */
    val photo: String = "",
    val stats: PublicStats = PublicStats(),
    val updatedAt: Long = 0
)

fun List<Session>.publicStats(today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): PublicStats {
    val days = map { Instant.ofEpochMilli(it.workout.date).atZone(zone).toLocalDate() }
    val weeks = days.map { it.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }.toSet()
    val thisWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    // a semana atual conta se já teve treino; senão a sequência vale até a semana passada
    var cursor = if (thisWeek in weeks) thisWeek else thisWeek.minusWeeks(1)
    var streak = 0
    while (cursor in weeks) {
        streak++
        cursor = cursor.minusWeeks(1)
    }
    return PublicStats(
        workouts = size,
        seconds = sumOf { it.workout.duration },
        volume = sumOf { it.volume.toDouble() },
        recent = days.count { !it.isBefore(today.minusDays(29)) && !it.isAfter(today) },
        streak = streak,
        lastWorkout = maxOfOrNull { it.workout.date } ?: 0)
}

/**
 * Tudo o que fala com o Firebase: login por e-mail, cópia dos dados do usuário e perfis públicos.
 *
 * Estrutura no Firestore (as regras de acesso ficam em firestore.rules, na raiz do projeto):
 * - users/{uid}: dados privados do dono. O backup fica em users/{uid}/backup/{parte}.
 * - profiles/{uid}: existe só enquanto o perfil é público. Quem está logado pode ler.
 * - profiles/{uid}/followers/{quem segue} e profiles/{uid}/following/{quem é seguido}.
 * - feedback/{id}: ideias enviadas pelo app. Ninguém lê pelo app.
 */
object Cloud {
    const val CONSENT_VERSION = "2026-11"
    private const val TIMEOUT = 25_000L
    private var ready = false

    /** No build de teste com emulador, um projeto de mentira no lugar do projeto real. */
    private var emulated: FirebaseApp? = null

    private val auth get() = emulated?.let { FirebaseAuth.getInstance(it) } ?: FirebaseAuth.getInstance()
    private val db get() = emulated?.let { FirebaseFirestore.getInstance(it) } ?: FirebaseFirestore.getInstance()

    /** Precisa rodar antes de qualquer outro uso. Devolve falso se o Firebase não está configurado neste build. */
    fun init(context: Context): Boolean {
        if (ready) return true
        return runCatching {
            if (BuildConfig.FIREBASE_EMULATOR) {
                // nada deste build toca o projeto real: nem a chave nem o identificador verdadeiros são usados
                emulated = FirebaseApp.initializeApp(context, FirebaseOptions.Builder().setProjectId("demo-meutreino")
                    .setApplicationId("1:1:android:1").setApiKey("chave-do-emulador").build(), "emulador")
                // 10.0.2.2 é o computador de quem roda o emulador do Android
                auth.useEmulator("10.0.2.2", 9099)
                db.useEmulator("10.0.2.2", 8080)
            }
            auth.setLanguageCode("pt-BR")
            ready = true
        }.isSuccess
    }

    val user: FirebaseUser? get() = if (ready) auth.currentUser else null

    fun listen(onChange: (FirebaseUser?) -> Unit) {
        if (ready) auth.addAuthStateListener { onChange(it.currentUser) }
    }

    private fun uid() = user?.uid ?: throw IllegalStateException("Sem login")
    private fun private(uid: String) = db.collection("users").document(uid)
    private fun public(uid: String) = db.collection("profiles").document(uid)

    private suspend fun <T> online(block: suspend () -> T): T = withTimeout(TIMEOUT) { block() }

    // -------------------------------------------------------------------- conta

    suspend fun signUp(email: String, password: String) = online {
        auth.createUserWithEmailAndPassword(email.trim(), password).await()
        private(uid()).set(mapOf("consentAt" to FieldValue.serverTimestamp(), "consentVersion" to CONSENT_VERSION),
            SetOptions.merge()).await()
        runCatching { user?.sendEmailVerification()?.await() }
        Unit
    }

    suspend fun signIn(email: String, password: String) = online {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
        Unit
    }

    suspend fun resetPassword(email: String) = online { auth.sendPasswordResetEmail(email.trim()).await(); Unit }

    suspend fun sendVerification() = online { user?.sendEmailVerification()?.await(); Unit }

    /** Atualiza a situação da conta. Devolve verdadeiro quando o e-mail já foi confirmado. */
    suspend fun refresh(): Boolean = online {
        val current = user ?: return@online false
        current.reload().await()
        // a confirmação só passa a valer nas regras do banco depois de renovar o token
        if (current.isEmailVerified) current.getIdToken(true).await()
        current.isEmailVerified
    }

    fun signOut() {
        if (ready) auth.signOut()
    }

    /**
     * Apaga tudo do usuário na nuvem e a própria conta. A senha é pedida de novo porque o Firebase só
     * exclui contas com login recente, e porque é uma ação sem volta.
     */
    suspend fun deleteAccount(password: String) = withTimeout(120_000) {
        val current = user ?: throw IllegalStateException("Sem login")
        val email = current.email ?: throw IllegalStateException("Conta sem e-mail")
        current.reauthenticate(EmailAuthProvider.getCredential(email, password)).await()
        val uid = current.uid
        // quem eu sigo: sai da minha lista e da lista de seguidores de cada pessoa
        for (doc in public(uid).collection("following").get().await().documents) {
            runCatching { public(doc.id).collection("followers").document(uid).delete().await() }
            doc.reference.delete().await()
        }
        for (doc in public(uid).collection("followers").get().await().documents) doc.reference.delete().await()
        public(uid).delete().await()
        for (doc in private(uid).collection("backup").get().await().documents) doc.reference.delete().await()
        private(uid).delete().await()
        current.delete().await()
    }

    // ------------------------------------------------------------------- backup

    /** Impressão digital do backup que está na nuvem, ou nulo quando ainda não há backup. */
    suspend fun remoteMark(): String? = online {
        private(uid()).get(Source.SERVER).await().takeIf { (it.getLong("chunks") ?: 0) > 0 }?.getString("mark")
    }

    suspend fun upload(json: String, mark: String, version: String) = withTimeout(90_000) {
        val root = private(uid())
        val parts = CloudCodec.pack(json)
        // o mesmo limite das regras do banco: 4 partes sem e-mail confirmado, 30 com ele
        if (parts.size > if (user?.isEmailVerified == true) 30 else 4) throw BackupTooLarge()
        val before = runCatching { root.get(Source.SERVER).await().getLong("chunks")?.toInt() }.getOrNull() ?: 0
        parts.forEachIndexed { index, data -> root.collection("backup").document("$index").set(mapOf("data" to data)).await() }
        for (index in parts.size until before) root.collection("backup").document("$index").delete().await()
        // o resumo vai por último: só aponta para um backup que já está completo
        root.set(mapOf("chunks" to parts.size, "mark" to mark, "version" to version.take(20),
            "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge()).await()
    }

    /** Backup guardado na nuvem, ou nulo quando a conta ainda não tem um. */
    suspend fun download(): String? = withTimeout(90_000) {
        val root = private(uid())
        val count = root.get(Source.SERVER).await().getLong("chunks")?.toInt() ?: 0
        if (count <= 0) return@withTimeout null
        val parts = (0 until count.coerceAtMost(30)).map { index ->
            root.collection("backup").document("$index").get(Source.SERVER).await().getString("data")
                ?: throw IllegalStateException("Backup incompleto na nuvem")
        }
        CloudCodec.unpack(parts)
    }

    // ----------------------------------------------------------- perfil público

    suspend fun publish(profile: PublicProfile) = online {
        public(uid()).set(mapOf(
            "name" to profile.name.take(60), "nameLower" to profile.name.normalized().take(60), "bio" to profile.bio.take(200),
            "photo" to profile.photo,
            "stats" to mapOf("workouts" to profile.stats.workouts, "seconds" to profile.stats.seconds, "volume" to profile.stats.volume,
                "recent" to profile.stats.recent, "streak" to profile.stats.streak, "lastWorkout" to profile.stats.lastWorkout),
            "updatedAt" to FieldValue.serverTimestamp())).await()
    }

    /** Tira o perfil do ar. Ele deixa de aparecer na busca e ninguém mais consegue abri-lo. */
    suspend fun unpublish() = online { public(uid()).delete().await(); Unit }

    private fun DocumentSnapshot.toProfile(): PublicProfile? {
        if (!exists()) return null
        val stats = get("stats") as? Map<*, *> ?: emptyMap<String, Any>()
        fun number(key: String) = (stats[key] as? Number) ?: 0
        return PublicProfile(id, getString("name").orEmpty().take(60), getString("bio").orEmpty().take(200),
            getString("photo").orEmpty().take(60_000),
            PublicStats(number("workouts").toInt(), number("seconds").toLong(), number("volume").toDouble(),
                number("recent").toInt(), number("streak").toInt(), number("lastWorkout").toLong()),
            getTimestamp("updatedAt")?.toDate()?.time ?: 0)
    }

    suspend fun profile(uid: String): PublicProfile? = online { public(uid).get().await().toProfile() }

    /** Busca perfis públicos pelo começo do nome. Com a busca vazia, mostra os atualizados mais recentemente. */
    suspend fun search(query: String): List<PublicProfile> = online {
        val text = query.normalized().take(40)
        val request = if (text.isEmpty()) db.collection("profiles").orderBy("updatedAt", Query.Direction.DESCENDING)
            else db.collection("profiles").orderBy("nameLower").startAt(text).endAt(text + "")
        request.limit(25).get().await().documents.mapNotNull { it.toProfile() }
    }

    suspend fun isFollowing(target: String): Boolean = online {
        public(uid()).collection("following").document(target).get().await().exists()
    }

    suspend fun follow(target: String) = online {
        val me = uid()
        val now = mapOf("at" to FieldValue.serverTimestamp())
        db.batch().set(public(target).collection("followers").document(me), now)
            .set(public(me).collection("following").document(target), now).commit().await()
        Unit
    }

    suspend fun unfollow(target: String) = online {
        val me = uid()
        db.batch().delete(public(target).collection("followers").document(me))
            .delete(public(me).collection("following").document(target)).commit().await()
        Unit
    }

    /** Quantos seguidores a pessoa tem e quantas pessoas ela segue. */
    suspend fun counts(uid: String): Pair<Int, Int> = online {
        val followers = public(uid).collection("followers").count().get(AggregateSource.SERVER).await().count
        val following = public(uid).collection("following").count().get(AggregateSource.SERVER).await().count
        followers.toInt() to following.toInt()
    }

    /** Perfis de quem segue a pessoa ([followers] verdadeiro) ou de quem ela segue. Quem tem perfil privado não aparece. */
    suspend fun people(uid: String, followers: Boolean): List<PublicProfile> = withTimeout(60_000) {
        public(uid).collection(if (followers) "followers" else "following").limit(60).get().await().documents
            .mapNotNull { doc -> runCatching { public(doc.id).get().await().toProfile() }.getOrNull() }
    }

    suspend fun feedback(text: String, version: String) = online {
        db.collection("feedback").add(mapOf("uid" to uid(), "text" to text.trim().take(2000), "version" to version.take(20),
            "at" to FieldValue.serverTimestamp())).await()
        Unit
    }

    /** Explica um erro do Firebase em português, sem detalhes técnicos. */
    fun message(error: Throwable): String = when (error) {
        is BackupTooLarge -> "O backup ficou grande demais para a nuvem. Confirme seu e-mail para aumentar o limite."
        is FirebaseAuthWeakPasswordException -> "A senha é fraca demais. Use pelo menos 8 caracteres."
        is FirebaseAuthUserCollisionException -> "Já existe uma conta com esse e-mail. Use Entrar."
        is FirebaseAuthRecentLoginRequiredException -> "Por segurança, saia e entre de novo antes de fazer isso."
        is FirebaseAuthInvalidUserException -> "Não existe conta com esse e-mail, ou ela foi desativada."
        is FirebaseAuthInvalidCredentialsException -> "E-mail ou senha incorretos."
        is FirebaseTooManyRequestsException -> "Muitas tentativas seguidas. Espere alguns minutos e tente de novo."
        is FirebaseNetworkException, is TimeoutCancellationException -> "Sem conexão com a internet. Tente de novo quando estiver online."
        is FirebaseFirestoreException -> when (error.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> "Sem permissão para isso. Confirme seu e-mail e tente de novo."
            FirebaseFirestoreException.Code.UNAVAILABLE -> "Sem conexão com a internet. Tente de novo quando estiver online."
            else -> "Não deu certo agora. Tente de novo em instantes."
        }
        else -> "Não deu certo agora. Tente de novo em instantes."
    }
}
