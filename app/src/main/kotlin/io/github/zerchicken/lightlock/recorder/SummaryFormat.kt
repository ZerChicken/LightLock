package io.github.zerchicken.lightlock.recorder

/** Small pure helpers for showing a [SessionSummary]. */
object SummaryFormat {
    /** 90_500 ms -> "1:30"; 3_725_000 ms -> "62:05". */
    fun duration(ms: Long): String {
        val total = (ms.coerceAtLeast(0) / 1000)
        return "%d:%02d".format(total / 60, total % 60)
    }

    /** "TYPE_VIEW_CLICKED" -> "VIEW_CLICKED". */
    fun typeLabel(name: String): String = name.removePrefix("TYPE_")
}
