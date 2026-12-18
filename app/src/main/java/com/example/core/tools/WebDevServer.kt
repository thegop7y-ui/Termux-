package com.example.core.tools

import com.example.core.fs.TermuxEnvironment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

enum class WebStack(
    val id: String,
    val label: String,
    val shortLabel: String,
    val defaultPort: Int,
    val badgeColorHex: Long,
    val description: String
) {
    VITE_TS(
        id = "vite-ts",
        label = "Vite + TypeScript",
        shortLabel = "Vite TS",
        defaultPort = 5173,
        badgeColorHex = 0xFF8B5CF6,
        description = "Transpilation TS/TSX à la volée & rechargement à chaud (HMR)."
    ),
    NODE(
        id = "node",
        label = "Node.js HTTP",
        shortLabel = "Node.js",
        defaultPort = 3000,
        badgeColorHex = 0xFF22C55E,
        description = "Serveur Node.js v20 avec routes API /api/status et fichiers statiques."
    ),
    PYTHON(
        id = "python",
        label = "Python http.server",
        shortLabel = "Python",
        defaultPort = 8000,
        badgeColorHex = 0xFF38BDF8,
        description = "Serveur HTTP Python 3.12 avec index automatique des dossiers."
    ),
    STATIC(
        id = "html",
        label = "HTML / CSS / JS",
        shortLabel = "Statique",
        defaultPort = 8080,
        badgeColorHex = 0xFFF59E0B,
        description = "Aperçu rapide de pages web statiques locales."
    )
}

data class WebServerSnapshot(
    val isRunning: Boolean = false,
    val stack: WebStack = WebStack.VITE_TS,
    val projectName: String = "vite-ts-site",
    val projectDir: String = "",
    val port: Int = 5173,
    val url: String = "",
    val requestCount: Int = 0,
    val startedAtMs: Long = 0L,
    val logs: List<String> = emptyList(),
    val lastError: String? = null
)

data class LocalSiteProject(
    val name: String,
    val directory: File,
    val detectedStack: WebStack,
    val fileCount: Int,
    val lastModifiedMs: Long
)

/**
 * Pure-Kotlin TypeScript / TSX transpiler that strips static types so browsers
 * can execute `.ts` and `.tsx` ES modules directly inside TermPlus WebView.
 */
object TypeScriptTranspiler {

    private val simpleTypeNames = listOf(
        "string", "number", "boolean", "any", "unknown", "void", "never", "null",
        "undefined", "object", "symbol", "bigint", "HTMLElement", "HTMLInputElement",
        "HTMLButtonElement", "HTMLDivElement", "HTMLCanvasElement", "Element", "Node",
        "Event", "MouseEvent", "KeyboardEvent", "SubmitEvent", "Error", "RegExp", "Date"
    )

    fun transpile(tsCode: String, isTsx: Boolean = false): String {
        val protectedStrings = mutableListOf<String>()
        // Mask string literals, template literals, and comments before type stripping
        val masked = maskStringsAndComments(tsCode, protectedStrings)

        var code = masked
        // Remove multi-line interface blocks (supports simple nested braces)
        code = stripKeywordBlocks(code, listOf("export interface ", "interface "))
        // Remove `type Foo = ...;` aliases
        code = code.replace(Regex("""(?m)^\s*(?:export\s+)?type\s+[A-Za-z_$][\w$]*(?:<[^>\n]+>)?\s*=[\s\S]*?;\s*$"""), "")
        // Remove `export type { ... };` and `import type ...;`
        code = code.replace(Regex("""(?m)^\s*import\s+type\s+[^;\n]+;?\s*$"""), "")
        code = code.replace(Regex("""(?m)^\s*export\s+type\s*\{[^}]*\}(?:\s+from\s+__STR_\d+__)?\s*;?\s*$"""), "")
        // Remove `declare ...;` statements
        code = code.replace(Regex("""(?m)^\s*declare\s+[^;\n]+;\s*$"""), "")
        // Remove generic type parameters on functions: `function foo<T, U>(...)`
        code = code.replace(Regex("""(function\s+[A-Za-z_$][\w$]*)\s*<[^>()\n]+>\s*\("""), "$1(")
        // Remove `implements Foo, Bar` on classes
        code = code.replace(Regex("""(\bclass\s+[A-Za-z_$][\w$]*[^{]*?)\s+implements\s+[^{]+(\{)"""), "$1 $2")
        // Remove visibility/readonly modifiers inside classes
        code = code.replace(Regex("""(?m)^(\s*)(?:public|private|protected|readonly)\s+"""), "$1")
        // Strip parameter type annotations inside function signatures & arrow functions
        code = stripParameterTypes(code)
        // Strip variable declaration type annotations: `const x: string = ...` / `let n: number[] = ...`
        code = code.replace(
            Regex("""\b(const|let|var)\s+([A-Za-z_$][\w$]*)\s*:\s*[^=;\n]*?[^\s=;\n](?=\s*[=;])"""),
            "$1 $2"
        )
        // Strip function return type annotations: `): SomeType {` or `): Promise<void> =>`
        code = code.replace(
            Regex("""\)\s*:\s*[A-Za-z_$][\w$<>,\s\[\]|&?.{}()]*(?=\s*(?:\{|=>))"""),
            ")"
        )
        // Strip `as Type` assertions (only for known identifiers/type syntax)
        val typeUnion = simpleTypeNames.joinToString("|")
        code = code.replace(
            Regex("""\s+as\s+(?:const|(?:$typeUnion|[A-Z][A-Za-z0-9_$]*)(?:<[^>\n]+>)?(?:\[\])*(?:\s*\|\s*(?:$typeUnion|[A-Z][A-Za-z0-9_$]*)(?:\[\])*)*)"""),
            ""
        )
        // Strip non-null assertions `foo!.bar` or `el!.value`
        code = code.replace(Regex("""([A-Za-z0-9_$\])])!(?=[.\[;,)\s])"""), "$1")
        // Remove generic arguments on common DOM calls e.g. `querySelector<HTMLDivElement>(...)`
        code = code.replace(Regex("""\b(querySelector|querySelectorAll|getElementById|Array|Promise|Map|Set)<[^>()\n]+>\s*\("""), "$1(")
        // Restore string literals & comments
        code = restoreStringsAndComments(code, protectedStrings)

        if (isTsx) {
            code = code.replace(Regex("""\bclassName\s*="""), "class=")
            code = code.replace(Regex("""\bhtmlFor\s*="""), "for=")
        }
        return code.replace(Regex("""\n{3,}"""), "\n\n").trimStart()
    }

