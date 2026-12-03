package io.github.zerchicken.lightlock.cases

/** One test case from docs/cases.csv (see scripts/cases-csv-to-json.py). */
data class Case(
    val id: String,
    val scenario: String,
    val expected: String,
    val priority: String,
    val toValidate: String,
    val category: String,
    val observed: String,
) {
    companion object {
        const val FREE_ID = "LIBRE"

        /** Pseudo-case for recordings that follow no scenario. */
        val FREE = Case(
            id = FREE_ID,
            scenario = "Enregistrement libre",
            expected = "",
            priority = "",
            toValidate = "",
            category = "",
            observed = "",
        )
    }
}
