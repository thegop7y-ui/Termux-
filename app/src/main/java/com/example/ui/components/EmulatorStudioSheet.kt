package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.emulator.Chip8Emulator
import com.example.core.emulator.TinyVmAssembler
import com.example.core.emulator.TinyVmEngine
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

enum class EmulatorTab { CHIP8, TINYVM }

private enum class PhosphorTheme(val label: String, val fg: Color, val bg: Color) {
    EMERALD("Émeraude", Color(0xFF00E676), Color(0xFF06110C)),
    AMBER("Ambre", Color(0xFFFBBF24), Color(0xFF140D04)),
    CYAN("Cyan", Color(0xFF38BDF8), Color(0xFF040F17)),
    CLASSIC("CRT Blanc", Color(0xFFE6EDF3), Color(0xFF0B0E11))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmulatorStudioSheet(
    chip8: Chip8Emulator,
    tinyVm: TinyVmEngine,
    initialTab: EmulatorTab,
    initialAsmSource: String?,
    onImportRom: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }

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
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (activeTab == EmulatorTab.CHIP8) Icons.Default.SportsEsports else Icons.Default.Memory,
                        contentDescription = null,
                        tint = TermuxEmerald,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Emulator Studio",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("emulator_close_btn")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Fermer Emulator Studio")
                }
            }

            Spacer(Modifier.height(8.dp))

            TabRow(
                selectedTabIndex = activeTab.ordinal,
                containerColor = TermuxSurfaceElevated,
                contentColor = TermuxEmerald,
                modifier = Modifier.clip(RoundedCornerShape(10.dp))
            ) {
                Tab(
                    selected = activeTab == EmulatorTab.CHIP8,
                    onClick = { activeTab = EmulatorTab.CHIP8 },
                    text = { Text("CHIP-8 Console") },
                    modifier = Modifier.testTag("emulator_tab_chip8")
                )
                Tab(
                    selected = activeTab == EmulatorTab.TINYVM,
                    onClick = { activeTab = EmulatorTab.TINYVM },
                    text = { Text("TinyVM CPU") },
                    modifier = Modifier.testTag("emulator_tab_tinyvm")
                )
            }

            Spacer(Modifier.height(12.dp))

            when (activeTab) {
                EmulatorTab.CHIP8 -> Chip8TabContent(chip8 = chip8, onImportRom = onImportRom)
                EmulatorTab.TINYVM -> TinyVmTabContent(tinyVm = tinyVm, initialAsmSource = initialAsmSource)
            }
        }
    }
}

