package com.example

import com.example.core.cpp.CppToolchain
import com.example.core.emulator.Chip8Emulator
import com.example.core.emulator.TinyVmAssembler
import com.example.core.emulator.TinyVmEngine
import com.example.core.python.PythonLexer
import com.example.core.python.PythonParser
import com.example.core.shell.ShellParser
import com.example.core.terminal.AnsiTerminalEmulator
import com.example.core.tools.ExtraCliTools
import com.example.core.tools.NetAndTextTools
import com.example.core.tools.TypeScriptTranspiler
import com.example.core.tools.WebDevServer
import com.example.core.tools.WebStack
import com.example.core.x11.X11AppKind
import com.example.core.x11.X11DisplayConfig
import com.example.core.x11.X11Server
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files

class ExampleUnitTest {

    @Test
    fun `x11 setup packet is valid protocol 11 success and wm manages windows`() {
        val cfg = X11DisplayConfig(displayNumber = 0, width = 1280, height = 720, dpi = 160)
        val pkt = X11Server.buildSetupSuccessPacket(cfg, ByteOrder.LITTLE_ENDIAN)
        val bb = ByteBuffer.wrap(pkt).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(1, bb.get().toInt()) // Success status
        bb.get() // unused
        assertEquals(11, bb.short.toInt()) // X11 major
        assertEquals(0, bb.short.toInt()) // X11 minor
        val additionalWords = bb.short.toInt() and 0xFFFF
        assertEquals(8 + additionalWords * 4, pkt.size)
        assertTrue(String(pkt, Charsets.US_ASCII).contains(X11Server.VENDOR_NAME))

        val server = X11Server()
        val initialCount = server.snapshot.value.windows.size
        val winId = server.openWindow(X11AppKind.XCALC)
        assertEquals(initialCount + 1, server.snapshot.value.windows.size)
        assertEquals(winId, server.snapshot.value.focusedWindowId)
        server.toggleMaximize(winId)
        assertTrue(server.snapshot.value.windows.first { it.id == winId }.maximized)
        server.closeWindow(winId)
        assertEquals(initialCount, server.snapshot.value.windows.size)
    }

    @Test
    fun `extra cli tools factor and cal work accurately`() {
        val fOut = StringBuilder()
        ExtraCliTools.runFactor(listOf("360"), "") { fOut.append(it) }
        assertEquals("360: 2 2 2 3 3 5\n", fOut.toString())

        val calOut = StringBuilder()
        ExtraCliTools.runCal(listOf("12", "2026")) { calOut.append(it) }
        assertTrue(calOut.toString().contains("December 2026"))
        assertTrue(calOut.toString().contains("Su Mo Tu We Th Fr Sa"))
    }

    @Test
    fun `ansi terminal emulator renders colors and alternate screen`() {
        val term = AnsiTerminalEmulator(40, 10)
        term.write("\u001B[32mHello\u001B[0m\r\nWorld")
        assertTrue(term.getPlainText().contains("Hello\nWorld"))

        term.write("\u001B[?1049hAltMode")
        assertTrue(term.snapshot.value.isAlternateScreen)
        assertTrue(term.getPlainText().contains("AltMode"))

        term.write("\u001B[?1049l")
        assertTrue(!term.snapshot.value.isAlternateScreen)
        assertTrue(term.getPlainText().contains("Hello"))
    }

    @Test
    fun `ansi terminal supports cursor save restore, insert delete chars, and search`() {
        val term = AnsiTerminalEmulator(40, 8)
        term.write("alpha beta alpha\r\ngamma delta\r\n")
        val hits = term.search("alpha")
        assertEquals(2, hits.size)
        assertEquals(0, hits[0].startCol)
        assertEquals(11, hits[1].startCol)

        // Save cursor, jump, write, restore
        term.write("\u001B[1;1H\u001B7\u001B[3;1HMARK\u001B8!")
        val lines = term.getPlainText().lines()
        assertTrue(lines[0].startsWith("!"))
        assertTrue(lines[2].startsWith("MARK"))

        // Insert & delete characters (CSI @ and CSI P)
        term.write("\u001B[2J\u001B[1;1Habcdef\u001B[1;3H\u001B[2@XY")
        assertTrue(term.getPlainText().lines()[0].startsWith("abXYcdef"))
        term.write("\u001B[1;3H\u001B[2P")
        assertTrue(term.getPlainText().lines()[0].startsWith("abcdef"))

        // DECSTBM scroll region
        term.write("\u001B[2;4r\u001B[2;1HL2\u001B[3;1HL3\u001B[4;1HL4\u001B[4;1H\nL5")
        val regionLines = term.getPlainText().lines()
        assertTrue(regionLines.any { it.contains("L5") })
    }

