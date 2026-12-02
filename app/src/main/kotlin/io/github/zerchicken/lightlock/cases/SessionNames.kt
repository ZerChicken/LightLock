package io.github.zerchicken.lightlock.cases

/** Session files are named `<CASE-ID>_<yyyyMMdd-HHmmss>.jsonl`; ids may themselves contain `_`. */
object SessionNames {
    fun caseIdOf(fileName: String): String =
        fileName.removeSuffix(".jsonl").substringBeforeLast('_', missingDelimiterValue = "")

    fun countByCase(fileNames: List<String>): Map<String, Int> =
        fileNames.filter { it.endsWith(".jsonl") }
            .groupingBy { caseIdOf(it) }
            .eachCount()
}
