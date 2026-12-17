package hu.sleepy.zbxmobile

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class ZbxException(msg: String, val auth: Boolean = false) : Exception(msg)

object ZabbixApi {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS)
        .followSslRedirects(false) // HTTP és HTTPS közötti átirányítást nem követünk (visszaminősítés ellen)
        .build()

    private class Sess(val token: String, val bearer: Boolean)
    private val sessions = ConcurrentHashMap<String, Sess>()

    /** Sima HTTP csak akkor, ha be van kapcsolva a beállítás, és a szerver a VPN-en át érhető el. */
    private fun checkTransport(url: String) {
        val u = url.toHttpUrl()
        if (u.isHttps) return
        val ctx = ZbxApp.instance
        if (!Prefs(ctx).httpOverVpn)
            throw ZbxException("Sima HTTP kapcsolat nem engedélyezett. Használj HTTPS-t, vagy kapcsold be a Beállítások → Kapcsolat alatt a HTTP-t VPN-en belül.")
        if (!Net.vpnCovers(ctx, u.host))
            throw ZbxException("Sima HTTP csak aktív VPN-kapcsolaton belül engedélyezett, és a(z) ${u.host} címnek a VPN-en át kell elérhetőnek lennie. Csatlakozz a VPN-hez, vagy használj HTTPS-t.")
    }

    private fun rpc(base: String, method: String, params: Any, s: Sess?): Any {
        val body = JSONObject().put("jsonrpc", "2.0").put("method", method).put("params", params).put("id", 1)
        if (s != null && !s.bearer) body.put("auth", s.token)
        val url = base.trimEnd('/') + "/api_jsonrpc.php"
        checkTransport(url)
        val rb = Request.Builder().url(url)
            .post(body.toString().toRequestBody("application/json-rpc".toMediaType()))
        if (s != null && s.bearer) rb.header("Authorization", "Bearer ${s.token}")
        client.newCall(rb.build()).execute().use { r ->
            val txt = r.body?.string().orEmpty()
            if (r.isRedirect) throw ZbxException("HTTP ${r.code}: átirányítás (${r.header("Location").orEmpty()}). Add meg a végleges címet; a HTTP és HTTPS közötti átirányítást az app biztonsági okból nem követi.")
            if (!r.isSuccessful) throw ZbxException("HTTP ${r.code}")
            val j = try { JSONObject(txt) } catch (e: Exception) { throw ZbxException("Érvénytelen válasz (nem Zabbix API?)") }
            if (j.has("error")) {
                val e = j.getJSONObject("error")
                val m = e.optString("message") + " " + e.optString("data")
                val auth = m.contains("Session terminated", true) || m.contains("Not authori", true) ||
                    m.contains("re-login", true) || m.contains("Not logged in", true)
                throw ZbxException(m.trim(), auth)
            }
            return j.get("result")
        }
    }

    private fun login(server: Server): Sess {
        val ver = rpc(server.url, "apiinfo.version", JSONArray(), null) as String
        val p = ver.split('.')
        val maj = p[0].toIntOrNull() ?: 6
        val min = p.getOrElse(1) { "0" }.filter { it.isDigit() }.toIntOrNull() ?: 0
        val bearer = maj > 6 || (maj == 6 && min >= 4)
        val userKey = if (maj > 5 || (maj == 5 && min >= 4)) "username" else "user"
        val tok = rpc(server.url, "user.login",
            JSONObject().put(userKey, server.user).put("password", server.password), null) as String
        return Sess(tok, bearer).also { sessions[server.id] = it }
    }

    private fun <T> withSession(server: Server, block: (Sess) -> T): T {
        val s = sessions[server.id] ?: login(server)
        return try { block(s) } catch (e: ZbxException) {
            if (!e.auth) throw e
            sessions.remove(server.id)
            block(login(server))
        }
    }

    fun test(server: Server): String {
        login(server)
        return rpc(server.url, "apiinfo.version", JSONArray(), null) as String
    }

    /** Aktív, nyugtázatlan, nem elnyomott problémák engedélyezett triggerrel és hoszttal. */
    fun problems(server: Server): List<Problem> = withSession(server) { s ->
        val arr = rpc(server.url, "problem.get", JSONObject()
            .put("output", "extend").put("acknowledged", false)
            .put("sortfield", JSONArray().put("eventid"))
            .put("sortorder", "DESC").put("limit", 200), s) as JSONArray
        val rows = (0 until arr.length()).map { arr.getJSONObject(it) }
            .filter { it.optString("acknowledged", "0") != "1" && it.optString("suppressed", "0") != "1" }

        fun isTrig(r: JSONObject) = r.optString("source", "0") == "0" && r.optString("object", "0") == "0"
        val trigIds = JSONArray()
        rows.filter { isTrig(it) }.map { it.getString("objectid") }.distinct().forEach { trigIds.put(it) }
        var monitored: Set<String>? = null
        val closable = HashSet<String>()
        if (trigIds.length() > 0) {
            monitored = try {
                val tr = rpc(server.url, "trigger.get", JSONObject().put("triggerids", trigIds)
                    .put("monitored", true)
                    .put("output", JSONArray().put("triggerid").put("manual_close")), s) as JSONArray
                (0 until tr.length()).map { tr.getJSONObject(it) }.onEach {
                    if (it.optString("manual_close", "0") == "1") closable.add(it.getString("triggerid"))
                }.map { it.getString("triggerid") }.toSet()
            } catch (e: ZbxException) { if (e.auth) throw e else null }
        }

        val ids = JSONArray()
        rows.forEach { ids.put(it.getString("eventid")) }
        val hosts = HashMap<String, String>()
        val disabled = HashSet<String>()
        if (ids.length() > 0) {
            val ev = rpc(server.url, "event.get", JSONObject().put("eventids", ids)
                .put("output", JSONArray().put("eventid"))
                .put("selectHosts", JSONArray().put("name").put("status")), s) as JSONArray
            for (i in 0 until ev.length()) {
                val o = ev.getJSONObject(i)
                val id = o.getString("eventid")
                val h = o.optJSONArray("hosts")
                if (h != null && h.length() > 0) {
                    hosts[id] = h.getJSONObject(0).optString("name")
                    if ((0 until h.length()).all { h.getJSONObject(it).optString("status", "0") == "1" }) disabled.add(id)
                }
            }
        }
        rows.filter { r ->
            val trigOk = monitored == null || !isTrig(r) || r.getString("objectid") in monitored
            trigOk && r.getString("eventid") !in disabled
        }.map {
            val id = it.getString("eventid")
            Problem(server.id, server.name, id, it.optString("name"), it.optString("severity", "0").toInt(),
                it.optString("clock", "0").toLong(), false, hosts[id].orEmpty(), server.color,
                if (isTrig(it)) it.getString("objectid") else "",
                isTrig(it) && it.getString("objectid") in closable)
        }
    }

    fun triggers(server: Server): List<TriggerInfo> = withSession(server) { s ->
        val arr = rpc(server.url, "trigger.get", JSONObject()
            .put("output", JSONArray().put("triggerid").put("description").put("priority").put("value").put("lastchange"))
            .put("monitored", true).put("expandDescription", true)
            .put("selectHosts", JSONArray().put("name"))
            .put("selectItems", JSONArray().put("itemid").put("name").put("units").put("value_type").put("lastvalue"))
            .put("sortfield", JSONArray().put("priority")).put("sortorder", "DESC").put("limit", 1000), s) as JSONArray
        (0 until arr.length()).map { arr.getJSONObject(it) }.map { o ->
            val h = o.optJSONArray("hosts")
            val its = o.optJSONArray("items") ?: JSONArray()
            TriggerInfo(server.id, server.name, server.color, o.getString("triggerid"),
                o.optString("description"),
                if (h != null && h.length() > 0) h.getJSONObject(0).optString("name") else "?",
                o.optString("priority", "0").toInt(), o.optString("value", "0").toInt(),
                o.optString("lastchange", "0").toLong(),
                (0 until its.length()).map { its.getJSONObject(it) }.map {
                    ItemVal(it.optString("name"), it.optString("units"), it.optString("value_type", "0").toInt(),
                        it.optString("lastvalue"))
                })
        }
    }

    fun items(server: Server, triggerId: String): List<Item> = withSession(server) { s ->
        if (triggerId.isBlank()) return@withSession emptyList<Item>()
        val tr = rpc(server.url, "trigger.get", JSONObject().put("triggerids", JSONArray().put(triggerId))
            .put("output", JSONArray().put("triggerid"))
            .put("selectItems", JSONArray().put("itemid").put("name").put("units").put("value_type")), s) as JSONArray
        if (tr.length() == 0) return@withSession emptyList<Item>()
        val its = tr.getJSONObject(0).optJSONArray("items") ?: JSONArray()
        (0 until its.length()).map { its.getJSONObject(it) }
            .map { Item(it.getString("itemid"), it.optString("name"), it.optString("units"), it.optString("value_type", "0").toInt()) }
            .filter { it.valueType == 0 || it.valueType == 3 }.take(4)
    }

    fun series(server: Server, item: Item, from: Long, trend: Boolean): List<Pt> = withSession(server) { s ->
        val p = JSONObject().put("itemids", JSONArray().put(item.id)).put("time_from", from)
        if (trend) {
            val a = rpc(server.url, "trend.get", p.put("output", JSONArray().put("clock").put("value_avg")), s) as JSONArray
            (0 until a.length()).map { a.getJSONObject(it) }
                .mapNotNull { o -> o.optString("value_avg").toDoubleOrNull()?.let { Pt(o.getString("clock").toLong(), it) } }
                .sortedBy { it.t }
        } else {
            val a = rpc(server.url, "history.get", p.put("history", item.valueType)
                .put("output", JSONArray().put("clock").put("value"))
                .put("sortfield", "clock").put("sortorder", "DESC").put("limit", 5000), s) as JSONArray
            (0 until a.length()).map { a.getJSONObject(it) }
                .mapNotNull { o -> o.optString("value").toDoubleOrNull()?.let { Pt(o.getString("clock").toLong(), it) } }
                .sortedBy { it.t }
        }
    }

    fun acknowledge(server: Server, eventId: String, message: String) = withSession(server) { s ->
        val p = JSONObject().put("eventids", JSONArray().put(eventId))
            .put("action", if (message.isBlank()) 2 else 6)
        if (message.isNotBlank()) p.put("message", message)
        rpc(server.url, "event.acknowledge", p, s)
        Unit
    }

    /** Probléma kézi lezárása (event.acknowledge, action 1; megjegyzéssel 1+4 = 5). Csak "Allow manual close" triggernél megy. */
    fun closeProblem(server: Server, eventId: String, message: String) = withSession(server) { s ->
        val p = JSONObject().put("eventids", JSONArray().put(eventId))
            .put("action", if (message.isBlank()) 1 else 5)
        if (message.isNotBlank()) p.put("message", message)
        try {
            rpc(server.url, "event.acknowledge", p, s)
        } catch (e: ZbxException) {
            val m = e.message.orEmpty()
            if (!e.auth && m.contains("permission", true))
                throw ZbxException("$m\nA Zabbix felhasználó szerepkörében engedélyezni kell a problémák lezárását (Close problems).")
            throw e
        }
        Unit
    }

    /** Probléma elnyomása a megadott időre (event.acknowledge, action 32 + suppress_until; Zabbix 6.4+). */
    fun suppress(server: Server, eventId: String, hours: Int) = withSession(server) { s ->
        val until = System.currentTimeMillis() / 1000 + hours * 3600L
        val p = JSONObject().put("eventids", JSONArray().put(eventId))
            .put("action", 32).put("suppress_until", until)
        try {
            rpc(server.url, "event.acknowledge", p, s)
        } catch (e: ZbxException) {
            val m = e.message.orEmpty()
            if (!e.auth && m.contains("permission", true))
                throw ZbxException("$m\nA Zabbix felhasználó szerepkörében engedélyezni kell a problémák elnyomását (Suppress problems).")
            throw e
        }
        Unit
    }

    fun addMessage(server: Server, eventId: String, message: String) = withSession(server) { s ->
        rpc(server.url, "event.acknowledge", JSONObject().put("eventids", JSONArray().put(eventId))
            .put("action", 4).put("message", message), s)
        Unit
    }

    fun mailUsers(server: Server): List<MailUser> = withSession(server) { s ->
        val us = rpc(server.url, "user.get", JSONObject()
            .put("output", JSONArray().put("userid").put("username").put("name").put("surname"))
            .put("selectMedias", JSONArray().put("sendto").put("active").put("mediatypeid"))
            .put("sortfield", JSONArray().put("username")), s) as JSONArray
        (0 until us.length()).map { us.getJSONObject(it) }.map { u ->
            val full = listOf(u.optString("surname"), u.optString("name")).filter { it.isNotBlank() }.joinToString(" ")
            val login = u.optString("username")
            val addrs = LinkedHashSet<String>()
            val ms = u.optJSONArray("medias") ?: JSONArray()
            for (i in 0 until ms.length()) {
                val m = ms.getJSONObject(i)
                if (m.optString("active", "0") != "0") continue
                val st = m.opt("sendto")
                val list = when (st) {
                    is JSONArray -> (0 until st.length()).map { st.optString(it) }
                    is String -> listOf(st)
                    else -> emptyList()
                }
                list.map { it.trim() }.filter { EMAIL_RE.matches(it) }.forEach { addrs.add(it) }
            }
            MailUser(u.getString("userid"), if (full.isBlank()) login else "$full ($login)", addrs.toList())
        }
    }

    fun smtpConfig(server: Server): SmtpCfg = withSession(server) { s ->
        val a = rpc(server.url, "mediatype.get", JSONObject()
            .put("output", JSONArray().put("mediatypeid").put("name").put("type").put("status")
                .put("smtp_server").put("smtp_port").put("smtp_helo").put("smtp_email")
                .put("smtp_security").put("smtp_verify_peer").put("smtp_authentication").put("username"))
            .put("filter", JSONObject().put("type", 0)), s) as JSONArray
        val o = (0 until a.length()).map { a.getJSONObject(it) }.sortedBy { it.optString("status", "0") }.firstOrNull()
            ?: throw ZbxException("Nincs E-mail típusú médiatípus ezen a szerveren.")
        val auth = o.optString("smtp_authentication", "0")
        if (auth != "0" && auth != "1") throw ZbxException("Ez a hitelesítési mód (pl. OAuth) az appban nem támogatott.")
        SmtpCfg(o.optString("smtp_server"), o.optString("smtp_port", "25").toIntOrNull() ?: 25,
            o.optString("smtp_security", "0").toIntOrNull() ?: 0, o.optString("smtp_email"),
            o.optString("smtp_helo"), auth == "1", o.optString("username"),
            o.optString("smtp_verify_peer", "0") == "1")
    }

    /** Levélküldés a Zabbix szerveren át: "Manual event action" globális szkript, a címzett a {MANUALINPUT}. */
    fun sendMail(server: Server, eventId: String, scriptName: String, address: String): String {
        require(EMAIL_RE.matches(address)) { "Érvénytelen e-mail cím" }
        return withSession(server) { s ->
            val sc = rpc(server.url, "script.get", JSONObject()
                .put("output", JSONArray().put("scriptid").put("name").put("scope"))
                .put("filter", JSONObject().put("name", JSONArray().put(scriptName))), s) as JSONArray
            if (sc.length() == 0) throw ZbxException(
                "Nem található \"$scriptName\" nevű globális szkript ezen a szerveren (lásd README.md).")
            val o = sc.getJSONObject(0)
            if (o.optString("scope") != "4") throw ZbxException(
                "A \"$scriptName\" szkript hatóköre nem \"Manual event action\" (lásd README.md).")
            val res = try {
                rpc(server.url, "script.execute", JSONObject().put("scriptid", o.getString("scriptid"))
                    .put("eventid", eventId).put("manualinput", address), s) as JSONObject
            } catch (e: ZbxException) {
                val m = e.message.orEmpty()
                if (m.contains("permission", true))
                    throw ZbxException("$m\nA Zabbix felhasználó szerepkörében engedélyezni kell a szkriptek futtatását (Execute scripts).")
                throw e
            }
            if (res.optString("response") != "success") {
                val v = res.optString("value")
                throw ZbxException(
                    if (v.contains("EnableGlobalScripts", true) || v.contains("disabled by server configuration", true))
                        "A Zabbix szerveren le van tiltva a globális szkriptek futtatása (EnableGlobalScripts=0). Lásd README.md."
                    else "A szkript futtatása sikertelen: $v")
            }
            res.optString("value")
        }
    }
}
