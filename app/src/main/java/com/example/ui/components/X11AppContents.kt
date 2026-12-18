package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.emulator.Chip8Emulator
import com.example.core.fs.TermuxEnvironment
import com.example.core.shell.ShellSession
import com.example.core.x11.X11Server
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TermuxAmber
import com.example.ui.theme.TermuxBorder
import com.example.ui.theme.TermuxCyan
import com.example.ui.theme.TermuxEmerald
import com.example.ui.theme.TermuxObsidian
import com.example.ui.theme.TermuxSurfaceElevated
import com.example.ui.theme.TermuxTextMuted
import com.example.ui.theme.TermuxTextPrimary
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun X11XtermContent(session: ShellSession) {
    val snapshot by session.terminal.snapshot.collectAsState()
    var cmdText by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().background(TermuxObsidian)) {
        val tailLines = remember(snapshot.version) {
            snapshot.lines.takeLast(14).map { cells ->
                cells.joinToString("") { it.ch.toString() }.trimEnd()
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(6.dp)
        ) {
            tailLines.forEach { line ->
                Text(
                    text = line.ifEmpty { " " },
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    color = TermuxEmerald
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TermuxSurfaceElevated)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("$ ", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = TermuxEmerald)
            BasicTextField(
                value = cmdText,
                onValueChange = { cmdText = it },
                singleLine = true,
                cursorBrush = SolidColor(TermuxEmerald),
                textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = TermuxTextPrimary),
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Run",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = TermuxObsidian,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(TermuxEmerald)
                    .clickable {
                        if (cmdText.isNotBlank()) {
                            session.submitCommandProgrammatically(cmdText)
                            cmdText = ""
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun X11ClockContent() {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }
    val cal = remember(nowMillis) { Calendar.getInstance().apply { timeInMillis = nowMillis } }
    val timeText = remember(nowMillis) {
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(nowMillis))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0F14))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Canvas(modifier = Modifier.size(130.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f - 6f
            drawCircle(color = Color(0xFF131D26), radius = radius, center = center)
            drawCircle(color = TermuxEmerald.copy(alpha = 0.7f), radius = radius, center = center, style = Stroke(3f))

            for (h in 0 until 12) {
                val angle = Math.toRadians((h * 30 - 90).toDouble())
                val start = Offset(
                    center.x + (radius * 0.82f * cos(angle)).toFloat(),
                    center.y + (radius * 0.82f * sin(angle)).toFloat()
                )
                val end = Offset(
                    center.x + (radius * 0.94f * cos(angle)).toFloat(),
                    center.y + (radius * 0.94f * sin(angle)).toFloat()
                )
                drawLine(TermuxTextPrimary, start, end, strokeWidth = if (h % 3 == 0) 4f else 2f)
            }

            val sec = cal.get(Calendar.SECOND)
            val min = cal.get(Calendar.MINUTE)
            val hr = cal.get(Calendar.HOUR)
            val hrAngle = Math.toRadians(((hr + min / 60.0) * 30.0 - 90.0))
            val minAngle = Math.toRadians(((min + sec / 60.0) * 6.0 - 90.0))
            val secAngle = Math.toRadians((sec * 6.0 - 90.0))

            drawLine(
                color = TermuxTextPrimary,
                start = center,
                end = Offset(center.x + (radius * 0.5f * cos(hrAngle)).toFloat(), center.y + (radius * 0.5f * sin(hrAngle)).toFloat()),
                strokeWidth = 5f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = TermuxCyan,
                start = center,
                end = Offset(center.x + (radius * 0.72f * cos(minAngle)).toFloat(), center.y + (radius * 0.72f * sin(minAngle)).toFloat()),
                strokeWidth = 3.5f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = TermuxEmerald,
                start = center,
                end = Offset(center.x + (radius * 0.8f * cos(secAngle)).toFloat(), center.y + (radius * 0.8f * sin(secAngle)).toFloat()),
                strokeWidth = 2f,
                cap = StrokeCap.Round
            )
            drawCircle(TermuxEmerald, radius = 5f, center = center)
        }
        Spacer(Modifier.height(8.dp))
        Text(timeText, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TermuxEmerald)
    }
}

@Composable
fun X11EyesContent(cursorPos: Offset) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF101820)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
            val cy = size.height / 2f
            val leftCenter = Offset(size.width * 0.28f, cy)
            val rightCenter = Offset(size.width * 0.72f, cy)
            val rx = size.width * 0.19f
            val ry = size.height * 0.36f
            val pupilR = minOf(rx, ry) * 0.36f

            listOf(leftCenter, rightCenter).forEach { center ->
                drawOval(
                    color = Color.White,
                    topLeft = Offset(center.x - rx, center.y - ry),
                    size = Size(rx * 2, ry * 2)
                )
                drawOval(
                    color = TermuxObsidian,
                    topLeft = Offset(center.x - rx, center.y - ry),
                    size = Size(rx * 2, ry * 2),
                    style = Stroke(5f)
                )
                val angle = atan2((cursorPos.y - center.y * 2f).toDouble(), (cursorPos.x - center.x * 2f).toDouble())
                val px = center.x + ((rx - pupilR - 4f) * 0.75f * cos(angle)).toFloat()
                val py = center.y + ((ry - pupilR - 4f) * 0.75f * sin(angle)).toFloat()
                drawCircle(Color(0xFF0B0E11), radius = pupilR, center = Offset(px, py))
                drawCircle(TermuxEmerald, radius = pupilR * 0.32f, center = Offset(px - pupilR * 0.2f, py - pupilR * 0.2f))
            }
        }
    }
}

