package com.github.andreyasadchy.xtra.devtools

data class DebugSection(val title: String, val rows: List<Pair<String, String>>) {

    fun toPlainText(): String = buildString {
        append("== ").append(title).append(" ==\n")
        rows.forEach { (label, value) -> append(label).append(": ").append(value).append('\n') }
    }

    companion object {
        fun yesNo(value: Boolean?): String = when (value) {
            true -> "да"
            false -> "нет"
            null -> "—"
        }

        fun age(atMs: Long, nowMs: Long = System.currentTimeMillis()): String {
            if (atMs <= 0L) return "—"
            val seconds = (nowMs - atMs).coerceAtLeast(0L) / 1000.0
            return when {
                seconds < 60 -> "%.1f с назад".format(seconds)
                seconds < 3600 -> "%.0f мин назад".format(seconds / 60)
                else -> "%.1f ч назад".format(seconds / 3600)
            }
        }
    }
}
