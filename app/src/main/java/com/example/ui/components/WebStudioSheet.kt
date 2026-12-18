package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.fs.TermuxEnvironment
import com.example.core.tools.LocalSiteProject
import com.example.core.tools.WebServerSnapshot
import com.example.core.tools.WebSiteScaffolder
import com.example.core.tools.WebStack
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TermuxAmber
import com.example.ui.theme.TermuxBorder
import com.example.ui.theme.TermuxCyan
import com.example.ui.theme.TermuxEmerald
import com.example.ui.theme.TermuxRed
import com.example.ui.theme.TermuxSurface
import com.example.ui.theme.TermuxSurfaceElevated
import com.example.ui.theme.TermuxTextPrimary
import com.example.ui.theme.TermuxViolet
import java.io.File

enum class WebStudioTab { SERVERS, BROWSER }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebStudioSheet(
    env: TermuxEnvironment,
    serverSnapshot: WebServerSnapshot,
    initialTab: WebStudioTab = WebStudioTab.SERVERS,
    initialBrowserUrl: String? = null,
    onStartServer: (File, WebStack, Int, Boolean) -> Unit,
    onStopServer: () -> Unit,
    onCreateSite: (String, WebStack) -> File,
    onOpenInCodeStudio: (String) -> Unit,
    onOpenExternalBrowser: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var browserUrl by remember(initialBrowserUrl, serverSnapshot.url) {
        mutableStateOf(initialBrowserUrl ?: serverSnapshot.url.ifBlank { "http://127.0.0.1:5173/" })
    }

    LaunchedEffect(initialBrowserUrl) {
        if (!initialBrowserUrl.isNullOrBlank()) {
            browserUrl = initialBrowserUrl
            activeTab = WebStudioTab.BROWSER
        }
    }

    val sites = remember(refreshTick) { WebSiteScaffolder.listSites(env) }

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
                .fillMaxHeight(0.92f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(TermuxViolet.copy(alpha = 0.3f), TermuxCyan.copy(alpha = 0.25f))
                                )
                            )
                            .border(1.dp, TermuxCyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Language,
                            contentDescription = null,
                            tint = TermuxCyan,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Web Studio & Browser",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (serverSnapshot.isRunning) {
                                "${serverSnapshot.stack.shortLabel} actif · :${serverSnapshot.port}"
                            } else {
                                "Python • Node.js • Vite • TypeScript"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (serverSnapshot.isRunning) TermuxEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("web_studio_close")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Fermer Web Studio")
                }
            }

            // Rounded Segmented Tab Switcher
            Surface(
                color = TermuxSurfaceElevated,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, TermuxBorder, RoundedCornerShape(50))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    WebTabPill(
                        label = "Serveurs Locaux",
                        icon = Icons.Default.Terminal,
                        selected = activeTab == WebStudioTab.SERVERS,
                        modifier = Modifier.weight(1f).testTag("web_tab_servers"),
                        onClick = { activeTab = WebStudioTab.SERVERS }
                    )
                    WebTabPill(
                        label = "Navigateur",
                        icon = Icons.Default.Language,
                        selected = activeTab == WebStudioTab.BROWSER,
                        badgeActive = serverSnapshot.isRunning,
                        modifier = Modifier.weight(1f).testTag("web_tab_browser"),
                        onClick = {
                            if (serverSnapshot.isRunning && browserUrl.isBlank()) {
                                browserUrl = serverSnapshot.url
                            }
                            activeTab = WebStudioTab.BROWSER
                        }
                    )
                }
            }

            if (activeTab == WebStudioTab.SERVERS) {
                ServersTabContent(
                    sites = sites,
                    snapshot = serverSnapshot,
                    onStartSite = { site ->
                        onStartServer(site.directory, site.detectedStack, site.detectedStack.defaultPort, false)
                        browserUrl = "http://127.0.0.1:${site.detectedStack.defaultPort}/"
                    },
                    onStartAndPreview = { site ->
                        onStartServer(site.directory, site.detectedStack, site.detectedStack.defaultPort, false)
                        browserUrl = "http://127.0.0.1:${site.detectedStack.defaultPort}/"
                        activeTab = WebStudioTab.BROWSER
                    },
                    onStopServer = onStopServer,
                    onOpenBrowser = { url ->
                        browserUrl = url
                        activeTab = WebStudioTab.BROWSER
                    },
                    onOpenExternal = onOpenExternalBrowser,
                    onEditSite = { site ->
                        val entry = listOf("src/main.ts", "server.js", "app.py", "public/index.html", "index.html")
                            .map { File(site.directory, it) }
                            .firstOrNull { it.exists() }
                        if (entry != null) {
                            onOpenInCodeStudio(entry.absolutePath)
                            onDismiss()
                        }
                    },
                    onOpenCreateDialog = { showCreateDialog = true },
                    modifier = Modifier.weight(1f)
                )
            } else {
                InAppBrowserContent(
                    initialUrl = browserUrl,
                    serverSnapshot = serverSnapshot,
                    onUrlChanged = { browserUrl = it },
                    onOpenExternal = onOpenExternalBrowser,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showCreateDialog) {
        CreateSiteDialog(
            onCreate = { name, stack ->
                val created = onCreateSite(name, stack)
                refreshTick++
                showCreateDialog = false
                onStartServer(created, stack, stack.defaultPort, false)
                browserUrl = "http://127.0.0.1:${stack.defaultPort}/"
                activeTab = WebStudioTab.BROWSER
            },
            onDismiss = { showCreateDialog = false }
        )
    }
}

