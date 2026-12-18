package com.example.ui.components

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.StatFs
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.fs.TermuxEnvironment
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TermuxAmber
import com.example.ui.theme.TermuxBorder
import com.example.ui.theme.TermuxCyan
import com.example.ui.theme.TermuxEmerald
import com.example.ui.theme.TermuxObsidian
import com.example.ui.theme.TermuxSurface
import com.example.ui.theme.TermuxSurfaceElevated
import com.example.ui.theme.TermuxTextMuted
import com.example.ui.theme.TermuxTextPrimary
import kotlinx.coroutines.delay
import java.net.NetworkInterface
import java.util.Collections

private data class DeviceStats(
    val cpuCores: Int,
    val ramUsedMb: Long,
    val ramTotalMb: Long,
    val diskUsedGb: Float,
    val diskTotalGb: Float,
    val batteryPct: Int,
    val batteryTempC: Float,
    val charging: Boolean,
    val ipList: String
)

private fun readDeviceStats(context: Context, env: TermuxEnvironment): DeviceStats {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    am.getMemoryInfo(memInfo)
    val ramTotal = (memInfo.totalMem / (1024 * 1024)).coerceAtLeast(1)
    val ramUsed = ((memInfo.totalMem - memInfo.availMem) / (1024 * 1024)).coerceAtLeast(0)

    val stat = StatFs(env.homeDir.absolutePath)
    val diskTotal = (stat.totalBytes / (1024f * 1024f * 1024f)).coerceAtLeast(0.1f)
    val diskUsed = ((stat.totalBytes - stat.availableBytes) / (1024f * 1024f * 1024f)).coerceAtLeast(0f)

    val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
    val tempC = (batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
    val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

    val ips = runCatching {
        Collections.list(NetworkInterface.getNetworkInterfaces())
            .filter { it.isUp && !it.isLoopback }
            .flatMap { Collections.list(it.inetAddresses) }
            .mapNotNull { it.hostAddress?.substringBefore('%') }
            .filter { it.contains('.') }
            .joinToString(", ")
            .ifBlank { "127.0.0.1 (hors ligne)" }
    }.getOrDefault("127.0.0.1")

    return DeviceStats(
        cpuCores = Runtime.getRuntime().availableProcessors(),
        ramUsedMb = ramUsed,
        ramTotalMb = ramTotal,
        diskUsedGb = diskUsed,
        diskTotalGb = diskTotal,
        batteryPct = pct,
        batteryTempC = tempC,
        charging = charging,
        ipList = ips
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemMonitorSheet(
    env: TermuxEnvironment,
    installedPackagesCount: Int,
    activeSessionsCount: Int,
    onRunCommand: (String) -> Unit,
    onOpenChip8: () -> Unit,
    onOpenTinyVm: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var stats by remember { mutableStateOf(readDeviceStats(context, env)) }
    val homeSummary = remember { env.homeUsageSummary() }

    LaunchedEffect(Unit) {
        while (true) {
            delay(2000L)
            stats = readDeviceStats(context, env)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = TermuxSurface,
        contentColor = TermuxTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Speed, contentDescription = null, tint = TermuxEmerald, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Moniteur Système", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TermuxTextMuted
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("sysmon_close_btn")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Fermer le moniteur")
                }
            }

            // Metrics Grid
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard(
                    icon = Icons.Default.Memory,
                    title = "RAM Android",
                    value = "${stats.ramUsedMb} / ${stats.ramTotalMb} MB",
                    progress = stats.ramUsedMb.toFloat() / stats.ramTotalMb.toFloat(),
                    accent = TermuxCyan,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    icon = Icons.Default.Storage,
                    title = "Stockage",
                    value = "%.1f / %.1f GB".format(stats.diskUsedGb, stats.diskTotalGb),
                    progress = stats.diskUsedGb / stats.diskTotalGb,
                    accent = TermuxEmerald,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard(
                    icon = Icons.Default.BatteryChargingFull,
                    title = if (stats.charging) "Batterie (Charge)" else "Batterie",
                    value = "${stats.batteryPct}% • %.1f°C".format(stats.batteryTempC),
                    progress = stats.batteryPct / 100f,
                    accent = if (stats.batteryPct < 20) TermuxAmber else TermuxEmerald,
                    modifier = Modifier.weight(1f)
                )
                InfoCard(
                    icon = Icons.Default.NetworkCheck,
                    title = "CPU & Sessions",
                    lines = listOf(
                        "${stats.cpuCores} cœurs (${Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64"})",
                        "$activeSessionsCount session(s) • $installedPackagesCount paquets",
                        "${homeSummary.first} fichiers dans ~"
                    ),
                    accent = TermuxAmber,
                    modifier = Modifier.weight(1f)
                )
            }

            // Network IP Bar
            Surface(
                color = TermuxObsidian,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, TermuxBorder, RoundedCornerShape(10.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("IP Locale", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = TermuxTextMuted)
                    Text(stats.ipList, fontFamily = JetBrainsMonoFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TermuxCyan)
                }
            }

            // Command Palette / Quick Launchers
            Text(
                text = "PALETTE DE COMMANDES RAPIDES",
                style = MaterialTheme.typography.labelSmall,
                color = TermuxTextMuted
            )

            val quickChips = remember {
                listOf(
                    "CHIP-8" to "action:chip8",
                    "TinyVM CPU" to "action:tinyvm",
                    "Démo C++" to "pkg install clang && g++ ~/examples/hello.cpp -o ~/hello && ~/hello",
                    "Démo Python" to "pkg install python && python3 ~/examples/fibonacci.py",
                    "Serveur HTTP" to "cd ~/examples && http-server 8080",
                    "Matrix Rain" to "cmatrix",
                    "neofetch" to "pkg install neofetch && neofetch",
                    "htop" to "pkg install htop && htop",
                    "ip addr" to "ip",
                    "ping 1.1.1.1" to "ping -c 3 1.1.1.1",
                    "cowsay" to "cowsay \"TermPlus Pro !\""
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickChips.forEach { (label, cmd) ->
                    Surface(
                        color = TermuxSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .border(1.dp, TermuxBorder, RoundedCornerShape(10.dp))
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                when (cmd) {
                                    "action:chip8" -> { onDismiss(); onOpenChip8() }
                                    "action:tinyvm" -> { onDismiss(); onOpenTinyVm() }
                                    else -> { onDismiss(); onRunCommand(cmd) }
                                }
                            }
                            .testTag("sysmon_cmd_${label.lowercase().replace(" ", "_")}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, fontFamily = JetBrainsMonoFamily, fontSize = 12.sp, color = TermuxEmerald)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCard(
    icon: ImageVector,
    title: String,
    value: String,
    progress: Float,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(TermuxObsidian)
            .border(1.dp, TermuxBorder, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(title, style = MaterialTheme.typography.labelSmall, color = TermuxTextMuted)
        }
        Text(value, fontFamily = JetBrainsMonoFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TermuxTextPrimary)
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            color = accent,
            trackColor = TermuxSurfaceElevated,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
        )
    }
}

@Composable
private fun InfoCard(
    icon: ImageVector,
    title: String,
    lines: List<String>,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(TermuxObsidian)
            .border(1.dp, TermuxBorder, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(title, style = MaterialTheme.typography.labelSmall, color = TermuxTextMuted)
        }
        lines.forEach { l ->
            Text(l, fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = TermuxTextPrimary.copy(alpha = 0.9f))
        }
    }
}
