package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.emulator.Chip8Emulator
import com.example.core.emulator.TinyVmEngine
import com.example.core.fs.TermuxEnvironment
import com.example.core.packages.PackageRepository
import com.example.core.packages.TermuxPackage
import com.example.core.shell.ShellSession
import com.example.core.shell.ShellUiAction
import com.example.core.tools.AndroidBridge
import com.example.core.tools.WebDevServer
import com.example.core.tools.WebServerSnapshot
import com.example.core.tools.WebSiteScaffolder
import com.example.core.tools.WebStack
import com.example.core.tui.TerminalKeyEvent
import com.example.core.x11.X11AppKind
import com.example.core.x11.X11Server
import com.example.data.SettingsRepository
import com.example.data.TerminalPreferences
import com.example.ui.theme.CursorStyle
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

enum class SplitMode { NONE, VERTICAL, HORIZONTAL }
enum class PaneFocus { PRIMARY, SECONDARY }

sealed interface UiEffect {
    data class OpenUrl(val url: String) : UiEffect
    data object LaunchSafImport : UiEffect
    data object LaunchSafRomImport : UiEffect
    data class OpenChip8Studio(val romPath: String? = null) : UiEffect
    data class OpenTinyVmStudio(val asmPath: String? = null) : UiEffect
    data class OpenCodeStudio(val filePath: String? = null) : UiEffect
    data object OpenSystemMonitor : UiEffect
    data class OpenX11Desktop(val appKind: X11AppKind? = null) : UiEffect
    data class OpenWebStudio(val openBrowserTab: Boolean = false, val url: String? = null) : UiEffect
    data object OpenPackages : UiEffect
}

data class SessionTabInfo(
    val id: String,
    val name: String,
    val cwd: String,
    val isRunning: Boolean
)

class TerminalViewModel(app: Application) : AndroidViewModel(app), AndroidBridge {

    val env = TermuxEnvironment(app)
    val packageRepo = PackageRepository(env)
    val settingsRepo = SettingsRepository(app)

    val chip8Emulator = Chip8Emulator()
    val tinyVmEngine = TinyVmEngine()
    val x11Server = X11Server()
    val webDevServer = WebDevServer()
    val webServerSnapshot: StateFlow<WebServerSnapshot> = webDevServer.snapshot

