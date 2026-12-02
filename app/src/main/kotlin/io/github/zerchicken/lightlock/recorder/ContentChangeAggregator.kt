package io.github.zerchicken.lightlock.recorder

/**
 * Compact mode: instead of one line per TYPE_WINDOW_CONTENT_CHANGED event, counts them per second
 * and per source view id and emits `{"k":"cc","t":<second start, ms>,"id":<view id>,"c":<count>}`
 * lines. A second's lines are written when the next second's first event arrives, or on [flush].
 */
class ContentChangeAggregator(private val emit: (String) -> Unit) {
    private var second = -1L
    private val counts = LinkedHashMap<String, Int>()

    /** [atMs] is the time since session start; [sourceId] null means the source had no view id. */
    fun add(atMs: Long, sourceId: String?) {
        val s = atMs / 1000
        if (s != second) {
            flush()
            second = s
        }
        val key = sourceId ?: ""
        counts[key] = (counts[key] ?: 0) + 1
    }

    fun flush() {
        for ((id, count) in counts) {
            emit(
                JsonObj()
                    .str("k", "cc")
                    .long("t", second * 1000)
                    .str("id", id.ifEmpty { null })
                    .int("c", count)
                    .toString(),
            )
        }
        counts.clear()
    }
}
