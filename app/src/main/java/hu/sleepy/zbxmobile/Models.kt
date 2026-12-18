package hu.sleepy.zbxmobile

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import java.util.UUID

val PALETTE = longArrayOf(0xFF43A047, 0xFF1E88E5, 0xFFFB8C00, 0xFF8E24AA, 0xFF00ACC1, 0xFFD81B60, 0xFF6D4C41, 0xFF546E7A)

data class Server(
    val id: String, val name: String, val url: String, val user: String, val password: String,
    val color: Int = 0, val smtpPass: String = "", val enabled: Boolean = true
)

data class Problem(
    val serverId: String, val serverName: String, val eventId: String, val name: String,
    val severity: Int, val clock: Long, val acked: Boolean, val host: String, val color: Int = 0,
    val triggerId: String = "", val manualClose: Boolean = false
)

data class Item(val id: String, val name: String, val units: String, val valueType: Int)
data class ItemVal(val name: String, val units: String, val valueType: Int, val last: String)
data class Pt(val t: Long, val v: Double)
data class Series(val item: Item, val pts: List<Pt>)
data class MailUser(val userId: String, val label: String, val addresses: List<String>)

/** Az E-mail médiatípus SMTP beállításai (mediatype.get). security: 0 nincs, 1 STARTTLS, 2 SSL/TLS. */
data class SmtpCfg(
    val host: String, val port: Int, val security: Int, val from: String, val helo: String,
    val auth: Boolean, val user: String, val verifyPeer: Boolean
)

class NeedSmtpPass(val user: String) : Exception("SMTP jelszó szükséges")

data class TriggerInfo(
    val serverId: String, val serverName: String, val color: Int, val triggerId: String,
    val name: String, val host: String, val priority: Int, val value: Int, val lastchange: Long,
    val items: List<ItemVal>
)

val SEVERITIES = listOf("Nincs besorolás", "Információ", "Figyelmeztetés", "Átlagos", "Magas", "Katasztrófa")
val EMAIL_RE = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

fun fmtMin(m: Int) = String.format(Locale.US, "%02d:%02d", (m / 60) % 24, m % 60)

fun normalizeUrl(raw: String): String {
    var u = raw.trim().trimEnd('/')
    if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://$u"
    return u
}

fun downsample(l: List<Pt>, n: Int = 300): List<Pt> {
    if (l.size <= n) return l
    val k = Math.ceil(l.size / n.toDouble()).toInt()
    return l.chunked(k).map { c -> Pt(c[c.size / 2].t, c.map { it.v }.average()) }
}

fun fmtVal(v: Double, u: String): String {
    fun f(x: Double) = String.format(Locale.US, "%.2f", x).trimEnd('0').trimEnd('.')
    if (u !in setOf("B", "Bps", "bps", "b")) return f(v) + if (u.isBlank()) "" else " $u"
    val base = if (u == "B" || u == "Bps") 1024.0 else 1000.0
    var x = v; var i = 0
    val pre = listOf("", "K", "M", "G", "T")
    while (Math.abs(x) >= base && i < 4) { x /= base; i++ }
    return f(x) + " " + pre[i] + u
}

fun itemDisplay(i: ItemVal): String {
    if (i.last.isBlank()) return "—"
    if (i.valueType == 0 || i.valueType == 3) i.last.toDoubleOrNull()?.let { return fmtVal(it, i.units) }
    return i.last.take(60)
}

class ServerStore(ctx: Context) {
    private val sp: SharedPreferences = EncryptedSharedPreferences.create(
        ctx, "servers_secure",
        MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun all(): List<Server> {
        val arr = JSONArray(sp.getString("servers", "[]"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Server(o.getString("id"), o.getString("name"), o.getString("url"), o.getString("user"),
                o.getString("password"), o.optInt("color", it % PALETTE.size), o.optString("smtpPass", ""),
                o.optBoolean("enabled", true))
        }
    }

    private fun save(list: List<Server>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("name", it.name).put("url", it.url)
                .put("user", it.user).put("password", it.password).put("color", it.color)
                .put("smtpPass", it.smtpPass).put("enabled", it.enabled))
        }
        sp.edit().putString("servers", arr.toString()).apply()
    }

