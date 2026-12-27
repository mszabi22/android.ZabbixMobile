package hu.sleepy.zbxmobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp

private const val TITLE = "Alkalmazás frissítése"

@Composable
fun UpdateDialog(vm: MainVm) {
    val ctx = LocalContext.current
    val uri = LocalUriHandler.current
    when (val s = vm.updateState) {
        UpdateState.Idle -> {}

        UpdateState.Checking -> AlertDialog(onDismissRequest = { vm.dismissUpdate() },
            title = { Text(TITLE) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Keresés a GitHubon...")
                }
            },
            confirmButton = {},
            dismissButton = { TextButton({ vm.dismissUpdate() }) { Text("Mégse") } })

        is UpdateState.UpToDate -> AlertDialog(onDismissRequest = { vm.dismissUpdate() },
            title = { Text(TITLE) },
            text = { Text("A legfrissebb verzió van telepítve (${s.version}).") },
            confirmButton = { TextButton({ vm.dismissUpdate() }) { Text("Rendben") } })

        is UpdateState.Available -> AlertDialog(onDismissRequest = { vm.dismissUpdate() },
            title = { Text("Új verzió érhető el") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val mb = if (s.info.size > 0) " (%.1f MB)".format(s.info.size / 1048576.0) else ""
                    Text("Telepített: ${Updater.installedVersion(ctx)}\nÚj: ${s.info.version}$mb",
                        style = MaterialTheme.typography.bodyMedium)
                    Text("A frissítés a telepített verziót cseréli le, a szervereid és a beállításaid megmaradnak.",
                        style = MaterialTheme.typography.bodySmall)
                    Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                        Text(s.info.notes.trim().ifEmpty { "Nincs leírás a kiadáshoz." }.take(1500),
                            style = MaterialTheme.typography.bodySmall)
                    }
                    if (s.info.pageUrl.isNotEmpty()) TextButton({ runCatching { uri.openUri(s.info.pageUrl) } }) {
                        Text("A kiadás oldala")
                    }
                }
            },
            confirmButton = { TextButton({ vm.startUpdate(s.info) }) { Text("Frissítés") } },
            dismissButton = { TextButton({ vm.dismissUpdate() }) { Text("Később") } })

        is UpdateState.NeedsPermission -> AlertDialog(onDismissRequest = { vm.dismissUpdate() },
            title = { Text("Engedély szükséges") },
            text = {
                Text("Az Android csak akkor engedi az app saját frissítését, ha az „Ismeretlen alkalmazások telepítése\" " +
                    "engedélyt megadod a Zabbix Mobile-nak. Nyisd meg a beállítást, kapcsold be, lépj vissza, és koppints a Folytatásra.")
            },
            confirmButton = { TextButton({ vm.startUpdate(s.info) }) { Text("Folytatás") } },
            dismissButton = {
                Row {
                    TextButton({ Updater.openInstallPermissionSettings(ctx) }) { Text("Beállítások megnyitása") }
                    TextButton({ vm.dismissUpdate() }) { Text("Mégse") }
                }
            })

        is UpdateState.Downloading -> AlertDialog(onDismissRequest = {},
            title = { Text("Letöltés") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LinearProgressIndicator(progress = { s.percent / 100f })
                    Text("${s.percent}%")
                }
            },
            confirmButton = {})

        is UpdateState.NeedsCleanInstall -> AlertDialog(onDismissRequest = { vm.dismissUpdate() },
            title = { Text("Tiszta telepítés szükséges") },
            text = {
                Text("Az új APK más kulccsal van aláírva, mint a telepített verzió, ezért az Android nem engedi felülre telepíteni. " +
                    "Az eltávolítással a mentett szerverek és beállítások elvesznek, ezért előbb exportáld őket " +
                    "(Beállítások, Exportálás), a szerverek jelszavait az import után újra meg kell adni. " +
                    "Az APK-t elmentem a Letöltések mappába, onnan telepítheted az eltávolítás után.")
            },
            confirmButton = { TextButton({ vm.cleanInstall(s.apk) }) { Text("Mentés és eltávolítás") } },
            dismissButton = { TextButton({ vm.dismissUpdate() }) { Text("Mégse") } })

        UpdateState.Installing -> AlertDialog(onDismissRequest = { vm.dismissUpdate() },
            title = { Text(TITLE) },
            text = { Text("A telepítést az Android végzi: ha rákérdez, erősítsd meg. A frissítés után az app újraindul.") },
            confirmButton = { TextButton({ vm.dismissUpdate() }) { Text("Bezár") } })

        is UpdateState.Error -> AlertDialog(onDismissRequest = { vm.dismissUpdate() },
            title = { Text(TITLE) },
            text = { Text(s.message) },
            confirmButton = { TextButton({ vm.dismissUpdate() }) { Text("Rendben") } })
    }
}