    @Test
    fun `chip8 emulator executes arithmetic draw clear and builtin roms`() {
        val emu = Chip8Emulator()
        // Program: V0=10, V1=250, V0+=V1 (overflow -> VF=1, V0=4), I=0x220, D231 draw, wait
        val prog = byteArrayOf(
            0x60.toByte(), 0x0A.toByte(), // V0 = 10
            0x61.toByte(), 0xFA.toByte(), // V1 = 250
            0x80.toByte(), 0x14.toByte(), // V0 += V1 -> V0=4, VF=1
            0xA2.toByte(), 0x0C.toByte(), // I = 0x20C
            0x62.toByte(), 0x05.toByte(), // V2 = 5 (x)
            0x63.toByte(), 0x06.toByte(), // V3 = 6 (y)
            0x00.toByte(), 0xE0.toByte(), // clear
            0xD2.toByte(), 0x31.toByte()  // draw 1 byte sprite at (5,6)
        )
        val withSprite = prog + byteArrayOf(0xF0.toByte(), 0x00.toByte())
        // Fix I to point to sprite at 0x210
        withSprite[6] = 0xA2.toByte()
        withSprite[7] = 0x10.toByte()

        emu.loadRom("unit_test", withSprite)
        emu.stepCycles(3)
        val arithSnap = emu.snapshot.value
        assertEquals(4, arithSnap.vRegs[0])
        assertEquals(1, arithSnap.vRegs[0xF])

        emu.stepCycles(5)
        val snap = emu.snapshot.value
        assertEquals(0, snap.vRegs[0xF])
        val litPixels = snap.display.count { it.toInt() == 1 }
        assertTrue("Expected drawn sprite pixels, got $litPixels", litPixels == 4)

        // All built-in ROMs load and run cleanly
        for (rom in Chip8Emulator.builtinRoms()) {
            emu.loadRom(rom.name, rom.bytes)
            emu.stepCycles(200)
            emu.tickTimers()
            assertTrue(emu.snapshot.value.instructionsExecuted > 0L)
        }
    }

    @Test
    fun `tinyvm assembler and engine run fibonacci factorial and stack presets`() {
        val vm = TinyVmEngine()
        val presets = TinyVmAssembler.presetPrograms

        vm.loadSource("fib", presets["Fibonacci (ASM)"]!!)
        val fibOut = vm.runToCompletion()
        assertTrue("Unexpected Fibonacci output: $fibOut", fibOut.contains("0 1 1 2 3 5 8 13 21 34 55 89"))

        vm.loadSource("fact", presets["Factorielle (CALL/RET)"]!!)
        val factOut = vm.runToCompletion()
        assertTrue("Unexpected Factorial output: $factOut", factOut.contains("6! = 720"))

        vm.loadSource("mem", presets["Memoire & Stack"]!!)
        val memOut = vm.runToCompletion()
        assertTrue("Unexpected Memory/Stack output: $memOut", memOut.contains("Somme pile = 141"))
        assertTrue("Unexpected MEM[0] output: $memOut", memOut.contains("MEM[0] = 42"))
    }

    @Test
    fun `net and text utilities process tr cowsay and cut`() {
        val trOut = StringBuilder()
        NetAndTextTools.runTr(listOf("abc", "XYZ"), "cab") { trOut.append(it) }
        assertEquals("ZXY", trOut.toString())

        val cowOut = StringBuilder()
        NetAndTextTools.runCowsay(listOf("Bonjour"), "") { cowOut.append(it) }
        assertTrue(cowOut.toString().contains("< Bonjour >"))
        assertTrue(cowOut.toString().contains("^__^"))
    }