    fun add(name: String, url: String, user: String, pass: String) {
        val cur = all()
        val free = PALETTE.indices.firstOrNull { c -> cur.none { it.color == c } } ?: (cur.size % PALETTE.size)
        save(cur + Server(UUID.randomUUID().toString(), name, url, user, pass, free))
    }

    fun setColor(id: String, color: Int) = save(all().map { if (it.id == id) it.copy(color = color) else it })
    fun setSmtpPass(id: String, pass: String) = save(all().map { if (it.id == id) it.copy(smtpPass = pass) else it })
    /** Importált szerver mentése a megadott jelszóval (a szín és az aktív állapot az exportfájlból jön). */
    fun addImported(n: ImportedServer, pass: String) {
        save(all() + Server(UUID.randomUUID().toString(), n.name, n.url, n.user, pass,
            n.color.coerceIn(0, PALETTE.size - 1), "", n.enabled))
    }
    fun setEnabled(id: String, on: Boolean) = save(all().map { if (it.id == id) it.copy(enabled = on) else it })
    fun remove(id: String) = save(all().filter { it.id != id })
    fun find(id: String) = all().firstOrNull { it.id == id }
}

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
    var enabled: Boolean get() = sp.getBoolean("enabled", true); set(v) = sp.edit().putBoolean("enabled", v).apply()
    var mode: Int get() = sp.getInt("mode", 0); set(v) = sp.edit().putInt("mode", v).apply()
    /** Munkaidő kezdete/vége az éjfél óta eltelt percekben (pl. 7:30 = 450). */
    var startMin: Int get() = sp.getInt("startm", sp.getInt("start", 7) * 60); set(v) = sp.edit().putInt("startm", v).apply()
    var endMin: Int get() = sp.getInt("endm", sp.getInt("end", 17) * 60); set(v) = sp.edit().putInt("endm", v).apply()
    var weekdaysOnly: Boolean get() = sp.getBoolean("weekdays", true); set(v) = sp.edit().putBoolean("weekdays", v).apply()
    var minSeverity: Int get() = sp.getInt("minsev", 2); set(v) = sp.edit().putInt("minsev", v).apply()
    var intervalSec: Int get() = sp.getInt("interval", 60); set(v) = sp.edit().putInt("interval", v).apply()
    var mailScript: String get() = sp.getString("mailscript", "ZbxMobile e-mail") ?: "ZbxMobile e-mail"
        set(v) = sp.edit().putString("mailscript", v).apply()
    /** 0 = SMTP az appból (tartalék), 1 = Zabbix globális szkript: a levelet a Zabbix szerver küldi (alapértelmezett) */
    var mailMode: Int get() = sp.getInt("mailmode", 1); set(v) = sp.edit().putInt("mailmode", v).apply()
    /** Megjelenés: 0 = rendszer, 1 = világos, 2 = sötét */
    var theme: Int get() = sp.getInt("theme", 0); set(v) = sp.edit().putInt("theme", v).apply()
    /** Sima HTTP engedélyezése, ha a szerver a VPN-en át érhető el */
    var httpOverVpn: Boolean get() = sp.getBoolean("httpvpn", true); set(v) = sp.edit().putBoolean("httpvpn", v).apply()

    fun inWindow(): Boolean {
        if (mode == 0) return true
        val c = Calendar.getInstance()
        val dow = c.get(Calendar.DAY_OF_WEEK)
        if (weekdaysOnly && (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY)) return false
        val m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        return when {
            startMin == endMin -> true
            startMin < endMin -> m in startMin until endMin
            else -> m >= startMin || m < endMin
        }
    }
}

/** Eltelt idő emberbarát alakban: "most", "5 perce", "2 órája", "3 napja". */
fun ago(clockSec: Long, nowSec: Long = System.currentTimeMillis() / 1000): String {
    val d = (nowSec - clockSec).coerceAtLeast(0)
    return when {
        d < 60 -> "most"
        d < 3600 -> "${d / 60} perce"
        d < 86400 -> "${d / 3600} órája"
        else -> "${d / 86400} napja"
    }
}
