package br.com.meutreino

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

val REPEAT_LABELS = listOf(0 to "Não repete", 1 to "Todo dia", 7 to "Toda semana", 14 to "A cada 2 semanas")

fun CalendarEvent.start(zone: ZoneId = ZoneId.systemDefault()): LocalDateTime =
    Instant.ofEpochMilli(time).atZone(zone).toLocalDateTime()

/** O compromisso acontece neste dia (o primeiro dia ou uma repetição). */
fun CalendarEvent.occursOn(day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Boolean {
    val first = start(zone).toLocalDate()
    if (day == first) return true
    if (repeat <= 0 || day.isBefore(first)) return false
    return ChronoUnit.DAYS.between(first, day) % repeat == 0L
}

/** Próxima ocorrência depois de [after], em milissegundos. Nulo quando o compromisso já passou e não repete. */
fun CalendarEvent.next(after: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
    if (time > after) return time
    if (repeat <= 0) return null
    val start = start(zone)
    val passed = ChronoUnit.DAYS.between(start.toLocalDate(), Instant.ofEpochMilli(after).atZone(zone).toLocalDate())
    var steps = (passed / repeat).coerceAtLeast(0)
    while (true) {
        val candidate = start.plusDays(steps * repeat).atZone(zone).toInstant().toEpochMilli()
        if (candidate > after) return candidate
        steps++
    }
}

/** Lembretes do calendário: um alarme do sistema por compromisso, que vira notificação na hora marcada. */
object Reminders {
    private const val CHANNEL = "lembretes"
    private const val PREFS = "lembretes"
    private const val BASE_ID = 1000

    /** Agenda o próximo aviso de cada compromisso e cancela os de compromissos apagados. */
    fun sync(context: Context, events: List<CalendarEvent>, now: Long = System.currentTimeMillis()) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val alarms = context.getSystemService(AlarmManager::class.java)
        val wanted = events.filter { it.notify }.mapNotNull { event -> event.next(now)?.let { event to it } }
        val known = prefs.getStringSet("ids", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }
        (known - wanted.map { it.first.id }.toSet()).forEach { alarms.cancel(pending(context, it, null)) }
        if (wanted.isNotEmpty()) channel(context)
        wanted.forEach { (event, at) ->
            val intent = pending(context, event.id, event)
            try {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
                    alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
                } else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
            } catch (_: SecurityException) {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
            }
        }
        prefs.edit().putStringSet("ids", wanted.map { it.first.id.toString() }.toSet()).apply()
    }

    fun show(context: Context, id: Long, title: String, note: String) {
        channel(context)
        val open = PendingIntent.getActivity(context, 1,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        runCatching {
            context.getSystemService(NotificationManager::class.java).notify(BASE_ID + (id % 100_000).toInt(),
                Notification.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(title.ifBlank { "Lembrete" })
                    .setContentText(note.ifBlank { "Marcado no calendário do Série Feita." })
                    .setAutoCancel(true)
                    .setCategory(Notification.CATEGORY_REMINDER)
                    .setContentIntent(open)
                    .build())
        }
    }

    private fun channel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Lembretes do calendário", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Avisos dos compromissos que você marcou no calendário"
                enableVibration(true)
            })
    }

    private fun pending(context: Context, id: Long, event: CalendarEvent?): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).setAction("br.com.meutreino.LEMBRETE.$id")
        if (event != null) intent.putExtra("id", event.id).putExtra("title", event.title).putExtra("note", event.note)
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Lê os compromissos do banco e agenda tudo de novo. Usado depois de ligar o aparelho ou atualizar o app. */
    fun resync(context: Context, done: () -> Unit = {}) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                sync(context, TrainingDatabase.get(context).trainingDao().allEvents())
            } catch (_: Exception) {
            } finally {
                done()
            }
        }
    }
}

/** O alarme de um compromisso disparou: mostra o aviso e agenda a próxima repetição. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Reminders.show(context, intent.getLongExtra("id", 0), intent.getStringExtra("title").orEmpty(),
            intent.getStringExtra("note").orEmpty())
        val result = goAsync()
        Reminders.resync(context) { result.finish() }
    }
}

/** Os alarmes do sistema somem quando o aparelho reinicia ou o app é atualizado. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val result = goAsync()
        Reminders.resync(context) { result.finish() }
    }
}
