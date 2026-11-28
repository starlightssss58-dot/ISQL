package com.sahlisoft.sqlconsole

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ConsoleVM(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)

    var config by mutableStateOf(store.load())
        private set

    var sql by mutableStateOf("")

    var running by mutableStateOf(false)
        private set
    var blocks by mutableStateOf<List<ResultBlock>>(emptyList())
        private set
    var selected by mutableIntStateOf(0)
    var status by mutableStateOf("Ready")
    var error by mutableStateOf<String?>(null)
        private set
    var lastOk by mutableStateOf<Boolean?>(null)
        private set
    var history by mutableStateOf(store.history())
        private set

    // Appearance
    var themeMode by mutableStateOf(store.themeMode())
        private set
    var viewMode by mutableStateOf(store.viewMode())
        private set

    // SET BLOBDISPLAY (client-side, like isql)
    var blobAll by mutableStateOf(store.blobAll())
        private set

    // Templates
    var templates by mutableStateOf(store.templates())
        private set

    // isql-style screen
    var transcript by mutableStateOf<List<TLine>>(emptyList())
        private set

    var testing by mutableStateOf(false)
        private set
    var testText by mutableStateOf<String?>(null)
        private set
    var testOk by mutableStateOf(false)
        private set

    fun saveConfig(c: ConnConfig) {
        store.save(c)
        config = c
        testText = null
    }

    fun clearTest() {
        testText = null
    }

    fun changeTheme(m: String) {
        themeMode = m
        store.saveThemeMode(m)
    }

    fun changeView(m: String) {
        viewMode = m
        store.saveViewMode(m)
    }

    fun test(c: ConnConfig) {
        if (testing) return
        testing = true
        testText = null
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { Db.test(c) }
            testText = r.first
            testOk = r.second
            testing = false
        }
    }

    private val blobCmd = Regex(
        "^SET\\s+BLOB\\s*(?:DISPLAY)?\\s*(ALL|OFF|\\d+)$",
        RegexOption.IGNORE_CASE,
    )

    private val showCmd = Regex(
        "^SHOW\\s+(TABLES?|VIEWS?|PROCEDURES?|GENERATORS?|SEQUENCES?)(?:\\s+(.+))?$",
        RegexOption.IGNORE_CASE,
    )

    // translated SQL -> the isql command the user typed (for the console echo)
    private val shown = mutableMapOf<String, String>()

    private fun tpl(name: String): String = Templates.all.first { it.first == name }.second

    /** Translates isql SHOW commands to SELECT statements; null if st is not a SHOW command. */
    private fun showToSql(st: String): String? {
        val m = showCmd.matchEntire(st.trim()) ?: return null
        val what = m.groupValues[1].uppercase()
        val arg = m.groupValues[2].trim()
        val sql = when {
            (what.startsWith("TABLE") || what.startsWith("VIEW")) && arg.isNotEmpty() -> {
                val name = if (arg.length > 1 && arg.startsWith("\"") && arg.endsWith("\"")) {
                    arg.substring(1, arg.length - 1)
                } else {
                    arg.uppercase()
                }
                tpl("Columns of a table").replace("'TABLE_NAME'", "'" + name.replace("'", "''") + "'")
            }
            what.startsWith("TABLE") -> tpl("Tables")
            what.startsWith("VIEW") -> tpl("Views")
            what.startsWith("PROCEDURE") -> tpl("Stored procedures")
            else -> tpl("Generators")
        }
        shown[sql] = st.trim()
        return sql
    }

    /** Handles isql-style SET BLOBDISPLAY here; returns the rest of the script to send to the server. */
    private fun extractSettings(raw: String): Pair<String, List<Pair<String, String>>> {
        if (raw.uppercase().startsWith("EXECUTE BLOCK")) return raw to emptyList()
        val rest = mutableListOf<String>()
        val notes = mutableListOf<Pair<String, String>>()
        for (st in SqlSplit.split(raw)) {
            val m = blobCmd.matchEntire(st.trim())
            if (m != null) {
                val v = m.groupValues[1].uppercase()
                val on = v != "OFF"
                blobAll = on
                store.saveBlobAll(on)
                notes.add(st.trim() to (if (on) "BLOB display is ON: BLOB contents are shown as text." else "BLOB display is OFF."))
            } else {
                rest.add(showToSql(st) ?: st)
            }
        }
        return rest.joinToString(";\n") to notes
    }

    fun run() {
        if (running) return
        val raw = sql.trim()
        if (raw.isEmpty()) return
        val (script, notes) = extractSettings(raw)
        if (script.isEmpty()) {
            val lines = notes.flatMap { listOf(TLine("SQL> ${it.first};", TLine.CMD), TLine(it.second, TLine.INFO)) }
            transcript = (transcript + lines).takeLast(120)
            status = notes.lastOrNull()?.second ?: "Done"
            pushHistory(raw)
            return
        }
        if (!config.isComplete) {
            val msg = "Set the server IP and database alias in Settings first."
            error = msg
            transcript = (transcript + listOf(TLine(msg, TLine.ERR))).takeLast(120)
            return
        }
        running = true
        error = null
        status = "Running…"
        val cfg = config
        val showBlob = blobAll
        viewModelScope.launch {
            val out = withContext(Dispatchers.IO) { Db.run(cfg, script, showBlob) }
            blocks = out.blocks
            error = out.error
            selected = out.blocks.indexOfLast { it is ResultBlock.Table }.coerceAtLeast(0)
            val t = out.blocks.lastOrNull { it is ResultBlock.Table } as? ResultBlock.Table
            status = when {
                out.error != null -> "Failed after ${out.millis} ms"
                t != null -> "${t.rows.size} row(s)" +
                    (if (t.truncated) ", limited to ${cfg.maxRows} rows" else "") +
                    " in ${out.millis} ms"
                else -> "Done in ${out.millis} ms"
            }
            lastOk = out.error == null
            appendTranscript(script, out, cfg, notes)
            pushHistory(raw)
            running = false
        }
    }

    private fun appendTranscript(
        script: String, out: RunOutcome, cfg: ConnConfig, notes: List<Pair<String, String>>,
    ) {
        val items = mutableListOf<TLine>()
        for (n in notes) {
            items.add(TLine("SQL> ${n.first};", TLine.CMD))
            items.add(TLine(n.second, TLine.INFO))
        }
        fun echo(text0: String) {
            val text = shown[text0.trim()] ?: text0
            val body = text.trim().lines()
                .mapIndexed { i, l -> (if (i == 0) "SQL> " else "CON> ") + l }
                .joinToString("\n")
            items.add(TLine("$body;", TLine.CMD))
        }
        if (out.blocks.isEmpty()) echo(script)
        for (b in out.blocks) {
            echo(b.sql)
            when (b) {
                is ResultBlock.Table -> {
                    val text = Isql.format(b, blobAll)
                    if (text.isNotEmpty()) {
                        text.lines().chunked(100).forEach { items.add(TLine(it.joinToString("\n"), TLine.OUT)) }
                    }
                    var note = "${b.rows.size} row(s)"
                    if (b.truncated) note += ", limited to ${cfg.maxRows} rows"
                    items.add(TLine("$note in ${b.millis} ms", TLine.INFO))
                }
                is ResultBlock.Message -> items.add(TLine(b.text, TLine.OUT))
            }
        }
        out.error?.let { items.add(TLine(it, TLine.ERR)) }
        transcript = (transcript + items).takeLast(120)
    }

    fun clearResults() {
        blocks = emptyList()
        error = null
        status = "Ready"
    }

    fun clearConsole() {
        transcript = emptyList()
        clearResults()
    }

    // ---- History ----

    private fun pushHistory(script: String) {
        val list = (listOf(script) + history.filter { it != script }).take(30)
        history = list
        store.saveHistory(list)
    }

    fun deleteHistory(item: String) {
        val list = history.filter { it != item }
        history = list
        store.saveHistory(list)
    }

    fun clearHistory() {
        history = emptyList()
        store.saveHistory(emptyList())
    }

    // ---- Templates ----

    private fun clean(s: String) = s.replace('\u0001', ' ').replace('\u0002', ' ').trim()

    private fun storeTemplates(list: List<Pair<String, String>>) {
        templates = list
        store.saveTemplates(list)
    }

    fun addTemplate(name: String, body: String) {
        storeTemplates(templates + listOf(clean(name) to clean(body)))
    }

    fun updateTemplate(index: Int, name: String, body: String) {
        if (index !in templates.indices) return
        val list = templates.toMutableList()
        list[index] = clean(name) to clean(body)
        storeTemplates(list)
    }

    fun deleteTemplate(index: Int) {
        if (index !in templates.indices) return
        storeTemplates(templates.filterIndexed { i, _ -> i != index })
    }

    fun resetTemplates() {
        store.resetTemplates()
        templates = store.templates()
    }
}