@Composable
private fun Chip8TabContent(
    chip8: Chip8Emulator,
    onImportRom: () -> Unit
) {
    val snap by chip8.snapshot.collectAsState()
    var running by remember { mutableStateOf(true) }
    var cyclesPerFrame by remember { mutableFloatStateOf(10f) }
    var phosphor by remember { mutableStateOf(PhosphorTheme.EMERALD) }
    var pressedKey by remember { mutableIntStateOf(-1) }
    val builtinRoms = remember { Chip8Emulator.builtinRoms() }

    LaunchedEffect(running, cyclesPerFrame) {
        while (running) {
            chip8.stepCycles(cyclesPerFrame.toInt().coerceIn(1, 30))
            chip8.tickTimers()
            delay(16L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // ROM Selector row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            builtinRoms.forEach { rom ->
                FilterChip(
                    selected = snap.romName == rom.name,
                    onClick = {
                        chip8.loadRom(rom.name, rom.bytes)
                        running = true
                    },
                    label = { Text(rom.name, fontSize = 12.sp) }
                )
            }
            OutlinedButton(
                onClick = onImportRom,
                modifier = Modifier.testTag("chip8_import_rom_btn")
            ) {
                Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("ROM .ch8", fontSize = 12.sp)
            }
        }

        // 64x32 CRT Display
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f)
                .clip(RoundedCornerShape(12.dp))
                .background(phosphor.bg)
                .border(1.5.dp, phosphor.fg.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                .padding(6.dp)
                .testTag("chip8_screen")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cellW = size.width / Chip8Emulator.WIDTH
                val cellH = size.height / Chip8Emulator.HEIGHT
                val pxGap = 0.7f
                val display = snap.display
                for (y in 0 until Chip8Emulator.HEIGHT) {
                    val rowOffset = y * Chip8Emulator.WIDTH
                    for (x in 0 until Chip8Emulator.WIDTH) {
                        if (display[rowOffset + x].toInt() == 1) {
                            drawRect(
                                color = phosphor.fg,
                                topLeft = Offset(x * cellW, y * cellH),
                                size = Size((cellW - pxGap).coerceAtLeast(1f), (cellH - pxGap).coerceAtLeast(1f))
                            )
                        }
                    }
                }
            }
        }

        // Compact CPU HUD
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(TermuxObsidian)
                .border(1.dp, TermuxBorder, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            HudStat("PC", "%03X".format(snap.pc))
            HudStat("I", "%03X".format(snap.indexReg))
            HudStat("SP", "%X".format(snap.sp))
            HudStat("DT", "%02d".format(snap.delayTimer))
            HudStat("OP", "%04X".format(snap.lastOpcode))
            HudStat("CYC", "${snap.instructionsExecuted / 1000}k")
        }

        // Playback Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { running = !running },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (running) TermuxAmber else TermuxEmerald,
                    contentColor = TermuxObsidian
                ),
                modifier = Modifier.weight(1f).testTag("chip8_play_pause_btn")
            ) {
                Icon(
                    imageVector = if (running) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (running) "Pause" else "Démarrer", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = {
                    running = false
                    chip8.stepCycles(1)
                },
                modifier = Modifier.testTag("chip8_step_btn")
            ) {
                Icon(Icons.Default.SkipNext, contentDescription = "Pas CPU", modifier = Modifier.size(18.dp))
            }
            OutlinedButton(
                onClick = { chip8.reset() },
                modifier = Modifier.testTag("chip8_reset_btn")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Réinitialiser", modifier = Modifier.size(18.dp))
            }
        }

        // Speed & Phosphor Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Vitesse: ${cyclesPerFrame.toInt()}/f",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp,
                color = TermuxTextMuted
            )
            Slider(
                value = cyclesPerFrame,
                onValueChange = { cyclesPerFrame = it },
                valueRange = 1f..25f,
                colors = SliderDefaults.colors(
                    thumbColor = TermuxEmerald,
                    activeTrackColor = TermuxEmerald
                ),
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PhosphorTheme.entries.forEach { t ->
                FilterChip(
                    selected = phosphor == t,
                    onClick = { phosphor = t },
                    label = { Text(t.label, fontSize = 11.sp) }
                )
            }
        }

        // 4x4 Hardware Hex Keypad (with 48.dp touch targets)
        val keypadLayout = remember {
            listOf(
                listOf(0x1, 0x2, 0x3, 0xC),
                listOf(0x4, 0x5, 0x6, 0xD),
                listOf(0x7, 0x8, 0x9, 0xE),
                listOf(0xA, 0x0, 0xB, 0xF)
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "CLAVIER HEXADÉCIMAL (Star Ship: 2↑ 4← 6→ 8↓)",
                style = MaterialTheme.typography.labelSmall,
                color = TermuxTextMuted
            )
            keypadLayout.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    row.forEach { code ->
                        val active = pressedKey == code
                        Surface(
                            color = if (active) TermuxEmerald.copy(alpha = 0.25f) else TermuxSurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .border(
                                    1.dp,
                                    if (active) TermuxEmerald else TermuxBorder,
                                    RoundedCornerShape(10.dp)
                                )
                                .pointerInput(code) {
                                    detectTapGestures(
                                        onPress = {
                                            pressedKey = code
                                            chip8.setKey(code, true)
                                            tryAwaitRelease()
                                            chip8.setKey(code, false)
                                            if (pressedKey == code) pressedKey = -1
                                        }
                                    )
                                }
                                .testTag("chip8_key_${code.toString(16)}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = code.toString(16).uppercase(),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = if (active) TermuxEmerald else TermuxTextPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HudStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontFamily = JetBrainsMonoFamily, fontSize = 9.sp, color = TermuxTextMuted)
        Text(value, fontFamily = JetBrainsMonoFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TermuxEmerald)
    }
}

@Composable
private fun TinyVmTabContent(
    tinyVm: TinyVmEngine,
    initialAsmSource: String?
) {
    val snap by tinyVm.snapshot.collectAsState()
    val presets = remember { TinyVmAssembler.presetPrograms }
    var selectedPreset by remember { mutableStateOf(presets.keys.first()) }
    var sourceCode by remember(initialAsmSource) {
        mutableStateOf(initialAsmSource ?: presets.values.first())
    }

    LaunchedEffect(initialAsmSource) {
        if (!initialAsmSource.isNullOrBlank()) {
            tinyVm.loadSource("Script ASM", initialAsmSource)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Preset Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.forEach { (name, code) ->
                FilterChip(
                    selected = selectedPreset == name,
                    onClick = {
                        selectedPreset = name
                        sourceCode = code
                        tinyVm.loadSource(name, code)
                    },
                    label = { Text(name, fontSize = 12.sp) }
                )
            }
        }

        // Source Code Input
        OutlinedTextField(
            value = sourceCode,
            onValueChange = { sourceCode = it },
            label = { Text("Assembleur TinyVM") },
            textStyle = MaterialTheme.typography.bodySmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp,
                lineHeight = 15.sp
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp, max = 180.dp)
                .testTag("tinyvm_source_input")
        )

        // Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    tinyVm.loadSource(selectedPreset, sourceCode)
                    tinyVm.runToCompletion()
                },
                colors = ButtonDefaults.buttonColors(containerColor = TermuxEmerald, contentColor = TermuxObsidian),
                modifier = Modifier.weight(1f).testTag("tinyvm_run_btn")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Exécuter", fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = {
                    if (snap.cycles == 0L && snap.program.isEmpty()) {
                        tinyVm.loadSource(selectedPreset, sourceCode)
                    }
                    tinyVm.step()
                },
                modifier = Modifier.testTag("tinyvm_step_btn")
            ) {
                Icon(Icons.Default.SkipNext, contentDescription = "Pas CPU", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Step")
            }
            OutlinedButton(
                onClick = { tinyVm.loadSource(selectedPreset, sourceCode) },
                modifier = Modifier.testTag("tinyvm_reset_btn")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Assembler & Reset", modifier = Modifier.size(18.dp))
            }
        }

        // Registers Grid (R0..R7)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(TermuxObsidian)
                .border(1.dp, TermuxBorder, RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FlagBadge("PC", snap.pc.toString(), TermuxCyan)
                FlagBadge("SP", snap.sp.toString(), TermuxCyan)
                FlagBadge("Z", if (snap.zeroFlag) "1" else "0", if (snap.zeroFlag) TermuxEmerald else TermuxTextMuted)
                FlagBadge("N", if (snap.negativeFlag) "1" else "0", if (snap.negativeFlag) TermuxAmber else TermuxTextMuted)
                FlagBadge(
                    "État",
                    if (snap.halted) "HALT" else "RUN",
                    if (snap.halted) TermuxRed else TermuxEmerald
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (r in 0..3) {
                    RegCell("R$r", snap.registers[r], Modifier.weight(1f))
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (r in 4..7) {
                    RegCell("R$r", snap.registers[r], Modifier.weight(1f))
                }
            }
        }

        // Console Output
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(TermuxObsidian)
                .border(1.dp, TermuxBorder, RoundedCornerShape(10.dp))
                .padding(10.dp)
        ) {
            Text(
                text = "SORTIE CONSOLE (${snap.cycles} cycles)",
                style = MaterialTheme.typography.labelSmall,
                color = TermuxTextMuted
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = snap.output.ifBlank { "(Cliquez sur Exécuter ou Step)" },
                fontFamily = JetBrainsMonoFamily,
                fontSize = 12.sp,
                color = TermuxEmerald
            )
        }

        // Disassembly view with highlighted PC
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(TermuxSurfaceElevated)
                .border(1.dp, TermuxBorder, RoundedCornerShape(10.dp))
                .padding(8.dp)
        ) {
            Text(
                text = "DÉSASSEMBLAGE (${snap.program.size} instructions)",
                style = MaterialTheme.typography.labelSmall,
                color = TermuxTextMuted,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                itemsIndexed(snap.program) { idx, inst ->
                    val current = idx == snap.pc && !snap.halted
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (current) TermuxEmerald.copy(alpha = 0.2f) else Color.Transparent)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "%02d:".format(idx),
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = if (current) TermuxEmerald else TermuxTextMuted,
                            modifier = Modifier.width(30.dp)
                        )
                        Text(
                            text = inst.rawLine,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                            color = if (current) TermuxTextPrimary else TermuxTextPrimary.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Non-zero Memory inspection
        val nonZeroMem = remember(snap.cycles, snap.halted) {
            snap.memory.indices.mapNotNull { idx ->
                val v = snap.memory[idx]
                if (v != 0) idx to v else null
            }.take(16)
        }
        if (nonZeroMem.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                nonZeroMem.forEach { (addr, value) ->
                    Surface(
                        color = TermuxObsidian,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.border(1.dp, TermuxBorder, RoundedCornerShape(6.dp))
                    ) {
                        Text(
                            text = "[$addr]=$value",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = TermuxCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FlagBadge(label: String, value: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$label:", fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = TermuxTextMuted)
        Spacer(Modifier.width(3.dp))
        Text(value, fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun RegCell(label: String, value: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(TermuxSurfaceElevated)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = TermuxTextMuted)
        Text(value.toString(), fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TermuxTextPrimary)
    }
}