    private fun maskStringsAndComments(input: String, store: MutableList<String>): String {
        val out = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val c = input[i]
            val next = if (i + 1 < input.length) input[i + 1] else '\u0000'
            when {
                c == '/' && next == '/' -> {
                    val start = i
                    while (i < input.length && input[i] != '\n') i++
                    val token = store.size
                    store.add(input.substring(start, i))
                    out.append("__STR_${token}__")
                }
                c == '/' && next == '*' -> {
                    val start = i
                    i += 2
                    while (i + 1 < input.length && !(input[i] == '*' && input[i + 1] == '/')) i++
                    i = (i + 2).coerceAtMost(input.length)
                    val token = store.size
                    store.add(input.substring(start, i))
                    out.append("__STR_${token}__")
                }
                c == '\'' || c == '"' || c == '`' -> {
                    val quote = c
                    val start = i
                    i++
                    while (i < input.length) {
                        if (input[i] == '\\' && i + 1 < input.length) {
                            i += 2
                            continue
                        }
                        if (input[i] == quote) {
                            i++
                            break
                        }
                        i++
                    }
                    val token = store.size
                    store.add(input.substring(start, i))
                    out.append("__STR_${token}__")
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }

    private fun restoreStringsAndComments(input: String, store: List<String>): String {
        return Regex("""__STR_(\d+)__""").replace(input) { match ->
            val idx = match.groupValues[1].toIntOrNull() ?: return@replace match.value
            store.getOrElse(idx) { match.value }
        }
    }

    private fun stripKeywordBlocks(input: String, prefixes: List<String>): String {
        var result = input
        for (prefix in prefixes) {
            var searchFrom = 0
            while (true) {
                val idx = result.indexOf(prefix, searchFrom)
                if (idx < 0) break
                val lineStart = result.lastIndexOf('\n', idx).let { if (it < 0) 0 else it + 1 }
                if (result.substring(lineStart, idx).isNotBlank()) {
                    searchFrom = idx + prefix.length
                    continue
                }
                val openBrace = result.indexOf('{', idx)
                if (openBrace < 0) break
                var depth = 0
                var pos = openBrace
                while (pos < result.length) {
                    when (result[pos]) {
                        '{' -> depth++
                        '}' -> {
                            depth--
                            if (depth == 0) break
                        }
                    }
                    pos++
                }
                if (pos >= result.length) break
                val endPos = (pos + 1).let { if (it < result.length && result[it] == ';') it + 1 else it }
                result = result.removeRange(lineStart, endPos)
                searchFrom = lineStart
            }
        }
        return result
    }

    private fun stripParameterTypes(code: String): String {
        // Strip `: Type` for parameters in `function name(...)`, `(...) =>`, and methods
        val fnParamsRegex = Regex("""((?:function(?:\s+[A-Za-z_$][\w$]*)?|catch)\s*\(|\()\s*([^()]*?)\s*(\)\s*(?::\s*[^={\n]+)?\s*(?:\{|=>))""")
        return fnParamsRegex.replace(code) { m ->
            val open = m.groupValues[1]
            val params = m.groupValues[2]
            val close = m.groupValues[3]
            if (!params.contains(':')) return@replace m.value
            // Avoid touching object literals like `({ a: 1 })`
            if (params.trimStart().startsWith('{') && !open.startsWith("function")) return@replace m.value
            val cleaned = splitTopLevelCommas(params).joinToString(", ") { raw ->
                val p = raw.trim()
                if (p.isEmpty()) return@joinToString ""
                val eqIdx = findTopLevelChar(p, '=')
                val defaultPart = if (eqIdx >= 0) " " + p.substring(eqIdx).trim() else ""
                val lhs = (if (eqIdx >= 0) p.substring(0, eqIdx) else p).trim()
                val colonIdx = findTopLevelChar(lhs, ':')
                val nameOnly = (if (colonIdx >= 0) lhs.substring(0, colonIdx) else lhs)
                    .trim()
                    .removeSuffix("?")
                nameOnly + defaultPart
            }
            "$open$cleaned$close"
        }
    }

    private fun splitTopLevelCommas(input: String): List<String> {
        val parts = mutableListOf<String>()
        var depth = 0
        var start = 0
        for (i in input.indices) {
            when (input[i]) {
                '<', '(', '[', '{' -> depth++
                '>', ')', ']', '}' -> if (depth > 0) depth--
                ',' -> if (depth == 0) {
                    parts.add(input.substring(start, i))
                    start = i + 1
                }
            }
        }
        parts.add(input.substring(start))
        return parts
    }

    private fun findTopLevelChar(input: String, target: Char): Int {
        var depth = 0
        for (i in input.indices) {
            when (input[i]) {
                '<', '(', '[', '{' -> depth++
                '>', ')', ']', '}' -> if (depth > 0) depth--
                target -> if (depth == 0) return i
            }
        }
        return -1
    }
}

/**
 * Scaffolds interactive starter websites under `$HOME/sites/` for Vite+TS, Node.js,
 * Python, and static HTML/CSS/JS so users can launch local sites in one tap.
 */
object WebSiteScaffolder {

    fun sitesRoot(env: TermuxEnvironment): File {
        val dir = File(env.homeDir, "sites")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun ensureStarterSites(env: TermuxEnvironment) {
        val root = sitesRoot(env)
        createIfMissing(File(root, "vite-ts-site"), WebStack.VITE_TS, "vite-ts-site")
        createIfMissing(File(root, "node-site"), WebStack.NODE, "node-site")
        createIfMissing(File(root, "python-site"), WebStack.PYTHON, "python-site")
        createIfMissing(File(root, "html-site"), WebStack.STATIC, "html-site")
    }

    fun createSite(env: TermuxEnvironment, rawName: String, stack: WebStack): File {
        val safeName = rawName.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9_-]+"), "-")
            .trim('-')
            .ifBlank { "${stack.id}-site" }
        val dir = File(sitesRoot(env), safeName)
        if (!dir.exists()) dir.mkdirs()
        populateSiteFiles(dir, stack, safeName, overwrite = false)
        return dir
    }

    fun listSites(env: TermuxEnvironment): List<LocalSiteProject> {
        ensureStarterSites(env)
        val root = sitesRoot(env)
        return (root.listFiles() ?: emptyArray())
            .filter { it.isDirectory }
            .map { dir ->
                val files = dir.walkTopDown().filter { it.isFile }.toList()
                val stack = detectStack(dir)
                LocalSiteProject(
                    name = dir.name,
                    directory = dir,
                    detectedStack = stack,
                    fileCount = files.size,
                    lastModifiedMs = files.maxOfOrNull { it.lastModified() } ?: dir.lastModified()
                )
            }
            .sortedWith(compareBy<LocalSiteProject> { it.detectedStack.ordinal }.thenBy { it.name })
    }

    fun detectStack(dir: File): WebStack {
        return when {
            File(dir, "vite.config.ts").exists() ||
                File(dir, "vite.config.js").exists() ||
                File(dir, "src/main.ts").exists() ||
                File(dir, "src/main.tsx").exists() -> WebStack.VITE_TS
            File(dir, "server.js").exists() || File(dir, "package.json").exists() -> WebStack.NODE
            dir.name.contains("python", ignoreCase = true) || File(dir, "app.py").exists() -> WebStack.PYTHON
            else -> WebStack.STATIC
        }
    }

    private fun createIfMissing(dir: File, stack: WebStack, name: String) {
        if (!dir.exists() || (dir.listFiles()?.isEmpty() != false)) {
            dir.mkdirs()
            populateSiteFiles(dir, stack, name, overwrite = false)
        }
    }

    private fun writeIfNeeded(file: File, content: String, overwrite: Boolean) {
        if (overwrite || !file.exists()) {
            file.parentFile?.mkdirs()
            file.writeText(content.trimIndent() + "\n")
        }
    }

    private fun populateSiteFiles(dir: File, stack: WebStack, name: String, overwrite: Boolean) {
        when (stack) {
            WebStack.VITE_TS -> {
                writeIfNeeded(
                    File(dir, "package.json"),
                    """
                    {
                      "name": "$name",
                      "private": true,
                      "version": "1.0.0",
                      "type": "module",
                      "scripts": {
                        "dev": "vite",
                        "build": "tsc && vite build",
                        "preview": "vite preview"
                      },
                      "devDependencies": {
                        "typescript": "^5.7.0",
                        "vite": "^6.1.0"
                      }
                    }
                    """,
                    overwrite
                )
                writeIfNeeded(
                    File(dir, "vite.config.ts"),
                    """
                    export interface ViteConfig {
                      server: { host: string; port: number; hmr: boolean };
                    }
                    const config: ViteConfig = {
                      server: { host: "127.0.0.1", port: 5173, hmr: true }
                    };
                    export default config;
                    """,
                    overwrite
                )
                writeIfNeeded(
                    File(dir, "index.html"),
                    """
                    <!doctype html>
                    <html lang="fr">
                    <head>
                      <meta charset="UTF-8" />
                      <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                      <title>$name · Vite + TypeScript</title>
                      <link rel="stylesheet" href="/src/style.css" />
                    </head>
                    <body>
                      <main class="shell">
                        <div class="badge">⚡ Vite + TypeScript · HMR Actif</div>
                        <h1>$name</h1>
                        <p class="subtitle">Code TypeScript transpilé à la volée par TermPlus directement sur votre téléphone.</p>
                        <section class="card">
                          <div class="counter-label">Compteur TypeScript typé</div>
                          <div id="count" class="count">0</div>
                          <div class="actions">
                            <button id="dec" class="btn secondary">−1</button>
                            <button id="inc" class="btn primary">+1 Incrémenter</button>
                            <button id="reset" class="btn secondary">Reset</button>
                          </div>
                        </section>
                        <section class="card">
                          <div class="row">
                            <input id="task-input" placeholder="Ajouter une tâche TS..." />
                            <button id="add-task" class="btn accent">Ajouter</button>
                          </div>
                          <ul id="task-list"></ul>
                        </section>
                      </main>
                      <script type="module" src="/src/main.ts"></script>
                    </body>
                    </html>
                    """,
                    overwrite
                )
                writeIfNeeded(
                    File(dir, "src/style.css"),
                    """
                    :root {
                      color-scheme: dark;
                      --bg: #080d16;
                      --card: rgba(20, 29, 46, 0.88);
                      --border: rgba(148, 163, 184, 0.18);
                      --accent: #8b5cf6;
                      --accent2: #22d3ee;
                      --text: #f8fafc;
                      --muted: #94a3b8;
                    }
                    * { box-sizing: border-box; margin: 0; padding: 0; }
                    body {
                      min-height: 100vh;
                      font-family: system-ui, -apple-system, sans-serif;
                      background: radial-gradient(circle at top right, #1e1b4b, var(--bg) 55%);
                      color: var(--text);
                      padding: 20px;
                    }
                    .shell { max-width: 520px; margin: 0 auto; display: grid; gap: 16px; }
                    .badge {
                      width: fit-content;
                      padding: 8px 14px;
                      border-radius: 999px;
                      background: rgba(139, 92, 246, 0.18);
                      border: 1px solid rgba(139, 92, 246, 0.45);
                      color: #ddd6fe;
                      font-size: 13px;
                      font-weight: 600;
                    }
                    h1 { font-size: 30px; letter-spacing: -0.02em; }
                    .subtitle { color: var(--muted); line-height: 1.5; font-size: 14px; }
                    .card {
                      background: var(--card);
                      border: 1px solid var(--border);
                      border-radius: 22px;
                      padding: 18px;
                      box-shadow: 0 12px 30px rgba(0,0,0,0.35);
                    }
                    .counter-label { color: var(--muted); font-size: 13px; }
                    .count { font-size: 48px; font-weight: 800; color: var(--accent2); margin: 8px 0 14px; }
                    .actions, .row { display: flex; gap: 10px; flex-wrap: wrap; }
                    .btn {
                      border: none;
                      border-radius: 14px;
                      padding: 11px 16px;
                      font-weight: 700;
                      font-size: 14px;
                      cursor: pointer;
                    }
                    .btn.primary { background: var(--accent); color: #fff; flex: 1; }
                    .btn.accent { background: var(--accent2); color: #052e16; }
                    .btn.secondary { background: rgba(148,163,184,0.16); color: var(--text); }
                    input {
                      flex: 1;
                      min-width: 160px;
                      border-radius: 14px;
                      border: 1px solid var(--border);
                      background: #0b1220;
                      color: var(--text);
                      padding: 11px 14px;
                      font-size: 14px;
                    }
                    ul { list-style: none; margin-top: 12px; display: grid; gap: 8px; }
                    li {
                      background: rgba(15, 23, 42, 0.9);
                      border: 1px solid var(--border);
                      border-radius: 14px;
                      padding: 10px 14px;
                      display: flex;
                      justify-content: space-between;
                      align-items: center;
                      font-size: 14px;
                    }
                    """,
                    overwrite
                )
                writeIfNeeded(
                    File(dir, "src/main.ts"),
                    """
                    interface TaskItem {
                      id: number;
                      label: string;
                      done: boolean;
                    }

                    let count: number = 0;
                    const tasks: TaskItem[] = [
                      { id: 1, label: "Serveur Vite local lancé", done: true },
                      { id: 2, label: "Modifier src/main.ts dans Code Studio", done: false }
                    ];

                    const countEl = document.getElementById("count") as HTMLElement;
                    const listEl = document.getElementById("task-list") as HTMLElement;
                    const inputEl = document.getElementById("task-input") as HTMLInputElement;

                    function updateCounter(delta: number): void {
                      count = delta === 0 ? 0 : count + delta;
                      countEl.textContent = String(count);
                    }

                    function renderTasks(): void {
                      listEl.innerHTML = "";
                      tasks.forEach((task: TaskItem) => {
                        const li = document.createElement("li");
                        li.textContent = (task.done ? "✅ " : "⚡ ") + task.label;
                        li.style.opacity = task.done ? "0.65" : "1";
                        li.onclick = () => {
                          task.done = !task.done;
                          renderTasks();
                        };
                        listEl.appendChild(li);
                      });
                    }

                    document.getElementById("inc")?.addEventListener("click", () => updateCounter(1));
                    document.getElementById("dec")?.addEventListener("click", () => updateCounter(-1));
                    document.getElementById("reset")?.addEventListener("click", () => updateCounter(0));
                    document.getElementById("add-task")?.addEventListener("click", () => {
                      const text: string = inputEl.value.trim();
                      if (!text) return;
                      tasks.unshift({ id: Date.now(), label: text, done: false });
                      inputEl.value = "";
                      renderTasks();
                    });

                    renderTasks();
                    """,
                    overwrite
                )
            }
            WebStack.NODE -> {
                writeIfNeeded(
                    File(dir, "package.json"),
                    """
                    {
                      "name": "$name",
                      "version": "1.0.0",
                      "main": "server.js",
                      "scripts": {
                        "start": "node server.js",
                        "dev": "node server.js"
                      }
                    }
                    """,
                    overwrite
                )
                writeIfNeeded(
                    File(dir, "server.js"),
                    """
                    const http = require("http");
                    const PORT = 3000;
                    // TermPlus Node.js Runtime — /api/status returns live JSON automatically
                    console.log("Node.js server listening on http://127.0.0.1:" + PORT);
                    """,
                    overwrite
                )
                writeIfNeeded(
                    File(dir, "public/index.html"),
                    """
                    <!doctype html>
                    <html lang="fr">
                    <head>
                      <meta charset="UTF-8" />
                      <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                      <title>$name · Node.js</title>
                      <style>
                        body {
                          margin: 0; padding: 22px; min-height: 100vh; color: #f8fafc;
                          font-family: system-ui, sans-serif;
                          background: radial-gradient(circle at top left, #064e3b, #070d14 55%);
                        }
                        .wrap { max-width: 520px; margin: 0 auto; display: grid; gap: 16px; }
                        .pill {
                          width: fit-content; padding: 8px 14px; border-radius: 999px;
                          background: rgba(34,197,94,0.18); border: 1px solid rgba(34,197,94,0.45);
                          color: #bbf7d0; font-size: 13px; font-weight: 700;
                        }
                        .card {
                          background: rgba(15,23,42,0.88); border: 1px solid rgba(148,163,184,0.2);
                          border-radius: 22px; padding: 18px;
                        }
                        button {
                          background: #22c55e; color: #052e16; border: none; border-radius: 14px;
                          padding: 12px 16px; font-weight: 800; font-size: 14px; cursor: pointer;
                        }
                        pre {
                          background: #020617; border-radius: 14px; padding: 12px;
                          overflow-x: auto; color: #67e8f9; font-size: 12px;
                        }
                      </style>
                    </head>
                    <body>
                      <div class="wrap">
                        <div class="pill">🟢 Node.js HTTP · API Locale</div>
                        <h1>$name</h1>
                        <div class="card">
                          <p>Cliquez pour interroger l'endpoint JSON local <code>/api/status</code> servi par TermPlus.</p>
                          <button id="ping">Tester /api/status</button>
                          <pre id="out">{ "ready": true }</pre>
                        </div>
                      </div>
                      <script>
                        document.getElementById("ping").onclick = async () => {
                          const r = await fetch("/api/status");
                          const data = await r.json();
                          document.getElementById("out").textContent = JSON.stringify(data, null, 2);
                        };
                      </script>
                    </body>
                    </html>
                    """,
                    overwrite
                )
            }
            WebStack.PYTHON -> {
                writeIfNeeded(
                    File(dir, "app.py"),
                    """
                    # Lancement : python3 -m http.server 8000
                    print("Serveur HTTP Python actif sur http://127.0.0.1:8000")
                    """,
                    overwrite
                )
                writeIfNeeded(
                    File(dir, "index.html"),
                    """
                    <!doctype html>
                    <html lang="fr">
                    <head>
                      <meta charset="UTF-8" />
                      <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                      <title>$name · Python HTTP</title>
                      <link rel="stylesheet" href="/style.css" />
                    </head>
                    <body>
                      <main class="wrap">
                        <span class="pill">🐍 Python 3.12 · http.server</span>
                        <h1>$name</h1>
                        <section class="card">
                          <p>Votre serveur local Python est opérationnel.</p>
                          <div id="clock" class="clock">--:--:--</div>
                          <button id="theme-btn">Changer l'accent</button>
                        </section>
                      </main>
                      <script src="/app.js"></script>
                    </body>
                    </html>
                    """,
                    overwrite
                )
                writeIfNeeded(
                    File(dir, "style.css"),
                    """
                    body {
                      margin: 0; padding: 22px; min-height: 100vh; color: #f8fafc;
                      font-family: system-ui, sans-serif;
                      background: radial-gradient(circle at top, #0c4a6e, #090d16 58%);
                    }
                    .wrap { max-width: 520px; margin: 0 auto; display: grid; gap: 16px; }
                    .pill {
                      width: fit-content; padding: 8px 14px; border-radius: 999px;
                      background: rgba(56,189,248,0.18); border: 1px solid rgba(56,189,248,0.45);
                      color: #bae6fd; font-size: 13px; font-weight: 700;
                    }
                    .card {
                      background: rgba(15,23,42,0.88); border: 1px solid rgba(148,163,184,0.2);
                      border-radius: 22px; padding: 20px; text-align: center;
                    }
                    .clock { font-size: 38px; font-weight: 800; color: #38bdf8; margin: 14px 0; }
                    button {
                      background: #38bdf8; color: #082f49; border: none; border-radius: 14px;
                      padding: 12px 18px; font-weight: 800; cursor: pointer;
                    }
                    """,
                    overwrite
                )
                writeIfNeeded(
                    File(dir, "app.js"),
                    """
                    const accents = ["#38bdf8", "#a78bfa", "#34d399", "#fbbf24"];
                    let i = 0;
                    const clock = document.getElementById("clock");
                    setInterval(() => {
                      clock.textContent = new Date().toLocaleTimeString("fr-FR");
                    }, 500);
                    document.getElementById("theme-btn").onclick = () => {
                      i = (i + 1) % accents.length;
                      clock.style.color = accents[i];
                    };
                    """,
                    overwrite
                )
            }
            WebStack.STATIC -> {
                writeIfNeeded(
                    File(dir, "index.html"),
                    """
                    <!doctype html>
                    <html lang="fr">
                    <head>
                      <meta charset="UTF-8" />
                      <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                      <title>$name · Site Statique</title>
                      <style>
                        body {
                          margin: 0; padding: 24px; min-height: 100vh; color: #f8fafc;
                          font-family: system-ui, sans-serif;
                          background: radial-gradient(circle at bottom right, #78350f, #0a0f18 55%);
                        }
                        .card {
                          max-width: 520px; margin: 0 auto; padding: 22px; border-radius: 24px;
                          background: rgba(17,24,39,0.88); border: 1px solid rgba(251,191,36,0.28);
                        }
                        .badge {
                          display: inline-block; padding: 6px 12px; border-radius: 999px;
                          background: rgba(245,158,11,0.18); color: #fde68a; font-size: 12px; font-weight: 700;
                        }
                        h1 { margin-top: 12px; }
                        p { color: #cbd5e1; line-height: 1.6; }
                      </style>
                    </head>
                    <body>
                      <div class="card">
                        <span class="badge">✨ HTML / CSS / JS</span>
                        <h1>$name</h1>
                        <p>Page web locale servie instantanément par TermPlus depuis <code>~/sites/$name</code>.</p>
                      </div>
                    </body>
                    </html>
                    """,
                    overwrite
                )
            }
        }
    }
}

/**
 * Managed local HTTP dev server supporting static HTML, Python-style directory listing,
 * Node.js API endpoints, and Vite-style on-the-fly TypeScript transpilation + HMR polling.
 */
class WebDevServer {
    private val running = AtomicBoolean(false)
    private val requestCounter = AtomicInteger(0)
    private val _snapshot = MutableStateFlow(WebServerSnapshot())
    val snapshot: StateFlow<WebServerSnapshot> = _snapshot.asStateFlow()

    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var workerPool = Executors.newCachedThreadPool()
    private val logBuffer = ArrayDeque<String>()
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.ROOT)

    fun start(projectDir: File, stack: WebStack, preferredPort: Int = stack.defaultPort): Result<WebServerSnapshot> {
        stop()
        if (!projectDir.exists()) projectDir.mkdirs()

        var boundSocket: ServerSocket? = null
        var chosenPort = preferredPort.coerceIn(1024, 65500)
        var lastException: Exception? = null
        for (offset in 0..20) {
            val candidate = if (preferredPort == 0) 0 else (chosenPort + offset).coerceAtMost(65530)
            try {
                boundSocket = ServerSocket(candidate, 32, InetAddress.getByName("127.0.0.1"))
                chosenPort = boundSocket.localPort
                break
            } catch (e: Exception) {
                lastException = e
                if (preferredPort == 0) break
            }
        }

        if (boundSocket == null) {
            val err = lastException?.message ?: "Impossible d'ouvrir un port local."
            _snapshot.value = _snapshot.value.copy(isRunning = false, lastError = err)
            return Result.failure(IllegalStateException(err))
        }

        serverSocket = boundSocket
        requestCounter.set(0)
        synchronized(logBuffer) { logBuffer.clear() }
        running.set(true)
        if (workerPool.isShutdown) workerPool = Executors.newCachedThreadPool()

        val url = "http://127.0.0.1:$chosenPort/"
        val startSnap = WebServerSnapshot(
            isRunning = true,
            stack = stack,
            projectName = projectDir.name,
            projectDir = projectDir.absolutePath,
            port = chosenPort,
            url = url,
            requestCount = 0,
            startedAtMs = System.currentTimeMillis(),
            logs = listOf("[${now()}] ${stack.label} démarré → $url"),
            lastError = null
        )
        synchronized(logBuffer) { logBuffer.addAll(startSnap.logs) }
        _snapshot.value = startSnap

        val canonicalRoot = projectDir.canonicalFile
        acceptThread = Thread({
            while (running.get()) {
                try {
                    val client = boundSocket.accept()
                    workerPool.execute { handleClient(client, canonicalRoot, stack, chosenPort) }
                } catch (_: Exception) {
                    if (running.get()) break
                }
            }
        }, "TermPlus-WebDevServer").apply {
            isDaemon = true
            start()
        }

        return Result.success(startSnap)
    }

    fun stop() {
        running.set(false)
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        acceptThread = null
        val prev = _snapshot.value
        if (prev.isRunning) {
            appendLog("Serveur arrêté.")
            _snapshot.value = _snapshot.value.copy(isRunning = false)
        }
    }

    fun shutdown() {
        stop()
        workerPool.shutdownNow()
    }

    private fun handleClient(socket: Socket, rootDir: File, stack: WebStack, port: Int) {
        socket.use { client ->
            try {
                client.soTimeout = 5000
                val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8))
                val requestLine = reader.readLine() ?: return
                // Drain headers
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                }

                val parts = requestLine.split(' ')
                val method = parts.getOrElse(0) { "GET" }
                val rawTarget = parts.getOrElse(1) { "/" }
                val pathOnly = URLDecoder.decode(rawTarget.substringBefore('?'), "UTF-8").ifBlank { "/" }

                val out = client.getOutputStream()

                // Vite live-reload polling endpoint
                if (pathOnly == "/__termplus_hmr") {
                    val version = computeDirectoryTimestamp(rootDir)
                    val body = """{"version":$version,"stack":"${stack.id}"}""".toByteArray(Charsets.UTF_8)
                    writeResponse(out, 200, "OK", "application/json; charset=utf-8", body)
                    return
                }

                // Node.js API endpoint
                if (pathOnly == "/api/status" && (stack == WebStack.NODE || File(rootDir, "server.js").exists())) {
                    val uptimeSec = ((System.currentTimeMillis() - _snapshot.value.startedAtMs) / 1000L).coerceAtLeast(0L)
                    val fileCount = rootDir.walkTopDown().count { it.isFile }
                    val json = """
                        {
                          "status": "online",
                          "runtime": "TermPlus Node.js v20",
                          "project": "${rootDir.name.replace("\"", "")}",
                          "port": $port,
                          "uptimeSeconds": $uptimeSec,
                          "requests": ${requestCounter.get()},
                          "files": $fileCount
                        }
                    """.trimIndent().toByteArray(Charsets.UTF_8)
                    incrementAndLog(method, pathOnly, 200)
                    writeResponse(out, 200, "OK", "application/json; charset=utf-8", json)
                    return
                }

                // Resolve document root (`public/` preferred for Node.js if it exists)
                val docRoot = if (stack == WebStack.NODE && File(rootDir, "public").isDirectory) {
                    File(rootDir, "public").canonicalFile
                } else {
                    rootDir
                }

                val rel = pathOnly.removePrefix("/")
                var target = File(docRoot, rel).canonicalFile
                val allowedInRoot = target.path.startsWith(rootDir.path)
                val allowedInDoc = target.path.startsWith(docRoot.path)
                if (!allowedInDoc && !allowedInRoot) {
                    incrementAndLog(method, pathOnly, 403)
                    writeResponse(out, 403, "Forbidden", "text/plain; charset=utf-8", "403 Forbidden".toByteArray())
                    return
                }

                // Fallback to project root for Node.js if not found under `public/`
                if (!target.exists() && docRoot != rootDir) {
                    val rootCandidate = File(rootDir, rel).canonicalFile
                    if (rootCandidate.path.startsWith(rootDir.path) && rootCandidate.exists()) {
                        target = rootCandidate
                    }
                }

                if (target.isDirectory) {
                    val index = File(target, "index.html")
                    if (index.exists() && index.isFile) {
                        target = index
                    } else {
                        val listing = buildDirectoryListing(pathOnly, target)
                        incrementAndLog(method, pathOnly, 200)
                        writeResponse(out, 200, "OK", "text/html; charset=utf-8", listing.toByteArray(Charsets.UTF_8))
                        return
                    }
                }

                if (!target.exists() || !target.isFile) {
                    // SPA fallback for Vite if route has no file extension
                    if (stack == WebStack.VITE_TS && !rel.substringAfterLast('/').contains('.')) {
                        val spaIndex = File(docRoot, "index.html")
                        if (spaIndex.exists()) {
                            target = spaIndex
                        }
                    }
                }

                if (!target.exists() || !target.isFile) {
                    incrementAndLog(method, pathOnly, 404)
                    val body = "<h2>404 Not Found</h2><p>$pathOnly</p>".toByteArray(Charsets.UTF_8)
                    writeResponse(out, 404, "Not Found", "text/html; charset=utf-8", body)
                    return
                }

                val ext = target.extension.lowercase(Locale.ROOT)
                when {
                    ext == "ts" || ext == "tsx" -> {
                        val transpiled = TypeScriptTranspiler.transpile(target.readText(Charsets.UTF_8), isTsx = ext == "tsx")
                        incrementAndLog(method, "$pathOnly [TS→JS]", 200)
                        writeResponse(out, 200, "OK", "application/javascript; charset=utf-8", transpiled.toByteArray(Charsets.UTF_8))
                    }
                    ext == "html" || ext == "htm" -> {
                        var html = target.readText(Charsets.UTF_8)
                        if (stack == WebStack.VITE_TS) {
                            html = injectHmrClient(html)
                        }
                        incrementAndLog(method, pathOnly, 200)
                        writeResponse(out, 200, "OK", "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8))
                    }
                    else -> {
                        val mime = mimeTypeFor(ext)
                        val bytes = target.readBytes()
                        incrementAndLog(method, pathOnly, 200)
                        writeResponse(out, 200, "OK", mime, bytes)
                    }
                }
            } catch (_: Exception) {
                // Client disconnected early
            }
        }
    }

    private fun writeResponse(
        out: java.io.OutputStream,
        code: Int,
        reason: String,
        contentType: String,
        body: ByteArray
    ) {
        val headers = buildString {
            append("HTTP/1.1 $code $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.ISO_8859_1))
        out.write(body)
        out.flush()
    }

    private fun injectHmrClient(html: String): String {
        val script = """
            <script>
            (function(){
              let lastVer = null;
              setInterval(async () => {
                try {
                  const res = await fetch('/__termplus_hmr', { cache: 'no-store' });
                  const data = await res.json();
                  if (lastVer !== null && data.version !== lastVer) location.reload();
                  lastVer = data.version;
                } catch (_) {}
              }, 1400);
            })();
            </script>
        """.trimIndent()
        return if (html.contains("</body>", ignoreCase = true)) {
            html.replace(Regex("</body>", RegexOption.IGNORE_CASE), "$script\n</body>")
        } else {
            "$html\n$script"
        }
    }

    private fun computeDirectoryTimestamp(dir: File): Long {
        return dir.walkTopDown()
            .maxDepth(4)
            .filter { it.isFile }
            .maxOfOrNull { it.lastModified() } ?: 0L
    }

    private fun buildDirectoryListing(requestPath: String, dir: File): String {
        val items = (dir.listFiles() ?: emptyArray())
            .sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase(Locale.ROOT) }))
            .joinToString("\n") { f ->
                val slash = if (f.isDirectory) "/" else ""
                val icon = if (f.isDirectory) "📁" else "📄"
                val href = (requestPath.trimEnd('/') + "/" + f.name + slash).replace("//", "/")
                """<li><a href="$href">$icon ${f.name}$slash</a><span>${if (f.isFile) "${f.length()} B" else ""}</span></li>"""
            }
        return """
            <!doctype html><html lang="fr"><head><meta charset="utf-8"/>
            <meta name="viewport" content="width=device-width,initial-scale=1"/>
            <title>Index of $requestPath</title>
            <style>
              body{background:#0b1120;color:#e2e8f0;font-family:system-ui,sans-serif;padding:20px;margin:0}
              h2{margin:0 0 14px;font-size:20px;color:#38bdf8}
              ul{list-style:none;padding:0;display:grid;gap:8px}
              li{background:#111827;border:1px solid #1e293b;border-radius:14px;padding:12px 14px;display:flex;justify-content:space-between}
              a{color:#f8fafc;text-decoration:none;font-weight:600}
              span{color:#94a3b8;font-size:12px}
            </style></head>
            <body><h2>Index of $requestPath</h2><ul>$items</ul></body></html>
        """.trimIndent()
    }

    private fun mimeTypeFor(ext: String): String = when (ext) {
        "html", "htm" -> "text/html; charset=utf-8"
        "css" -> "text/css; charset=utf-8"
        "js", "mjs", "cjs" -> "application/javascript; charset=utf-8"
        "json" -> "application/json; charset=utf-8"
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "ico" -> "image/x-icon"
        "woff2" -> "font/woff2"
        "txt", "md", "py", "cpp", "h" -> "text/plain; charset=utf-8"
        else -> "application/octet-stream"
    }

    private fun incrementAndLog(method: String, path: String, status: Int) {
        val count = requestCounter.incrementAndGet()
        appendLog("$method $path → $status", count)
    }

    private fun appendLog(message: String, updatedCount: Int? = null) {
        val line = "[${now()}] $message"
        val logsCopy = synchronized(logBuffer) {
            logBuffer.addLast(line)
            while (logBuffer.size > 40) logBuffer.removeFirst()
            logBuffer.toList()
        }
        _snapshot.value = _snapshot.value.copy(
            requestCount = updatedCount ?: _snapshot.value.requestCount,
            logs = logsCopy
        )
    }

    private fun now(): String = timeFormat.format(Date())
}
