package hu.sleepy.zbxmobile

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Exportfájlból beolvasott szerver (jelszó nélkül). */
data class ImportedServer(val name: String, val url: String, val user: String, val color: Int, val enabled: Boolean)

class ImportData(val settings: JSONObject?, val servers: List<ImportedServer>)

object Transfer {
    const val FORMAT = 1
    private const val APP_ID = "hu.sleepy.zbxmobile"

    /** A beállítások és a szerverek JSON-ban. Jelszót (szerver, SMTP) szándékosan nem tartalmaz. */
    fun export(ctx: Context, servers: List<Server>): String {
        val p = Prefs(ctx)
        val st = JSONObject()
            .put("enabled", p.enabled).put("mode", p.mode)
            .put("startm", p.startMin).put("endm", p.endMin).put("weekdays", p.weekdaysOnly)
            .put("minsev", p.minSeverity).put("interval", p.intervalSec)
            .put("mailscript", p.mailScript).put("mailmode", p.mailMode)
            .put("theme", p.theme).put("httpvpn", p.httpOverVpn)
        val arr = JSONArray()
        servers.forEach {
            arr.put(JSONObject().put("name", it.name).put("url", it.url).put("user", it.user)
                .put("color", it.color).put("enabled", it.enabled))
        }
        return JSONObject().put("app", APP_ID).put("format", FORMAT)
            .put("settings", st).put("servers", arr).toString(2)
    }

    fun parse(text: String): ImportData {
        val o = try { JSONObject(text) } catch (_: Exception) {
            throw IllegalArgumentException("Ez nem érvényes exportfájl.")
        }
        require(o.optString("app") == APP_ID) { "Ez nem Zabbix Mobile exportfájl." }
        require(o.optInt("format", 0) in 1..FORMAT) { "Ismeretlen vagy újabb fájlformátum." }
        val arr = o.optJSONArray("servers") ?: JSONArray()
        val list = (0 until arr.length()).mapNotNull { i ->
            val s = arr.optJSONObject(i) ?: return@mapNotNull null
            val url = s.optString("url").trim()
            val user = s.optString("user").trim()
            if (url.isEmpty() || user.isEmpty()) null
            else ImportedServer(s.optString("name").trim().ifBlank { url }, normalizeUrl(url), user,
                s.optInt("color", 0).coerceIn(0, PALETTE.size - 1), s.optBoolean("enabled", true))
        }
        return ImportData(o.optJSONObject("settings"), list)
    }

    /** Csak ismert kulcsokat vesz át, érvényes tartományra szűrve. */
    fun applySettings(p: Prefs, s: JSONObject) {
        if (s.has("enabled")) p.enabled = s.optBoolean("enabled", p.enabled)
        if (s.has("mode")) p.mode = s.optInt("mode", p.mode).coerceIn(0, 1)
        if (s.has("startm")) p.startMin = s.optInt("startm", p.startMin).coerceIn(0, 1439)
        if (s.has("endm")) p.endMin = s.optInt("endm", p.endMin).coerceIn(0, 1439)
        if (s.has("weekdays")) p.weekdaysOnly = s.optBoolean("weekdays", p.weekdaysOnly)
        if (s.has("minsev")) p.minSeverity = s.optInt("minsev", p.minSeverity).coerceIn(0, 5)
        if (s.has("interval")) p.intervalSec = s.optInt("interval", p.intervalSec).coerceIn(15, 600)
        if (s.has("mailscript")) s.optString("mailscript").trim().take(100).takeIf { it.isNotEmpty() }?.let { p.mailScript = it }
        if (s.has("mailmode")) p.mailMode = s.optInt("mailmode", p.mailMode).coerceIn(0, 1)
        if (s.has("theme")) p.theme = s.optInt("theme", p.theme).coerceIn(0, 2)
        if (s.has("httpvpn")) p.httpOverVpn = s.optBoolean("httpvpn", p.httpOverVpn)
    }
}