    val preferences: StateFlow<TerminalPreferences> = settingsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, TerminalPreferences())

    val installedPackages: StateFlow<Set<String>> = packageRepo.installedIds

    private val sessionCounter = AtomicInteger(1)
    private val sessionsMap = linkedMapOf<String, ShellSession>()

    private val _sessions = MutableStateFlow<List<ShellSession>>(emptyList())
    val sessions: StateFlow<List<ShellSession>> = _sessions.asStateFlow()

    private val _activeSessionId = MutableStateFlow("")
    val activeSessionId: StateFlow<String> = _activeSessionId.asStateFlow()

    private val _splitMode = MutableStateFlow(SplitMode.NONE)
    val splitMode: StateFlow<SplitMode> = _splitMode.asStateFlow()

    private val _secondarySessionId = MutableStateFlow<String?>(null)
    val secondarySessionId: StateFlow<String?> = _secondarySessionId.asStateFlow()

    private val _focusedPane = MutableStateFlow(PaneFocus.PRIMARY)
    val focusedPane: StateFlow<PaneFocus> = _focusedPane.asStateFlow()

    private val _ctrlActive = MutableStateFlow(false)
    val ctrlActive: StateFlow<Boolean> = _ctrlActive.asStateFlow()

    private val _altActive = MutableStateFlow(false)
    val altActive: StateFlow<Boolean> = _altActive.asStateFlow()

    private val _effects = MutableSharedFlow<UiEffect>(extraBufferCapacity = 16)
    val effects = _effects.asSharedFlow()

    private val _installingPackageIds = MutableStateFlow<Set<String>>(emptySet())
    val installingPackageIds: StateFlow<Set<String>> = _installingPackageIds.asStateFlow()

    init {
        createNewSession()
    }

    fun activeSession(): ShellSession? = sessionsMap[_activeSessionId.value] ?: _sessions.value.firstOrNull()

    fun secondarySession(): ShellSession? = _secondarySessionId.value?.let { sessionsMap[it] }

    fun focusedSession(): ShellSession? {
        if (_splitMode.value != SplitMode.NONE && _focusedPane.value == PaneFocus.SECONDARY) {
            secondarySession()?.let { return it }
        }
        return activeSession()
    }

    fun createNewSession(initialCommand: String? = null, selectAsActive: Boolean = true): ShellSession {
        val num = sessionCounter.getAndIncrement()
        val id = "session_$num"
        val session = ShellSession(
            id = id,
            initialName = "Session $num",
            context = getApplication(),
            env = env,
            packageRepo = packageRepo,
            bridge = this,
            scope = viewModelScope,
            sessionNamesProvider = { _sessions.value.map { it.sessionName.value } },
            onCloseRequested = { closeId -> closeSession(closeId) },
            onUiAction = { action -> handleShellUiAction(action) }
        )
        sessionsMap[id] = session
        _sessions.value = sessionsMap.values.toList()
        if (selectAsActive) {
            _activeSessionId.value = id
            _focusedPane.value = PaneFocus.PRIMARY
        }
        if (!initialCommand.isNullOrBlank()) {
            session.submitCommandProgrammatically(initialCommand)
        }
        return session
    }

    private fun handleShellUiAction(action: ShellUiAction) {
        when (action) {
            is ShellUiAction.OpenChip8 -> {
                action.romPath?.let { path ->
                    val f = File(path)
                    if (f.exists() && f.isFile) {
                        runCatching { chip8Emulator.loadRom(f.nameWithoutExtension, f.readBytes()) }
                    }
                }
                _effects.tryEmit(UiEffect.OpenChip8Studio(action.romPath))
            }
            is ShellUiAction.OpenTinyVm -> _effects.tryEmit(UiEffect.OpenTinyVmStudio(action.asmPath))
            is ShellUiAction.OpenCodeStudio -> _effects.tryEmit(UiEffect.OpenCodeStudio(action.filePath))
            ShellUiAction.OpenSystemMonitor -> _effects.tryEmit(UiEffect.OpenSystemMonitor)
            is ShellUiAction.OpenX11 -> {
                if (action.external) {
                    launchExternalTermuxX11()
                } else {
                    startX11Server()
                    action.appKind?.let { x11Server.openWindow(it) }
                    _effects.tryEmit(UiEffect.OpenX11Desktop(action.appKind))
                }
            }
            ShellUiAction.StopX11 -> stopX11Server()
            is ShellUiAction.SplitPane -> {
                when (action.mode) {
                    "vertical" -> setSplitMode(if (_splitMode.value == SplitMode.VERTICAL) SplitMode.NONE else SplitMode.VERTICAL)
                    "horizontal" -> setSplitMode(if (_splitMode.value == SplitMode.HORIZONTAL) SplitMode.NONE else SplitMode.HORIZONTAL)
                    "none" -> setSplitMode(SplitMode.NONE)
                    else -> toggleSplitPane()
                }
            }
            ShellUiAction.NewSession -> createNewSession()
            is ShellUiAction.StartWebServer -> {
                startWebServer(File(action.projectDir), action.stack, action.port, action.openBrowser)
            }
            ShellUiAction.StopWebServer -> stopWebServer()
            is ShellUiAction.OpenBrowser -> {
                _effects.tryEmit(UiEffect.OpenWebStudio(openBrowserTab = true, url = action.url))
            }
            ShellUiAction.OpenWebStudio -> {
                _effects.tryEmit(UiEffect.OpenWebStudio(openBrowserTab = false, url = null))
            }
            ShellUiAction.OpenPackages -> _effects.tryEmit(UiEffect.OpenPackages)
        }
    }

    fun toggleSplitPane() {
        val next = when (_splitMode.value) {
            SplitMode.NONE -> SplitMode.VERTICAL
            SplitMode.VERTICAL -> SplitMode.HORIZONTAL
            SplitMode.HORIZONTAL -> SplitMode.NONE
        }
        setSplitMode(next)
    }

    fun setSplitMode(mode: SplitMode) {
        _splitMode.value = mode
        if (mode == SplitMode.NONE) {
            _focusedPane.value = PaneFocus.PRIMARY
            return
        }
        val currentSecondary = _secondarySessionId.value
        if (currentSecondary == null || !sessionsMap.containsKey(currentSecondary) || currentSecondary == _activeSessionId.value) {
            val other = _sessions.value.firstOrNull { it.id != _activeSessionId.value }
                ?: createNewSession(selectAsActive = false)
            _secondarySessionId.value = other.id
        }
    }

    fun focusPane(pane: PaneFocus) {
        _focusedPane.value = pane
    }

    fun selectSession(id: String) {
        if (!sessionsMap.containsKey(id)) return
        if (_splitMode.value != SplitMode.NONE && _focusedPane.value == PaneFocus.SECONDARY) {
            _secondarySessionId.value = id
        } else {
            _activeSessionId.value = id
        }
    }

    fun renameSession(id: String, newName: String) {
        sessionsMap[id]?.rename(newName)
    }

    fun closeSession(id: String) {
        val target = sessionsMap.remove(id)
        target?.dispose()
        if (sessionsMap.isEmpty()) {
            _splitMode.value = SplitMode.NONE
            _secondarySessionId.value = null
            createNewSession()
            return
        }
        _sessions.value = sessionsMap.values.toList()
        if (_activeSessionId.value == id) {
            _activeSessionId.value = _sessions.value.first().id
        }
        if (_secondarySessionId.value == id) {
            val replacement = _sessions.value.firstOrNull { it.id != _activeSessionId.value }
            if (replacement != null) {
                _secondarySessionId.value = replacement.id
            } else {
                _secondarySessionId.value = null
                _splitMode.value = SplitMode.NONE
                _focusedPane.value = PaneFocus.PRIMARY
            }
        }
    }

    fun toggleCtrl() {
        _ctrlActive.value = !_ctrlActive.value
    }

    fun toggleAlt() {
        _altActive.value = !_altActive.value
    }

    fun sendTextOrChar(ch: Char) {
        val session = focusedSession() ?: return
        if (_ctrlActive.value) {
            _ctrlActive.value = false
            session.handleKey(TerminalKeyEvent.Ctrl(ch))
        } else {
            if (_altActive.value) _altActive.value = false
            session.handleKey(TerminalKeyEvent.CharInput(ch))
        }
    }

    fun sendSpecialKey(event: TerminalKeyEvent) {
        val session = focusedSession() ?: return
        if (event is TerminalKeyEvent.CharInput && _ctrlActive.value) {
            _ctrlActive.value = false
            session.handleKey(TerminalKeyEvent.Ctrl(event.ch))
            return
        }
        if (_altActive.value) _altActive.value = false
        session.handleKey(event)
    }

    fun runCommandInActiveSession(command: String) {
        focusedSession()?.submitCommandProgrammatically(command)
    }

    fun installPackageFromSheet(pkg: TermuxPackage) {
        if (pkg.id in _installingPackageIds.value) return
        viewModelScope.launch {
            _installingPackageIds.value = _installingPackageIds.value + pkg.id
            try {
                val session = focusedSession()
                packageRepo.installPackage(pkg.id) { line ->
                    session?.terminal?.write(line.replace("\n", "\r\n"))
                }
            } finally {
                _installingPackageIds.value = _installingPackageIds.value - pkg.id
            }
        }
    }

    fun removePackageFromSheet(pkg: TermuxPackage) {
        viewModelScope.launch {
            val session = focusedSession()
            packageRepo.removePackage(pkg.id) { line ->
                session?.terminal?.write(line.replace("\n", "\r\n"))
            }
        }
    }

    fun copyTerminalToClipboard() {
        val text = focusedSession()?.terminal?.getPlainText() ?: return
        setClipboard(text)
        showToast("Contenu du terminal copié")
    }

    fun exportActiveSessionLog() {
        val session = focusedSession() ?: return
        val text = session.terminal.getPlainText()
        viewModelScope.launch {
            try {
                val logsDir = File(env.homeDir, "logs").apply { mkdirs() }
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val outFile = File(logsDir, "session_$stamp.txt")
                outFile.writeText(text)
                showToast("Journal enregistré: ~/logs/${outFile.name}")
            } catch (e: Exception) {
                showToast("Erreur export: ${e.message}")
            }
        }
    }

    fun pasteClipboardToTerminal() {
        val text = getClipboard()
        if (text.isNotEmpty()) {
            focusedSession()?.pasteText(text)
        }
    }

    fun importSafUriToHome(uri: Uri, fileName: String) {
        viewModelScope.launch {
            try {
                val resolver = getApplication<Application>().contentResolver
                val destDir = File(env.homeDir, "storage/shared").apply { mkdirs() }
                val target = File(destDir, fileName.ifBlank { "imported_${System.currentTimeMillis()}" })
                resolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
                showToast("Importé vers ~/storage/shared/${target.name}")
            } catch (e: Exception) {
                showToast("Erreur d'import: ${e.message}")
            }
        }
    }

    fun importSafRom(uri: Uri, fileName: String) {
        viewModelScope.launch {
            try {
                val resolver = getApplication<Application>().contentResolver
                val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return@launch
                val cleanName = fileName.ifBlank { "rom_${System.currentTimeMillis()}.ch8" }
                val romsDir = File(env.homeDir, "roms").apply { mkdirs() }
                val target = File(romsDir, cleanName)
                target.writeBytes(bytes)
                chip8Emulator.loadRom(cleanName.substringBeforeLast('.'), bytes)
                showToast("ROM chargée: ${target.name}")
            } catch (e: Exception) {
                showToast("Erreur import ROM: ${e.message}")
            }
        }
    }

    fun updateTheme(id: String) = viewModelScope.launch { settingsRepo.setThemeId(id) }
    fun updateFontSize(sizeSp: Float) = viewModelScope.launch { settingsRepo.setFontSize(sizeSp) }
    fun updateCursorStyle(style: CursorStyle) = viewModelScope.launch { settingsRepo.setCursorStyle(style) }
    fun updateShowExtraKeys(show: Boolean) = viewModelScope.launch { settingsRepo.setShowExtraKeys(show) }
    fun updateShowCodingRow(show: Boolean) = viewModelScope.launch { settingsRepo.setShowCodingRow(show) }
    fun updateVibrate(enabled: Boolean) = viewModelScope.launch { settingsRepo.setVibrateOnKey(enabled) }
    fun updateKeepScreenOn(enabled: Boolean) = viewModelScope.launch { settingsRepo.setKeepScreenOn(enabled) }

    override fun showToast(message: String) {
        viewModelScope.launch {
            Toast.makeText(getApplication(), message, Toast.LENGTH_SHORT).show()
        }
    }

    override fun getClipboard(): String {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        return cm.primaryClip?.getItemAt(0)?.coerceToText(getApplication())?.toString() ?: ""
    }

    override fun setClipboard(text: String) {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("TermPlus", text))
    }

    override fun openUrl(url: String) {
        _effects.tryEmit(UiEffect.OpenUrl(url))
    }

    override fun openStorageSetup() {
        _effects.tryEmit(UiEffect.LaunchSafImport)
    }

    fun startX11Server() {
        x11Server.startServer(viewModelScope)
    }

    fun stopX11Server() {
        x11Server.stopServer()
    }

    fun launchExternalTermuxX11() {
        val ctx = getApplication<Application>()
        val ok = X11Server.launchExternalTermuxX11(ctx, x11Server.snapshot.value.config.displayString)
        if (!ok) {
            showToast("com.termux.x11 non installé — bureau X11 intégré prêt !")
        }
    }

    fun startWebServer(projectDir: File, stack: WebStack, port: Int, openBrowser: Boolean) {
        val result = webDevServer.start(projectDir, stack, port)
        result.onSuccess { snap ->
            showToast("${stack.shortLabel} actif → ${snap.url}")
            if (openBrowser) {
                _effects.tryEmit(UiEffect.OpenWebStudio(openBrowserTab = true, url = snap.url))
            }
        }.onFailure { err ->
            showToast("Erreur serveur: ${err.message}")
        }
    }

    fun stopWebServer() {
        webDevServer.stop()
        showToast("Serveur web local arrêté")
    }

    fun createNewSite(name: String, stack: WebStack): File {
        val created = WebSiteScaffolder.createSite(env, name, stack)
        showToast("Site créé: ~/sites/${created.name}")
        return created
    }

    fun generateX11LauncherScript() {
        val f = X11Server.writeTermuxX11LauncherScript(env, x11Server.snapshot.value.config)
        showToast("Script généré: ~/${f.name}")
    }

    override fun onCleared() {
        super.onCleared()
        webDevServer.shutdown()
        x11Server.stopServer()
        sessionsMap.values.forEach { it.dispose() }
    }
}
