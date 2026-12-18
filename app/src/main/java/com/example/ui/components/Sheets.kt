package com.example.ui.components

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.fs.TermuxEnvironment
import com.example.core.packages.TermuxPackage
import com.example.data.TerminalPreferences
import com.example.ui.theme.CursorStyle
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TerminalSchemes
import com.example.ui.theme.TermuxBorder
import com.example.ui.theme.TermuxCyan
import com.example.ui.theme.TermuxEmerald
import com.example.ui.theme.TermuxRed
import com.example.ui.theme.TermuxSurface
import com.example.ui.theme.TermuxSurfaceElevated
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

private enum class PkgTab { INSTALLED, CATALOG }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackageManagerSheet(
    catalog: List<TermuxPackage>,
    installedIds: Set<String>,
    installingIds: Set<String>,
    onInstall: (TermuxPackage) -> Unit,
    onRemove: (TermuxPackage) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by remember { mutableStateOf(PkgTab.INSTALLED) }
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Tous") }
    var confirmRemovePkg by remember { mutableStateOf<TermuxPackage?>(null) }

    val installedPackages = remember(catalog, installedIds) {
        catalog.filter { it.id in installedIds }.sortedWith(compareBy<TermuxPackage> { !it.essential }.thenBy { it.id })
    }
    val totalInstalledMb = remember(installedPackages) {
        installedPackages.sumOf { it.sizeKb } / 1024.0
    }
    val removableCount = remember(installedPackages) {
        installedPackages.count { !it.essential }
    }

    val categories = remember(catalog) {
        listOf("Tous") + catalog.map { it.category }.distinct()
    }
    val filtered = remember(catalog, installedPackages, activeTab, query, selectedCategory) {
        val source = if (activeTab == PkgTab.INSTALLED) installedPackages else catalog
        source.filter { pkg ->
            val catOk = activeTab == PkgTab.INSTALLED || selectedCategory == "Tous" || pkg.category == selectedCategory
            val q = query.trim().lowercase()
            val qOk = q.isEmpty() || pkg.id.contains(q) || pkg.description.lowercase().contains(q) ||
                pkg.binaries.any { it.contains(q) } || pkg.category.lowercase().contains(q)
            catOk && qOk
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = TermuxSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.90f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(TermuxEmerald.copy(alpha = 0.16f))
                        .border(1.dp, TermuxEmerald.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Inventory2, contentDescription = null, tint = TermuxEmerald, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Paquets TermPlus (pkg)", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "${installedIds.size} installés sur ${catalog.size} disponibles",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Rounded Pill Tab Switcher
            Surface(
                color = TermuxSurfaceElevated,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, TermuxBorder, RoundedCornerShape(50))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PkgTabPill(
                        label = "Installés (${installedPackages.size})",
                        selected = activeTab == PkgTab.INSTALLED,
                        modifier = Modifier.weight(1f).testTag("pkg_tab_installed"),
                        onClick = { activeTab = PkgTab.INSTALLED }
                    )
                    PkgTabPill(
                        label = "Catalogue (${catalog.size})",
                        selected = activeTab == PkgTab.CATALOG,
                        modifier = Modifier.weight(1f).testTag("pkg_tab_catalog"),
                        onClick = { activeTab = PkgTab.CATALOG }
                    )
                }
            }

            // Summary Card on Installed Tab
            if (activeTab == PkgTab.INSTALLED) {
                Surface(
                    color = TermuxSurfaceElevated,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TermuxEmerald.copy(alpha = 0.28f), RoundedCornerShape(20.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(listOf(TermuxEmerald.copy(alpha = 0.12f), Color.Transparent))
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Espace utilisé", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = String.format(Locale.US, "%.1f Mo", totalInstalledMb),
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                color = TermuxEmerald,
                                fontSize = 18.sp
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Essentiels", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${installedPackages.size - removableCount}",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Supprimables", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "$removableCount",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                color = TermuxCyan,
                                fontSize = 18.sp
                            )
                        }
                    }
                }
            }

            // Search bar
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                shape = RoundedCornerShape(16.dp),
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = {
                    Text(if (activeTab == PkgTab.INSTALLED) "Filtrer les paquets installés..." else "Rechercher vite, typescript, python, clang...")
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("pkg_search_input")
            )

            // Category Filter Chips (Catalog Tab)
            if (activeTab == PkgTab.CATALOG) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            shape = RoundedCornerShape(50),
                            label = { Text(cat) }
                        )
                    }
                }
            }

            // Package List
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (filtered.isEmpty()) {
                    item {
                        Surface(
                            color = TermuxSurfaceElevated,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                        ) {
                            Text(
                                text = "Aucun paquet trouvé pour \"$query\".",
                                modifier = Modifier.padding(18.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                items(filtered, key = { it.id }) { pkg ->
                    val isInstalled = pkg.id in installedIds
                    val isBusy = pkg.id in installingIds
                    Surface(
                        color = TermuxSurfaceElevated,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (isInstalled) TermuxEmerald.copy(alpha = 0.25f) else TermuxBorder,
                                RoundedCornerShape(20.dp)
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = pkg.id,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isInstalled) TermuxEmerald else MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        color = Color(0xFF0A1018),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = "v${pkg.version}",
                                            fontFamily = JetBrainsMonoFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "${pkg.sizeKb} kB",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = pkg.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = "${pkg.category} · ${pkg.binaries.take(4).joinToString(", ")}",
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TermuxCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            when {
                                isBusy -> CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.dp)
                                isInstalled && pkg.essential -> Surface(
                                    color = TermuxEmerald.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Lock, contentDescription = "Système", tint = TermuxEmerald, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Système", color = TermuxEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                isInstalled -> OutlinedButton(
                                    onClick = { confirmRemovePkg = pkg },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TermuxRed),
                                    modifier = Modifier.testTag("pkg_remove_${pkg.id}")
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Supprimer ${pkg.id}", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Suppr.")
                                }
                                else -> Button(
                                    onClick = { onInstall(pkg) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.testTag("pkg_install_${pkg.id}")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = "Installer", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Installer")
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }

    confirmRemovePkg?.let { pkg ->
        AlertDialog(
            onDismissRequest = { confirmRemovePkg = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = TermuxSurface,
            title = { Text("Supprimer ${pkg.id} ?") },
            text = {
                Text(
                    "Les binaires (${pkg.binaries.joinToString(", ")}) seront retirés de \$PREFIX/bin et ${pkg.sizeKb} kB seront libérés.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRemove(pkg)
                        confirmRemovePkg = null
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = TermuxRed, contentColor = Color(0xFF1F0606)),
                    modifier = Modifier.testTag("pkg_confirm_remove_btn")
                ) { Text("Supprimer", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemovePkg = null }) { Text("Annuler") }
            }
        )
    }
}

@Composable
private fun PkgTabPill(
    label: String,
    selected: Boolean,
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
        Text(
            text = label,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 13.sp,
            color = fg,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileManagerSheet(
    env: TermuxEnvironment,
    onRunInTerminal: (String) -> Unit,
    onLaunchSafImport: () -> Unit,
    onDismiss: () -> Unit
) {
    var currentDir by remember { mutableStateOf(env.homeDir) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var newFileName by remember { mutableStateOf("main.cpp") }

    val entries = remember(currentDir, refreshTick) {
        currentDir.listFiles()
            ?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
            .orEmpty()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = TermuxSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (currentDir.canonicalPath != env.homeDir.canonicalPath && currentDir.parentFile != null) {
                        IconButton(onClick = { currentDir = currentDir.parentFile!! }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Dossier parent")
                        }
                    }
                    Column {
                        Text("Explorateur de fichiers", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            env.toDisplayPath(currentDir),
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = TermuxCyan
                        )
                    }
                }
                Row {
                    IconButton(onClick = onLaunchSafImport, modifier = Modifier.testTag("file_import_saf")) {
                        Icon(Icons.Default.UploadFile, contentDescription = "Importer depuis Android", tint = TermuxCyan)
                    }
                    IconButton(onClick = { showNewFileDialog = true }, modifier = Modifier.testTag("file_new_btn")) {
                        Icon(Icons.Default.Add, contentDescription = "Nouveau fichier", tint = TermuxEmerald)
                    }
                }
            }
            HorizontalDivider(color = TermuxBorder, modifier = Modifier.padding(vertical = 8.dp))
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(entries, key = { it.absolutePath }) { f ->
                    Surface(
                        color = TermuxSurfaceElevated,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, TermuxBorder, RoundedCornerShape(16.dp))
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                if (f.isDirectory) currentDir = f
                                else {
                                    onRunInTerminal("nano ${f.absolutePath}")
                                    onDismiss()
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (f.isDirectory) Icons.Default.Folder else Icons.Default.Description,
                                contentDescription = null,
                                tint = if (f.isDirectory) TermuxCyan else TermuxEmerald
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(f.name, fontFamily = JetBrainsMonoFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (f.isFile) {
                                    Text("${f.length()} octets", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (f.isFile && (f.name.endsWith(".cpp") || f.name.endsWith(".py") || f.name.endsWith(".sh") || f.name.endsWith(".ts"))) {
                                IconButton(onClick = {
                                    val cmd = when {
                                        f.name.endsWith(".cpp") -> "pkg install clang && g++ \"${f.absolutePath}\" -o \"${currentDir.absolutePath}/app\" && \"${currentDir.absolutePath}/app\""
                                        f.name.endsWith(".py") -> "pkg install python && python3 \"${f.absolutePath}\""
                                        f.name.endsWith(".ts") -> "tsc \"${f.absolutePath}\""
                                        else -> "bash \"${f.absolutePath}\""
                                    }
                                    onRunInTerminal(cmd)
                                    onDismiss()
                                }) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Exécuter", tint = TermuxEmerald)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showNewFileDialog) {
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = TermuxSurface,
            title = { Text("Créer un fichier") },
            text = {
                OutlinedTextField(
                    value = newFileName,
                    onValueChange = { newFileName = it },
                    shape = RoundedCornerShape(16.dp),
                    label = { Text("Nom (ex: test.cpp, script.py, app.ts)") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val created = File(currentDir, newFileName.trim().ifEmpty { "note.txt" })
                    val template = when {
                        created.name.endsWith(".cpp") -> "#include <iostream>\nusing namespace std;\n\nint main() {\n    cout << \"Hello C++!\" << endl;\n    return 0;\n}\n"
                        created.name.endsWith(".py") -> "print('Hello Python!')\n"
                        created.name.endsWith(".ts") -> "const msg: string = 'Hello TypeScript!';\nconsole.log(msg);\n"
                        else -> ""
                    }
                    created.writeText(template)
                    showNewFileDialog = false
                    refreshTick++
                    onRunInTerminal("nano \"${created.absolutePath}\"")
                    onDismiss()
                }) { Text("Créer & éditer") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) { Text("Annuler") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    prefs: TerminalPreferences,
    onSelectTheme: (String) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onCursorStyleChange: (CursorStyle) -> Unit,
    onShowExtraKeysChange: (Boolean) -> Unit,
    onVibrateChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = TermuxSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Apparence & Terminal", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

            Text("Thème de couleurs", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TerminalSchemes.all.forEach { scheme ->
                    val selected = prefs.themeId == scheme.id
                    Surface(
                        color = scheme.background,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) TermuxEmerald else TermuxBorder,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectTheme(scheme.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(scheme.cursor)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(scheme.name, color = scheme.foreground, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            Surface(
                color = TermuxSurfaceElevated,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, TermuxBorder, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Taille de police : ${prefs.fontSizeSp.roundToInt()} sp", style = MaterialTheme.typography.titleSmall)
                    Slider(
                        value = prefs.fontSizeSp,
                        onValueChange = onFontSizeChange,
                        valueRange = 10f..22f
                    )
                    Text("Style du curseur", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CursorStyle.entries.forEach { style ->
                            FilterChip(
                                selected = prefs.cursorStyle == style,
                                onClick = { onCursorStyleChange(style) },
                                shape = RoundedCornerShape(50),
                                label = { Text(style.label) }
                            )
                        }
                    }
                }
            }

            Surface(
                color = TermuxSurfaceElevated,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, TermuxBorder, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    SettingToggleRow("Afficher la barre Extra Keys", prefs.showExtraKeys, onShowExtraKeysChange)
                    SettingToggleRow("Retour haptique sur les touches", prefs.vibrateOnKey, onVibrateChange)
                    SettingToggleRow("Garder l'écran allumé", prefs.keepScreenOn, onKeepScreenOnChange)
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun SettingToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun ShortcutsHelpDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = TermuxSurface,
        title = { Text("Aide & Raccourcis TermPlus") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Web & Browser :", fontWeight = FontWeight.Bold, color = TermuxCyan)
                Text("web | vite | npm run dev | tsc app.ts | browser", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(4.dp))
                Text("Paquets :", fontWeight = FontWeight.Bold, color = TermuxEmerald)
                Text("pkg search <mot>  |  pkg install vite typescript python", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(4.dp))
                Text("C++20 / Python :", fontWeight = FontWeight.Bold, color = TermuxCyan)
                Text("g++ ~/examples/hello.cpp -o hello && ./hello\npython3 -m http.server 8000", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(4.dp))
                Text("Raccourcis clavier :", fontWeight = FontWeight.Bold)
                Text("• CTRL + C : Interrompre\n• CTRL + L : Effacer\n• TAB : Auto-complétion\n• Pincer l'écran : Zoomer", style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, shape = RoundedCornerShape(50)) { Text("Fermer") }
        }
    )
}
