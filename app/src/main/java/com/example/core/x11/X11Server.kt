package com.example.core.x11

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.example.core.fs.TermuxEnvironment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.DataInputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger

const val TERMUX_X11_PACKAGE = "com.termux.x11"

enum class X11TouchMode(val label: String) {
    DIRECT("Tactile direct"),
    TRACKPAD("Trackpad")
}

enum class X11Wallpaper(val label: String) {
    CYBER_GRID("Grille Cyber"),
    DEEP_AURORA("Aurore"),
    RETRO_TEAL("Unix Teal")
}

data class X11DisplayConfig(
    val displayNumber: Int = 0,
    val width: Int = 1280,
    val height: Int = 720,
    val dpi: Int = 160,
    val touchMode: X11TouchMode = X11TouchMode.DIRECT,
    val wallpaper: X11Wallpaper = X11Wallpaper.CYBER_GRID,
    val showCursor: Boolean = true,
    val pulseAudioEnabled: Boolean = true
) {
    val displayString: String get() = ":$displayNumber"
    val tcpPort: Int get() = 6000 + displayNumber
}

enum class X11AppKind(val defaultTitle: String) {
    XTERM("xterm — bash"),
    XCLOCK("xclock"),
    XEYES("xeyes"),
    XCALC("xcalc"),
    CHIP8("CHIP-8 X11"),
    TEXTPAD("TextPad — ~/notes.txt"),
    XDPYINFO("X11 Display Info")
}

data class X11WindowState(
    val id: Int,
    val kind: X11AppKind,
    val title: String,
    val xDp: Float,
    val yDp: Float,
    val widthDp: Float,
    val heightDp: Float,
    val zIndex: Int,
    val minimized: Boolean = false,
    val maximized: Boolean = false
)

data class X11ServerSnapshot(
    val isRunning: Boolean = false,
    val config: X11DisplayConfig = X11DisplayConfig(),
    val connectedClients: Int = 0,
    val totalConnections: Int = 0,
    val totalRequestsHandled: Long = 0L,
    val lastError: String? = null,
    val windows: List<X11WindowState> = emptyList(),
    val focusedWindowId: Int? = null,
    val remoteClientWindows: Int = 0
)

/**
 * Embedded X11 protocol display server (TCP 127.0.0.1:6000+N) + Window Manager state
 * and companion bridge for the external Termux:X11 Android app (com.termux.x11).
 */
