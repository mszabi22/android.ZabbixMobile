package hu.sleepy.zbxmobile

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun hostColor(host: String): Color =
    Color.hsv((Math.abs(host.hashCode()) % 360).toFloat(), 0.65f, 0.80f)

@Composable
fun ChipRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
        content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TriggersScreen(vm: MainVm) {
    var detail by remember { mutableStateOf<Problem?>(null) }
    LaunchedEffect(Unit) { while (true) { vm.refreshTriggers(); delay(60000) } }
    val fmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
    val q = vm.tQuery.trim()
    val filtered = vm.triggers.filter { t ->
        (vm.tServer == null || t.serverId == vm.tServer) && t.priority >= vm.tMinSev &&
            (vm.tStatus == 0 || (vm.tStatus == 1 && t.value == 1) || (vm.tStatus == 2 && t.value == 0)) &&
            (q.isEmpty() || t.host.contains(q, true) || t.name.contains(q, true))
    }.sortedWith(compareByDescending<TriggerInfo> { it.value }.thenByDescending { it.priority }
        .thenBy { it.host.lowercase() }.thenBy { it.name.lowercase() })
    val groups: List<Pair<String, List<TriggerInfo>>> = when (vm.tGroup) {
        0 -> listOf("" to filtered)
        1 -> filtered.groupBy { it.serverName }.toList().sortedBy { it.first }
        2 -> filtered.groupBy { it.host }.toList().sortedBy { it.first.lowercase() }
        3 -> filtered.groupBy { it.priority }.toList().sortedByDescending { it.first }
            .map { SEVERITIES[it.first.coerceIn(0, 5)] to it.second }
        else -> filtered.groupBy { it.value }.toList().sortedByDescending { it.first }
            .map { (if (it.first == 1) "Probléma" else "OK") to it.second }
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(vm.tQuery, { vm.tQuery = it }, singleLine = true, modifier = Modifier.weight(1f),
                    label = { Text("Keresés (hoszt / trigger)") })
                IconButton({ vm.refreshTriggers() }) { Icon(Icons.Default.Refresh, "Frissítés") }
            }
            ChipRow {
                listOf("Mind", "Probléma", "OK").forEachIndexed { i, l ->
                    FilterChip(vm.tStatus == i, { vm.tStatus = i }, { Text(l) })
                }
                FilterChip(vm.tMinSev > 0, { vm.tMinSev = (vm.tMinSev + 1) % 6 },
                    { Text("Súlyosság ≥ ${SEVERITIES[vm.tMinSev]}") })
            }
            if (vm.servers.size > 1) ChipRow {
                FilterChip(vm.tServer == null, { vm.tServer = null }, { Text("Minden szerver") })
                vm.servers.forEach { s ->
                    FilterChip(vm.tServer == s.id, { vm.tServer = s.id }, { Text(s.name) },
                        leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(serverColor(s.color))) })
                }
            }
            ChipRow {
                Text("Csoportosítás:", style = MaterialTheme.typography.labelMedium)
                listOf("Nincs", "Szerver", "Hoszt", "Súlyosság", "Állapot").forEachIndexed { i, l ->
                    FilterChip(vm.tGroup == i, { vm.tGroup = i }, { Text(l) })
                }
            }
            Text("Triggerek: ${filtered.size} / ${vm.triggers.size} · csík = hoszt színe, pont = szerver színe",
                style = MaterialTheme.typography.labelSmall)
        }
        if (vm.tLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
        vm.tError?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp)) }
        LazyColumn(contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            groups.forEach { (title, list) ->
                if (title.isNotBlank()) item(key = "hdr_$title") {
                    Text("$title (${list.size})", style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 8.dp))
                }
                items(list, key = { it.serverId + "/" + it.triggerId }) { t ->
                    val bad = t.value == 1
                    Card(onClick = {
                        detail = Problem(t.serverId, t.serverName, "t" + t.triggerId, t.name, t.priority,
                            if (bad) t.lastchange else 0L, false, t.host, t.color, t.triggerId)
                    }, colors = if (bad) CardDefaults.cardColors(
                        containerColor = sevCardColor(t.priority), contentColor = MaterialTheme.colorScheme.onSurface)
                    else CardDefaults.cardColors()) {
                        Row(Modifier.height(IntrinsicSize.Min)) {
                            Box(Modifier.width(8.dp).fillMaxHeight().background(hostColor(t.host)))
                            Column(Modifier.padding(12.dp).fillMaxWidth()) {
                                Text(t.name, style = MaterialTheme.typography.titleSmall)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(serverColor(t.color)))
                                    Spacer(Modifier.width(6.dp))
                                    Text("${t.host} · ${t.serverName}", style = MaterialTheme.typography.bodySmall)
                                }
                                Text("${if (bad) "PROBLÉMA" else "OK"} · ${SEVERITIES[t.priority.coerceIn(0, 5)]} · ${ago(t.lastchange)} (${fmt.format(Date(t.lastchange * 1000))})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isDarkUi()) (if (bad) Color(0xFFFF8A80) else Color(0xFF81C784))
                                        else (if (bad) Color(0xFFC62828) else Color(0xFF2E7D32)))
                                t.items.take(3).forEach {
                                    Text("${it.name}: ${itemDisplay(it)}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    detail?.let { GraphDialog(vm, it) { detail = null } }
}
