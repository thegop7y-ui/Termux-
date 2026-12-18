package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.core.emulator.Chip8Emulator
import com.example.core.fs.TermuxEnvironment
import com.example.core.shell.ShellSession
import com.example.core.x11.X11AppKind
import com.example.core.x11.X11Server
import com.example.core.x11.X11TouchMode
import com.example.core.x11.X11Wallpaper
import com.example.core.x11.X11WindowState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TermuxAmber
import com.example.ui.theme.TermuxBorder
import com.example.ui.theme.TermuxCyan
import com.example.ui.theme.TermuxEmerald
import com.example.ui.theme.TermuxObsidian
import com.example.ui.theme.TermuxRed
import com.example.ui.theme.TermuxSurface
import com.example.ui.theme.TermuxSurfaceElevated
import com.example.ui.theme.TermuxTextMuted
import com.example.ui.theme.TermuxTextPrimary
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun X11DesktopOverlay(
    x11Server: X11Server,
    env: TermuxEnvironment,
    shellSession: ShellSession,
    chip8: Chip8Emulator,
    onToggleServer: (Boolean) -> Unit,
    onLaunchExternalTermuxX11: () -> Unit,
    onGenerateLauncherScript: () -> Unit,
    onExitDesktop: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val snap by x11Server.snapshot.collectAsState()
    var showLauncher by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var cursorPos by remember { mutableStateOf(Offset(260f, 320f)) }
    var clockStr by remember { mutableStateOf(SimpleDateFormat("HH:mm", Locale.US).format(Date())) }

    BackHandler {
        if (showSettings) showSettings = false
        else if (showLauncher) showLauncher = false
        else onExitDesktop()
    }

    LaunchedEffect(Unit) {
        while (true) {
            clockStr = SimpleDateFormat("HH:mm", Locale.US).format(Date())
            delay(10_000L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TermuxObsidian)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("x11_desktop_overlay")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top X11 Status Panel (XFCE-style)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(Color(0xFF0E141B))
                    .border(0.5.dp, TermuxBorder)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        IconButton(
                            onClick = { showLauncher = true },
                            modifier = Modifier.testTag("x11_launcher_btn")
                        ) {
                            Icon(Icons.Default.Apps, contentDescription = "Applications X11", tint = TermuxEmerald)
                        }
                        DropdownMenu(
                            expanded = showLauncher,
                            onDismissRequest = { showLauncher = false }
                        ) {
                            X11MenuItem("xterm (Terminal)", Icons.Default.Terminal) {
                                showLauncher = false; x11Server.openWindow(X11AppKind.XTERM)
                            }
                            X11MenuItem("xclock (Horloge)", Icons.Default.Schedule) {
                                showLauncher = false; x11Server.openWindow(X11AppKind.XCLOCK)
                            }
                            X11MenuItem("xeyes (Curseur)", Icons.Default.Visibility) {
                                showLauncher = false; x11Server.openWindow(X11AppKind.XEYES)
                            }
                            X11MenuItem("xcalc (Calculatrice)", Icons.Default.Calculate) {
                                showLauncher = false; x11Server.openWindow(X11AppKind.XCALC)
                            }
                            X11MenuItem("CHIP-8 Console", Icons.Default.SportsEsports) {
                                showLauncher = false; x11Server.openWindow(X11AppKind.CHIP8)
                            }
                            X11MenuItem("TextPad (~/notes.txt)", Icons.Default.Description) {
                                showLauncher = false; x11Server.openWindow(X11AppKind.TEXTPAD)
                            }
                            X11MenuItem("xdpyinfo (Serveur)", Icons.Default.Info) {
                                showLauncher = false; x11Server.openWindow(X11AppKind.XDPYINFO)
                            }
                            X11MenuItem("Paramètres Termux:X11", Icons.Default.Settings) {
                                showLauncher = false; showSettings = true
                            }
                            X11MenuItem("Ouvrir Termux:X11 externe", Icons.Default.Launch) {
                                showLauncher = false; onLaunchExternalTermuxX11()
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (snap.isRunning) TermuxEmerald else TermuxAmber)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "X11 ${snap.config.displayString} :${snap.config.tcpPort}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = TermuxTextPrimary
                    )
                }

                // Minimized / open window pills
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    snap.windows.forEach { win ->
                        val active = win.id == snap.focusedWindowId && !win.minimized
                        Text(
                            text = win.title.substringBefore(" "),
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = if (active) TermuxEmerald else TermuxTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) TermuxEmerald.copy(alpha = 0.16f) else TermuxSurfaceElevated)
                                .border(0.5.dp, if (active) TermuxEmerald else TermuxBorder, RoundedCornerShape(6.dp))
                                .clickable { x11Server.focusWindow(win.id) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showSettings = true },
                        modifier = Modifier.testTag("x11_settings_btn")
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "Paramètres X11", tint = TermuxCyan, modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = clockStr,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = TermuxTextPrimary,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    IconButton(
                        onClick = onExitDesktop,
                        modifier = Modifier.testTag("x11_exit_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Retour au terminal", tint = TermuxRed, modifier = Modifier.size(19.dp))
                    }
                }
            }

            // Desktop Workspace Canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(snap.config.touchMode) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            cursorPos = Offset(
                                (cursorPos.x + dragAmount.x).coerceIn(0f, size.width.toFloat()),
                                (cursorPos.y + dragAmount.y).coerceIn(0f, size.height.toFloat())
                            )
                        }
                    }
            ) {
                X11WallpaperBackground(wallpaper = snap.config.wallpaper)

                // Desktop shortcut column
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DesktopShortcut("xterm", Icons.Default.Terminal, TermuxEmerald) { x11Server.openWindow(X11AppKind.XTERM) }
                    DesktopShortcut("xeyes", Icons.Default.Visibility, TermuxCyan) { x11Server.openWindow(X11AppKind.XEYES) }
                    DesktopShortcut("xcalc", Icons.Default.Calculate, TermuxAmber) { x11Server.openWindow(X11AppKind.XCALC) }
                    DesktopShortcut("CHIP-8", Icons.Default.SportsEsports, TermuxEmerald) { x11Server.openWindow(X11AppKind.CHIP8) }
                }

                // Floating X11 Windows
                snap.windows.filterNot { it.minimized }.sortedBy { it.zIndex }.forEach { win ->
                    X11WindowFrame(
                        window = win,
                        isFocused = win.id == snap.focusedWindowId,
                        onFocus = { x11Server.focusWindow(win.id) },
                        onClose = { x11Server.closeWindow(win.id) },
                        onMinimize = { x11Server.toggleMinimize(win.id) },
                        onMaximize = { x11Server.toggleMaximize(win.id) },
                        onDragDp = { dx, dy -> x11Server.moveWindowBy(win.id, dx, dy) },
                        densityScale = density.density
                    ) {
                        when (win.kind) {
                            X11AppKind.XTERM -> X11XtermContent(session = shellSession)
                            X11AppKind.XCLOCK -> X11ClockContent()
                            X11AppKind.XEYES -> X11EyesContent(cursorPos = cursorPos)
                            X11AppKind.XCALC -> X11CalcContent()
                            X11AppKind.CHIP8 -> X11Chip8Content(chip8 = chip8)
                            X11AppKind.TEXTPAD -> X11TextPadContent(env = env)
                            X11AppKind.XDPYINFO -> X11DisplayInfoContent(
                                x11Server = x11Server,
                                onLaunchExternal = onLaunchExternalTermuxX11,
                                onGenerateScript = onGenerateLauncherScript
                            )
                        }
                    }
                }

                // Virtual X11 Cursor (for Trackpad mode or xeyes)
                if (snap.config.showCursor && snap.config.touchMode == X11TouchMode.TRACKPAD) {
                    Canvas(modifier = Modifier.fillMaxSize().zIndex(9999f)) {
                        val path = Path().apply {
                            moveTo(cursorPos.x, cursorPos.y)
                            lineTo(cursorPos.x, cursorPos.y + 24f)
                            lineTo(cursorPos.x + 8f, cursorPos.y + 18f)
                            lineTo(cursorPos.x + 17f, cursorPos.y + 17f)
                            close()
                        }
                        drawPath(path, color = Color.White)
                    }
                }
            }

            // Slim Bottom Dock / Quick Toggle Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0E141B))
                    .border(0.5.dp, TermuxBorder)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            val next = if (snap.config.touchMode == X11TouchMode.DIRECT) X11TouchMode.TRACKPAD else X11TouchMode.DIRECT
                            x11Server.updateConfig { it.copy(touchMode = next) }
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Mouse, contentDescription = "Mode tactile", tint = TermuxCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(snap.config.touchMode.label, fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = TermuxTextPrimary)
                }

                Text(
                    text = "${snap.config.width}×${snap.config.height} • ${snap.connectedClients} client(s)",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = TermuxTextMuted
                )

                Text(
                    text = "Termux:X11",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TermuxEmerald,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(TermuxEmerald.copy(alpha = 0.14f))
                        .border(1.dp, TermuxEmerald.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .clickable(onClick = onLaunchExternalTermuxX11)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }

    if (showSettings) {
        val extInstalled = remember(context) { X11Server.isTermuxX11Installed(context) }
        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = TermuxSurface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.DesktopWindows, contentDescription = null, tint = TermuxEmerald)
                    Spacer(Modifier.width(8.dp))
                    Text("Configuration Termux:X11")
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Serveur X11 local (:0)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("TCP 127.0.0.1:${snap.config.tcpPort}", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = TermuxTextMuted)
                        }
                        Switch(checked = snap.isRunning, onCheckedChange = onToggleServer)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Audio Pulse (127.0.0.1)", fontSize = 13.sp)
                        Switch(
                            checked = snap.config.pulseAudioEnabled,
                            onCheckedChange = { en -> x11Server.updateConfig { it.copy(pulseAudioEnabled = en) } }
                        )
                    }

                    Text("Résolution", style = MaterialTheme.typography.labelSmall, color = TermuxTextMuted)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(800 to 600, 1024 to 768, 1280 to 720, 1920 to 1080).forEach { (w, h) ->
                            FilterChip(
                                selected = snap.config.width == w && snap.config.height == h,
                                onClick = { x11Server.updateConfig { it.copy(width = w, height = h) } },
                                label = { Text("${w}×$h", fontSize = 11.sp) }
                            )
                        }
                    }

                    Text("Fond d'écran", style = MaterialTheme.typography.labelSmall, color = TermuxTextMuted)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        X11Wallpaper.entries.forEach { wp ->
                            FilterChip(
                                selected = snap.config.wallpaper == wp,
                                onClick = { x11Server.updateConfig { it.copy(wallpaper = wp) } },
                                label = { Text(wp.label, fontSize = 11.sp) }
                            )
                        }
                    }

                    Surface(
                        color = TermuxObsidian,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, TermuxBorder, RoundedCornerShape(8.dp))
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "App com.termux.x11 : ${if (extInstalled) "Installée ✓" else "Non détectée"}",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = if (extInstalled) TermuxEmerald else TermuxAmber
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onGenerateLauncherScript) {
                                    Text("Script .sh", fontSize = 11.sp)
                                }
                                Button(
                                    onClick = onLaunchExternalTermuxX11,
                                    colors = ButtonDefaults.buttonColors(containerColor = TermuxEmerald, contentColor = TermuxObsidian)
                                ) {
                                    Text("Lancer X11", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettings = false }) { Text("Fermer") }
            }
        )
    }
}

