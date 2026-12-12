package com.arrullo.app.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.arrullo.app.R
import com.arrullo.app.container
import com.arrullo.app.data.EventEntity
import com.arrullo.app.data.EventType
import com.arrullo.app.data.Fmt
import com.arrullo.app.data.Repository
import com.arrullo.app.data.Timers
import com.arrullo.app.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Notificación fija con cronómetro vivo mientras hay una toma, extracción o sueño en curso. */
object TimerNotifier {
    private const val CHANNEL = "timers"
    private const val TAG = "arrullo_timer"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL, context.getString(R.string.channel_timers), NotificationManager.IMPORTANCE_LOW)
            .apply { setShowBadge(false) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    suspend fun refresh(context: Context, repo: Repository) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val active = runCatching { repo.activeInFamily() }.getOrDefault(emptyList())
        val activeIds = active.map { it.id.hashCode() }.toSet()
        nm.activeNotifications
            .filter { it.tag == TAG && it.id !in activeIds }
            .forEach { nm.cancel(TAG, it.id) }
        if (!canNotify(context)) return
        val now = System.currentTimeMillis()
        for (e in active) {
            val babyName = repo.database.babies().get(e.babyId)?.name ?: ""
            try {
                nm.notify(TAG, e.id.hashCode(), build(context, e, babyName, now))
            } catch (_: SecurityException) {
                return
            }
        }
    }

    private fun build(context: Context, e: EventEntity, babyName: String, now: Long): android.app.Notification {
        val type = EventType.of(e.type)
        val d = Timers.json(e)
        val running = Timers.isRunning(d)
        val elapsed = Timers.durationMs(e, now)
        val detail = when (type) {
            EventType.BREAST -> {
                val (l, r) = Timers.breastElapsed(d, now)
                val side = if (d.optString("side") == "L") "izquierdo" else "derecho"
                "Lado $side · Izq ${Fmt.clock(l)} · Der ${Fmt.clock(r)}"
            }
            EventType.SLEEP -> "Durmiendo"
            else -> type.label
        }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_arrullo)
            .setContentTitle("${type.emoji} ${type.label} · $babyName")
            .setContentText(if (running) detail else "En pausa · ${Fmt.clock(elapsed)}")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setContentIntent(open)
        if (running) b.setUsesChronometer(true).setShowWhen(true).setWhen(now - elapsed) else b.setShowWhen(false)
        b.addAction(0, if (running) "Pausar" else "Reanudar", action(context, e, TimerActionReceiver.TOGGLE))
        if (type == EventType.BREAST) b.addAction(0, "Cambiar lado", action(context, e, TimerActionReceiver.SWITCH))
        b.addAction(0, "Terminar", action(context, e, TimerActionReceiver.STOP))
        return b.build()
    }

    private fun action(context: Context, e: EventEntity, what: String): PendingIntent {
        val intent = Intent(context, TimerActionReceiver::class.java)
            .setAction(what)
            .putExtra(TimerActionReceiver.EXTRA_ID, e.id)
        return PendingIntent.getBroadcast(
            context, (e.id + what).hashCode(), intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

class TimerActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_ID) ?: return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repo = context.container.repo
                val e = repo.getEvent(id)
                if (e != null && e.endAt == null && !e.deleted) {
                    when (intent.action) {
                        TOGGLE -> repo.togglePause(e)
                        STOP -> repo.stopTimer(e)
                        SWITCH -> {
                            val side = if (Timers.json(e).optString("side") == "L") "R" else "L"
                            repo.breastTap(e.babyId, side)
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_ID = "event_id"
        const val TOGGLE = "com.arrullo.app.TIMER_TOGGLE"
        const val STOP = "com.arrullo.app.TIMER_STOP"
        const val SWITCH = "com.arrullo.app.TIMER_SWITCH"
    }
}
