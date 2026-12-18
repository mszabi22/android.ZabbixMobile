package hu.sleepy.zbxmobile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LineChart(pts: List<Pt>, from: Long, to: Long, marker: Long?, color: Color, modifier: Modifier) {
    val grid = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
    Canvas(modifier) {
        if (pts.isEmpty()) return@Canvas
        var mn = pts.minOf { it.v }; var mx = pts.maxOf { it.v }
        if (mx - mn < 1e-9) { mn -= 1; mx += 1 }
        val pad = (mx - mn) * 0.08; mn -= pad; mx += pad
        val w = size.width; val h = size.height
        for (i in 0..4) {
            val y = h * i / 4f
            drawLine(grid, Offset(0f, y), Offset(w, y))
        }
        fun x(t: Long) = ((t - from).toFloat() / (to - from).coerceAtLeast(1)) * w
        fun y(v: Double) = (h - ((v - mn) / (mx - mn) * h)).toFloat()
        val path = Path()
        pts.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.t), y(p.v)) else path.lineTo(x(p.t), y(p.v)) }
        drawPath(path, color, style = Stroke(width = 3f))
        if (pts.size == 1) drawCircle(color, 6f, Offset(x(pts[0].t), y(pts[0].v)))
        if (marker != null && marker in from..to) {
            drawLine(Color.Red, Offset(x(marker), 0f), Offset(x(marker), h), strokeWidth = 3f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
        }
    }
}

@Composable
fun GraphDialog(vm: MainVm, p: Problem, onClose: () -> Unit) {
    var range by remember { mutableLongStateOf(21600L) }
    var data by remember { mutableStateOf<List<Series>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(p.eventId, range) {
        data = null; err = null
        runCatching { vm.graphData(p, range) }.onSuccess { data = it }.onFailure { err = it.message ?: "Hiba" }
    }
    val to = remember(data, range) { System.currentTimeMillis() / 1000 }
    val from = to - range
    val fmt = remember(range) { SimpleDateFormat(if (range >= 86400) "MM-dd HH:mm" else "HH:mm", Locale.getDefault()) }
    val d = data
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(p.name, style = MaterialTheme.typography.titleSmall) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("${p.host} · ${p.serverName}", style = MaterialTheme.typography.bodySmall)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("1ó" to 3600L, "6ó" to 21600L, "24ó" to 86400L, "7n" to 604800L, "30n" to 2592000L).forEach { (l, s) ->
                        FilterChip(selected = range == s, onClick = { range = s }, label = { Text(l) })
                    }
                }
                when {
                    err != null -> Text(err!!, color = MaterialTheme.colorScheme.error)
                    d == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    d.isEmpty() -> Text("Ehhez a triggerhez nincs numerikus adatelem.")
                    else -> d.forEach { sr ->
                        Text(sr.item.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                        if (sr.pts.isEmpty()) Text("Nincs adat a kiválasztott időszakban.", style = MaterialTheme.typography.bodySmall)
                        else {
                            val u = sr.item.units
                            Text("Utolsó: ${fmtVal(sr.pts.last().v, u)} · Min: ${fmtVal(sr.pts.minOf { it.v }, u)} · Max: ${fmtVal(sr.pts.maxOf { it.v }, u)}",
                                style = MaterialTheme.typography.bodySmall)
                            LineChart(sr.pts, from, to, p.clock, serverColor(p.color),
                                Modifier.fillMaxWidth().height(140.dp).padding(vertical = 4.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(fmt.format(Date(from * 1000)), style = MaterialTheme.typography.labelSmall)
                                Text(fmt.format(Date(to * 1000)), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                Text("Piros szaggatott vonal: a probléma kezdete.", style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(onClose) { Text("Bezár") } }
    )
}
