package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.shell.ShellSession
import com.example.core.tui.TerminalKeyEvent
import com.example.ui.PaneFocus
import com.example.ui.SplitMode
import com.example.ui.TerminalViewModel
import com.example.ui.UiEffect
import com.example.ui.components.CodeStudioSheet
import com.example.ui.components.EmulatorStudioSheet
import com.example.ui.components.EmulatorTab
import com.example.ui.components.ExtraKeysBar
import com.example.ui.components.FileManagerSheet
import com.example.ui.components.PackageManagerSheet
import com.example.ui.components.SettingsSheet
import com.example.ui.components.ShortcutsHelpDialog
import com.example.ui.components.SystemMonitorSheet
import com.example.ui.components.TerminalCanvas
import com.example.ui.components.TermuxDrawerContent
import com.example.ui.components.WebStudioSheet
import com.example.ui.components.WebStudioTab
import com.example.ui.components.X11DesktopOverlay
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TerminalColorScheme
import com.example.ui.theme.TerminalSchemes
import com.example.ui.theme.TermuxCppTheme
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TermuxCppTheme {
                TermuxAppRoot(activity = this)
            }
        }
    }
}

@Composable
fun TermuxAppRoot(
    activity: ComponentActivity,
    vm: TerminalViewModel = viewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    val prefs by vm.preferences.collectAsState()
    val sessions by vm.sessions.collectAsState()
    val activeSessionId by vm.activeSessionId.collectAsState()
    val splitMode by vm.splitMode.collectAsState()
    val secondarySessionId by vm.secondarySessionId.collectAsState()
    val focusedPane by vm.focusedPane.collectAsState()
    val installedIds by vm.installedPackages.collectAsState()
    val installingIds by vm.installingPackageIds.collectAsState()
    val ctrlActive by vm.ctrlActive.collectAsState()
    val altActive by vm.altActive.collectAsState()
    val webSnapshot by vm.webServerSnapshot.collectAsState()

    val scheme = remember(prefs.themeId) { TerminalSchemes.byId(prefs.themeId) }
    val primarySession = remember(sessions, activeSessionId) { vm.activeSession() }
    val secondarySession = remember(sessions, secondarySessionId) { vm.secondarySession() }
    val focusedSession = remember(sessions, activeSessionId, secondarySessionId, splitMode, focusedPane) {
        vm.focusedSession()
    }

    var showPackageSheet by remember { mutableStateOf(false) }
    var showFileSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var showTopMenu by remember { mutableStateOf(false) }

    // Pro Studio Sheets
    var showEmulatorSheet by remember { mutableStateOf(false) }
    var emulatorInitialTab by remember { mutableStateOf(EmulatorTab.CHIP8) }
    var emulatorInitialAsm by remember { mutableStateOf<String?>(null) }
    var showCodeStudio by remember { mutableStateOf(false) }
    var codeStudioInitialFile by remember { mutableStateOf<String?>(null) }
    var showSystemMonitor by remember { mutableStateOf(false) }
    var showX11Desktop by remember { mutableStateOf(false) }
    var showWebStudio by remember { mutableStateOf(false) }
    var webStudioInitialTab by remember { mutableStateOf(WebStudioTab.SERVERS) }
    var webStudioInitialUrl by remember { mutableStateOf<String?>(null) }

    // Terminal Search State
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var activeMatchIdx by remember { mutableIntStateOf(0) }

    val focusedSnapshot = focusedSession?.terminal?.snapshot?.collectAsState()?.value
    val searchMatches = remember(showSearchBar, searchQuery, focusedSnapshot?.version, focusedSession?.id) {
        if (!showSearchBar || searchQuery.isBlank() || focusedSession == null) emptyList()
        else focusedSession.terminal.search(searchQuery, ignoreCase = true)
    }
    LaunchedEffect(searchMatches.size) {
        activeMatchIdx = if (searchMatches.isEmpty()) 0 else (searchMatches.lastIndex).coerceAtMost(activeMatchIdx)
    }
    val activeMatch = searchMatches.getOrNull(activeMatchIdx)

    val safImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            var fileName = "imported_file"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) {
                    fileName = cursor.getString(idx)
                }
            }
            vm.importSafUriToHome(uri, fileName)
        }
    }

    val safRomLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            var fileName = "game.ch8"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) {
                    fileName = cursor.getString(idx)
                }
            }
            vm.importSafRom(uri, fileName)
        }
    }

    LaunchedEffect(Unit) {
        vm.effects.collect { eff ->
            when (eff) {
                is UiEffect.OpenUrl -> {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(eff.url))
                    runCatching { context.startActivity(intent) }
                }
                UiEffect.LaunchSafImport -> safImportLauncher.launch(arrayOf("*/*"))
                UiEffect.LaunchSafRomImport -> safRomLauncher.launch(arrayOf("*/*"))
                is UiEffect.OpenChip8Studio -> {
                    emulatorInitialTab = EmulatorTab.CHIP8
                    emulatorInitialAsm = null
                    showEmulatorSheet = true
                }
                is UiEffect.OpenTinyVmStudio -> {
                    emulatorInitialTab = EmulatorTab.TINYVM
                    emulatorInitialAsm = eff.asmPath?.let { path ->
                        runCatching { File(path).readText() }.getOrNull()
                    }
                    showEmulatorSheet = true
                }
                is UiEffect.OpenCodeStudio -> {
                    codeStudioInitialFile = eff.filePath
                    showCodeStudio = true
                }
                UiEffect.OpenSystemMonitor -> showSystemMonitor = true
                is UiEffect.OpenX11Desktop -> showX11Desktop = true
                is UiEffect.OpenWebStudio -> {
                    webStudioInitialTab = if (eff.openBrowserTab) WebStudioTab.BROWSER else WebStudioTab.SERVERS
                    webStudioInitialUrl = eff.url
                    showWebStudio = true
                }
                UiEffect.OpenPackages -> showPackageSheet = true
            }
        }
    }

    DisposableEffect(prefs.keepScreenOn) {
        if (prefs.keepScreenOn) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }
    BackHandler(enabled = !drawerState.isOpen && showSearchBar) {
        showSearchBar = false
        searchQuery = ""
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            TermuxDrawerContent(
                sessions = sessions,
                activeSessionId = focusedSession?.id ?: activeSessionId,
                installedCount = installedIds.size,
                onSelectSession = { id ->
                    vm.selectSession(id)
                    scope.launch { drawerState.close() }
                },
                onNewSession = {
                    vm.createNewSession()
                    scope.launch { drawerState.close() }
                },
                onRenameSession = vm::renameSession,
                onCloseSession = vm::closeSession,
                onOpenPackages = {
                    scope.launch { drawerState.close() }
                    showPackageSheet = true
                },
                onOpenFiles = {
                    scope.launch { drawerState.close() }
                    showFileSheet = true
                },
                onOpenEmulatorStudio = {
                    scope.launch { drawerState.close() }
                    emulatorInitialTab = EmulatorTab.CHIP8
                    emulatorInitialAsm = null
                    showEmulatorSheet = true
                },
                onOpenCodeStudio = {
                    scope.launch { drawerState.close() }
                    codeStudioInitialFile = null
                    showCodeStudio = true
                },
                onOpenWebStudio = {
                    scope.launch { drawerState.close() }
                    webStudioInitialTab = WebStudioTab.SERVERS
                    webStudioInitialUrl = null
                    showWebStudio = true
                },
                onOpenX11Desktop = {
                    scope.launch { drawerState.close() }
                    vm.startX11Server()
                    showX11Desktop = true
                },
                onOpenSystemMonitor = {
                    scope.launch { drawerState.close() }
                    showSystemMonitor = true
                },
                onExportLog = {
                    scope.launch { drawerState.close() }
                    vm.exportActiveSessionLog()
                },
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    showSettingsSheet = true
                },
                onOpenHelp = {
                    scope.launch { drawerState.close() }
                    showHelpDialog = true
                },
                onToggleKeyboard = {
                    scope.launch { drawerState.close() }
                    keyboardController?.show()
                },
                onQuickRunCppDemo = {
                    scope.launch { drawerState.close() }
                    vm.runCommandInActiveSession("pkg install clang && g++ ~/examples/hello.cpp -o ~/hello && ~/hello")
                },
                onQuickRunPythonDemo = {
                    scope.launch { drawerState.close() }
                    vm.runCommandInActiveSession("pkg install python && python3 ~/examples/fibonacci.py")
                }
            )
        }
    ) {
        Scaffold(
            containerColor = scheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { _ ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scheme.background)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                if (primarySession != null) {
                    val activeHeaderSession = focusedSession ?: primarySession
                    val cwdDisplay by activeHeaderSession.cwdDisplay.collectAsState()
                    val isRunning by activeHeaderSession.isRunningCommand.collectAsState()

                    // Floating Modern Rounded Header Bar
                    Surface(
                        color = scheme.extraKeysBg.copy(alpha = 0.96f),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 2.dp)
                            .border(1.dp, scheme.foreground.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("open_drawer_btn")
                                ) {
                                    Icon(
                                        Icons.Default.Menu,
                                        contentDescription = "Menu sessions",
                                        tint = scheme.foreground,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { scope.launch { drawerState.open() } }
                                        .padding(horizontal = 6.dp, vertical = 6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (isRunning) scheme.ansiColors[6] else scheme.cursor)
                                    )
                                    Spacer(Modifier.width(7.dp))
                                    Text(
                                        text = cwdDisplay,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        color = scheme.foreground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        webStudioInitialTab = if (webSnapshot.isRunning) WebStudioTab.BROWSER else WebStudioTab.SERVERS
                                        webStudioInitialUrl = if (webSnapshot.isRunning) webSnapshot.url else null
                                        showWebStudio = true
                                    },
                                    modifier = Modifier.testTag("top_web_btn")
                                ) {
                                    Box(contentAlignment = Alignment.TopEnd) {
                                        Icon(
                                            Icons.Default.Language,
                                            contentDescription = "Web Studio & Browser",
                                            tint = if (webSnapshot.isRunning) scheme.cursor else scheme.ansiColors[6],
                                            modifier = Modifier.size(20.dp)
                                        )
                                        if (webSnapshot.isRunning) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(scheme.cursor)
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = { showPackageSheet = true },
                                    modifier = Modifier.testTag("top_packages_btn")
                                ) {
                                    Icon(
                                        Icons.Default.Inventory2,
                                        contentDescription = "Paquets installés",
                                        tint = scheme.cursor,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        showSearchBar = !showSearchBar
                                        if (!showSearchBar) searchQuery = ""
                                    },
                                    modifier = Modifier.testTag("top_search_btn")
                                ) {
                                    Icon(
                                        Icons.Default.Search,
                                        contentDescription = "Rechercher dans le terminal",
                                        tint = if (showSearchBar) scheme.cursor else scheme.foreground.copy(alpha = 0.82f),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Box {
                                    IconButton(
                                        onClick = { showTopMenu = true },
                                        modifier = Modifier.testTag("top_more_btn")
                                    ) {
                                        Icon(
                                            Icons.Default.MoreVert,
                                            contentDescription = "Plus d'options",
                                            tint = scheme.foreground.copy(alpha = 0.82f),
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showTopMenu,
                                        onDismissRequest = { showTopMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Web Studio & Browser") },
                                            leadingIcon = { Icon(Icons.Default.Language, contentDescription = null) },
                                            onClick = {
                                                showTopMenu = false
                                                webStudioInitialTab = WebStudioTab.SERVERS
                                                webStudioInitialUrl = null
                                                showWebStudio = true
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Paquets installés (${installedIds.size})") },
                                            leadingIcon = { Icon(Icons.Default.Inventory2, contentDescription = null) },
                                            onClick = {
                                                showTopMenu = false
                                                showPackageSheet = true
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Fractionner le terminal") },
                                            leadingIcon = {
                                                Icon(
                                                    if (splitMode == SplitMode.VERTICAL) Icons.Default.ViewAgenda else Icons.Default.ViewColumn,
                                                    contentDescription = null
                                                )
                                            },
                                            onClick = {
                                                showTopMenu = false
                                                vm.toggleSplitPane()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Bureau Termux:X11 (:0)") },
                                            leadingIcon = { Icon(Icons.Default.DesktopWindows, contentDescription = null) },
                                            onClick = {
                                                showTopMenu = false
                                                vm.startX11Server()
                                                showX11Desktop = true
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Code Studio IDE") },
                                            leadingIcon = { Icon(Icons.Default.Code, contentDescription = null) },
                                            onClick = {
                                                showTopMenu = false
                                                codeStudioInitialFile = null
                                                showCodeStudio = true
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Moniteur Système") },
                                            leadingIcon = { Icon(Icons.Default.Speed, contentDescription = null) },
                                            onClick = {
                                                showTopMenu = false
                                                showSystemMonitor = true
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Copier tout le terminal") },
                                            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                                            onClick = {
                                                showTopMenu = false
                                                vm.copyTerminalToClipboard()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Coller presse-papiers") },
                                            leadingIcon = { Icon(Icons.Default.ContentPaste, contentDescription = null) },
                                            onClick = {
                                                showTopMenu = false
                                                vm.pasteClipboardToTerminal()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Exporter le journal (~/logs)") },
                                            leadingIcon = { Icon(Icons.Default.SaveAlt, contentDescription = null) },
                                            onClick = {
                                                showTopMenu = false
                                                vm.exportActiveSessionLog()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Envoyer Ctrl+C") },
                                            onClick = {
                                                showTopMenu = false
                                                vm.sendSpecialKey(TerminalKeyEvent.Ctrl('c'))
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Paramètres") },
                                            leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                            onClick = {
                                                showTopMenu = false
                                                showSettingsSheet = true
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Rounded Quick-Action Pill Dock
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        QuickPillChip(
                            label = if (webSnapshot.isRunning) "Web :${webSnapshot.port}" else "Web",
                            icon = Icons.Default.Language,
                            accent = if (webSnapshot.isRunning) scheme.cursor else scheme.ansiColors[6],
                            scheme = scheme,
                            active = webSnapshot.isRunning,
                            modifier = Modifier.testTag("quick_web_pill"),
                            onClick = {
                                webStudioInitialTab = if (webSnapshot.isRunning) WebStudioTab.BROWSER else WebStudioTab.SERVERS
                                webStudioInitialUrl = if (webSnapshot.isRunning) webSnapshot.url else null
                                showWebStudio = true
                            }
                        )
                        QuickPillChip(
                            label = "Paquets (${installedIds.size})",
                            icon = Icons.Default.Inventory2,
                            accent = scheme.cursor,
                            scheme = scheme,
                            modifier = Modifier.testTag("quick_pkg_pill"),
                            onClick = { showPackageSheet = true }
                        )
                        QuickPillChip(
                            label = "X11",
                            icon = Icons.Default.DesktopWindows,
                            accent = scheme.ansiColors[6],
                            scheme = scheme,
                            modifier = Modifier.testTag("quick_x11_pill"),
                            onClick = {
                                vm.startX11Server()
                                showX11Desktop = true
                            }
                        )
                        QuickPillChip(
                            label = "Émulateur",
                            icon = Icons.Default.SportsEsports,
                            accent = scheme.ansiColors[5],
                            scheme = scheme,
                            modifier = Modifier.testTag("quick_emu_pill"),
                            onClick = {
                                emulatorInitialTab = EmulatorTab.CHIP8
                                emulatorInitialAsm = null
                                showEmulatorSheet = true
                            }
                        )
                        QuickPillChip(
                            label = "Code IDE",
                            icon = Icons.Default.Code,
                            accent = scheme.ansiColors[3],
                            scheme = scheme,
                            modifier = Modifier.testTag("quick_ide_pill"),
                            onClick = {
                                codeStudioInitialFile = null
                                showCodeStudio = true
                            }
                        )
                        QuickPillChip(
                            label = "Split",
                            icon = if (splitMode == SplitMode.VERTICAL) Icons.Default.ViewAgenda else Icons.Default.ViewColumn,
                            accent = if (splitMode != SplitMode.NONE) scheme.cursor else scheme.foreground.copy(alpha = 0.8f),
                            scheme = scheme,
                            active = splitMode != SplitMode.NONE,
                            modifier = Modifier.testTag("top_split_btn"),
                            onClick = { vm.toggleSplitPane() }
                        )
                    }

                    // Slim Horizontal Session Pill Tab Bar
                    SessionTabStrip(
                        sessions = sessions,
                        activeId = focusedSession?.id ?: activeSessionId,
                        scheme = scheme,
                        onSelect = vm::selectSession,
                        onNew = { vm.createNewSession() }
                    )

                    // Rounded Inline Terminal Search Bar
                    if (showSearchBar) {
                        Surface(
                            color = scheme.extraKeysBg,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                .border(1.dp, scheme.cursor.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = null,
                                    tint = scheme.cursor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = {
                                        searchQuery = it
                                        activeMatchIdx = 0
                                    },
                                    singleLine = true,
                                    cursorBrush = SolidColor(scheme.cursor),
                                    textStyle = TextStyle(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 12.sp,
                                        color = scheme.foreground
                                    ),
                                    decorationBox = { inner ->
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                "Rechercher dans le scrollback...",
                                                fontFamily = JetBrainsMonoFamily,
                                                fontSize = 12.sp,
                                                color = scheme.foreground.copy(alpha = 0.45f)
                                            )
                                        }
                                        inner()
                                    },
                                    modifier = Modifier.weight(1f).testTag("terminal_search_input")
                                )
                                Text(
                                    text = if (searchMatches.isEmpty()) "0/0" else "${activeMatchIdx + 1}/${searchMatches.size}",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    color = scheme.foreground.copy(alpha = 0.7f),
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )
                                IconButton(
                                    onClick = {
                                        if (searchMatches.isNotEmpty()) {
                                            activeMatchIdx = (activeMatchIdx - 1 + searchMatches.size) % searchMatches.size
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Précédent", tint = scheme.foreground, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        if (searchMatches.isNotEmpty()) {
                                            activeMatchIdx = (activeMatchIdx + 1) % searchMatches.size
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Suivant", tint = scheme.foreground, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        showSearchBar = false
                                        searchQuery = ""
                                    }
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Fermer recherche", tint = scheme.foreground, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    // Main Rounded Terminal Viewport Card (Single or Split Panes)
                    Surface(
                        color = scheme.background,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .border(1.dp, scheme.foreground.copy(alpha = 0.10f), RoundedCornerShape(20.dp))
                            .clip(RoundedCornerShape(20.dp))
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                        val isSplit = splitMode != SplitMode.NONE && secondarySession != null
                        if (!isSplit) {
                            TerminalPaneHost(
                                session = primarySession,
                                scheme = scheme,
                                fontSizeSp = prefs.fontSizeSp,
                                cursorStyle = prefs.cursorStyle,
                                isFocused = true,
                                showFocusBorder = false,
                                searchQuery = if (showSearchBar) searchQuery else "",
                                searchMatches = if (showSearchBar) searchMatches else emptyList(),
                                activeSearchMatch = if (showSearchBar) activeMatch else null,
                                onFocused = { vm.focusPane(PaneFocus.PRIMARY) },
                                onCharInput = vm::sendTextOrChar,
                                onSpecialKey = vm::sendSpecialKey,
                                onFontSizeChange = vm::updateFontSize,
                                onOpenContextMenu = { showTopMenu = true },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else if (splitMode == SplitMode.VERTICAL) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                TerminalPaneHost(
                                    session = primarySession,
                                    scheme = scheme,
                                    fontSizeSp = (prefs.fontSizeSp * 0.88f).coerceAtLeast(9.5f),
                                    cursorStyle = prefs.cursorStyle,
                                    isFocused = focusedPane == PaneFocus.PRIMARY,
                                    showFocusBorder = true,
                                    searchQuery = if (showSearchBar && focusedPane == PaneFocus.PRIMARY) searchQuery else "",
                                    searchMatches = if (showSearchBar && focusedPane == PaneFocus.PRIMARY) searchMatches else emptyList(),
                                    activeSearchMatch = if (showSearchBar && focusedPane == PaneFocus.PRIMARY) activeMatch else null,
                                    onFocused = { vm.focusPane(PaneFocus.PRIMARY) },
                                    onCharInput = { vm.focusPane(PaneFocus.PRIMARY); vm.sendTextOrChar(it) },
                                    onSpecialKey = { vm.focusPane(PaneFocus.PRIMARY); vm.sendSpecialKey(it) },
                                    onFontSizeChange = vm::updateFontSize,
                                    onOpenContextMenu = { showTopMenu = true },
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )
                                Box(modifier = Modifier.width(2.dp).fillMaxHeight().background(scheme.cursor.copy(alpha = 0.2f)))
                                TerminalPaneHost(
                                    session = secondarySession!!,
                                    scheme = scheme,
                                    fontSizeSp = (prefs.fontSizeSp * 0.88f).coerceAtLeast(9.5f),
                                    cursorStyle = prefs.cursorStyle,
                                    isFocused = focusedPane == PaneFocus.SECONDARY,
                                    showFocusBorder = true,
                                    searchQuery = if (showSearchBar && focusedPane == PaneFocus.SECONDARY) searchQuery else "",
                                    searchMatches = if (showSearchBar && focusedPane == PaneFocus.SECONDARY) searchMatches else emptyList(),
                                    activeSearchMatch = if (showSearchBar && focusedPane == PaneFocus.SECONDARY) activeMatch else null,
                                    onFocused = { vm.focusPane(PaneFocus.SECONDARY) },
                                    onCharInput = { vm.focusPane(PaneFocus.SECONDARY); vm.sendTextOrChar(it) },
                                    onSpecialKey = { vm.focusPane(PaneFocus.SECONDARY); vm.sendSpecialKey(it) },
                                    onFontSizeChange = vm::updateFontSize,
                                    onOpenContextMenu = { showTopMenu = true },
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )
                            }
                        } else {
                            Column(modifier = Modifier.fillMaxSize()) {
                                TerminalPaneHost(
                                    session = primarySession,
                                    scheme = scheme,
                                    fontSizeSp = prefs.fontSizeSp,
                                    cursorStyle = prefs.cursorStyle,
                                    isFocused = focusedPane == PaneFocus.PRIMARY,
                                    showFocusBorder = true,
                                    searchQuery = if (showSearchBar && focusedPane == PaneFocus.PRIMARY) searchQuery else "",
                                    searchMatches = if (showSearchBar && focusedPane == PaneFocus.PRIMARY) searchMatches else emptyList(),
                                    activeSearchMatch = if (showSearchBar && focusedPane == PaneFocus.PRIMARY) activeMatch else null,
                                    onFocused = { vm.focusPane(PaneFocus.PRIMARY) },
                                    onCharInput = { vm.focusPane(PaneFocus.PRIMARY); vm.sendTextOrChar(it) },
                                    onSpecialKey = { vm.focusPane(PaneFocus.PRIMARY); vm.sendSpecialKey(it) },
                                    onFontSizeChange = vm::updateFontSize,
                                    onOpenContextMenu = { showTopMenu = true },
                                    modifier = Modifier.weight(1f).fillMaxWidth()
                                )
                                HorizontalDivider(thickness = 2.dp, color = scheme.cursor.copy(alpha = 0.25f))
                                TerminalPaneHost(
                                    session = secondarySession!!,
                                    scheme = scheme,
                                    fontSizeSp = prefs.fontSizeSp,
                                    cursorStyle = prefs.cursorStyle,
                                    isFocused = focusedPane == PaneFocus.SECONDARY,
                                    showFocusBorder = true,
                                    searchQuery = if (showSearchBar && focusedPane == PaneFocus.SECONDARY) searchQuery else "",
                                    searchMatches = if (showSearchBar && focusedPane == PaneFocus.SECONDARY) searchMatches else emptyList(),
                                    activeSearchMatch = if (showSearchBar && focusedPane == PaneFocus.SECONDARY) activeMatch else null,
                                    onFocused = { vm.focusPane(PaneFocus.SECONDARY) },
                                    onCharInput = { vm.focusPane(PaneFocus.SECONDARY); vm.sendTextOrChar(it) },
                                    onSpecialKey = { vm.focusPane(PaneFocus.SECONDARY); vm.sendSpecialKey(it) },
                                    onFontSizeChange = vm::updateFontSize,
                                    onOpenContextMenu = { showTopMenu = true },
                                    modifier = Modifier.weight(1f).fillMaxWidth()
                                )
                            }
                        }
                    }
                    }

                    // Termux Extra Keys Bar
                    if (prefs.showExtraKeys) {
                        ExtraKeysBar(
                            scheme = scheme,
                            ctrlActive = ctrlActive,
                            altActive = altActive,
                            showCodingRow = prefs.showCodingSymbolsRow,
                            vibrateOnKey = prefs.vibrateOnKey,
                            onToggleCtrl = vm::toggleCtrl,
                            onToggleAlt = vm::toggleAlt,
                            onToggleCodingRow = { vm.updateShowCodingRow(!prefs.showCodingSymbolsRow) },
                            onSpecialKey = vm::sendSpecialKey,
                            onChar = vm::sendTextOrChar
                        )
                    }
                }
            }
        }
    }

    if (showPackageSheet) {
        PackageManagerSheet(
            catalog = vm.packageRepo.catalog,
            installedIds = installedIds,
            installingIds = installingIds,
            onInstall = vm::installPackageFromSheet,
            onRemove = vm::removePackageFromSheet,
            onDismiss = { showPackageSheet = false }
        )
    }

    if (showFileSheet) {
        FileManagerSheet(
            env = vm.env,
            onRunInTerminal = vm::runCommandInActiveSession,
            onLaunchSafImport = { safImportLauncher.launch(arrayOf("*/*")) },
            onDismiss = { showFileSheet = false }
        )
    }

    if (showSettingsSheet) {
        SettingsSheet(
            prefs = prefs,
            onSelectTheme = vm::updateTheme,
            onFontSizeChange = vm::updateFontSize,
            onCursorStyleChange = vm::updateCursorStyle,
            onShowExtraKeysChange = vm::updateShowExtraKeys,
            onVibrateChange = vm::updateVibrate,
            onKeepScreenOnChange = vm::updateKeepScreenOn,
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showEmulatorSheet) {
        EmulatorStudioSheet(
            chip8 = vm.chip8Emulator,
            tinyVm = vm.tinyVmEngine,
            initialTab = emulatorInitialTab,
            initialAsmSource = emulatorInitialAsm,
            onImportRom = { safRomLauncher.launch(arrayOf("*/*")) },
            onDismiss = { showEmulatorSheet = false }
        )
    }

    if (showCodeStudio) {
        CodeStudioSheet(
            env = vm.env,
            initialFilePath = codeStudioInitialFile,
            onSaveAndRun = vm::runCommandInActiveSession,
            onDismiss = { showCodeStudio = false }
        )
    }

    if (showSystemMonitor) {
        SystemMonitorSheet(
            env = vm.env,
            installedPackagesCount = installedIds.size,
            activeSessionsCount = sessions.size,
            onRunCommand = vm::runCommandInActiveSession,
            onOpenChip8 = {
                emulatorInitialTab = EmulatorTab.CHIP8
                emulatorInitialAsm = null
                showEmulatorSheet = true
            },
            onOpenTinyVm = {
                emulatorInitialTab = EmulatorTab.TINYVM
                emulatorInitialAsm = null
                showEmulatorSheet = true
            },
            onDismiss = { showSystemMonitor = false }
        )
    }

    if (showHelpDialog) {
        ShortcutsHelpDialog(onDismiss = { showHelpDialog = false })
    }

    if (showWebStudio) {
        WebStudioSheet(
            env = vm.env,
            serverSnapshot = webSnapshot,
            initialTab = webStudioInitialTab,
            initialBrowserUrl = webStudioInitialUrl,
            onStartServer = { dir, stack, port, openBrowser -> vm.startWebServer(dir, stack, port, openBrowser) },
            onStopServer = vm::stopWebServer,
            onCreateSite = vm::createNewSite,
            onOpenInCodeStudio = { path ->
                codeStudioInitialFile = path
                showCodeStudio = true
            },
            onOpenExternalBrowser = { url ->
                vm.openUrl(url)
            },
            onDismiss = { showWebStudio = false }
        )
    }

    if (showX11Desktop && primarySession != null) {
        X11DesktopOverlay(
            x11Server = vm.x11Server,
            env = vm.env,
            shellSession = focusedSession ?: primarySession,
            chip8 = vm.chip8Emulator,
            onToggleServer = { enable -> if (enable) vm.startX11Server() else vm.stopX11Server() },
            onLaunchExternalTermuxX11 = vm::launchExternalTermuxX11,
            onGenerateLauncherScript = vm::generateX11LauncherScript,
            onExitDesktop = { showX11Desktop = false }
        )
    }
}

@Composable
private fun QuickPillChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    scheme: TerminalColorScheme,
    active: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = if (active) accent.copy(alpha = 0.22f) else scheme.extraKeysBg,
            shape = RoundedCornerShape(50),
            modifier = Modifier.border(
                width = 1.dp,
                color = if (active) accent.copy(alpha = 0.65f) else scheme.foreground.copy(alpha = 0.10f),
                shape = RoundedCornerShape(50)
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = label,
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 11.sp,
                    color = if (active) accent else scheme.foreground.copy(alpha = 0.92f),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SessionTabStrip(
    sessions: List<ShellSession>,
    activeId: String,
    scheme: TerminalColorScheme,
    onSelect: (String) -> Unit,
    onNew: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(scheme.background)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        sessions.forEach { session ->
            val selected = session.id == activeId
            val name by session.sessionName.collectAsState()
            val running by session.isRunningCommand.collectAsState()
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .clickable { onSelect(session.id) }
                    .testTag("session_tab_${session.id}"),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = if (selected) scheme.cursor.copy(alpha = 0.18f) else scheme.extraKeysBg,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.border(
                        width = 1.dp,
                        color = if (selected) scheme.cursor.copy(alpha = 0.6f) else scheme.foreground.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(50)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (running) scheme.ansiColors[6] else if (selected) scheme.cursor else scheme.foreground.copy(alpha = 0.4f))
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = name,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = if (selected) scheme.cursor else scheme.foreground.copy(alpha = 0.8f),
                            maxLines = 1
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(onClick = onNew)
                .testTag("session_tab_new"),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = scheme.extraKeysBg,
                shape = RoundedCornerShape(50),
                modifier = Modifier.border(1.dp, scheme.foreground.copy(alpha = 0.15f), RoundedCornerShape(50))
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "Nouvelle session",
                        tint = scheme.cursor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TerminalPaneHost(
    session: ShellSession,
    scheme: TerminalColorScheme,
    fontSizeSp: Float,
    cursorStyle: com.example.ui.theme.CursorStyle,
    isFocused: Boolean,
    showFocusBorder: Boolean,
    searchQuery: String,
    searchMatches: List<com.example.core.terminal.SearchMatch>,
    activeSearchMatch: com.example.core.terminal.SearchMatch?,
    onFocused: () -> Unit,
    onCharInput: (Char) -> Unit,
    onSpecialKey: (TerminalKeyEvent) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onOpenContextMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snapshot by session.terminal.snapshot.collectAsState()
    TerminalCanvas(
        snapshot = snapshot,
        scheme = scheme,
        fontSizeSp = fontSizeSp,
        cursorStyle = cursorStyle,
        onResizeGrid = { cols, rows -> session.terminal.resize(cols, rows) },
        onCharInput = onCharInput,
        onSpecialKey = onSpecialKey,
        onFontSizeChange = onFontSizeChange,
        onOpenContextMenu = onOpenContextMenu,
        isFocused = isFocused,
        showFocusBorder = showFocusBorder,
        onFocused = onFocused,
        searchQuery = searchQuery,
        searchMatches = searchMatches,
        activeSearchMatch = activeSearchMatch,
        modifier = modifier
    )
}
