package com.example.core.emulator

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VmInstruction(
    val opcode: String,
    val operands: List<String>,
    val rawLine: String
)

data class TinyVmSnapshot(
    val registers: IntArray, // R0..R7
    val pc: Int,
    val sp: Int,
    val zeroFlag: Boolean,
    val negativeFlag: Boolean,
    val halted: Boolean,
    val cycles: Long,
    val output: String,
    val memory: IntArray, // 256 words
    val program: List<VmInstruction>,
    val programName: String
)

/**
 * Real 32-bit Register Virtual Machine & Assembler (TinyVM).
 * Supports labels, arithmetic, memory load/store, stack push/pop, calls, jumps, and console I/O.
 */
object TinyVmAssembler {
    fun assemble(source: String): Pair<List<VmInstruction>, Map<String, Int>> {
        val labels = mutableMapOf<String, Int>()
        val instructions = mutableListOf<VmInstruction>()

        // Pass 1: collect labels
        var pc = 0
        for (raw in source.lines()) {
            val noComment = raw.substringBefore(';').substringBefore("//").trim()
            if (noComment.isEmpty()) continue
            var rest = noComment
            if (rest.contains(':')) {
                val label = rest.substringBefore(':').trim()
                if (label.isNotEmpty()) labels[label] = pc
                rest = rest.substringAfter(':').trim()
            }
            if (rest.isNotEmpty()) pc++
        }

        // Pass 2: parse instructions
        for (raw in source.lines()) {
            val noComment = raw.substringBefore(';').substringBefore("//").trim()
            if (noComment.isEmpty()) continue
            var rest = noComment
            if (rest.contains(':')) {
                rest = rest.substringAfter(':').trim()
            }
            if (rest.isEmpty()) continue

            val firstSpace = rest.indexOfFirst { it.isWhitespace() }
            val opcode = (if (firstSpace < 0) rest else rest.substring(0, firstSpace)).uppercase()
            val opStr = if (firstSpace < 0) "" else rest.substring(firstSpace).trim()
            val operands = if (opStr.isEmpty()) emptyList() else splitOperands(opStr)
            instructions.add(VmInstruction(opcode, operands, rest))
        }
        return instructions to labels
    }

    private fun splitOperands(raw: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuote = false
        for (ch in raw) {
            when {
                ch == '"' -> { inQuote = !inQuote; cur.append(ch) }
                ch == ',' && !inQuote -> { out.add(cur.toString().trim()); cur.clear() }
                else -> cur.append(ch)
            }
        }
        if (cur.isNotEmpty()) out.add(cur.toString().trim())
        return out
    }

    val presetPrograms = linkedMapOf(
        "Fibonacci (ASM)" to """
            ; Calcul des 12 premiers nombres de Fibonacci
            MOV R0, 0      ; a = 0
            MOV R1, 1      ; b = 1
            MOV R2, 12     ; compteur
            PRINTC "--- Fibonacci TinyVM ---\n"
            loop:
              PRINT R0
              PRINTC " "
              MOV R3, R0
              ADD R3, R1
              MOV R0, R1
              MOV R1, R3
              SUB R2, 1
              CMP R2, 0
              JNE loop
            PRINTC "\nTermine !\n"
            HALT
        """.trimIndent(),
        "Factorielle (CALL/RET)" to """
            ; Appel de sous-routine factorielle(6)
            MOV R0, 6
            MOV R1, 1
            CALL fact
            PRINTC "6! = "
            PRINT R1
            PRINTC "\n"
            HALT
            fact:
              CMP R0, 1
              JLE done
              MUL R1, R0
              SUB R0, 1
              JMP fact
            done:
              RET
        """.trimIndent(),
        "Memoire & Stack" to """
            ; Test ecriture memoire [addr] + pile PUSH/POP
            MOV R0, 10
            MOV R1, 42
            STORE R1, 0
            MOV R2, 99
            STORE R2, 1
            PUSH R1
            PUSH R2
            POP R3
            POP R4
            ADD R3, R4
            PRINTC "Somme pile = "
            PRINT R3
            LOAD R5, 0
            PRINTC "\nMEM[0] = "
            PRINT R5
            PRINTC "\n"
            HALT
        """.trimIndent()
    )
}

class TinyVmEngine {
    companion object {
        const val MEM_SIZE = 256
        const val STACK_TOP = MEM_SIZE - 1
    }

