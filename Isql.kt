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

    fun format(t: ResultBlock.Table): String {
        val n = t.columns.size
        if (n == 0) return ""
        val heads = t.columns.map { it.take(MAX_W) }
        val cells = t.rows.map { r -> List(n) { i -> clean(r.getOrNull(i)) } }
        val numeric = BooleanArray(n) { i ->
            val vals = t.rows.mapNotNull { it.getOrNull(i) }
            vals.isNotEmpty() && vals.all { num.matches(it.trim()) }
        }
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
}
