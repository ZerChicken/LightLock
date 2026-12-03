package io.github.zerchicken.lightlock.cases

/** Session files are named `<CASE-ID>_<yyyyMMdd-HHmmss>.jsonl`; ids may themselves contain `_`. */
object SessionNames {
    fun caseIdOf(fileName: String): String =
        fileName.removeSuffix(".jsonl").substringBeforeLast('_', missingDelimiterValue = "")

    /**
     * Sessions per case. A route session (named after the route id) also counts for every case
     * of that route, given in [routes] as route id -> case ids.
     */
    fun countByCase(fileNames: List<String>, routes: Map<String, List<String>> = emptyMap()): Map<String, Int> {
        val counts = HashMap<String, Int>()
        for (name in fileNames) {
            if (!name.endsWith(".jsonl")) continue
            val id = caseIdOf(name)
            counts.merge(id, 1, Int::plus)
            routes[id]?.forEach { counts.merge(it, 1, Int::plus) }
        }
        return counts
    }
}
