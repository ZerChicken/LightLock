package io.github.zerchicken.lightlock.auto

import android.content.Context

/** The automatic scripts shipped in the app (assets/auto.json). */
object AutoCatalog {
    private var cached: List<AutoRoute>? = null

    fun load(context: Context): List<AutoRoute> = cached ?: synchronized(this) {
        cached ?: read(context).also { cached = it }
    }

    private fun read(context: Context): List<AutoRoute> {
        val text = context.assets.open("auto.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        return AutoScripts.parse(text)
    }
}
