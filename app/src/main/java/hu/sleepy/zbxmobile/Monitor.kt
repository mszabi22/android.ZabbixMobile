package hu.sleepy.zbxmobile

import android.annotation.SuppressLint
import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*

object Notifier {
    const val CH_ALERT = "alerts"
    const val CH_SVC = "service"

    fun ensureChannels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_ALERT, "Zabbix riasztások", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_SVC, "Háttérfigyelés", NotificationManager.IMPORTANCE_MIN))
    }

    fun foreground(c: Context): Notification = NotificationCompat.Builder(c, CH_SVC)
        .setSmallIcon(android.R.drawable.stat_notify_sync).setContentTitle("Zabbix figyelés aktív")
        .setOngoing(true).setPriority(NotificationCompat.PRIORITY_MIN).build()

    @SuppressLint("MissingPermission")
    fun problem(c: Context, p: Problem) {
        val nid = (p.serverId + p.eventId).hashCode()
        val open = PendingIntent.getActivity(c, nid, Intent(c, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val ack = PendingIntent.getBroadcast(c, nid, Intent(c, AckReceiver::class.java)
            .putExtra("sid", p.serverId).putExtra("eid", p.eventId).putExtra("nid", nid),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(c, CH_ALERT)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setColor(PALETTE[p.color.coerceIn(0, PALETTE.size - 1)].toInt())
            .setContentTitle("[${SEVERITIES[p.severity.coerceIn(0, 5)]}] ${p.host}")
            .setContentText(p.name).setSubText(p.serverName)
            .setStyle(NotificationCompat.BigTextStyle().bigText(p.name))
            .setContentIntent(open).setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(0, "Nyugtáz", ack).build()
        try { NotificationManagerCompat.from(c).notify(nid, n) } catch (_: SecurityException) {}
    }
}

object Poller {
    fun pollOnce(ctx: Context) {
        val prefs = Prefs(ctx)
        val inWin = prefs.inWindow()
        val sp = ctx.getSharedPreferences("seen", Context.MODE_PRIVATE)
        for (server in ServerStore(ctx).all()) {
            val probs = try { ZabbixApi.problems(server) } catch (_: Exception) { continue }
            val key = "seen_" + server.id
            val seen = sp.getStringSet(key, null)
            if (seen == null) {
                sp.edit().putStringSet(key, probs.map { it.eventId }.toSet()).apply(); continue
            }
            val ns = seen.toMutableSet()
            for (p in probs) {
                if (p.eventId in seen || p.severity < prefs.minSeverity) continue
                if (inWin) { Notifier.problem(ctx, p); ns.add(p.eventId) }
            }
            ns.retainAll(probs.map { it.eventId }.toSet())
            sp.edit().putStringSet(key, ns).apply()
        }
    }
}

class MonitorService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Notifier.ensureChannels(this)
        ServiceCompat.startForeground(this, 1, Notifier.foreground(this),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        if (job == null) job = scope.launch {
            while (isActive) {
                try { Poller.pollOnce(applicationContext) } catch (_: Exception) {}
                delay(Prefs(applicationContext).intervalSec.coerceAtLeast(15) * 1000L)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}

class AckReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val sid = i.getStringExtra("sid") ?: return
        val eid = i.getStringExtra("eid") ?: return
        val nid = i.getIntExtra("nid", 0)
        val pr = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ServerStore(c).find(sid)?.let { ZabbixApi.acknowledge(it, eid, "") }
                NotificationManagerCompat.from(c).cancel(nid)
            } catch (_: Exception) {
            } finally { pr.finish() }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (Prefs(c).enabled) ContextCompat.startForegroundService(c, Intent(c, MonitorService::class.java))
    }
}
