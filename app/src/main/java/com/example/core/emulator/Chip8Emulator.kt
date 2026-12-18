package com.example.core.emulator

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.random.Random

data class Chip8Snapshot(
    val display: ByteArray, // 64 * 32 = 2048 pixels (0 or 1)
    val pc: Int,
    val indexReg: Int,
    val sp: Int,
    val delayTimer: Int,
    val soundTimer: Int,
    val vRegs: IntArray,
    val lastOpcode: Int,
    val romName: String,
    val instructionsExecuted: Long,
    val frameId: Long
)

data class BuiltinChip8Rom(
    val id: String,
    val name: String,
    val description: String,
    val bytes: ByteArray
)

/**
 * Full, real CHIP-8 Virtual Machine CPU emulator (64x32 framebuffer, 4 KB RAM, 16 V-registers,
 * stack, delay/sound timers, hex keypad, all standard CHIP-8 opcodes).
 */
class Chip8Emulator {
    companion object {
        const val WIDTH = 64
        const val HEIGHT = 32
        const val MEMORY_SIZE = 4096
        const val PROGRAM_START = 0x200

        private val FONTSET = intArrayOf(
            0xF0, 0x90, 0x90, 0x90, 0xF0, // 0
            0x20, 0x60, 0x20, 0x20, 0x70, // 1
            0xF0, 0x10, 0xF0, 0x80, 0xF0, // 2
            0xF0, 0x10, 0xF0, 0x10, 0xF0, // 3
            0x90, 0x90, 0xF0, 0x10, 0x10, // 4
            0xF0, 0x80, 0xF0, 0x10, 0xF0, // 5
            0xF0, 0x80, 0xF0, 0x90, 0xF0, // 6
            0xF0, 0x10, 0x20, 0x40, 0x40, // 7
            0xF0, 0x90, 0xF0, 0x90, 0xF0, // 8
            0xF0, 0x90, 0xF0, 0x10, 0xF0, // 9
            0xF0, 0x90, 0xF0, 0x90, 0x90, // A
            0xE0, 0x90, 0xE0, 0x90, 0xE0, // B
            0xF0, 0x80, 0x80, 0x80, 0xF0, // C
            0xE0, 0x90, 0x90, 0x90, 0xE0, // D
            0xF0, 0x80, 0xF0, 0x80, 0xF0, // E
            0xF0, 0x80, 0xF0, 0x80, 0x80  // F
        )

        private fun assembleOpcodes(vararg words: Int): ByteArray {
            val out = ByteArray(words.size * 2)
            for (i in words.indices) {
                out[i * 2] = ((words[i] ushr 8) and 0xFF).toByte()
                out[i * 2 + 1] = (words[i] and 0xFF).toByte()
            }
            return out
        }

        /** Real runnable CHIP-8 binary ROMs assembled directly in opcodes */
        fun builtinRoms(): List<BuiltinChip8Rom> {
            // 1. Diagonal Maze (classic 10PRINT maze drawn on real CHIP-8 CPU!)
            val mazeCode = assembleOpcodes(
                0x6000, // 200: V0 = x = 0
                0x6100, // 202: V1 = y = 0
                0xC201, // 204: V2 = rnd & 1
                0x3201, // 206: skip if V2 == 1
                0x120E, // 208: jmp 20E
                0xA224, // 20A: I = slash sprite
                0x1210, // 20C: jmp 210
                0xA228, // 20E: I = backslash sprite
                0xD014, // 210: draw 4px sprite at (V0, V1)
                0x7004, // 212: V0 += 4
                0x3040, // 214: skip if V0 == 64
                0x1204, // 216: jmp 204
                0x6000, // 218: V0 = 0
                0x7104, // 21A: V1 += 4
                0x3120, // 21C: skip if V1 == 32
                0x1204, // 21E: jmp 204
                0x00E0, // 220: clear screen to loop endlessly
                0x1200, // 222: jmp 200
                0x8040, 0x2010, // 224: sprite '/'
                0x1020, 0x4080  // 228: sprite '\'
            )

            // 2. Bouncing Ball / DVD Bounce Demo (interactive speed with keys 2/8 or auto!)
            val bounceCode = assembleOpcodes(
                0x600A, // 200: V0 = x = 10
                0x6108, // 202: V1 = y = 8
                0x6201, // 204: V2 = dx = +1
                0x6301, // 206: V3 = dy = +1
                0xA238, // 208: I = ball sprite (4x4)
                0xD014, // 20A: draw ball
                0x6402, // 20C: V4 = 2 ticks delay
                0xF415, // 20E: DT = V4
                0xF507, // 210: V5 = DT
                0x3500, // 212: skip if DT == 0
                0x1210, // 214: wait
                0xD014, // 216: erase ball (XOR)
                0x8024, // 218: V0 += V2
                0x8134, // 21A: V1 += V3
                0x303C, // 21C: skip if x == 60
                0x1222, // 21E: check left
                0x62FF, // 220: dx = -1
                0x3000, // 222: skip if x == 0
                0x1228, // 224: check bottom
                0x6201, // 226: dx = +1
                0x311C, // 228: skip if y == 28
                0x122E, // 22A: check top
                0x63FF, // 22C: dy = -1
                0x3100, // 22E: skip if y == 0
                0x1234, // 230: loop
                0x6301, // 232: dy = +1
                0x120A, // 234: loop draw
                0x0000, // 236: padding
                0x60F0, 0xF060 // 238: 4x4 ball sprite
            )

            // 3. Controllable Sprite Walker (use keypad 2=Up, 8=Down, 4=Left, 6=Right!)
            val walkerCode = assembleOpcodes(
                0x601E, // 200: V0 = x = 30
                0x610E, // 202: V1 = y = 14
                0xA236, // 204: I = ship sprite
                0xD015, // 206: draw ship
                0x6403, // 208: delay 3 ticks
                0xF415, // 20A: DT = 3
                0xF507, // 20C: V5 = DT
                0x3500, // 20E: wait
                0x120C, // 210: loop wait
                0xD015, // 212: erase ship
                0x6202, // 214: key 2 (UP)
                0xE2A1, // 216: skip if not pressed
                0x71FE, // 218: y -= 2
                0x6208, // 21A: key 8 (DOWN)
                0xE2A1, // 21C: skip if not pressed
                0x7102, // 21E: y += 2
                0x6204, // 220: key 4 (LEFT)
                0xE2A1, // 222: skip if not pressed
                0x70FE, // 224: x -= 2
                0x6206, // 226: key 6 (RIGHT)
                0xE2A1, // 228: skip if not pressed
                0x7002, // 22A: x += 2
                0x663F, // 22C: mask 63
                0x8062, // 22E: x &= 63
                0x661F, // 230: mask 31
                0x8162, // 232: y &= 31
                0x1206, // 234: loop
                0x183C, 0x7E99, 0xFF00 // 236: ship sprite (5 bytes + pad)
            )

            // 4. Random Starfield / Matrix Counter (FX29 font renderer!)
            val hexClockCode = assembleOpcodes(
                0x6000, // 200: V0 = digit 0
                0x611A, // 202: V1 = x = 26
                0x620C, // 204: V2 = y = 12
                0x00E0, // 206: clear
                0xF029, // 208: I = font[V0]
                0xD125, // 20A: draw digit
                0x640F, // 20C: delay 15 ticks
                0xF415, // 20E: DT = V4
                0xF507, // 210: V5 = DT
                0x3500, // 212: wait
                0x1210, // 214: loop wait
                0x7001, // 216: V0++
                0x660F, // 218: mask 0x0F
                0x8062, // 21A: V0 &= 0x0F
                0x1206  // 21C: loop
            )

            return listOf(
                BuiltinChip8Rom("maze", "10PRINT Maze", "Labyrinthe procédural aléatoire", mazeCode),
                BuiltinChip8Rom("bounce", "DVD Bounce", "Rebond 64×32 avec timers temps réel", bounceCode),
                BuiltinChip8Rom("walker", "Star Ship", "Contrôlable au pavé (2/4/6/8)", walkerCode),
                BuiltinChip8Rom("hex_counter", "Hex Counter", "Compteur 0–F via police ROM CHIP-8", hexClockCode)
            )
        }
    }

