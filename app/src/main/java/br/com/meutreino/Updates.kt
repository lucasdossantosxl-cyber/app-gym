package br.com.meutreino

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Aviso de versão nova. O app pergunta ao GitHub qual é a publicação mais recente do repositório e compara
 * com a versão instalada. Nenhum dado do usuário é enviado: é só uma consulta à página pública do projeto.
 */
object Updates {
    private const val REPO = "lucasdossantosxl-cyber/app-gym"
    const val PAGE = "https://github.com/$REPO/releases/latest"
    const val APK = "$PAGE/download/repique.apk"
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"
    private const val CHANNEL = "atualizacoes"
    private const val NOTIFICATION_ID = 3
    private const val WORK = "aviso-de-atualizacao"
    private const val WORK_NOW = "aviso-de-atualizacao-agora"
    private const val PREFS = "atualizacoes"

    /**
     * Código da versão publicada com esta etiqueta. A automação nomeia cada publicação como
     * "android-<número da execução>-<tentativa>" e grava no APK o código "número da execução + 100".
     */
    fun versionCode(tag: String): Int? =
        Regex("""^android-(\d{1,7})-\d+$""").find(tag.trim())?.groupValues?.get(1)?.toIntOrNull()?.plus(100)

    fun installed(context: Context): Int = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else @Suppress("DEPRECATION") info.versionCode
    }.getOrDefault(0)

    private fun open(url: String, method: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = method
        instanceFollowRedirects = false
        connectTimeout = 8000
        readTimeout = 8000
        setRequestProperty("User-Agent", "Repique-Android")
    }

    /** Etiqueta da publicação mais recente, ou nulo sem internet ou se o GitHub não respondeu como esperado. */
    private fun latestTag(): String? {
        // a página "latest" redireciona para a etiqueta e não gasta a cota da API pública
        val redirected = runCatching {
            val connection = open(PAGE, "HEAD")
            try {
                connection.getHeaderField("Location")?.substringAfter("/releases/tag/", "")?.takeIf { it.isNotEmpty() }
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
        if (redirected != null) return redirected
        return runCatching {
            val connection = open(API, "GET").apply { setRequestProperty("Accept", "application/vnd.github+json") }
            try {
                if (connection.responseCode != 200) return@runCatching null
                val text = connection.inputStream.bufferedReader().use { it.readText().take(200_000) }
                JSONObject(text).optString("tag_name").takeIf { it.isNotEmpty() }
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    /** Código da versão mais nova publicada, quando é maior que a instalada. Nulo se não há ou não deu para saber. */
    suspend fun newer(context: Context): Int? = withContext(Dispatchers.IO) {
        val latest = latestTag()?.let(::versionCode) ?: return@withContext null
        latest.takeIf { it > installed(context) }
    }

    /** Avisa uma única vez por versão nova, para não repetir a notificação todo dia. */
    fun notifyOnce(context: Context, version: Int) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getInt("avisada", 0) >= version) return
        val notifications = context.getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, "Atualizações do app", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Aviso quando sai uma versão nova do Repique"
            })
        if (!notifications.areNotificationsEnabled() ||
            notifications.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return
        val download = PendingIntent.getActivity(context, 2, Intent(Intent.ACTION_VIEW, Uri.parse(APK)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        runCatching {
            notifications.notify(NOTIFICATION_ID, Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Nova versão do Repique")
                .setContentText("Toque para baixar. Ela instala por cima, sem apagar seus treinos.")
                .setAutoCancel(true)
                .setContentIntent(download)
                .build())
            prefs.edit().putInt("avisada", version).apply()
        }
    }

    /**
     * Liga ou desliga a verificação em segundo plano, feita só quando há internet.
     *
     * São duas: uma agora, ao abrir o app, e outra diária. A diária sozinha demorava demais — ela
     * só começa seis horas depois e o Android ainda a adia em economia de bateria, então quem abria
     * o app todo dia por pouco tempo podia nunca ser avisado de uma versão nova.
     */
    fun schedule(context: Context, enabled: Boolean) {
        val work = WorkManager.getInstance(context)
        if (!enabled) {
            work.cancelUniqueWork(WORK)
            work.cancelUniqueWork(WORK_NOW)
            return
        }
        work.enqueueUniqueWork(WORK_NOW, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<UpdateWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build())
        val request = PeriodicWorkRequestBuilder<UpdateWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(6, TimeUnit.HOURS)
            .build()
        work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}

/** Verificação diária em segundo plano: se há versão nova, mostra a notificação. */
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Updates.newer(applicationContext)?.let { Updates.notifyOnce(applicationContext, it) }
        return Result.success()
    }
}