    private val regs = IntArray(8)
    private val mem = IntArray(MEM_SIZE)
    private var pc = 0
    private var sp = STACK_TOP
    private var zeroFlag = false
    private var negFlag = false
    private var halted = false
    private var cycles = 0L
    private val outputBuf = StringBuilder()

    private var program: List<VmInstruction> = emptyList()
    private var labels: Map<String, Int> = emptyMap()
    private var programName = "Fibonacci (ASM)"

    private val _snapshot = MutableStateFlow(buildSnapshot())
    val snapshot: StateFlow<TinyVmSnapshot> = _snapshot.asStateFlow()

    init {
        val (name, code) = TinyVmAssembler.presetPrograms.entries.first()
        loadSource(name, code)
    }

    fun loadSource(name: String, source: String) {
        val (prog, lbls) = TinyVmAssembler.assemble(source)
        programName = name
        program = prog
        labels = lbls
        reset()
    }

    fun reset() {
        regs.fill(0)
        mem.fill(0)
        pc = 0
        sp = STACK_TOP
        zeroFlag = false
        negFlag = false
        halted = program.isEmpty()
        cycles = 0L
        outputBuf.clear()
        _snapshot.value = buildSnapshot()
    }

    fun step(): Boolean {
        if (halted || pc !in program.indices) {
            halted = true
            _snapshot.value = buildSnapshot()
            return false
        }
        val inst = program[pc]
        val oldPc = pc
        pc++
        cycles++

        when (inst.opcode) {
            "MOV" -> writeReg(inst.operands.getOrNull(0), readVal(inst.operands.getOrNull(1)))
            "ADD" -> {
                val res = readVal(inst.operands.getOrNull(0)) + readVal(inst.operands.getOrNull(1))
                writeReg(inst.operands.getOrNull(0), res)
                updateFlags(res)
            }
            "SUB" -> {
                val res = readVal(inst.operands.getOrNull(0)) - readVal(inst.operands.getOrNull(1))
                writeReg(inst.operands.getOrNull(0), res)
                updateFlags(res)
            }
            "MUL" -> {
                val res = readVal(inst.operands.getOrNull(0)) * readVal(inst.operands.getOrNull(1))
                writeReg(inst.operands.getOrNull(0), res)
                updateFlags(res)
            }
            "DIV" -> {
                val den = readVal(inst.operands.getOrNull(1))
                if (den != 0) {
                    val res = readVal(inst.operands.getOrNull(0)) / den
                    writeReg(inst.operands.getOrNull(0), res)
                    updateFlags(res)
                } else {
                    outputBuf.append("[DIV0]\n")
                    halted = true
                }
            }
            "MOD" -> {
                val den = readVal(inst.operands.getOrNull(1))
                if (den != 0) {
                    val res = readVal(inst.operands.getOrNull(0)) % den
                    writeReg(inst.operands.getOrNull(0), res)
                    updateFlags(res)
                }
            }
            "INC" -> {
                val res = readVal(inst.operands.getOrNull(0)) + 1
                writeReg(inst.operands.getOrNull(0), res)
                updateFlags(res)
            }
            "DEC" -> {
                val res = readVal(inst.operands.getOrNull(0)) - 1
                writeReg(inst.operands.getOrNull(0), res)
                updateFlags(res)
            }
            "AND" -> {
                val res = readVal(inst.operands.getOrNull(0)) and readVal(inst.operands.getOrNull(1))
                writeReg(inst.operands.getOrNull(0), res)
                updateFlags(res)
            }
            "OR" -> {
                val res = readVal(inst.operands.getOrNull(0)) or readVal(inst.operands.getOrNull(1))
                writeReg(inst.operands.getOrNull(0), res)
                updateFlags(res)
            }
            "XOR" -> {
                val res = readVal(inst.operands.getOrNull(0)) xor readVal(inst.operands.getOrNull(1))
                writeReg(inst.operands.getOrNull(0), res)
                updateFlags(res)
            }
            "CMP" -> updateFlags(readVal(inst.operands.getOrNull(0)) - readVal(inst.operands.getOrNull(1)))
            "JMP" -> pc = resolveTarget(inst.operands.getOrNull(0), pc)
            "JEQ", "JZ" -> if (zeroFlag) pc = resolveTarget(inst.operands.getOrNull(0), pc)
            "JNE", "JNZ" -> if (!zeroFlag) pc = resolveTarget(inst.operands.getOrNull(0), pc)
            "JLT" -> if (negFlag) pc = resolveTarget(inst.operands.getOrNull(0), pc)
            "JLE" -> if (negFlag || zeroFlag) pc = resolveTarget(inst.operands.getOrNull(0), pc)
            "JGT" -> if (!negFlag && !zeroFlag) pc = resolveTarget(inst.operands.getOrNull(0), pc)
            "JGE" -> if (!negFlag) pc = resolveTarget(inst.operands.getOrNull(0), pc)
            "CALL" -> {
                if (sp >= 0) {
                    mem[sp] = pc
                    sp--
                }
                pc = resolveTarget(inst.operands.getOrNull(0), pc)
            }
            "RET" -> {
                if (sp < STACK_TOP) {
                    sp++
                    pc = mem[sp]
                } else {
                    halted = true
                }
            }
            "PUSH" -> {
                if (sp >= 0) {
                    mem[sp] = readVal(inst.operands.getOrNull(0))
                    sp--
                }
            }
            "POP" -> {
                if (sp < STACK_TOP) {
                    sp++
                    writeReg(inst.operands.getOrNull(0), mem[sp])
                }
            }
            "STORE" -> {
                val value = readVal(inst.operands.getOrNull(0))
                val addr = readVal(inst.operands.getOrNull(1)).coerceIn(0, MEM_SIZE - 1)
                mem[addr] = value
            }
            "LOAD" -> {
                val addr = readVal(inst.operands.getOrNull(1)).coerceIn(0, MEM_SIZE - 1)
                writeReg(inst.operands.getOrNull(0), mem[addr])
            }
            "PRINT" -> outputBuf.append(readVal(inst.operands.getOrNull(0)))
            "PRINTLN" -> outputBuf.append(readVal(inst.operands.getOrNull(0))).append('\n')
            "PRINTC" -> {
                val raw = inst.operands.getOrNull(0) ?: ""
                val text = raw.trim('"').replace("\\n", "\n").replace("\\t", "\t")
                outputBuf.append(text)
            }
            "NOP" -> Unit
            "HALT" -> halted = true
            else -> {
                outputBuf.append("[ERR @ PC=$oldPc: unknown opcode ${inst.opcode}]\n")
                halted = true
            }
        }
        _snapshot.value = buildSnapshot()
        return !halted
    }

