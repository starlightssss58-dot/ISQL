package com.sahlisoft.sqlconsole

/** One entry of the console (isql-style) screen. */
data class TLine(val text: String, val kind: Int) {
    companion object {
        const val CMD = 0
        const val OUT = 1
        const val ERR = 2
        const val INFO = 3
    }
}

/** Formats a result table like the isql tool in cmd. */
object Isql {
    private val num = Regex("^-?\\d+(\\.\\d+)?([eE][-+]?\\d+)?$")
    private const val MAX_W = 100

    private fun clean(v: String?): String {
        val s = (v ?: "<null>").replace('\n', ' ').replace('\r', ' ')
        return if (s.length > MAX_W) s.take(MAX_W - 1) + "…" else s
    }

    /** Splits a value into lines of at most MAX_W characters, keeping ALL the text. */
    private fun wrap(v: String?): List<String> {
        val s = (v ?: "<null>").replace("\r\n", "\n").replace('\r', '\n').replace("\t", "    ")
        return s.split('\n').flatMap { if (it.isEmpty()) listOf("") else it.chunked(MAX_W) }
    }

    /** full = true shows complete values (long text and BLOBs) on several lines. */
    fun format(t: ResultBlock.Table, full: Boolean = false): String {
        val n = t.columns.size
        if (n == 0) return ""
        val heads = t.columns.map { it.take(MAX_W) }
        val numeric = BooleanArray(n) { i ->
            val vals = t.rows.mapNotNull { it.getOrNull(i) }
            vals.isNotEmpty() && vals.all { num.matches(it.trim()) }
        }

        if (!full) {
            val cells = t.rows.map { r -> List(n) { i -> clean(r.getOrNull(i)) } }
            val widths = IntArray(n) { i ->
                maxOf(heads[i].length, cells.maxOfOrNull { it[i].length } ?: 0)
            }
            fun pad(s: String, i: Int): String =
                if (numeric[i]) s.padStart(widths[i]) else s.padEnd(widths[i])

            val sb = StringBuilder()
            sb.append((0 until n).joinToString(" ") { pad(heads[it], it) }.trimEnd()).append('\n')
            sb.append((0 until n).joinToString(" ") { "=".repeat(widths[it]) })
            for (row in cells) {
                sb.append('\n')
                sb.append((0 until n).joinToString(" ") { pad(row[it], it) }.trimEnd())
            }
            return sb.toString()
        }

        val cells = t.rows.map { r -> List(n) { i -> wrap(r.getOrNull(i)) } }
        val widths = IntArray(n) { i ->
            maxOf(heads[i].length, cells.maxOfOrNull { row -> row[i].maxOf { it.length } } ?: 0)
        }
        fun pad(s: String, i: Int): String =
            if (numeric[i]) s.padStart(widths[i]) else s.padEnd(widths[i])

        val sb = StringBuilder()
        sb.append((0 until n).joinToString(" ") { pad(heads[it], it) }.trimEnd()).append('\n')
        sb.append((0 until n).joinToString(" ") { "=".repeat(widths[it]) })
        for (row in cells) {
            val h = row.maxOf { it.size }
            for (k in 0 until h) {
                sb.append('\n')
                sb.append((0 until n).joinToString(" ") { pad(row[it].getOrElse(k) { "" }, it) }.trimEnd())
            }
        }
        return sb.toString()
    }
}
