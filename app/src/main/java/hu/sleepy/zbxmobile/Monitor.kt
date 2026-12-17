package hu.sleepy.zbxmobile

import android.annotation.SuppressLint
import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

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

    private fun downId(s: Server) = ("down_" + s.id).hashCode()

    @SuppressLint("MissingPermission")
    fun down(c: Context, s: Server, reason: String) {
        val nid = downId(s)
        val open = PendingIntent.getActivity(c, nid, Intent(c, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = "${s.name}: $reason"
        val n = NotificationCompat.Builder(c, CH_ALERT)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setColor(PALETTE[s.color.coerceIn(0, PALETTE.size - 1)].toInt())
            .setContentTitle("Zabbix szerver nem elérhető")
            .setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH).build()
        try { NotificationManagerCompat.from(c).notify(nid, n) } catch (_: SecurityException) {}
    }

    fun cancelDown(c: Context, s: Server) = NotificationManagerCompat.from(c).cancel(downId(s))
}

object Poller {
    /** Ennyi egymást követő sikertelen lekérdezés után jelzünk, hogy a szerver nem elérhető. */
    private const val DOWN_AFTER = 3

    private fun health(ctx: Context) = ctx.getSharedPreferences("health", Context.MODE_PRIVATE)

    /** Van-e egyáltalán hálózata a telefonnak (ha nincs, nem a szerver a hibás). */
    private fun online(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return true
        val net = cm.activeNetwork ?: return false
        return cm.getNetworkCapabilities(net)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    private fun reason(e: Exception): String {
        val r = when (e) {
            is UnknownHostException -> "a hostnév nem oldható fel"
            is SocketTimeoutException -> "időtúllépés"
            is ConnectException -> "a kapcsolat nem hozható létre"
            is SSLException -> "TLS/tanúsítvány hiba"
            is ZbxException -> e.message.orEmpty().lineSequence().firstOrNull().orEmpty()
            else -> e.message?.lineSequence()?.firstOrNull() ?: e.javaClass.simpleName
        }
        return r.take(120)
    }

    /** Inaktívvá tett szerver állapotának törlése: visszakapcsoláskor az első lekérdezés csendes lesz. */
    fun forget(ctx: Context, server: Server) {
        ctx.getSharedPreferences("seen", Context.MODE_PRIVATE).edit().remove("seen_" + server.id).apply()
        health(ctx).edit().remove("fail_" + server.id).remove("down_" + server.id).apply()
        Notifier.cancelDown(ctx, server)
    }

    private fun markUp(ctx: Context, server: Server) {
        val h = health(ctx)
        val fk = "fail_" + server.id
        val dk = "down_" + server.id
        if (!h.contains(fk) && !h.contains(dk)) return
        if (h.getBoolean(dk, false)) Notifier.cancelDown(ctx, server)
        h.edit().remove(fk).remove(dk).apply()
    }

    private fun markFailed(ctx: Context, server: Server, e: Exception, inWin: Boolean) {
        if (!online(ctx)) return
        val h = health(ctx)
        val n = (h.getInt("fail_" + server.id, 0) + 1).coerceAtMost(1000)
        h.edit().putInt("fail_" + server.id, n).apply()
        if (n >= DOWN_AFTER && inWin && !h.getBoolean("down_" + server.id, false)) {
            Notifier.down(ctx, server, reason(e))
            h.edit().putBoolean("down_" + server.id, true).apply()
        }
    }

    fun pollOnce(ctx: Context) {
        val prefs = Prefs(ctx)
        val inWin = prefs.inWindow()
        val sp = ctx.getSharedPreferences("seen", Context.MODE_PRIVATE)
        for (server in ServerStore(ctx).all().filter { it.enabled }) {
            val probs = try {
                ZabbixApi.problems(server).also { markUp(ctx, server) }
            } catch (e: Exception) {
                markFailed(ctx, server, e, inWin); continue
            }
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
