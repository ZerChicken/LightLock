package io.github.zerchicken.lightlock.cases

/** Local progress of a case on the test phone. [key] is what gets stored on disk. */
enum class CaseStatus(val key: String) {
    TO_TEST("todo"),
    IN_PROGRESS("doing"),
    OK("ok"),
    TO_FIX("fix"),
    DECISION("decision"),
    OUT_OF_SCOPE("out");

    companion object {
        fun fromKey(key: String?): CaseStatus = entries.firstOrNull { it.key == key } ?: TO_TEST
    }
}