    private val memory = IntArray(MEMORY_SIZE)
    private val v = IntArray(16)
    private val stack = IntArray(16)
    private val display = ByteArray(WIDTH * HEIGHT)
    private val keys = BooleanArray(16)

    private var iReg = 0
    private var pc = PROGRAM_START
    private var sp = 0
    private var delayTimer = 0
    private var soundTimer = 0
    private var lastOpcode = 0
    private var instructionsExecuted = 0L
    private var frameCounter = 1L
    private var currentRomName = "Aucun"
    private var currentRomBytes: ByteArray = ByteArray(0)
    private var waitingKeyReg = -1

    private val lock = Any()
    private val _snapshot = MutableStateFlow(buildSnapshotLocked())
    val snapshot: StateFlow<Chip8Snapshot> = _snapshot.asStateFlow()

    init {
        val defaultRom = builtinRoms().first()
        loadRom(defaultRom.name, defaultRom.bytes)
    }

    fun loadRom(name: String, bytes: ByteArray) {
        synchronized(lock) {
            currentRomName = name
            currentRomBytes = bytes.copyOf()
            resetLocked()
            emitLocked()
        }
    }

    fun reset() {
        synchronized(lock) {
            resetLocked()
            emitLocked()
        }
    }

    private fun resetLocked() {
        memory.fill(0)
        for (idx in FONTSET.indices) memory[idx] = FONTSET[idx]
        val maxLen = minOf(currentRomBytes.size, MEMORY_SIZE - PROGRAM_START)
        for (idx in 0 until maxLen) {
            memory[PROGRAM_START + idx] = currentRomBytes[idx].toInt() and 0xFF
        }
        v.fill(0)
        stack.fill(0)
        display.fill(0)
        keys.fill(false)
        iReg = 0
        pc = PROGRAM_START
        sp = 0
        delayTimer = 0
        soundTimer = 0
        lastOpcode = 0
        instructionsExecuted = 0L
        waitingKeyReg = -1
    }

