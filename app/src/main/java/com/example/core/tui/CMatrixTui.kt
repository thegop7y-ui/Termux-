package com.example.core.tui

import com.example.core.terminal.AnsiTerminalEmulator
import kotlinx.coroutines.delay
import kotlin.random.Random

/**
 * Animated full-screen Matrix digital rain TUI (alternate screen buffer).
 */
class CMatrixTui(private val terminal: AnsiTerminalEmulator) {
    private val glyphs = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789@#$%&*+-=<>"

    suspend fun run(isCancelled: () -> Boolean, pollKey: () -> TerminalKeyEvent?) {
        terminal.write("\u001B[?1049h\u001B[?25l")
        val snap0 = terminal.snapshot.value
        val cols = snap0.cols.coerceAtLeast(24)
        val rows = snap0.rows.coerceAtLeast(10)
        val drops = IntArray(cols) { Random.nextInt(-rows, rows) }
        val lengths = IntArray(cols) { Random.nextInt(4, (rows / 2).coerceAtLeast(6)) }

        try {
            while (!isCancelled()) {
                val key = pollKey()
                if (key is TerminalKeyEvent.CharInput && key.ch.lowercaseChar() == 'q') break
                if (key is TerminalKeyEvent.Ctrl && key.key.lowercaseChar() == 'c') break
                if (key == TerminalKeyEvent.Escape) break

                val sb = StringBuilder("\u001B[H")
                for (r in 0 until rows - 1) {
                    for (c in 0 until cols) {
                        val d = drops[c]
                        val dist = d - r
                        when {
                            dist == 0 -> sb.append("\u001B[1;37m").append(glyphs[Random.nextInt(glyphs.length)])
                            dist in 1..2 -> sb.append("\u001B[1;32m").append(glyphs[Random.nextInt(glyphs.length)])
                            dist in 3..lengths[c] -> sb.append("\u001B[32m").append(glyphs[Random.nextInt(glyphs.length)])
                            else -> sb.append(' ')
                        }
                    }
                    sb.append("\u001B[0m\r\n")
                }
                sb.append("\u001B[2;32mTermPlus cmatrix — appuyez sur 'q' ou CTRL+C pour quitter\u001B[0m")
                terminal.write(sb.toString())

                for (c in 0 until cols) {
                    drops[c]++
                    if (drops[c] - lengths[c] > rows) {
                        drops[c] = Random.nextInt(-8, 0)
                        lengths[c] = Random.nextInt(4, (rows / 2).coerceAtLeast(6))
                    }
                }
                delay(75)
            }
        } finally {
            terminal.write("\u001B[?25h\u001B[?1049l")
        }
    }
}
