package hu.sleepy.zbxmobile

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.io.File
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.mail.AuthenticationFailedException

/** A projekt GitHub-oldala (Névjegy). */
const val REPO_URL = "https://github.com/mszabi22/android.ZabbixMobile"

fun serverColor(i: Int) = Color(PALETTE[i.coerceIn(0, PALETTE.size - 1)])

fun sevColor(s: Int) = when (s) {
    5 -> Color(0xFFE45959); 4 -> Color(0xFFE97659); 3 -> Color(0xFFFFA059)
    2 -> Color(0xFFFFC859); 1 -> Color(0xFF7499FF); else -> Color(0xFF97AAB3)
}

class MainVm(app: Application) : AndroidViewModel(app) {
    val store = ServerStore(app)
    val prefs = Prefs(app)
    var servers by mutableStateOf(store.all())
    var themeMode by mutableIntStateOf(prefs.theme)
    var settingsRev by mutableIntStateOf(0)
    var transferMsg by mutableStateOf<String?>(null)
    var pendingImport by mutableStateOf(listOf<ImportedServer>())
    var problems by mutableStateOf(listOf<Problem>())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var failTick by mutableIntStateOf(0)

    var triggers by mutableStateOf(listOf<TriggerInfo>())
    var tLoading by mutableStateOf(false)
    var tError by mutableStateOf<String?>(null)
    var tQuery by mutableStateOf("")
    var tMinSev by mutableIntStateOf(0)
    var tStatus by mutableIntStateOf(0)
    var tServer by mutableStateOf<String?>(null)
    var tGroup by mutableIntStateOf(0)

    var mailTarget by mutableStateOf<Problem?>(null)
    var mailUsers by mutableStateOf(listOf<MailUser>())
    var mailBusy by mutableStateOf(false)
    var mailStatus by mutableStateOf<String?>(null)
    var mailOk by mutableStateOf(false)
    var mailNeedPass by mutableStateOf(false)
    var mailSmtpUser by mutableStateOf("")

    fun refresh() {
        if (loading) return
        viewModelScope.launch {
            loading = true
            val errs = mutableListOf<String>()
            val res = withContext(Dispatchers.IO) {
                servers.filter { it.enabled }.map { s -> async { runCatching { ZabbixApi.problems(s) }.also { r ->
                    r.exceptionOrNull()?.let { errs.add("${s.name}: ${it.message}") } } } }
                    .awaitAll().flatMap { it.getOrDefault(emptyList()) }
            }
            problems = res.sortedByDescending { it.clock }
            error = errs.takeIf { it.isNotEmpty() }?.joinToString("\n")
            loading = false
        }
    }

    fun refreshTriggers() {
        if (tLoading) return
        viewModelScope.launch {
            tLoading = true
            val errs = mutableListOf<String>()
            val res = withContext(Dispatchers.IO) {
                servers.filter { it.enabled }.map { s -> async { runCatching { ZabbixApi.triggers(s) }.also { r ->
                    r.exceptionOrNull()?.let { errs.add("${s.name}: ${it.message}") } } } }
                    .awaitAll().flatMap { it.getOrDefault(emptyList()) }
            }
            triggers = res
            tError = errs.takeIf { it.isNotEmpty() }?.joinToString("\n")
            tLoading = false
        }
    }

    suspend fun graphData(p: Problem, rangeSec: Long): List<Series> = withContext(Dispatchers.IO) {
        val s = servers.first { it.id == p.serverId }
        val items = ZabbixApi.items(s, p.triggerId)
        val from = System.currentTimeMillis() / 1000 - rangeSec
        coroutineScope {
            items.map { it -> async { Series(it, downsample(ZabbixApi.series(s, it, from, rangeSec >= 86400))) } }.awaitAll()
        }
    }

