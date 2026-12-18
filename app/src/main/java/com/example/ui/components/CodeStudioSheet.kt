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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.fs.TermuxEnvironment
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TermuxAmber
import com.example.ui.theme.TermuxBorder
import com.example.ui.theme.TermuxCyan
import com.example.ui.theme.TermuxEmerald
import com.example.ui.theme.TermuxObsidian
import com.example.ui.theme.TermuxSurface
import com.example.ui.theme.TermuxSurfaceElevated
import com.example.ui.theme.TermuxTextMuted
import com.example.ui.theme.TermuxTextPrimary
import java.io.File

private val codeKeywords = setOf(
    "int", "float", "double", "char", "void", "bool", "auto", "const", "return", "if", "else",
    "for", "while", "switch", "case", "break", "continue", "class", "struct", "namespace",
    "using", "include", "def", "import", "from", "print", "elif", "try", "except", "with",
    "MOV", "ADD", "SUB", "MUL", "DIV", "CMP", "JMP", "JEQ", "JNE", "JLE", "JLT", "JGT", "JGE",
    "CALL", "RET", "PUSH", "POP", "LOAD", "STORE", "PRINT", "PRINTC", "HALT", "SELECT", "FROM",
    "WHERE", "CREATE", "TABLE", "INSERT", "INTO", "VALUES", "echo", "export", "function"
)

private class CodeHighlightTransformation(private val extension: String) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val highlighted = buildAnnotatedString {
            append(raw)
            // Comments
            val commentRegex = if (extension == "py" || extension == "sh") Regex("#.*")
            else if (extension == "asm") Regex("(;|//).*")
            else Regex("//.*")
            commentRegex.findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = Color(0xFF6E7681)), m.range.first, m.range.last + 1)
            }
            // Strings
            Regex("\"([^\"\\\\]|\\\\.)*\"|'([^'\\\\]|\\\\.)*'").findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = Color(0xFFA5D6FF)), m.range.first, m.range.last + 1)
            }
            // Numbers
            Regex("\\b\\d+(\\.\\d+)?\\b").findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = TermuxAmber), m.range.first, m.range.last + 1)
            }
            // Keywords
            Regex("\\b[A-Za-z_][A-Za-z0-9_]*\\b").findAll(raw).forEach { m ->
                if (m.value in codeKeywords) {
                    addStyle(
                        SpanStyle(color = TermuxEmerald, fontWeight = FontWeight.SemiBold),
                        m.range.first,
                        m.range.last + 1
                    )
                }
            }
            // Preprocessor / headers
            Regex("^\\s*#\\w+").findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = TermuxCyan), m.range.first, m.range.last + 1)
            }
        }
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}

