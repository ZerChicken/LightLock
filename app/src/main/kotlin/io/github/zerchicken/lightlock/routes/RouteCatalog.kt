package io.github.zerchicken.lightlock.routes

import android.content.Context

/** The routes shipped in the app (assets/routes.json). */
object RouteCatalog {
    private var cached: List<Route>? = null

    fun load(context: Context): List<Route> = cached ?: synchronized(this) {
        cached ?: read(context).also { cached = it }
    }

    private fun read(context: Context): List<Route> {
        val text = context.assets.open("routes.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        return RouteLoader.parse(text)
    }
}
