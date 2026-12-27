package hu.sleepy.zbxmobile

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val version: String,
    val notes: String,
    val pageUrl: String,
    val apkName: String,
    val apkUrl: String,
    val sumsUrl: String?,
    val size: Long,
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val version: String) : UpdateState
    data class Available(val info: ReleaseInfo) : UpdateState
    /** Az Android „ismeretlen forrásból való telepítés" engedélye még hiányzik. */
    data class NeedsPermission(val info: ReleaseInfo) : UpdateState
    data class Downloading(val percent: Int) : UpdateState
    /** Az új APK más kulccsal van aláírva, ezért csak a régi eltávolítása után telepíthető. */
    data class NeedsCleanInstall(val info: ReleaseInfo, val apk: File) : UpdateState
    data object Installing : UpdateState
    data class Error(val message: String) : UpdateState
}

/**
 * Önfrissítés a GitHub legfrissebb kiadásából (REPO_URL/releases).
 * A letöltött APK-t a kiadás SHA256SUMS.txt fájlával ellenőrizzük, a telepítést az Android rendszertelepítője végzi,
 * ami csak az eredetivel azonos kulccsal aláírt csomagot enged felülre telepíteni (a beállítások és a szerverek megmaradnak).
 * Az app csak akkor csatlakozik a GitHubhoz, ha a felhasználó elindítja a frissítés-keresést.
 */
object Updater {
    private val REPO = REPO_URL.removePrefix("https://github.com/")
    private val API = "https://api.github.com/repos/$REPO/releases/latest"

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun installedVersion(ctx: Context): String =
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"

    /** Pozitív, ha a > b. Az előzetes verzió (pl. 1.2.0-rc1) a végleges előtt van. */
    fun compare(a: String, b: String): Int {
        fun core(v: String) = v.removePrefix("v").substringBefore('+').substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val x = core(a)
        val y = core(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        val pa = a.contains('-')
        val pb = b.contains('-')
        return when {
            pa == pb -> 0
            pa -> -1
            else -> 1
        }
    }

    private fun request(url: String): Request.Builder {
        require(url.startsWith("https://")) { "Csak HTTPS cím engedélyezett" }
        return Request.Builder().url(url).header("User-Agent", "ZabbixMobile-updater")
    }

    suspend fun check(ctx: Context): UpdateState = withContext(Dispatchers.IO) {
        try {
            val req = request(API).header("Accept", "application/vnd.github+json").build()
            http.newCall(req).execute().use { r ->
                if (r.code == 404) return@withContext UpdateState.Error("Még nincs közzétett kiadás (vagy a tároló nem nyilvános).")
                if (r.code == 403) return@withContext UpdateState.Error("A GitHub átmenetileg korlátozta a lekérdezést, próbáld később.")
                if (!r.isSuccessful) return@withContext UpdateState.Error("A GitHub nem válaszol (HTTP ${r.code}).")
                val j = JSONObject(r.body!!.string())
                val tag = j.getString("tag_name").removePrefix("v")
                val installed = installedVersion(ctx)
                if (compare(tag, installed) <= 0) return@withContext UpdateState.UpToDate(installed)

                val assets = j.getJSONArray("assets")
                var apk: JSONObject? = null
                var sums: String? = null
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    val n = a.getString("name")
                    if (n.endsWith(".apk")) apk = a
                    if (n == "SHA256SUMS.txt") sums = a.getString("browser_download_url")
                }
                val a = apk ?: return@withContext UpdateState.Error("A kiadáshoz nincs APK csatolva.")
                UpdateState.Available(
                    ReleaseInfo(tag, j.optString("body"), j.optString("html_url"), a.getString("name"), a.getString("browser_download_url"), sums, a.optLong("size"))
                )
            }
        } catch (e: Exception) {
            UpdateState.Error("Nem sikerült a keresés: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /** Letölti és ellenőrzi az APK-t. Hibánál kivételt dob (a hibás fájlt törli). */
    suspend fun download(ctx: Context, info: ReleaseInfo, onProgress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val out = File(dir, info.apkName)
        val md = MessageDigest.getInstance("SHA-256")

        http.newCall(request(info.apkUrl).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Letöltési hiba: HTTP ${r.code}")
            val body = r.body!!
            val total = body.contentLength().takeIf { it > 0 } ?: info.size
            body.byteStream().use { input ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var last = -1
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        o.write(buf, 0, n)
                        md.update(buf, 0, n)
                        done += n
                        if (total > 0) {
                            val p = (done * 100 / total).toInt().coerceIn(0, 100)
                            if (p != last) { last = p; onProgress(p) }
                        }
                    }
                }
            }
        }

        val actual = md.digest().joinToString("") { "%02x".format(it) }
        info.sumsUrl?.let { url ->
            val text = http.newCall(request(url).build()).execute().use { it.body!!.string() }
            val expected = text.lineSequence().map { it.trim().split(Regex("\\s+"), 2) }
                .firstOrNull { it.size == 2 && it[1].trimStart('*') == info.apkName }?.get(0)?.lowercase()
            if (expected == null || expected != actual) {
                out.delete()
                throw IOException("Az ellenőrző összeg nem egyezik, a letöltött fájlt eldobtam.")
            }
        }
        out
    }

    /**
     * Egyezik-e a letöltött APK aláírása a telepítettével? Ha nem, az Android nem engedi a felülre telepítést.
     * null = nem sikerült megállapítani (ilyenkor a normál telepítést próbáljuk).
     */
    @Suppress("DEPRECATION")
    fun signaturesMatch(ctx: Context, apk: File): Boolean? = runCatching {
        val pm = ctx.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        fun sigs(i: PackageInfo?): Set<String>? =
            if (Build.VERSION.SDK_INT >= 28) i?.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet()
            else i?.signatures?.map { it.toCharsString() }?.toSet()
        val installed = sigs(pm.getPackageInfo(ctx.packageName, flags))
        val archive = sigs(pm.getPackageArchiveInfo(apk.path, flags))
        if (installed == null || archive == null) null else installed == archive
    }.getOrNull()

    /** Fájl mentése a nyilvános Letöltések mappába (az app eltávolítása után is megmarad). Visszatér a fájl nevével. */
    fun saveToDownloads(ctx: Context, name: String, mime: String, writer: (java.io.OutputStream) -> Unit): String {
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("A Letöltések mappa nem írható.")
            ctx.contentResolver.openOutputStream(uri)!!.use(writer)
        } else {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).apply { mkdirs() }
            File(dir, name).outputStream().use(writer)
        }
        return name
    }

    /** Az app eltávolítása (a rendszer megerősítést kér). */
    fun uninstallSelf(ctx: Context) {
        ctx.startActivity(
            Intent(Intent.ACTION_DELETE, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Az Android-ban az „ismeretlen forrásból való telepítés" engedélyét alkalmanként külön kell megadni. */
    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(ctx: Context) {
        ctx.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun install(ctx: Context, apk: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", apk)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