    fun setKey(hexKey: Int, pressed: Boolean) {
        if (hexKey !in 0..15) return
        synchronized(lock) {
            keys[hexKey] = pressed
            if (pressed && waitingKeyReg in 0..15) {
                v[waitingKeyReg] = hexKey
                waitingKeyReg = -1
            }
        }
    }

    fun tickTimers() {
        synchronized(lock) {
            if (delayTimer > 0) delayTimer--
            if (soundTimer > 0) soundTimer--
        }
    }

    fun stepCycles(cycles: Int = 10) {
        synchronized(lock) {
            repeat(cycles) {
                if (waitingKeyReg >= 0) return@repeat
                executeOneLocked()
            }
            emitLocked()
        }
    }

    private fun executeOneLocked() {
        if (pc < 0 || pc + 1 >= MEMORY_SIZE) {
            pc = PROGRAM_START
            return
        }
        val opcode = (memory[pc] shl 8) or memory[pc + 1]
        lastOpcode = opcode
        pc = (pc + 2) and 0xFFF
        instructionsExecuted++

        val nnn = opcode and 0x0FFF
        val nn = opcode and 0x00FF
        val n = opcode and 0x000F
        val x = (opcode ushr 8) and 0x0F
        val y = (opcode ushr 4) and 0x0F

        when (opcode and 0xF000) {
            0x0000 -> when (nn) {
                0xE0 -> display.fill(0)
                0xEE -> if (sp > 0) {
                    sp--
                    pc = stack[sp]
                }
            }
            0x1000 -> pc = nnn
            0x2000 -> {
                if (sp < stack.size) {
                    stack[sp] = pc
                    sp++
                }
                pc = nnn
            }
            0x3000 -> if (v[x] == nn) pc = (pc + 2) and 0xFFF
            0x4000 -> if (v[x] != nn) pc = (pc + 2) and 0xFFF
            0x5000 -> if (v[x] == v[y]) pc = (pc + 2) and 0xFFF
            0x6000 -> v[x] = nn
            0x7000 -> v[x] = (v[x] + nn) and 0xFF
            0x8000 -> when (n) {
                0x0 -> v[x] = v[y]
                0x1 -> v[x] = (v[x] or v[y]) and 0xFF
                0x2 -> v[x] = (v[x] and v[y]) and 0xFF
                0x3 -> v[x] = (v[x] xor v[y]) and 0xFF
                0x4 -> {
                    val sum = v[x] + v[y]
                    v[0xF] = if (sum > 0xFF) 1 else 0
                    v[x] = sum and 0xFF
                }
                0x5 -> {
                    v[0xF] = if (v[x] >= v[y]) 1 else 0
                    v[x] = (v[x] - v[y]) and 0xFF
                }
                0x6 -> {
                    v[0xF] = v[x] and 1
                    v[x] = (v[x] ushr 1) and 0xFF
                }
                0x7 -> {
                    v[0xF] = if (v[y] >= v[x]) 1 else 0
                    v[x] = (v[y] - v[x]) and 0xFF
                }
                0xE -> {
                    v[0xF] = (v[x] ushr 7) and 1
                    v[x] = (v[x] shl 1) and 0xFF
                }
            }
            0x9000 -> if (v[x] != v[y]) pc = (pc + 2) and 0xFFF
            0xA000 -> iReg = nnn
            0xB000 -> pc = (nnn + v[0]) and 0xFFF
            0xC000 -> v[x] = Random.nextInt(0, 256) and nn
            0xD000 -> {
                val xPos = v[x] % WIDTH
                val yPos = v[y] % HEIGHT
                v[0xF] = 0
                for (row in 0 until n) {
                    val addr = (iReg + row) and 0xFFF
                    val spriteByte = memory[addr]
                    val py = (yPos + row) % HEIGHT
                    for (bit in 0 until 8) {
                        if ((spriteByte and (0x80 ushr bit)) != 0) {
                            val px = (xPos + bit) % WIDTH
                            val idx = py * WIDTH + px
                            if (display[idx].toInt() == 1) v[0xF] = 1
                            display[idx] = (display[idx].toInt() xor 1).toByte()
                        }
                    }
                }
            }
            0xE000 -> when (nn) {
                0x9E -> if (keys[v[x] and 0xF]) pc = (pc + 2) and 0xFFF
                0xA1 -> if (!keys[v[x] and 0xF]) pc = (pc + 2) and 0xFFF
            }
            0xF000 -> when (nn) {
                0x07 -> v[x] = delayTimer
                0x0A -> waitingKeyReg = x
                0x15 -> delayTimer = v[x]
                0x18 -> soundTimer = v[x]
                0x1E -> iReg = (iReg + v[x]) and 0xFFF
                0x29 -> iReg = (v[x] and 0xF) * 5
                0x33 -> {
                    val num = v[x]
                    memory[iReg and 0xFFF] = num / 100
                    memory[(iReg + 1) and 0xFFF] = (num / 10) % 10
                    memory[(iReg + 2) and 0xFFF] = num % 10
                }
                0x55 -> for (idx in 0..x) memory[(iReg + idx) and 0xFFF] = v[idx]
                0x65 -> for (idx in 0..x) v[idx] = memory[(iReg + idx) and 0xFFF]
            }
        }
    }

    private fun emitLocked() {
        _snapshot.value = buildSnapshotLocked()
    }

    private fun buildSnapshotLocked(): Chip8Snapshot = Chip8Snapshot(
        display = display.copyOf(),
        pc = pc,
        indexReg = iReg,
        sp = sp,
        delayTimer = delayTimer,
        soundTimer = soundTimer,
        vRegs = v.copyOf(),
        lastOpcode = lastOpcode,
        romName = currentRomName,
        instructionsExecuted = instructionsExecuted,
        frameId = frameCounter++
    )
}