    fun openMail(p: Problem) {
        mailTarget = p; mailUsers = emptyList(); mailStatus = null; mailOk = false; mailNeedPass = false
        val s = servers.firstOrNull { it.id == p.serverId } ?: return
        viewModelScope.launch {
            mailBusy = true
            val r = withContext(Dispatchers.IO) { runCatching { ZabbixApi.mailUsers(s) } }
            mailUsers = r.getOrDefault(emptyList())
            mailStatus = r.exceptionOrNull()?.message
            mailBusy = false
        }
    }

    fun sendMail(p: Problem, u: MailUser, addr: String, newSmtpPass: String? = null) {
        val s = servers.firstOrNull { it.id == p.serverId } ?: return
        viewModelScope.launch {
            mailBusy = true; mailStatus = null; mailOk = false
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    if (prefs.mailMode == 1) {
                        ZabbixApi.sendMail(s, p.eventId, prefs.mailScript, addr)
                    } else {
                        val cfg = ZabbixApi.smtpConfig(s)
                        val pass = newSmtpPass ?: s.smtpPass
                        if (cfg.auth && pass.isBlank()) throw NeedSmtpPass(cfg.user)
                        Mailer.send(cfg, pass, addr, mailSubject(p), mailBody(p, s))
                        if (cfg.auth && newSmtpPass != null) store.setSmtpPass(s.id, newSmtpPass)
                    }
                    runCatching { ZabbixApi.addMessage(s, p.eventId, "E-mail értesítés elküldve: ${u.label} <$addr>") }
                }
            }
            servers = store.all()
            val e = r.exceptionOrNull()
            when {
                e == null -> { mailOk = true; mailNeedPass = false; mailStatus = "Elküldve: ${u.label} <$addr>" }
                e is NeedSmtpPass -> { mailNeedPass = true; mailSmtpUser = e.user
                    mailStatus = "Add meg az SMTP jelszót, majd koppints újra a Küldés gombra." }
                e is AuthenticationFailedException -> { mailNeedPass = true
                    mailStatus = "SMTP hitelesítés sikertelen – add meg újra a jelszót." }
                else -> mailStatus = e.message ?: "Ismeretlen hiba"
            }
            mailBusy = false
        }
    }

    fun addServer(name: String, url: String, user: String, pass: String, done: (String?) -> Unit) {
        viewModelScope.launch {
            val u = normalizeUrl(url)
            val r = withContext(Dispatchers.IO) {
                runCatching { ZabbixApi.test(Server("test", name, u, user, pass)) }
            }
            if (r.isSuccess) {
                store.add(name, u, user, pass); servers = store.all(); done(null); refresh()
                startSvc(getApplication())
            } else done(r.exceptionOrNull()?.message ?: "Ismeretlen hiba")
        }
    }

    fun exportTo(uri: Uri) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val text = Transfer.export(app, servers)
                    val out = app.contentResolver.openOutputStream(uri, "wt") ?: error("A fájl nem írható")
                    out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
            }
            transferMsg = if (r.isSuccess) "A beállítások és a szerverlista exportálva. A fájl jelszót nem tartalmaz."
            else "Az exportálás nem sikerült: ${r.exceptionOrNull()?.message}"
        }
    }

    fun importFrom(uri: Uri) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("A fájl nem olvasható")
                    require(bytes.size <= 1_000_000) { "A fájl túl nagy" }
                    Transfer.parse(bytes.toString(Charsets.UTF_8))
                }
            }
            if (r.isFailure) {
                transferMsg = "Az importálás nem sikerült: ${r.exceptionOrNull()?.message}"
                return@launch
            }
            val data = r.getOrThrow()
            data.settings?.let { Transfer.applySettings(prefs, it) }
            themeMode = prefs.theme
            settingsRev++
            if (prefs.enabled) startSvc(app) else app.stopService(Intent(app, MonitorService::class.java))
            val (dups, fresh) = data.servers.partition { n ->
                servers.any { it.user == n.user && it.url.trimEnd('/').equals(n.url.trimEnd('/'), true) }
            }
            pendingImport = fresh
            transferMsg = buildString {
                append("A beállítások importálva.")
                if (fresh.isNotEmpty()) append(" ${fresh.size} új szerver van a fájlban: a következő ablakokban add meg a jelszavukat.")
                if (dups.isNotEmpty()) append(" ${dups.size} szerver már szerepelt, ezeket kihagytam.")
                if (fresh.isEmpty() && dups.isEmpty()) append(" A fájl nem tartalmazott szervert.")
            }
        }
    }

    /** Importált szerver mentése a megadott jelszóval; verify = true esetén előbb kapcsolatot tesztel. */
    fun importServer(n: ImportedServer, pass: String, verify: Boolean, done: (String?) -> Unit) {
        viewModelScope.launch {
            val err: Throwable? = if (verify) withContext(Dispatchers.IO) {
                runCatching { ZabbixApi.test(Server("test", n.name, n.url, n.user, pass)) }.exceptionOrNull()
            } else null
            if (err == null) {
                store.addImported(n, pass); servers = store.all()
                pendingImport = pendingImport.filter { it !== n }
                done(null)
                if (n.enabled) { refresh(); startSvc(getApplication()) }
            } else done(err.message ?: "Ismeretlen hiba")
        }
    }

    fun skipImport(n: ImportedServer) { pendingImport = pendingImport.filter { it !== n } }

    var updateState by mutableStateOf<UpdateState>(UpdateState.Idle)

    fun checkUpdate() {
        updateState = UpdateState.Checking
        viewModelScope.launch { updateState = Updater.check(getApplication()) }
    }

    fun dismissUpdate() { updateState = UpdateState.Idle }

    /** Letöltés, ellenőrzés és átadás a rendszertelepítőnek (a telepített verziót cseréli le). */
    fun startUpdate(info: ReleaseInfo) {
        val app = getApplication<Application>()
        if (!Updater.canInstall(app)) { updateState = UpdateState.NeedsPermission(info); return }
        viewModelScope.launch {
            updateState = UpdateState.Downloading(0)
            try {
                val apk = Updater.download(app, info) { p -> updateState = UpdateState.Downloading(p) }
                if (Updater.signaturesMatch(app, apk) == false) {
                    updateState = UpdateState.NeedsCleanInstall(info, apk)
                } else {
                    updateState = UpdateState.Installing
                    Updater.install(app, apk)
                }
            } catch (e: Exception) {
                updateState = UpdateState.Error("A frissítés nem sikerült: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    /** Eltérő aláírásnál: az APK mentése a Letöltések mappába, majd az app eltávolítása. */
    fun cleanInstall(apk: File) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            try {
                val name = withContext(Dispatchers.IO) {
                    Updater.saveToDownloads(app, apk.name, "application/vnd.android.package-archive") { out ->
                        apk.inputStream().use { it.copyTo(out) }
                    }
                }
                updateState = UpdateState.Error("Az APK a Letöltések mappába került ($name). Az eltávolítás után onnan telepítheted.")
                Updater.uninstallSelf(app)
            } catch (e: Exception) {
                updateState = UpdateState.Error("Nem sikerült elmenteni a Letöltések mappába: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    fun setTheme(mode: Int) { themeMode = mode; prefs.theme = mode }

    /** Szerver aktív/inaktív állapota: az inaktívat az app nem kérdezi le, és nem is értesít róla. */
    fun setServerEnabled(id: String, on: Boolean) {
        store.setEnabled(id, on); servers = store.all()
        if (!on) {
            problems = problems.filter { it.serverId != id }
            triggers = triggers.filter { it.serverId != id }
            if (tServer == id) tServer = null
            servers.firstOrNull { it.id == id }?.let { Poller.forget(getApplication(), it) }
        } else {
            refresh(); refreshTriggers()
        }
    }

    fun removeServer(id: String) {
        store.remove(id); servers = store.all()
        if (tServer == id) tServer = null
        refresh(); refreshTriggers()
    }

    fun cycleColor(id: String) {
        val cur = servers.firstOrNull { it.id == id }?.color ?: return
        val next = (cur + 1) % PALETTE.size
        store.setColor(id, next); servers = store.all()
        problems = problems.map { if (it.serverId == id) it.copy(color = next) else it }
        triggers = triggers.map { if (it.serverId == id) it.copy(color = next) else it }
    }

    private fun act(p: Problem, call: (Server) -> Unit) {
        viewModelScope.launch {
            val s = servers.firstOrNull { it.id == p.serverId } ?: return@launch
            val r = withContext(Dispatchers.IO) { runCatching { call(s) } }
            if (r.isFailure) { error = r.exceptionOrNull()?.message; failTick++ } else {
                problems = problems.filter { it.serverId != p.serverId || it.eventId != p.eventId }
            }
            loading = false
            refresh()
        }
    }

    fun ack(p: Problem, msg: String) = act(p) { ZabbixApi.acknowledge(it, p.eventId, msg) }
    fun close(p: Problem, msg: String) = act(p) { ZabbixApi.closeProblem(it, p.eventId, msg) }
    fun snooze(p: Problem, hours: Int) = act(p) { ZabbixApi.suppress(it, p.eventId, hours) }
}

fun startSvc(c: Context) {
    if (Prefs(c).enabled) ContextCompat.startForegroundService(c, Intent(c, MonitorService::class.java))
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Notifier.ensureChannels(this)
        setContent {
            val vm: MainVm = viewModel()
            ZbxTheme(vm.themeMode) { App(vm) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(vm: MainVm = viewModel()) {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { startSvc(ctx) }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else startSvc(ctx)
    }
    Scaffold(
        topBar = { TopAppBar(title = { Text("Zabbix Mobile") }) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(tab == 0, { tab = 0 }, { Icon(Icons.Default.Warning, null) }, label = { Text("Problémák") })
                NavigationBarItem(tab == 1, { tab = 1 }, { Icon(Icons.Default.List, null) }, label = { Text("Triggerek") })
                NavigationBarItem(tab == 2, { tab = 2 }, { Icon(Icons.Default.Home, null) }, label = { Text("Szerverek") })
                NavigationBarItem(tab == 3, { tab = 3 }, { Icon(Icons.Default.Settings, null) }, label = { Text("Beállítások") })
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) { 0 -> ProblemsScreen(vm); 1 -> TriggersScreen(vm); 2 -> ServersScreen(vm); else -> key(vm.settingsRev) { SettingsScreen(vm) } }
            TransferDialogs(vm)
            UpdateDialog(vm)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProblemsScreen(vm: MainVm) {
    var target by remember { mutableStateOf<Problem?>(null) }
    var closeTarget by remember { mutableStateOf<Problem?>(null) }
    var snoozeTarget by remember { mutableStateOf<Problem?>(null) }
    var closeMsg by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf<Problem?>(null) }
    var msg by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { while (true) { vm.refresh(); delay(30000) } }
    val fmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
    val list = vm.problems
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Aktív problémák: ${list.size}", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.weight(1f))
            IconButton({ vm.refresh() }) { Icon(Icons.Default.Refresh, "Frissítés") }
        }
        Text("Koppintás: grafikon · Balra húzás: nyugtázás · Jobbra húzás: e-mail küldése",
            Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
        if (vm.servers.size > 1) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                vm.servers.forEach { s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(serverColor(s.color)))
                        Spacer(Modifier.width(4.dp))
                        Text(s.name, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        vm.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp)) }
        if (vm.servers.isEmpty()) Text("Nincs szerver. Add hozzá a Szerverek fülön.", Modifier.padding(16.dp))
        LazyColumn(contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.serverId + it.eventId }) { p ->
                key(vm.failTick) {
                    val state = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
                        when (v) {
                            SwipeToDismissBoxValue.EndToStart -> { vm.ack(p, ""); true }
                            SwipeToDismissBoxValue.StartToEnd -> { vm.openMail(p); false }
                            else -> false
                        }
                    })
                    SwipeToDismissBox(
                        state = state,
                        backgroundContent = {
                            val right = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
                            Box(Modifier.fillMaxSize()
                                .background(if (right) Color(0xFF1E88E5) else Color(0xFF43A047))
                                .padding(horizontal = 20.dp),
                                contentAlignment = if (right) Alignment.CenterStart else Alignment.CenterEnd) {
                                Icon(if (right) Icons.Default.Email else Icons.Default.Check,
                                    if (right) "E-mail küldése" else "Nyugtázás", tint = Color.White)
                            }
                        }
                    ) {
                        Card(onClick = { detail = p },
                            colors = CardDefaults.cardColors(containerColor = sevCardColor(p.severity),
                                contentColor = MaterialTheme.colorScheme.onSurface)) {
                            Row(Modifier.height(IntrinsicSize.Min)) {
                                Box(Modifier.width(8.dp).fillMaxHeight().background(serverColor(p.color)))
                                Column(Modifier.padding(12.dp).fillMaxWidth()) {
                                    Text(p.name, style = MaterialTheme.typography.titleSmall)
                                    Text("${p.host} · ${p.serverName}", style = MaterialTheme.typography.bodySmall)
                                    Text("${SEVERITIES[p.severity.coerceIn(0, 5)]} · ${ago(p.clock)} (${fmt.format(Date(p.clock * 1000))})",
                                        style = MaterialTheme.typography.bodySmall)
                                    Row {
                                        TextButton({ target = p; msg = "" }) { Text("Nyugtázás megjegyzéssel") }
                                        TextButton({ snoozeTarget = p }) { Text("Elnémítás") }
                                    }
                                    if (p.manualClose) TextButton({ closeTarget = p; closeMsg = "" }) { Text("Lezárás") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    detail?.let { GraphDialog(vm, it) { detail = null } }
    vm.mailTarget?.let { MailDialog(vm, it) }
    snoozeTarget?.let { p ->
        AlertDialog(onDismissRequest = { snoozeTarget = null },
            title = { Text("Elnémítás") },
            text = {
                Column {
                    Text(p.name, style = MaterialTheme.typography.bodyMedium)
                    Text("A probléma a megadott ideig el lesz rejtve (a Zabbixban is elnyomottá válik), utána magától visszatér.",
                        style = MaterialTheme.typography.bodySmall)
                    listOf(1 to "1 óra", 4 to "4 óra", 24 to "24 óra", 336 to "14 nap").forEach { (h, label) ->
                        TextButton({ vm.snooze(p, h); snoozeTarget = null }) { Text(label) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton({ snoozeTarget = null }) { Text("Mégse") } })
    }
    closeTarget?.let { p ->
        AlertDialog(onDismissRequest = { closeTarget = null },
            title = { Text("Probléma lezárása") },
            text = {
                Column {
                    Text(p.name, style = MaterialTheme.typography.bodyMedium)
                    Text("A probléma a Zabbixban kézzel lezárt (megoldott) állapotba kerül.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(closeMsg, { closeMsg = it }, label = { Text("Megjegyzés (opcionális)") })
                }
            },
            confirmButton = { TextButton({ vm.close(p, closeMsg); closeTarget = null }) { Text("Lezárás") } },
            dismissButton = { TextButton({ closeTarget = null }) { Text("Mégse") } })
    }
    target?.let { p ->
        AlertDialog(onDismissRequest = { target = null },
            title = { Text("Nyugtázás") },
            text = { OutlinedTextField(msg, { msg = it }, label = { Text("Megjegyzés (opcionális)") }) },
            confirmButton = { TextButton({ vm.ack(p, msg); target = null }) { Text("OK") } },
            dismissButton = { TextButton({ target = null }) { Text("Mégse") } })
    }
}

@Composable
fun ServersScreen(vm: MainVm) {
    var show by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(vm.servers, key = { it.id }) { s ->
                Card(Modifier.fillMaxWidth().alpha(if (s.enabled) 1f else 0.65f)) {
                    Row(Modifier.height(IntrinsicSize.Min)) {
                        Box(Modifier.width(8.dp).fillMaxHeight().background(serverColor(s.color)))
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(s.name, style = MaterialTheme.typography.titleMedium)
                                Text(s.url, style = MaterialTheme.typography.bodySmall)
                                Text("Felhasználó: ${s.user}", style = MaterialTheme.typography.bodySmall)
                                Text("Szín: koppints a körre a váltáshoz", style = MaterialTheme.typography.labelSmall)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(s.enabled, { vm.setServerEnabled(s.id, it) })
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (s.enabled) "Aktív" else "Inaktív: nem kérdezi le az app",
                                        style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            Box(Modifier.size(32.dp).clip(CircleShape).background(serverColor(s.color))
                                .clickable { vm.cycleColor(s.id) })
                            IconButton({ vm.removeServer(s.id) }) { Icon(Icons.Default.Delete, "Törlés") }
                        }
                    }
                }
            }
        }
        FloatingActionButton({ show = true }, Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
            Icon(Icons.Default.Add, "Szerver hozzáadása")
        }
    }
    if (show) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        var user by remember { mutableStateOf("") }
        var pass by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        AlertDialog(onDismissRequest = { if (!busy) show = false },
            title = { Text("Zabbix szerver hozzáadása") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Név") }, singleLine = true)
                    OutlinedTextField(url, { url = it }, label = { Text("Hostnév / URL (pl. zabbix.pelda.hu)") }, singleLine = true)
                    Text("Sima HTTP-hez írd ki az URL elejét (http://...); ez csak aktív VPN-en belül működik.",
                        style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(user, { user = it }, label = { Text("Felhasználónév") }, singleLine = true)
                    OutlinedTextField(pass, { pass = it }, label = { Text("Jelszó") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation())
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && url.isNotBlank() && user.isNotBlank() && pass.isNotBlank(), onClick = {
                    busy = true; err = null
                    vm.addServer(name.ifBlank { url }, url, user, pass) { e -> busy = false; if (e == null) show = false else err = e }
                }) { Text("Csatlakozás és mentés") }
            },
            dismissButton = { TextButton({ show = false }, enabled = !busy) { Text("Mégse") } })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainVm) {
    val ctx = LocalContext.current
    val p = vm.prefs
    var enabled by remember { mutableStateOf(p.enabled) }
    var mode by remember { mutableIntStateOf(p.mode) }
    var sm by remember { mutableIntStateOf(p.startMin) }
    var em by remember { mutableIntStateOf(p.endMin) }
    var picker by remember { mutableIntStateOf(-1) }
    var wd by remember { mutableStateOf(p.weekdaysOnly) }
    var sev by remember { mutableFloatStateOf(p.minSeverity.toFloat()) }
    var iv by remember { mutableFloatStateOf(p.intervalSec.toFloat()) }
    var script by remember { mutableStateOf(p.mailScript) }
    var mmode by remember { mutableIntStateOf(p.mailMode) }
    var httpVpn by remember { mutableStateOf(p.httpOverVpn) }
    var showAbout by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportTo(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFrom(uri)
    }
    Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Értesítések", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Switch(enabled, {
                enabled = it; p.enabled = it
                if (it) startSvc(ctx) else ctx.stopService(Intent(ctx, MonitorService::class.java))
            })
        }
        Text("Mikor kérek értesítést?", style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(mode == 0, { mode = 0; p.mode = 0 }); Text("0–24")
            Spacer(Modifier.width(16.dp))
            RadioButton(mode == 1, { mode = 1; p.mode = 1 }); Text("Csak munkaidőben")
        }
        if (mode == 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton({ picker = 0 }) { Text("Kezdés: ${fmtMin(sm)}") }
                OutlinedButton({ picker = 1 }) { Text("Vége: ${fmtMin(em)}") }
            }
            if (picker == 0) TimeDialog("Munkaidő kezdete", sm, { sm = it; p.startMin = it; picker = -1 }, { picker = -1 })
            if (picker == 1) TimeDialog("Munkaidő vége", em, { em = it; p.endMin = it; picker = -1 }, { picker = -1 })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(wd, { wd = it; p.weekdaysOnly = it }); Text("Csak hétköznap")
            }
        }
        Text("Minimum súlyosság: ${SEVERITIES[sev.toInt()]}", style = MaterialTheme.typography.titleSmall)
        Slider(sev, { sev = it }, valueRange = 0f..5f, steps = 4, onValueChangeFinished = { p.minSeverity = sev.toInt() })
        Text("Lekérdezési időköz: ${iv.toInt()} mp", style = MaterialTheme.typography.titleSmall)
        Slider(iv, { iv = (Math.round(it / 15f) * 15f).coerceAtLeast(15f) }, valueRange = 15f..600f,
            onValueChangeFinished = { p.intervalSec = iv.toInt() })
        Text("A munkaidőn kívül keletkezett, nyugtázatlan problémákról a munkaidő kezdetekor kapsz értesítést.",
            style = MaterialTheme.typography.bodySmall)
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text("E-mail küldés módja", style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(mmode == 1, { mmode = 1; p.mailMode = 1 })
            Text("A Zabbix szerveren át (ajánlott, 7.0+)")
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(mmode == 0, { mmode = 0; p.mailMode = 0 })
            Text("SMTP az appból (tartalék)")
        }
        if (mmode == 1) {
            OutlinedTextField(script, { script = it; p.mailScript = it.trim() }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), label = { Text("Globális szkript neve a Zabbixban") })
            Text("A levelet a Zabbix szerver küldi (pl. a helyi postfixszel), a telefonnak nem kell elérnie a levelezőszervert. " +
                "A szkriptet szerverenként létre kell hozni (lásd README.md).", style = MaterialTheme.typography.bodySmall)
        } else {
            Text("A telefon közvetlenül az SMTP szerverhez kapcsolódik, a szervert, portot, titkosítást és feladót a Zabbix E-mail " +
                "médiatípusából veszi; a jelszót az első küldéskor egyszer kell megadni.", style = MaterialTheme.typography.bodySmall)
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text("Megjelenés", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Rendszer", "Világos", "Sötét").forEachIndexed { i, label ->
                FilterChip(vm.themeMode == i, { vm.setTheme(i) }, { Text(label) })
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("HTTP engedélyezése VPN-en belül", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Switch(httpVpn, { httpVpn = it; p.httpOverVpn = it })
        }
        Text("Ha egy szerver címe http://-vel kezdődik, az app csak akkor csatlakozik hozzá, ha a telefonon aktív VPN van, " +
            "és a szerver címe a VPN-en át érhető el, így az adatok a VPN-alagútban titkosítva utaznak. " +
            "HTTPS címeknél nincs korlátozás.", style = MaterialTheme.typography.bodySmall)
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text("Beállítások mentése", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ exportLauncher.launch("zabbix-mobile-beallitasok.json") }) { Text("Exportálás") }
            OutlinedButton({ importLauncher.launch(arrayOf("*/*")) }) { Text("Importálás") }
        }
        Text("A fájl a beállításokat és a szerverek nevét, címét, felhasználónevét tartalmazza, jelszót nem. " +
            "Importáláskor minden új szerver jelszavát újra meg kell adni. A fájlt kezeld bizalmasan.",
            style = MaterialTheme.typography.bodySmall)
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text("Telepített verzió: ${Updater.installedVersion(LocalContext.current)}", style = MaterialTheme.typography.bodySmall)
        OutlinedButton({ vm.checkUpdate() }) {
            Icon(Icons.Default.Refresh, null)
            Spacer(Modifier.width(8.dp))
            Text("Alkalmazás frissítése")
        }
        Spacer(Modifier.height(4.dp))
        OutlinedButton({ showAbout = true }) {
            Icon(Icons.Default.Info, null)
            Spacer(Modifier.width(8.dp))
            Text("Névjegy")
        }
    }
    if (showAbout) AboutDialog { showAbout = false }
}

@Composable
fun TransferDialogs(vm: MainVm) {
    vm.transferMsg?.let { m ->
        AlertDialog(onDismissRequest = { vm.transferMsg = null },
            title = { Text("Export / import") },
            text = { Text(m) },
            confirmButton = { TextButton({ vm.transferMsg = null }) { Text("Rendben") } })
    }
    if (vm.transferMsg == null) vm.pendingImport.firstOrNull()?.let { n ->
        var pass by remember(n) { mutableStateOf("") }
        var err by remember(n) { mutableStateOf<String?>(null) }
        var busy by remember(n) { mutableStateOf(false) }
        AlertDialog(onDismissRequest = {},
            title = { Text("Jelszó megadása (${vm.pendingImport.size} szerver vár)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${n.name}\n${n.user} @ ${n.url}", style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(pass, { pass = it }, label = { Text("Jelszó") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation())
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    if (err != null) TextButton({ vm.importServer(n, pass, false) { } }, enabled = pass.isNotEmpty()) {
                        Text("Mentés ellenőrzés nélkül")
                    }
                }
            },
            confirmButton = {
                TextButton({ busy = true; err = null; vm.importServer(n, pass, true) { e -> busy = false; err = e } },
                    enabled = pass.isNotEmpty() && !busy) { Text(if (busy) "Ellenőrzés..." else "Mentés") }
            },
            dismissButton = { TextButton({ vm.skipImport(n) }) { Text("Kihagyás") } })
    }
}

@Composable
fun AboutDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val uri = LocalUriHandler.current
    val ver = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"
    }
    AlertDialog(onDismissRequest = onClose,
        title = { Text("Zabbix Mobile") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Verzió: $ver", style = MaterialTheme.typography.bodyMedium)
                Text("Egyszerű, gyors Android kliens a Zabbixhoz: több szerver problémái és triggerei egy helyen, " +
                    "grafikonok, nyugtázás, lezárás, elnémítás és háttérértesítések. Nincs telemetria, reklám és " +
                    "Google-szolgáltatás: az app az általad megadott Zabbix szerverekkel kommunikál, a GitHubhoz csak akkor csatlakozik, ha te indítod a frissítés-keresést.",
                    style = MaterialTheme.typography.bodySmall)
                Text("Készítette: mszabi22", style = MaterialTheme.typography.bodySmall)
                Text("Licenc: MIT", style = MaterialTheme.typography.bodySmall)
                Text("Nem hivatalos projekt: a Zabbix a Zabbix SIA védjegye, az alkalmazás nem áll kapcsolatban a Zabbix SIA-val.",
                    style = MaterialTheme.typography.bodySmall)
                TextButton({ runCatching { uri.openUri(REPO_URL) } }) { Text("Forráskód a GitHubon") }
                TextButton({ runCatching { uri.openUri("$REPO_URL/issues") } }) { Text("Hibabejelentés") }
            }
        },
        confirmButton = { TextButton(onClose) { Text("Bezár") } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(title: String, initMin: Int, onOk: (Int) -> Unit, onCancel: () -> Unit) {
    val st = rememberTimePickerState(initialHour = initMin / 60, initialMinute = initMin % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = { TimePicker(state = st) },
        confirmButton = { TextButton({ onOk(st.hour * 60 + st.minute) }) { Text("OK") } },
        dismissButton = { TextButton(onCancel) { Text("Mégse") } }
    )
}