@Composable
fun X11CalcContent() {
    var expr by remember { mutableStateOf("") }
    var display by remember { mutableStateOf("0") }

    fun evalSimple(raw: String): String {
        return try {
            val tokens = Regex("\\d+(?:\\.\\d+)?|[+\\-*/]").findAll(raw).map { it.value }.toList()
            if (tokens.isEmpty()) return "0"
            var acc = tokens[0].toDouble()
            var i = 1
            while (i + 1 < tokens.size) {
                val op = tokens[i]
                val rhs = tokens[i + 1].toDouble()
                acc = when (op) {
                    "+" -> acc + rhs
                    "-" -> acc - rhs
                    "*" -> acc * rhs
                    "/" -> if (rhs == 0.0) return "Err" else acc / rhs
                    else -> acc
                }
                i += 2
            }
            if (acc % 1.0 == 0.0) acc.toLong().toString() else "%.4f".format(Locale.US, acc).trimEnd('0').trimEnd('.')
        } catch (_: Exception) {
            "Err"
        }
    }

    val rows = remember {
        listOf(
            listOf("7", "8", "9", "/"),
            listOf("4", "5", "6", "*"),
            listOf("1", "2", "3", "-"),
            listOf("C", "0", "=", "+")
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TermuxObsidian)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF0E1D15))
                .border(1.dp, TermuxEmerald.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                .padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            Text(
                text = display,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = TermuxEmerald,
                textAlign = TextAlign.End,
                maxLines = 1
            )
        }
        rows.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { key ->
                    val isOp = key in listOf("/", "*", "-", "+", "=")
                    Surface(
                        color = when {
                            key == "=" -> TermuxEmerald
                            key == "C" -> TermuxAmber.copy(alpha = 0.2f)
                            isOp -> TermuxSurfaceElevated
                            else -> Color(0xFF151C24)
                        },
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clickable {
                                when (key) {
                                    "C" -> { expr = ""; display = "0" }
                                    "=" -> {
                                        val res = evalSimple(expr)
                                        display = res
                                        expr = if (res == "Err") "" else res
                                    }
                                    else -> {
                                        expr += key
                                        display = expr
                                    }
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = key,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                color = if (key == "=") TermuxObsidian else if (key == "C") TermuxAmber else TermuxTextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun X11Chip8Content(chip8: Chip8Emulator) {
    val snap by chip8.snapshot.collectAsState()
    var running by remember { mutableStateOf(true) }

    LaunchedEffect(running) {
        while (running) {
            chip8.stepCycles(10)
            chip8.tickTimers()
            delay(16L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TermuxObsidian)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF040D08))
                .border(1.dp, TermuxEmerald.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                .padding(4.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cw = size.width / Chip8Emulator.WIDTH
                val ch = size.height / Chip8Emulator.HEIGHT
                val display = snap.display
                for (y in 0 until Chip8Emulator.HEIGHT) {
                    val ro = y * Chip8Emulator.WIDTH
                    for (x in 0 until Chip8Emulator.WIDTH) {
                        if (display[ro + x].toInt() == 1) {
                            drawRect(TermuxEmerald, Offset(x * cw, y * ch), Size(cw, ch))
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(snap.romName, fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = TermuxTextMuted)
            Row {
                IconButton(onClick = { running = !running }) {
                    Icon(
                        if (running) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (running) "Pause" else "Play",
                        tint = TermuxEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = { chip8.reset() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Reset", tint = TermuxCyan, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
fun X11TextPadContent(env: TermuxEnvironment) {
    val notesFile = remember(env.homeDir.absolutePath) { File(env.homeDir, "notes.txt") }
    var text by remember {
        mutableStateOf(
            if (notesFile.exists()) notesFile.readText()
            else "# Notes TermPlus X11\nCompatible avec com.termux.x11 !\n"
        )
    }
    var savedBanner by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TermuxObsidian)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        BasicTextField(
            value = text,
            onValueChange = { text = it; savedBanner = false },
            cursorBrush = SolidColor(TermuxEmerald),
            textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, lineHeight = 16.sp, color = TermuxTextPrimary),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF10151C))
                .padding(8.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (savedBanner) "Enregistré !" else "~/notes.txt",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                color = if (savedBanner) TermuxEmerald else TermuxTextMuted
            )
            OutlinedButton(onClick = {
                notesFile.writeText(text)
                savedBanner = true
            }) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Sauver", fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun X11DisplayInfoContent(
    x11Server: X11Server,
    onLaunchExternal: () -> Unit,
    onGenerateScript: () -> Unit
) {
    val context = LocalContext.current
    val snap by x11Server.snapshot.collectAsState()
    val infoText = remember(snap, context) { x11Server.formatXdpyInfo(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TermuxObsidian)
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = infoText,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            color = TermuxCyan
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(
                onClick = onLaunchExternal,
                colors = ButtonDefaults.buttonColors(containerColor = TermuxEmerald, contentColor = TermuxObsidian),
                modifier = Modifier.weight(1f)
            ) {
                Text("Termux:X11", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onGenerateScript,
                modifier = Modifier.weight(1f)
            ) {
                Text("Script .sh", fontSize = 11.sp)
            }
        }
    }
}