@Composable
private fun WebTabPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    badgeActive: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = if (selected) TermuxEmerald.copy(alpha = 0.2f) else Color.Transparent
    val fg = if (selected) TermuxEmerald else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) TermuxEmerald.copy(alpha = 0.45f) else Color.Transparent,
                shape = RoundedCornerShape(50)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 13.sp,
                color = fg,
                maxLines = 1
            )
            if (badgeActive) {
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(TermuxEmerald)
                )
            }
        }
    }
}

@Composable
private fun ServersTabContent(
    sites: List<LocalSiteProject>,
    snapshot: WebServerSnapshot,
    onStartSite: (LocalSiteProject) -> Unit,
    onStartAndPreview: (LocalSiteProject) -> Unit,
    onStopServer: () -> Unit,
    onOpenBrowser: (String) -> Unit,
    onOpenExternal: (String) -> Unit,
    onEditSite: (LocalSiteProject) -> Unit,
    onOpenCreateDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Active Server Status Hero Card
        item {
            Surface(
                color = TermuxSurfaceElevated,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (snapshot.isRunning) TermuxEmerald.copy(alpha = 0.55f) else TermuxBorder,
                        RoundedCornerShape(22.dp)
                    )
            ) {
                Column(
                    modifier = Modifier
                        .background(
                            if (snapshot.isRunning) {
                                Brush.linearGradient(
                                    listOf(TermuxEmerald.copy(alpha = 0.14f), Color.Transparent)
                                )
                            } else {
                                Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                            }
                        )
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (snapshot.isRunning) TermuxEmerald else Color.Gray)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (snapshot.isRunning) "Serveur en ligne" else "Aucun serveur actif",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                        if (snapshot.isRunning) {
                            Surface(
                                color = Color(snapshot.stack.badgeColorHex).copy(alpha = 0.2f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = snapshot.stack.shortLabel,
                                    color = Color(snapshot.stack.badgeColorHex),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (snapshot.isRunning) {
                        Text(
                            text = "${snapshot.projectName} · ${snapshot.url}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            color = TermuxCyan
                        )
                        Text(
                            text = "${snapshot.requestCount} requêtes HTTP servies",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onOpenBrowser(snapshot.url) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).testTag("web_open_inapp_btn")
                            ) {
                                Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Aperçu")
                            }
                            OutlinedButton(
                                onClick = { onOpenExternal(snapshot.url) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.testTag("web_open_ext_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Navigateur externe", modifier = Modifier.size(16.dp))
                            }
                            OutlinedButton(
                                onClick = onStopServer,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = TermuxRed),
                                modifier = Modifier.testTag("web_stop_btn")
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = "Arrêter", modifier = Modifier.size(16.dp))
                            }
                        }
                    } else {
                        Text(
                            text = "Choisissez un projet ci-dessous pour démarrer un serveur local et l'ouvrir instantanément dans le navigateur intégré.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    snapshot.lastError?.let { err ->
                        Text(err, color = TermuxRed, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Projects Section Header + New Site Button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Mes Sites Locaux (~/sites)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Button(
                    onClick = onOpenCreateDialog,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.testTag("web_create_site_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Nouveau site")
                }
            }
        }

        // Project Cards
        items(sites, key = { it.directory.absolutePath }) { site ->
            val isThisRunning = snapshot.isRunning && snapshot.projectDir == site.directory.absolutePath
            val accent = Color(site.detectedStack.badgeColorHex)
            Surface(
                color = TermuxSurfaceElevated,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (isThisRunning) accent.copy(alpha = 0.7f) else TermuxBorder,
                        RoundedCornerShape(20.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = site.name,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    color = accent.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = site.detectedStack.shortLabel,
                                        color = accent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${site.fileCount} fichiers · Port :${site.detectedStack.defaultPort}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { onEditSite(site) },
                            modifier = Modifier.testTag("web_edit_${site.name}")
                        ) {
                            Icon(Icons.Default.Code, contentDescription = "Éditer le code", tint = TermuxCyan)
                        }
                    }
                    Text(
                        text = site.detectedStack.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onStartAndPreview(site) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isThisRunning) TermuxEmerald else accent,
                                contentColor = Color(0xFF071018)
                            ),
                            modifier = Modifier.weight(1f).testTag("web_launch_${site.name}")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isThisRunning) "Ouvrir l'aperçu" else "Lancer & Ouvrir", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onStartSite(site) },
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Serveur seul")
                        }
                    }
                }
            }
        }

        // Live Request Log Console
        if (snapshot.logs.isNotEmpty()) {
            item {
                Surface(
                    color = Color(0xFF070B10),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TermuxBorder, RoundedCornerShape(18.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Journal HTTP en direct",
                            style = MaterialTheme.typography.labelSmall,
                            color = TermuxCyan,
                            fontWeight = FontWeight.Bold
                        )
                        snapshot.logs.takeLast(10).forEach { line ->
                            Text(
                                text = line,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = if (line.contains("→ 40")) TermuxRed else Color(0xFFCBD5E1),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(10.dp)) }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun InAppBrowserContent(
    initialUrl: String,
    serverSnapshot: WebServerSnapshot,
    onUrlChanged: (String) -> Unit,
    onOpenExternal: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var addressInput by remember(initialUrl) { mutableStateOf(initialUrl) }
    var activeUrl by remember(initialUrl) { mutableStateOf(initialUrl) }
    var loadProgress by remember { mutableIntStateOf(100) }
    var desktopMode by remember { mutableStateOf(false) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(initialUrl) {
        if (initialUrl.isNotBlank() && initialUrl != activeUrl) {
            activeUrl = initialUrl
            addressInput = initialUrl
            webViewRef?.loadUrl(initialUrl)
        }
    }

    fun normalizeAndLoad(raw: String) {
        val trimmed = raw.trim()
        val url = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("localhost") || trimmed.startsWith("127.0.0.1") -> "http://$trimmed"
            trimmed.isEmpty() -> serverSnapshot.url.ifBlank { "http://127.0.0.1:5173/" }
            else -> "http://$trimmed"
        }
        addressInput = url
        activeUrl = url
        onUrlChanged(url)
        webViewRef?.loadUrl(url)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Rounded Browser Toolbar
        Surface(
            color = TermuxSurfaceElevated,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, TermuxBorder, RoundedCornerShape(18.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { webViewRef?.goBack() }, enabled = canGoBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Précédent", modifier = Modifier.size(18.dp))
                }
                BasicTextField(
                    value = addressInput,
                    onValueChange = { addressInput = it },
                    singleLine = true,
                    cursorBrush = SolidColor(TermuxEmerald),
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        color = TermuxTextPrimary
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { normalizeAndLoad(addressInput) }),
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF0A0F16))
                                .padding(horizontal = 10.dp, vertical = 9.dp)
                        ) {
                            if (addressInput.isEmpty()) {
                                Text("http://127.0.0.1:5173/", fontFamily = JetBrainsMonoFamily, fontSize = 12.sp, color = Color.Gray)
                            }
                            inner()
                        }
                    },
                    modifier = Modifier.weight(1f).testTag("browser_url_input")
                )
                IconButton(onClick = { webViewRef?.reload() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Actualiser", tint = TermuxEmerald, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = {
                    desktopMode = !desktopMode
                    webViewRef?.settings?.apply {
                        useWideViewPort = desktopMode
                        loadWithOverviewMode = desktopMode
                        userAgentString = if (desktopMode) {
                            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/126.0.0.0 Safari/537.36"
                        } else {
                            null
                        }
                    }
                    webViewRef?.reload()
                }) {
                    Icon(
                        if (desktopMode) Icons.Default.Computer else Icons.Default.Smartphone,
                        contentDescription = "Mode Mobile / Bureau",
                        tint = if (desktopMode) TermuxCyan else TermuxTextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = { onOpenExternal(activeUrl) }) {
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Ouvrir dans le navigateur externe",
                        tint = TermuxAmber,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        AnimatedVisibility(visible = loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                color = TermuxEmerald,
                trackColor = TermuxSurfaceElevated,
                modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(50))
            )
        }

        // Rounded WebView Container
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF080D14),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .border(1.dp, TermuxBorder, RoundedCornerShape(22.dp))
                .clip(RoundedCornerShape(22.dp))
        ) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        setBackgroundColor(android.graphics.Color.parseColor("#080D14"))
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (!url.isNullOrBlank()) {
                                    addressInput = url
                                    activeUrl = url
                                }
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                loadProgress = 100
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                            }

                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val u = request?.url?.toString() ?: return false
                                return if (u.startsWith("http://127.0.0.1") || u.startsWith("http://localhost")) {
                                    false
                                } else {
                                    onOpenExternal(u)
                                    true
                                }
                            }
                        }
                        webViewRef = this
                        loadUrl(activeUrl)
                    }
                },
                modifier = Modifier.fillMaxSize().testTag("web_inapp_webview")
            )
        }

        if (canGoForward) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { webViewRef?.goForward() }) {
                    Text("Avancer")
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun CreateSiteDialog(
    onCreate: (String, WebStack) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("mon-app-web") }
    var selectedStack by remember { mutableStateOf(WebStack.VITE_TS) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = TermuxSurface,
        title = { Text("Créer un nouveau site local") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    label = { Text("Nom du dossier (~/sites/...)") },
                    modifier = Modifier.fillMaxWidth().testTag("create_site_name_input")
                )
                Text("Technologie", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WebStack.entries.forEach { stack ->
                        FilterChip(
                            selected = selectedStack == stack,
                            onClick = { selectedStack = stack },
                            shape = RoundedCornerShape(50),
                            label = { Text(stack.shortLabel) }
                        )
                    }
                }
                Text(
                    text = selectedStack.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, selectedStack) },
                shape = RoundedCornerShape(50),
                modifier = Modifier.testTag("create_site_confirm_btn")
            ) { Text("Créer & Lancer") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}