@Composable
private fun X11MenuItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, fontSize = 13.sp) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
        onClick = onClick
    )
}

@Composable
private fun DesktopShortcut(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(62.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(TermuxObsidian.copy(alpha = 0.72f))
                .border(1.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(3.dp))
        Text(label, fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = TermuxTextPrimary)
    }
}

@Composable
private fun X11WallpaperBackground(wallpaper: X11Wallpaper) {
    when (wallpaper) {
        X11Wallpaper.CYBER_GRID -> Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(Brush.linearGradient(listOf(Color(0xFF07110E), Color(0xFF09141F), Color(0xFF060B10))))
            val step = 42.dp.toPx()
            var x = 0f
            while (x < size.width) {
                drawLine(TermuxEmerald.copy(alpha = 0.06f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += step
            }
            var y = 0f
            while (y < size.height) {
                drawLine(TermuxCyan.copy(alpha = 0.05f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += step
            }
        }
        X11Wallpaper.DEEP_AURORA -> Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0xFF0B132B), Color(0xFF1C2541), Color(0xFF0A2E2A)))
            )
        )
        X11Wallpaper.RETRO_TEAL -> Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.linearGradient(listOf(Color(0xFF0D4747), Color(0xFF093135)))
            )
        )
    }
}

@Composable
private fun X11WindowFrame(
    window: X11WindowState,
    isFocused: Boolean,
    onFocus: () -> Unit,
    onClose: () -> Unit,
    onMinimize: () -> Unit,
    onMaximize: () -> Unit,
    onDragDp: (Float, Float) -> Unit,
    densityScale: Float,
    content: @Composable () -> Unit
) {
    val sizeMod = if (window.maximized) {
        Modifier.fillMaxSize()
    } else {
        Modifier
            .offset { IntOffset((window.xDp * densityScale).roundToInt(), (window.yDp * densityScale).roundToInt()) }
            .width(window.widthDp.dp)
            .height(window.heightDp.dp)
    }

    Column(
        modifier = sizeMod
            .zIndex(window.zIndex.toFloat())
            .shadow(if (isFocused) 12.dp else 4.dp, RoundedCornerShape(if (window.maximized) 0.dp else 10.dp))
            .clip(RoundedCornerShape(if (window.maximized) 0.dp else 10.dp))
            .border(
                width = if (isFocused) 1.5.dp else 1.dp,
                color = if (isFocused) TermuxEmerald.copy(alpha = 0.8f) else TermuxBorder,
                shape = RoundedCornerShape(if (window.maximized) 0.dp else 10.dp)
            )
            .background(TermuxObsidian)
            .clickable(onClick = onFocus)
    ) {
        // Draggable Titlebar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(if (isFocused) Color(0xFF17222B) else Color(0xFF121820))
                .pointerInput(window.id, window.maximized) {
                    detectDragGestures(
                        onDragStart = { onFocus() },
                        onDrag = { change, drag ->
                            change.consume()
                            onDragDp(drag.x / densityScale, drag.y / densityScale)
                        }
                    )
                }
                .padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = window.title,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp,
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Normal,
                color = if (isFocused) TermuxTextPrimary else TermuxTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(32.dp).clickable(onClick = onMinimize),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Réduire", tint = TermuxAmber, modifier = Modifier.size(14.dp))
                }
                Box(
                    modifier = Modifier.size(32.dp).clickable(onClick = onMaximize),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.CropSquare, contentDescription = "Agrandir", tint = TermuxCyan, modifier = Modifier.size(13.dp))
                }
                Box(
                    modifier = Modifier.size(32.dp).clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Fermer fenêtre", tint = TermuxRed, modifier = Modifier.size(15.dp))
                }
            }
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            content()
        }
    }
}