    fun runToCompletion(maxCycles: Int = 5000): String {
        var count = 0
        while (!halted && count < maxCycles) {
            step()
            count++
        }
        if (!halted) {
            outputBuf.append("\n[STOPPED: max cycles $maxCycles reached]\n")
            _snapshot.value = buildSnapshot()
        }
        return outputBuf.toString()
    }

    private fun updateFlags(value: Int) {
        zeroFlag = value == 0
        negFlag = value < 0
    }

    private fun regIndex(tok: String?): Int? {
        if (tok == null) return null
        val u = tok.trim().uppercase()
        if (u.startsWith("R")) return u.drop(1).toIntOrNull()?.takeIf { it in 0..7 }
        return null
    }

    private fun readVal(tok: String?): Int {
        if (tok == null) return 0
        regIndex(tok)?.let { return regs[it] }
        val clean = tok.trim()
        return when {
            clean.startsWith("0x", true) -> clean.drop(2).toIntOrNull(16) ?: 0
            clean.startsWith("0b", true) -> clean.drop(2).toIntOrNull(2) ?: 0
            else -> clean.toIntOrNull() ?: 0
        }
    }

    private fun writeReg(tok: String?, value: Int) {
        regIndex(tok)?.let { regs[it] = value }
    }

    private fun resolveTarget(tok: String?, fallback: Int): Int {
        if (tok == null) return fallback
        return labels[tok.trim()] ?: tok.trim().toIntOrNull() ?: fallback
    }

    private fun buildSnapshot(): TinyVmSnapshot = TinyVmSnapshot(
        registers = regs.copyOf(),
        pc = pc,
        sp = sp,
        zeroFlag = zeroFlag,
        negativeFlag = negFlag,
        halted = halted,
        cycles = cycles,
        output = outputBuf.toString(),
        memory = mem.copyOf(),
        program = program,
        programName = programName
    )
}