private fun starterTemplateFor(ext: String): String = when (ext) {
    "cpp" -> """
        #include <iostream>
        using namespace std;

        int main() {
            cout << "Hello from Code Studio!" << endl;
            return 0;
        }
    """.trimIndent() + "\n"
    "py" -> """
        def greet(name):
            return f"Bonjour {name} depuis Code Studio !"

        print(greet("TermPlus"))
    """.trimIndent() + "\n"
    "asm" -> """
        ; Programme TinyVM
        MOV R0, 21
        MOV R1, 2
        MUL R0, R1
        PRINTC "Reponse = "
        PRINT R0
        PRINTC "\n"
        HALT
    """.trimIndent() + "\n"
    "sh" -> """
        #!/bin/sh
        echo "Execution script TermPlus"
        uname -a
    """.trimIndent() + "\n"
    "sql" -> "CREATE TABLE notes (id INTEGER, title TEXT);\nINSERT INTO notes VALUES (1, 'TermPlus Pro');\nSELECT * FROM notes;\n"
    "html" -> "<!DOCTYPE html>\n<html>\n<body style='background:#0b0e11;color:#00e676;font-family:monospace'>\n<h1>TermPlus Web</h1>\n</body>\n</html>\n"
    else -> ""
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CodeStudioSheet(
    env: TermuxEnvironment,
    initialFilePath: String?,
    onSaveAndRun: (command: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val availableFiles = remember(env.homeDir.absolutePath) {
        val examples = File(env.homeDir, "examples").listFiles()?.filter { it.isFile }.orEmpty()
        val homeFiles = env.homeDir.listFiles()?.filter { it.isFile && !it.name.endsWith(".ch8") }.orEmpty()
        (examples + homeFiles).distinctBy { it.absolutePath }.sortedBy { it.name }
    }

    var currentFile by remember(initialFilePath) {
        val found = initialFilePath?.let { File(it) }?.takeIf { it.exists() && it.isFile }
        mutableStateOf(found ?: availableFiles.firstOrNull() ?: File(env.homeDir, "examples/hello.cpp"))
    }
    var editorValue by remember(currentFile.absolutePath) {
        val content = if (currentFile.exists()) currentFile.readText() else starterTemplateFor(currentFile.extension)
        mutableStateOf(TextFieldValue(content, TextRange(content.length)))
    }
    var statusText by remember { mutableStateOf<String?>(null) }
    var showNewDialog by remember { mutableStateOf(false) }
    var newFileName by remember { mutableStateOf("script.py") }

    val ext = currentFile.extension.lowercase()
    val highlighter = remember(ext) { CodeHighlightTransformation(ext) }
    val lineCount = remember(editorValue.text) { editorValue.text.count { it == '\n' } + 1 }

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
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Code, contentDescription = null, tint = TermuxCyan, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Code Studio IDE", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = env.toDisplayPath(currentFile),
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = TermuxTextMuted
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showNewDialog = true },
                        modifier = Modifier.testTag("ide_new_file_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Nouveau fichier", tint = TermuxEmerald)
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("ide_close_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Fermer Code Studio")
                    }
                }
            }

            // Quick File Switcher Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                availableFiles.forEach { file ->
                    FilterChip(
                        selected = file.absolutePath == currentFile.absolutePath,
                        onClick = {
                            currentFile = file
                            statusText = null
                        },
                        label = { Text(file.name, fontFamily = JetBrainsMonoFamily, fontSize = 11.sp) }
                    )
                }
            }

            // Line-numbered syntax-highlighted code editor
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(270.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(TermuxObsidian)
                    .border(1.dp, TermuxBorder, RoundedCornerShape(10.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp)
            ) {
                val numbers = remember(lineCount) { (1..lineCount).joinToString("\n") }
                Text(
                    text = numbers,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = TermuxTextMuted.copy(alpha = 0.65f),
                    modifier = Modifier.padding(end = 10.dp)
                )
                Box(modifier = Modifier.weight(1f)) {
                    BasicTextField(
                        value = editorValue,
                        onValueChange = {
                            editorValue = it
                            statusText = null
                        },
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = TermuxTextPrimary
                        ),
                        cursorBrush = SolidColor(TermuxEmerald),
                        visualTransformation = highlighter,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ide_editor_input")
                    )
                }
            }

            // Coding Symbol Insert Row
            val symbols = remember { listOf("    ", "{", "}", "(", ")", "[", "]", ";", "#", "//", "->", "==", ":") }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                symbols.forEach { sym ->
                    val label = if (sym == "    ") "TAB" else sym
                    Surface(
                        color = TermuxSurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .border(1.dp, TermuxBorder, RoundedCornerShape(8.dp))
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                val text = editorValue.text
                                val start = editorValue.selection.start.coerceIn(0, text.length)
                                val end = editorValue.selection.end.coerceIn(0, text.length)
                                val updated = text.replaceRange(start, end, sym)
                                val nextCursor = start + sym.length
                                editorValue = TextFieldValue(updated, TextRange(nextCursor))
                            }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, fontFamily = JetBrainsMonoFamily, fontSize = 12.sp, color = TermuxCyan)
                        }
                    }
                }
            }

            statusText?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = TermuxEmerald)
            }

            // Save & Run Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        currentFile.parentFile?.mkdirs()
                        currentFile.writeText(editorValue.text)
                        statusText = "Enregistré dans ${env.toDisplayPath(currentFile)}"
                    },
                    modifier = Modifier.weight(1f).testTag("ide_save_btn")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sauvegarder")
                }
                Button(
                    onClick = {
                        currentFile.parentFile?.mkdirs()
                        currentFile.writeText(editorValue.text)
                        val rel = env.toDisplayPath(currentFile)
                        val cmd = when (currentFile.extension.lowercase()) {
                            "cpp", "cc", "c" -> "pkg install clang && g++ \"$rel\" -o ~/ide_out && ~/ide_out"
                            "py" -> "pkg install python && python3 \"$rel\""
                            "asm" -> "emu \"$rel\""
                            "sh" -> "sh \"$rel\""
                            "html" -> "http-server 8080"
                            else -> "cat \"$rel\""
                        }
                        onSaveAndRun(cmd)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TermuxEmerald, contentColor = TermuxObsidian),
                    modifier = Modifier.weight(1f).testTag("ide_run_btn")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Exécuter", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showNewDialog) {
        AlertDialog(
            onDismissRequest = { showNewDialog = false },
            title = { Text("Nouveau fichier") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newFileName,
                        onValueChange = { newFileName = it },
                        singleLine = true,
                        label = { Text("Nom (ex: app.cpp, test.py, cpu.asm)") }
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("app.cpp", "script.py", "prog.asm", "run.sh", "page.html").forEach { preset ->
                            FilterChip(
                                selected = newFileName == preset,
                                onClick = { newFileName = preset },
                                label = { Text(preset, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val safeName = newFileName.trim().substringAfterLast('/').ifBlank { "note.txt" }
                    val target = File(env.homeDir, "examples/$safeName")
                    target.parentFile?.mkdirs()
                    if (!target.exists()) target.writeText(starterTemplateFor(target.extension.lowercase()))
                    currentFile = target
                    showNewDialog = false
                }) { Text("Créer") }
            },
            dismissButton = {
                TextButton(onClick = { showNewDialog = false }) { Text("Annuler") }
            }
        )
    }
}
