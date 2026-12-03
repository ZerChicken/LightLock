package io.github.zerchicken.lightlock.cases

import java.util.Locale

/** Null means "no restriction" for category, priority and status. */
data class CaseFilter(
    val category: String? = null,
    val priority: String? = null,
    val status: CaseStatus? = null,
    val query: String = "",
)

fun List<Case>.filtered(filter: CaseFilter, statusOf: (String) -> CaseStatus): List<Case> {
    val needle = filter.query.trim().lowercase(Locale.ROOT)
    return filter {
        (filter.category == null || it.category == filter.category) &&
            (filter.priority == null || it.priority == filter.priority) &&
            (filter.status == null || statusOf(it.id) == filter.status) &&
            (
                needle.isEmpty() ||
                    it.id.lowercase(Locale.ROOT).contains(needle) ||
                    it.scenario.lowercase(Locale.ROOT).contains(needle)
                )
    }
}
