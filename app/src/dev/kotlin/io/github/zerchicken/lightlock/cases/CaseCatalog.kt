package io.github.zerchicken.lightlock.cases

import android.content.Context

/** The test cases shipped in the app (assets/cases.json), with the free-recording pseudo-case first. */
object CaseCatalog {
    private var cached: List<Case>? = null

    fun load(context: Context): List<Case> = cached ?: synchronized(this) {
        cached ?: read(context).also { cached = it }
    }

    private fun read(context: Context): List<Case> {
        val text = context.assets.open("cases.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        return listOf(Case.FREE) + CaseLoader.parse(text)
    }
}