class X11Server {
    companion object {
        const val ROOT_WINDOW_ID = 0x00000020
        const val VISUAL_ID = 0x00000021
        const val COLORMAP_ID = 0x00000022
        const val VENDOR_NAME = "TermPlus X11 Server"

        fun isTermuxX11Installed(context: Context): Boolean = try {
            context.packageManager.getPackageInfo(TERMUX_X11_PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }

        fun launchExternalTermuxX11(context: Context, display: String = ":0"): Boolean {
            return try {
                val pm = context.packageManager
                val intent = pm.getLaunchIntentForPackage(TERMUX_X11_PACKAGE)
                    ?: Intent().apply {
                        setClassName(TERMUX_X11_PACKAGE, "$TERMUX_X11_PACKAGE.MainActivity")
                    }
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                intent.putExtra("DISPLAY", display)
                context.startActivity(intent)
                true
            } catch (_: Exception) {
                false
            }
        }

        fun writeTermuxX11LauncherScript(env: TermuxEnvironment, config: X11DisplayConfig): File {
            val script = File(env.homeDir, "start-termux-x11.sh")
            val content = """
                #!/data/data/com.termux/files/usr/bin/sh
                # TermPlus -> Termux:X11 compatibility launcher
                export DISPLAY=${config.displayString}
                export XDG_RUNTIME_DIR="${'$'}TMPDIR"
                export PULSE_SERVER=${if (config.pulseAudioEnabled) "127.0.0.1" else ""}
                export GDK_SCALE=1
                export QT_SCALE_FACTOR=1

                echo "Starting Termux:X11 on ${'$'}DISPLAY (${config.width}x${config.height})..."
                # If using external com.termux.x11 app:
                am start --user 0 -n com.termux.x11/com.termux.x11.MainActivity >/dev/null 2>&1 || true
                echo "Environment ready: DISPLAY=${'$'}DISPLAY XDG_RUNTIME_DIR=${'$'}XDG_RUNTIME_DIR"
                echo "Tip: Inside TermPlus, run 'startx11' to open the built-in X11 Desktop!"
            """.trimIndent() + "\n"
            script.writeText(content)
            script.setExecutable(true)
            return script
        }

        /**
         * Builds a compliant X11 Core Protocol Setup Success response packet (little-endian).
         * Allows real X11 clients and diagnostic probes to negotiate with TermPlus :0.
         */
        fun buildSetupSuccessPacket(
            config: X11DisplayConfig,
            order: ByteOrder = ByteOrder.LITTLE_ENDIAN
        ): ByteArray {
            val vendorBytes = VENDOR_NAME.toByteArray(Charsets.US_ASCII)
            val vendorPad = (4 - (vendorBytes.size % 4)) % 4
            // 1 PixmapFormat (8 bytes) + 1 Screen (40 bytes) + 1 Depth (8 bytes) + 1 VisualType (24 bytes) = 80 bytes
            val additionalDataLenBytes = 32 + vendorBytes.size + vendorPad + 8 + 40 + 8 + 24
            val additionalWords = additionalDataLenBytes / 4

            val buf = ByteBuffer.allocate(8 + additionalDataLenBytes).order(order)
            // Header (8 bytes)
            buf.put(1.toByte()) // Success
            buf.put(0.toByte()) // unused
            buf.putShort(11.toShort()) // protocol-major-version
            buf.putShort(0.toShort()) // protocol-minor-version
            buf.putShort(additionalWords.toShort())

            // Fixed info (32 bytes)
            buf.putInt(12011000) // release-number
            buf.putInt(0x00200000) // resource-id-base
            buf.putInt(0x001FFFFF) // resource-id-mask
            buf.putInt(256) // motion-buffer-size
            buf.putShort(vendorBytes.size.toShort())
            buf.putShort(65535.toShort()) // maximum-request-length
            buf.put(1.toByte()) // number of SCREENS
            buf.put(1.toByte()) // number of FORMATs
            buf.put(0.toByte()) // image-byte-order LSBFirst
            buf.put(0.toByte()) // bitmap-format-bit-order LeastSignificant
            buf.put(32.toByte()) // bitmap-format-scanline-unit
            buf.put(32.toByte()) // bitmap-format-scanline-pad
            buf.put(8.toByte()) // min-keycode
            buf.put(255.toByte()) // max-keycode
            buf.putInt(0) // unused

            // Vendor string + padding
            buf.put(vendorBytes)
            repeat(vendorPad) { buf.put(0.toByte()) }

            // 1 Pixmap format (8 bytes)
            buf.put(24.toByte()) // depth
            buf.put(32.toByte()) // bits-per-pixel
            buf.put(32.toByte()) // scanline-pad
            repeat(5) { buf.put(0.toByte()) }

            // 1 Screen (40 bytes)
            val widthMm = ((config.width * 25.4f) / config.dpi.coerceAtLeast(72)).toInt().coerceAtLeast(50)
            val heightMm = ((config.height * 25.4f) / config.dpi.coerceAtLeast(72)).toInt().coerceAtLeast(50)
            buf.putInt(ROOT_WINDOW_ID) // root
            buf.putInt(COLORMAP_ID) // default-colormap
            buf.putInt(0x00FFFFFF) // white-pixel
            buf.putInt(0x00000000) // black-pixel
            buf.putInt(0) // current-input-masks
            buf.putShort(config.width.toShort())
            buf.putShort(config.height.toShort())
            buf.putShort(widthMm.toShort())
            buf.putShort(heightMm.toShort())
            buf.putShort(1.toShort()) // min-installed-maps
            buf.putShort(1.toShort()) // max-installed-maps
            buf.putInt(VISUAL_ID) // root-visual
            buf.put(1.toByte()) // backing-stores (WhenMapped)
            buf.put(0.toByte()) // save-unders
            buf.put(24.toByte()) // root-depth
            buf.put(1.toByte()) // allowed-depths length

            // 1 Depth (8 bytes)
            buf.put(24.toByte()) // depth
            buf.put(0.toByte()) // unused
            buf.putShort(1.toShort()) // visuals length
            buf.putInt(0) // unused

            // 1 VisualType TrueColor (24 bytes)
            buf.putInt(VISUAL_ID)
            buf.put(4.toByte()) // class = TrueColor
            buf.put(8.toByte()) // bits-per-rgb-value
            buf.putShort(256.toShort()) // colormap-entries
            buf.putInt(0x00FF0000) // red-mask
            buf.putInt(0x0000FF00) // green-mask
            buf.putInt(0x000000FF) // blue-mask
            buf.putInt(0) // unused

            return buf.array()
        }
    }

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private val nextWindowId = AtomicInteger(1)
    private val zCounter = AtomicInteger(1)
    private val remoteClients = AtomicInteger(0)
    private val totalConns = AtomicInteger(0)
    private val totalReqs = java.util.concurrent.atomic.AtomicLong(0L)
    private val remoteMappedCount = AtomicInteger(0)
    private val lock = Any()

    private val _snapshot = MutableStateFlow(X11ServerSnapshot())
    val snapshot: StateFlow<X11ServerSnapshot> = _snapshot.asStateFlow()

    init {
        // Pre-seed classic Termux:X11 starter windows so the desktop feels immediately alive
        openWindow(X11AppKind.XTERM)
        openWindow(X11AppKind.XCLOCK)
    }

    fun startServer(scope: CoroutineScope, config: X11DisplayConfig = _snapshot.value.config) {
        stopServer()
        updateState { it.copy(config = config, lastError = null) }
        serverJob = scope.launch(Dispatchers.IO) {
            try {
                val addr = InetAddress.getByName("127.0.0.1")
                val ss = ServerSocket(config.tcpPort, 16, addr).apply {
                    soTimeout = 700
                    reuseAddress = true
                }
                serverSocket = ss
                updateState { it.copy(isRunning = true, lastError = null) }
                while (serverSocket === ss && !ss.isClosed) {
                    val client = try {
                        ss.accept()
                    } catch (_: SocketTimeoutException) {
                        continue
                    } catch (_: Exception) {
                        break
                    }
                    totalConns.incrementAndGet()
                    remoteClients.incrementAndGet()
                    publishCounters()
                    launch(Dispatchers.IO) { handleX11Client(client, config) }
                }
            } catch (e: Exception) {
                updateState { it.copy(isRunning = false, lastError = e.message) }
            } finally {
                updateState { it.copy(isRunning = false) }
            }
        }
    }

    fun stopServer() {
        val ss = serverSocket
        serverSocket = null
        runCatching { ss?.close() }
        serverJob?.cancel()
        serverJob = null
        updateState { it.copy(isRunning = false) }
    }

    private fun handleX11Client(socket: Socket, config: X11DisplayConfig) {
        try {
            socket.use { s ->
                s.soTimeout = 10_000
                val input = DataInputStream(s.getInputStream())
                val output = s.getOutputStream()

                // Read 12-byte X11 connection setup header
                val setupHdr = ByteArray(12)
                input.readFully(setupHdr)
                val order = if (setupHdr[0] == 'B'.code.toByte()) ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN
                val bb = ByteBuffer.wrap(setupHdr).order(order)
                bb.get() // byte-order
                bb.get() // unused
                val major = bb.short.toInt() and 0xFFFF
                val minor = bb.short.toInt() and 0xFFFF
                val authNameLen = bb.short.toInt() and 0xFFFF
                val authDataLen = bb.short.toInt() and 0xFFFF

                val skipName = authNameLen + ((4 - (authNameLen % 4)) % 4)
                val skipData = authDataLen + ((4 - (authDataLen % 4)) % 4)
                if (skipName > 0) input.skipBytes(skipName)
                if (skipData > 0) input.skipBytes(skipData)

                if (major != 11) {
                    val fail = ByteBuffer.allocate(8).order(order)
                    fail.put(0.toByte()).put(0.toByte())
                        .putShort(11.toShort()).putShort(0.toShort()).putShort(0.toShort())
                    output.write(fail.array())
                    output.flush()
                    return
                }

                // Respond with real X11 Setup Success reply
                val reply = buildSetupSuccessPacket(config, order)
                output.write(reply)
                output.flush()

                // Core request loop
                var seqNum = 0
                val reqHdr = ByteArray(4)
                val atoms = mutableMapOf<String, Int>("WM_NAME" to 39, "WM_CLASS" to 67, "UTF8_STRING" to 315)
                var nextAtom = 400
                while (!s.isClosed) {
                    val readCount = try {
                        input.read(reqHdr)
                    } catch (_: SocketTimeoutException) {
                        continue
                    }
                    if (readCount < 4) break
                    val rbb = ByteBuffer.wrap(reqHdr).order(order)
                    val opcode = rbb.get().toInt() and 0xFF
                    val dataByte = rbb.get().toInt() and 0xFF
                    val reqLenWords = rbb.short.toInt() and 0xFFFF
                    val bodyBytesLen = ((reqLenWords - 1) * 4).coerceAtLeast(0)
                    val body = if (bodyBytesLen > 0) {
                        ByteArray(bodyBytesLen).also { input.readFully(it) }
                    } else ByteArray(0)
                    seqNum = (seqNum + 1) and 0xFFFF
                    totalReqs.incrementAndGet()

                    when (opcode) {
                        8 -> { // MapWindow
                            remoteMappedCount.incrementAndGet()
                        }
                        10, 4 -> { // UnmapWindow / DestroyWindow
                            if (remoteMappedCount.get() > 0) remoteMappedCount.decrementAndGet()
                        }
                        16 -> { // InternAtom (expects 32-byte reply)
                            val nameLen = if (body.size >= 4) {
                                ByteBuffer.wrap(body).order(order).short.toInt() and 0xFFFF
                            } else 0
                            val atomName = if (body.size >= 4 + nameLen) {
                                String(body, 4, nameLen, Charsets.US_ASCII)
                            } else ""
                            val atomId = atoms.getOrPut(atomName) {
                                if (dataByte != 0) 0 else nextAtom++
                            }
                            output.write(buildSimpleReply(order, seqNum, atomId))
                            output.flush()
                        }
                        14 -> { // GetGeometry (32-byte reply)
                            val rep = ByteBuffer.allocate(32).order(order)
                            rep.put(1.toByte()).put(24.toByte()).putShort(seqNum.toShort()).putInt(0)
                            rep.putInt(ROOT_WINDOW_ID)
                            rep.putShort(0).putShort(0)
                            rep.putShort(config.width.toShort()).putShort(config.height.toShort())
                            rep.putShort(0)
                            output.write(rep.array())
                            output.flush()
                        }
                        15 -> { // QueryTree (32-byte reply, 0 children)
                            val rep = ByteBuffer.allocate(32).order(order)
                            rep.put(1.toByte()).put(0.toByte()).putShort(seqNum.toShort()).putInt(0)
                            rep.putInt(ROOT_WINDOW_ID).putInt(0).putShort(0)
                            output.write(rep.array())
                            output.flush()
                        }
                        20 -> { // GetProperty (32-byte empty reply)
                            output.write(ByteBuffer.allocate(32).order(order).apply {
                                put(1.toByte()).put(0.toByte()).putShort(seqNum.toShort()).putInt(0)
                            }.array())
                            output.flush()
                        }
                        3, 43 -> { // GetWindowAttributes / GetInputFocus
                            output.write(buildSimpleReply(order, seqNum, ROOT_WINDOW_ID))
                            output.flush()
                        }
                    }
                    publishCounters()
                }
            }
        } catch (_: Exception) {
        } finally {
            if (remoteClients.get() > 0) remoteClients.decrementAndGet()
            publishCounters()
        }
    }

    private fun buildSimpleReply(order: ByteOrder, seq: Int, value: Int): ByteArray =
        ByteBuffer.allocate(32).order(order).apply {
            put(1.toByte()) // Reply
            put(0.toByte())
            putShort(seq.toShort())
            putInt(0) // extra length
            putInt(value)
        }.array()

    fun updateConfig(transform: (X11DisplayConfig) -> X11DisplayConfig) {
        updateState { it.copy(config = transform(it.config)) }
    }

    fun openWindow(kind: X11AppKind, customTitle: String? = null): Int {
        val id = nextWindowId.getAndIncrement()
        val offset = ((id - 1) % 6) * 20f
        val (w, h) = when (kind) {
            X11AppKind.XTERM -> 330f to 240f
            X11AppKind.XCLOCK -> 210f to 240f
            X11AppKind.XEYES -> 220f to 160f
            X11AppKind.XCALC -> 220f to 290f
            X11AppKind.CHIP8 -> 310f to 230f
            X11AppKind.TEXTPAD -> 300f to 240f
            X11AppKind.XDPYINFO -> 300f to 250f
        }
        val win = X11WindowState(
            id = id,
            kind = kind,
            title = customTitle ?: kind.defaultTitle,
            xDp = 16f + offset,
            yDp = 18f + offset,
            widthDp = w,
            heightDp = h,
            zIndex = zCounter.getAndIncrement()
        )
        updateState { st ->
            st.copy(
                windows = st.windows + win,
                focusedWindowId = id
            )
        }
        return id
    }

    fun focusWindow(id: Int) {
        val newZ = zCounter.getAndIncrement()
        updateState { st ->
            st.copy(
                windows = st.windows.map {
                    if (it.id == id) it.copy(zIndex = newZ, minimized = false) else it
                },
                focusedWindowId = id
            )
        }
    }

    fun closeWindow(id: Int) {
        updateState { st ->
            val remaining = st.windows.filterNot { it.id == id }
            val nextFocus = if (st.focusedWindowId == id) remaining.maxByOrNull { it.zIndex }?.id else st.focusedWindowId
            st.copy(windows = remaining, focusedWindowId = nextFocus)
        }
    }

    fun toggleMinimize(id: Int) {
        updateState { st ->
            st.copy(windows = st.windows.map {
                if (it.id == id) it.copy(minimized = !it.minimized) else it
            })
        }
    }

    fun toggleMaximize(id: Int) {
        updateState { st ->
            st.copy(windows = st.windows.map {
                if (it.id == id) it.copy(maximized = !it.maximized, minimized = false, zIndex = zCounter.getAndIncrement()) else it
            }, focusedWindowId = id)
        }
    }

    fun moveWindowBy(id: Int, dxDp: Float, dyDp: Float) {
        updateState { st ->
            st.copy(windows = st.windows.map {
                if (it.id == id && !it.maximized) {
                    it.copy(
                        xDp = (it.xDp + dxDp).coerceIn(-120f, 900f),
                        yDp = (it.yDp + dyDp).coerceIn(0f, 700f)
                    )
                } else it
            })
        }
    }

    fun formatXdpyInfo(context: Context): String {
        val st = _snapshot.value
        val cfg = st.config
        val extInstalled = isTermuxX11Installed(context)
        return buildString {
            append("name of display:    ${cfg.displayString}\n")
            append("version number:     11.0\n")
            append("vendor string:      $VENDOR_NAME\n")
            append("dimensions:         ${cfg.width}x${cfg.height} pixels (${cfg.dpi} DPI)\n")
            append("depth of root:      24 planes (TrueColor 32bpp)\n")
            append("tcp socket:         127.0.0.1:${cfg.tcpPort} [${if (st.isRunning) "LISTEN" else "STOPPED"}]\n")
            append("open X11 windows:   ${st.windows.size} (clients: ${st.connectedClients}, reqs: ${st.totalRequestsHandled})\n")
            append("external app:       $TERMUX_X11_PACKAGE [${if (extInstalled) "INSTALLED" else "NOT INSTALLED"}]\n")
            append("pulse audio:        ${if (cfg.pulseAudioEnabled) "127.0.0.1 (enabled)" else "disabled"}\n")
        }
    }

    private fun publishCounters() {
        updateState {
            it.copy(
                connectedClients = remoteClients.get(),
                totalConnections = totalConns.get(),
                totalRequestsHandled = totalReqs.get(),
                remoteClientWindows = remoteMappedCount.get()
            )
        }
    }

    private fun updateState(transform: (X11ServerSnapshot) -> X11ServerSnapshot) {
        synchronized(lock) {
            _snapshot.value = transform(_snapshot.value)
        }
    }
}