    @Test
    fun `cpp20 compiler and runtime executes vectors algorithms and recursion`() = runTest {
        val tmpDir = Files.createTempDirectory("termux_cpp_test").toFile()
        try {
            val src = File(tmpDir, "main.cpp")
            src.writeText(
                """
                #include <iostream>
                #include <vector>
                #include <algorithm>
                #include <cmath>
                using namespace std;

                int fact(int n) {
                    if (n <= 1) return 1;
                    return n * fact(n - 1);
                }

                int main() {
                    vector<int> v = {9, 2, 7, 1};
                    sort(v.begin(), v.end());
                    for (auto x : v) cout << x << " ";
                    cout << "| fact(5)=" << fact(5) << " | sqrt(81)=" << sqrt(81) << endl;
                    return 0;
                }
                """.trimIndent()
            )
            val outBin = File(tmpDir, "main")
            val compileOut = StringBuilder()
            val cCode = CppToolchain.compile(listOf(src), outBin, tmpDir) { compileOut.append(it) }
            assertEquals("Compile errors: $compileOut", 0, cCode)

            val runOut = StringBuilder()
            val rCode = CppToolchain.runBinary(outBin, emptyList(), tmpDir, { runOut.append(it) }, { null }, { false })
            assertEquals(0, rCode)
            assertEquals("1 2 7 9 | fact(5)=120 | sqrt(81)=9\n", runOut.toString())
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun `python3 parser handles functions f-strings and comprehensions`() {
        val code = """
            def fib(n):
                a, b = 0, 1
                res = []
                for _ in range(n):
                    res.append(a)
                    a, b = b, a + b
                return res
            print(f"fib={fib(6)}")
            sq = [x * x for x in range(5) if x % 2 == 0]
        """.trimIndent()
        val tokens = PythonLexer(code).tokenize()
        val stmts = PythonParser(tokens).parseProgram()
        assertEquals(3, stmts.size)
    }

    @Test
    fun `shell parser handles pipes redirections and logical chaining`() {
        val chain = ShellParser.parseChain("cat main.cpp | grep int > out.txt && echo ok")
        assertEquals(2, chain.size)
        assertEquals(2, chain[0].pipeline.commands.size)
        assertEquals("&&", chain[1].connector)
        assertEquals("out.txt", chain[0].pipeline.commands[1].redirections.first().target)
    }

    @Test
    fun `typescript transpiler strips types while keeping runtime code and strings`() {
        val ts = """
            interface User {
              name: string;
              age: number;
            }
            type Id = string | number;
            const title: string = "Hello: string world";
            function greet(user: User, prefix: string = "Hi"): string {
              return prefix + " " + user.name;
            }
            const el = document.getElementById("app") as HTMLElement;
        """.trimIndent()
        val js = TypeScriptTranspiler.transpile(ts)
        assertFalse("interface should be stripped: $js", js.contains("interface User"))
        assertFalse("type alias should be stripped: $js", js.contains("type Id ="))
        assertFalse("as cast should be stripped: $js", js.contains("as HTMLElement"))
        assertTrue("string literal must remain intact: $js", js.contains("\"Hello: string world\""))
        assertTrue("runtime function must remain: $js", js.contains("function greet(user, prefix = \"Hi\")"))

        val tsx = """<div className="card">ok</div>"""
        assertTrue(TypeScriptTranspiler.transpile(tsx, isTsx = true).contains("class=\"card\""))
    }

    @Test
    fun `web dev server serves vite ts transpiled module, hmr json, and blocks traversal`() {
        val tmpDir = Files.createTempDirectory("termplus_web_test").toFile()
        val server = WebDevServer()
        try {
            File(tmpDir, "index.html").writeText("<html><body><h1>Hi</h1></body></html>")
            File(tmpDir, "src").mkdirs()
            File(tmpDir, "src/main.ts").writeText("const x: number = 42;\nconsole.log(x);")

            val snap = server.start(tmpDir, WebStack.VITE_TS, preferredPort = 0).getOrThrow()
            assertTrue(snap.isRunning)

            fun rawGet(path: String): String {
                Socket("127.0.0.1", snap.port).use { sock ->
                    sock.soTimeout = 3000
                    sock.getOutputStream().write("GET $path HTTP/1.1\r\nHost: 127.0.0.1\r\nConnection: close\r\n\r\n".toByteArray())
                    return sock.getInputStream().readBytes().toString(Charsets.UTF_8)
                }
            }

            val htmlResp = rawGet("/")
            assertTrue(htmlResp.contains("200 OK"))
            assertTrue(htmlResp.contains("/__termplus_hmr"))

            val tsResp = rawGet("/src/main.ts")
            assertTrue(tsResp.contains("200 OK"))
            assertTrue(tsResp.contains("application/javascript"))
            assertTrue(tsResp.contains("const x = 42;"))

            val hmrResp = rawGet("/__termplus_hmr")
            assertTrue(hmrResp.contains("200 OK"))
            assertTrue(hmrResp.contains("\"version\":"))

            val badResp = rawGet("/../../etc/passwd")
            assertTrue("Expected 403 Forbidden, got: $badResp", badResp.contains("403 Forbidden"))
        } finally {
            server.shutdown()
            tmpDir.deleteRecursively()
        }
    }
}
