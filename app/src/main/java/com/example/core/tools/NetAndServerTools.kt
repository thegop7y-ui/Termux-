package com.example.core.tools

import com.example.core.fs.TermuxEnvironment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.Collections
import java.util.Locale

class LocalHttpServer(private val rootDir: File, val port: Int) {
    private var serverSocket: ServerSocket? = null
    @Volatile var isRunning = false
        private set

    suspend fun start(isCancelled: () -> Boolean, onLog: (String) -> Unit) = withContext(Dispatchers.IO) {
        try {
            val ss = ServerSocket(port)
            ss.soTimeout = 600
            serverSocket = ss
            isRunning = true
            onLog("Serving HTTP on 127.0.0.1 port $port (http://127.0.0.1:$port/) from ${rootDir.absolutePath}\n")
            while (isRunning && !isCancelled()) {
                val client = try {
                    ss.accept()
                } catch (_: java.net.SocketTimeoutException) {
                    continue
                } catch (_: Exception) {
                    break
                }
                handleClient(client, onLog)
            }
        } catch (e: Exception) {
            onLog("HTTP server error: ${e.message}\n")
        } finally {
            stop()
        }
    }

    private fun handleClient(socket: Socket, onLog: (String) -> Unit) {
        try {
            socket.use { s ->
                val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                val reqLine = reader.readLine() ?: return
                val parts = reqLine.split(' ')
                val rawPath = parts.getOrNull(1)?.substringBefore('?') ?: "/"
                val decoded = URLDecoder.decode(rawPath, "UTF-8").trimStart('/')
                val target = if (decoded.isEmpty()) File(rootDir, "index.html") else File(rootDir, decoded)
                val out = s.getOutputStream()

                if (!target.canonicalPath.startsWith(rootDir.canonicalPath)) {
                    writeResponse(out, "403 Forbidden", "text/plain", "Forbidden".toByteArray())
                    onLog("GET $rawPath -> 403\n")
                } else if (target.exists() && target.isFile) {
                    val mime = guessMime(target.name)
                    writeResponse(out, "200 OK", mime, target.readBytes())
                    onLog("GET $rawPath -> 200 (${target.length()}B)\n")
                } else if (target.exists() && target.isDirectory || decoded.isEmpty()) {
                    val dir = if (decoded.isEmpty()) rootDir else target
                    val items = dir.listFiles()?.sortedBy { it.name }.orEmpty()
                    val html = buildString {
                        append("<html><body style='background:#0b0e11;color:#e6edf3;font-family:monospace;padding:24px'>")
                        append("<h2 style='color:#00e676'>TermPlus HTTP Server</h2><p>Index of /${decoded}</p><ul>")
                        for (f in items) {
                            val rel = f.relativeTo(rootDir).path
                            val suffix = if (f.isDirectory) "/" else ""
                            append("<li><a style='color:#38bdf8' href='/$rel'>${f.name}$suffix</a> (${f.length()} B)</li>")
                        }
                        append("</ul></body></html>")
                    }
                    writeResponse(out, "200 OK", "text/html; charset=utf-8", html.toByteArray())
                    onLog("GET $rawPath -> 200 (index)\n")
                } else {
                    writeResponse(out, "404 Not Found", "text/plain", "404 Not Found".toByteArray())
                    onLog("GET $rawPath -> 404\n")
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun writeResponse(out: java.io.OutputStream, status: String, mime: String, body: ByteArray) {
        val header = "HTTP/1.1 $status\r\nContent-Type: $mime\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray())
        out.write(body)
        out.flush()
    }

    private fun guessMime(name: String): String = when {
        name.endsWith(".html") -> "text/html; charset=utf-8"
        name.endsWith(".css") -> "text/css"
        name.endsWith(".js") -> "application/javascript"
        name.endsWith(".json") -> "application/json"
        name.endsWith(".png") -> "image/png"
        name.endsWith(".jpg") -> "image/jpeg"
        name.endsWith(".txt") || name.endsWith(".py") || name.endsWith(".cpp") -> "text/plain; charset=utf-8"
        else -> "application/octet-stream"
    }

    fun stop() {
        isRunning = false
        runCatching { serverSocket?.close() }
        serverSocket = null
    }
}

object NetAndTextTools {

    suspend fun runPing(args: List<String>, isCancelled: () -> Boolean, onPrint: (String) -> Unit): Int {
        var count = 4
        var host: String? = null
        var i = 0
        while (i < args.size) {
            if (args[i] == "-c") count = args.getOrNull(++i)?.toIntOrNull()?.coerceIn(1, 20) ?: 4
            else if (!args[i].startsWith("-")) host = args[i]
            i++
        }
        val target = host ?: run {
            onPrint("ping: usage error: Destination address required\n")
            return 1
        }
        return withContext(Dispatchers.IO) {
            try {
                val addr = InetAddress.getByName(target)
                onPrint("PING $target (${addr.hostAddress}): TCP/ICMP reachability probe\n")
                var ok = 0
                var minMs = Double.MAX_VALUE
                var maxMs = 0.0
                var sumMs = 0.0
                for (seq in 1..count) {
                    if (isCancelled()) break
                    val startNs = System.nanoTime()
                    val reachable = try {
                        Socket().use { s ->
                            s.connect(InetSocketAddress(addr, 443), 2000)
                        }
                        true
                    } catch (_: Exception) {
                        try {
                            Socket().use { s ->
                                s.connect(InetSocketAddress(addr, 80), 2000)
                            }
                            true
                        } catch (_: Exception) {
                            addr.isReachable(1800)
                        }
                    }
                    val ms = (System.nanoTime() - startNs) / 1_000_000.0
                    if (reachable) {
                        ok++
                        minMs = minOf(minMs, ms)
                        maxMs = maxOf(maxMs, ms)
                        sumMs += ms
                        onPrint(String.format(Locale.US, "Reply from %s: seq=%d time=%.2f ms\n", addr.hostAddress, seq, ms))
                    } else {
                        onPrint("Request timeout for seq $seq\n")
                    }
                    if (seq < count) delay(450)
                }
                val loss = ((count - ok) * 100 / count.coerceAtLeast(1))
                onPrint("\n--- $target ping statistics ---\n$count packets transmitted, $ok received, $loss% packet loss\n")
                if (ok > 0) {
                    onPrint(String.format(Locale.US, "rtt min/avg/max = %.2f/%.2f/%.2f ms\n", minMs, sumMs / ok, maxMs))
                }
                if (ok > 0) 0 else 1
            } catch (e: Exception) {
                onPrint("ping: $target: ${e.message}\n")
                2
            }
        }
    }

    suspend fun runNslookup(args: List<String>, onPrint: (String) -> Unit): Int {
        val host = args.firstOrNull { !it.startsWith("-") } ?: run {
            onPrint("Usage: nslookup <hostname>\n")
            return 1
        }
        return withContext(Dispatchers.IO) {
            try {
                val addrs = InetAddress.getAllByName(host)
                onPrint("Name:\t$host\n")
                addrs.forEach { a ->
                    onPrint("Address: ${a.hostAddress}\n")
                }
                0
            } catch (e: Exception) {
                onPrint("** server can't find $host: ${e.message}\n")
                1
            }
        }
    }

    fun runIpAddr(onPrint: (String) -> Unit): Int {
        return try {
            val ifaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            ifaces.filter { it.isUp }.forEach { ni ->
                onPrint("\u001B[1;36m${ni.name}\u001B[0m: <UP${if (ni.isLoopback) ",LOOPBACK" else ""}> mtu ${ni.mtu}\n")
                Collections.list(ni.inetAddresses).forEach { addr ->
                    onPrint("    inet ${addr.hostAddress}\n")
                }
            }
            0
        } catch (e: Exception) {
            onPrint("ip: ${e.message}\n")
            1
        }
    }

    fun runDiff(args: List<String>, env: TermuxEnvironment, cwd: File, onPrint: (String) -> Unit): Int {
        val files = args.filter { !it.startsWith("-") }
        if (files.size < 2) { onPrint("diff: missing operand\n"); return 2 }
        val f1 = env.resolvePath(cwd, files[0])
        val f2 = env.resolvePath(cwd, files[1])
        if (!f1.exists() || !f2.exists()) { onPrint("diff: file not found\n"); return 2 }
        val l1 = f1.readLines()
        val l2 = f2.readLines()
        if (l1 == l2) return 0
        onPrint("\u001B[1m--- ${f1.name}\u001B[0m\n\u001B[1m+++ ${f2.name}\u001B[0m\n")
        val maxLen = maxOf(l1.size, l2.size)
        for (i in 0 until maxLen) {
            val a = l1.getOrNull(i)
            val b = l2.getOrNull(i)
            if (a != b) {
                if (a != null) onPrint("\u001B[31m- $a\u001B[0m\n")
                if (b != null) onPrint("\u001B[32m+ $b\u001B[0m\n")
            }
        }
        return 1
    }

    fun runCut(args: List<String>, stdin: String, env: TermuxEnvironment, cwd: File, onPrint: (String) -> Unit): Int {
        var delim = "\t"
        var fieldIdx = 1
        val files = mutableListOf<String>()
        var i = 0
        while (i < args.size) {
            when {
                args[i] == "-d" -> delim = args.getOrNull(++i) ?: "\t"
                args[i].startsWith("-d") -> delim = args[i].removePrefix("-d")
                args[i] == "-f" -> fieldIdx = args.getOrNull(++i)?.toIntOrNull() ?: 1
                args[i].startsWith("-f") -> fieldIdx = args[i].removePrefix("-f").toIntOrNull() ?: 1
                !args[i].startsWith("-") -> files.add(args[i])
            }
            i++
        }
        val text = if (files.isEmpty()) stdin else files.joinToString("") { env.resolvePath(cwd, it).takeIf { f -> f.exists() }?.readText() ?: "" }
        text.trimEnd('\n').lines().forEach { line ->
            val parts = line.split(delim)
            onPrint((parts.getOrNull(fieldIdx - 1) ?: "") + "\n")
        }
        return 0
    }

    fun runTr(args: List<String>, stdin: String, onPrint: (String) -> Unit): Int {
        val pos = args.filter { !it.startsWith("-") }
        if (pos.size < 2) return 1
        val from = pos[0]
        val to = pos[1]
        val sb = StringBuilder()
        for (ch in stdin) {
            val idx = from.indexOf(ch)
            if (idx >= 0) sb.append(to.getOrElse(idx) { to.last() }) else sb.append(ch)
        }
        onPrint(sb.toString())
        return 0
    }

    fun runCowsay(args: List<String>, stdin: String, onPrint: (String) -> Unit): Int {
        val msg = args.joinToString(" ").ifBlank { stdin.trim().ifBlank { "TermPlus dépasse Termux !" } }
        val line = "-".repeat(msg.length + 2)
        val cow = """
             $line
            < $msg >
             $line
                    \   ^__^
                     \  (oo)\_______
                        (__)\       )\/\
                            ||----w |
                            ||     ||
        """.trimIndent()
        onPrint("\u001B[1;32m$cow\u001B[0m\n")
        return 0
    }
}
