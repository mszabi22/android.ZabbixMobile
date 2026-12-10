package hu.crnl.zbxmobile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Properties
import javax.mail.Authenticator
import javax.mail.Message
import javax.mail.PasswordAuthentication
import javax.mail.Session
import javax.mail.Transport
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeMessage

object Mailer {
    /** Levél küldése a Zabbix E-mail médiatípusának SMTP beállításaival (blokkoló – IO szálról hívd). */
    fun send(cfg: SmtpCfg, pass: String, to: String, subject: String, body: String) {
        require(EMAIL_RE.matches(to)) { "Érvénytelen e-mail cím" }
        val props = Properties().apply {
            put("mail.smtp.host", cfg.host)
            put("mail.smtp.port", cfg.port.toString())
            put("mail.smtp.connectiontimeout", "15000")
            put("mail.smtp.timeout", "20000")
            put("mail.smtp.writetimeout", "20000")
            when (cfg.security) {
                1 -> { put("mail.smtp.starttls.enable", "true"); put("mail.smtp.starttls.required", "true") }
                2 -> put("mail.smtp.ssl.enable", "true")
            }
            if (cfg.security != 0 && !cfg.verifyPeer) put("mail.smtp.ssl.trust", "*")
            if (cfg.helo.isNotBlank()) put("mail.smtp.localhost", cfg.helo)
            if (cfg.auth) put("mail.smtp.auth", "true")
        }
        val session = if (cfg.auth)
            Session.getInstance(props, object : Authenticator() {
                override fun getPasswordAuthentication() = PasswordAuthentication(cfg.user, pass)
            })
        else Session.getInstance(props)
        val msg = MimeMessage(session).apply {
            setFrom(InternetAddress(cfg.from.ifBlank { cfg.user }))
            setRecipients(Message.RecipientType.TO, InternetAddress.parse(to, false))
            setSubject(subject, "UTF-8")
            setText(body, "UTF-8")
            sentDate = Date()
        }
        Transport.send(msg)
    }
}

fun mailSubject(p: Problem) = "[Zabbix] ${p.name}"

fun mailBody(p: Problem, s: Server): String {
    val t = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(p.clock * 1000))
    val link = if (p.triggerId.isNotBlank()) "\nLink: ${s.url}/tr_events.php?triggerid=${p.triggerId}&eventid=${p.eventId}" else ""
    return "Kérlek nézd meg ezt a problémát a Zabbixban.\n\n" +
        "Probléma: ${p.name}\nHoszt: ${p.host}\nSzerver: ${p.serverName}\n" +
        "Súlyosság: ${SEVERITIES[p.severity.coerceIn(0, 5)]}\nKezdete: $t$link\n"
}

@Composable
fun MailDialog(vm: MainVm, p: Problem) {
    var sel by remember { mutableStateOf<Pair<MailUser, String>?>(null) }
    var filter by remember { mutableStateOf("") }
    var smtpPass by remember { mutableStateOf("") }
    val users = vm.mailUsers.filter {
        it.addresses.isNotEmpty() && (filter.isBlank() || it.label.contains(filter, true) ||
            it.addresses.any { a -> a.contains(filter, true) })
    }
    AlertDialog(
        onDismissRequest = { if (!vm.mailBusy) vm.mailTarget = null },
        title = { Text("E-mail értesítés küldése") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(p.name, style = MaterialTheme.typography.titleSmall)
                Text("${p.host} · ${p.serverName}", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(filter, { filter = it }, singleLine = true,
                    label = { Text("Felhasználó keresése") },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                if (vm.mailBusy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
                vm.mailStatus?.let {
                    Text(it, modifier = Modifier.padding(vertical = 6.dp),
                        color = if (vm.mailOk) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error)
                }
                if (vm.mailNeedPass) {
                    OutlinedTextField(smtpPass, { smtpPass = it }, singleLine = true,
                        label = { Text("SMTP jelszó (${vm.mailSmtpUser})") },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth())
                    Text("Egyszer kell megadni, az app titkosítva tárolja.", style = MaterialTheme.typography.labelSmall)
                }
                if (!vm.mailBusy && users.isEmpty() && vm.mailStatus == null)
                    Text("Nincs e-mail címmel rendelkező felhasználó.", Modifier.padding(top = 8.dp))
                users.forEach { u ->
                    u.addresses.forEach { a ->
                        val selected = sel?.first?.userId == u.userId && sel?.second == a
                        Row(Modifier.fillMaxWidth().clickable { sel = u to a }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected, { sel = u to a })
                            Column {
                                Text(u.label, style = MaterialTheme.typography.bodyMedium)
                                Text(a, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = sel != null && !vm.mailBusy && !vm.mailOk,
                onClick = { sel?.let { vm.sendMail(p, it.first, it.second, smtpPass.ifBlank { null }) } }) { Text("Küldés") }
        },
        dismissButton = { TextButton(enabled = !vm.mailBusy, onClick = { vm.mailTarget = null }) { Text("Bezár") } }
    )
}
