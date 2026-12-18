package com.example.core.tools

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import java.util.Calendar
import java.util.Locale

object ExtraCliTools {

    fun runCal(args: List<String>, onPrint: (String) -> Unit): Int {
        val now = Calendar.getInstance()
        val todayYear = now.get(Calendar.YEAR)
        val todayMonth = now.get(Calendar.MONTH) + 1
        val todayDay = now.get(Calendar.DAY_OF_MONTH)

        val month = args.getOrNull(0)?.toIntOrNull()?.takeIf { it in 1..12 } ?: todayMonth
        val year = args.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1970..2100 } ?: todayYear

        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val monthName = cal.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.US) ?: "$month"
        val header = "$monthName $year"
        val pad = ((20 - header.length) / 2).coerceAtLeast(0)
        onPrint(" ".repeat(pad) + "\u001B[1;36m$header\u001B[0m\n")
        onPrint("Su Mo Tu We Th Fr Sa\n")

        val firstDow = cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val sb = StringBuilder()
        repeat(firstDow) { sb.append("   ") }
        var col = firstDow
        for (d in 1..maxDay) {
            val cell = String.format(Locale.US, "%2d", d)
            if (year == todayYear && month == todayMonth && d == todayDay) {
                sb.append("\u001B[7;32m$cell\u001B[0m")
            } else {
                sb.append(cell)
            }
            col++
            if (col == 7) {
                sb.append('\n')
                col = 0
            } else {
                sb.append(' ')
            }
        }
        if (col != 0) sb.append('\n')
        onPrint(sb.toString())
        return 0
    }

    fun runFactor(args: List<String>, stdin: String, onPrint: (String) -> Unit): Int {
        val nums = if (args.isNotEmpty()) args else stdin.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (nums.isEmpty()) {
            onPrint("Usage: factor <integer...>\n")
            return 1
        }
        for (tok in nums) {
            var n = tok.toLongOrNull()
            if (n == null || n < 0) {
                onPrint("factor: '$tok' is not a valid positive integer\n")
                continue
            }
            val orig = n
            val factors = mutableListOf<Long>()
            var d = 2L
            while (d * d <= n) {
                while (n % d == 0L) {
                    factors.add(d)
                    n /= d
                }
                d = if (d == 2L) 3L else d + 2L
            }
            if (n > 1L) factors.add(n)
            onPrint("$orig: ${factors.joinToString(" ")}\n")
        }
        return 0
    }

    fun runFree(context: Context, args: List<String>, onPrint: (String) -> Unit): Int {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        val human = args.any { it.startsWith("-") && it.contains('h') }
        val total = info.totalMem
        val avail = info.availMem
        val used = (total - avail).coerceAtLeast(0L)
        if (human) {
            onPrint("              total        used        free   available\n")
            onPrint(
                String.format(
                    Locale.US,
                    "Mem:        %6.1fG     %6.1fG     %6.1fG     %6.1fG\n",
                    total / 1.073741824e9, used / 1.073741824e9, avail / 1.073741824e9, avail / 1.073741824e9
                )
            )
        } else {
            onPrint("              total        used        free   available\n")
            onPrint(
                String.format(
                    Locale.US,
                    "Mem:       %8d    %8d    %8d    %8d\n",
                    total / 1024, used / 1024, avail / 1024, avail / 1024
                )
            )
        }
        return 0
    }

    fun runLscpu(onPrint: (String) -> Unit): Int {
        val arch = Build.SUPPORTED_ABIS.firstOrNull() ?: "aarch64"
        val cores = Runtime.getRuntime().availableProcessors()
        onPrint("Architecture:        $arch\n")
        onPrint("CPU op-mode(s):      ${if (Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()) "32-bit, 64-bit" else "32-bit"}\n")
        onPrint("CPU(s):              $cores\n")
        onPrint("Vendor / SoC:        ${Build.HARDWARE} (${Build.BOARD})\n")
        onPrint("Model name:          ${Build.MANUFACTURER} ${Build.MODEL}\n")
        onPrint("Supported ABIs:      ${Build.SUPPORTED_ABIS.joinToString(", ")}\n")
        return 0
    }
}
