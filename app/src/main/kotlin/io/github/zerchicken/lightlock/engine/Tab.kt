package io.github.zerchicken.lightlock.engine

/** View ids of Instagram, with or without the package prefix. */
internal object ViewIds {
    const val PACKAGE = "com.instagram.android"
    const val PACKAGE_PREFIX = "$PACKAGE:id/"

    /** The id without its package prefix; null for a missing or empty id. */
    fun bare(viewId: String?): String? {
        if (viewId.isNullOrEmpty()) return null
        return viewId.removePrefix(PACKAGE_PREFIX)
    }
}

/**
 * The five bottom tabs of Instagram's current layout (seen on the A23, Instagram 457), told apart
 * by view id and never by label, which changes with the language. The ids are data (`assets/config.json`).
 */
enum class Tab(val allowed: Boolean) {
    HOME(allowed = false),
    REELS(allowed = false),
    MESSAGES(allowed = true),
    SEARCH(allowed = true),
    PROFILE(allowed = true),
    ;

    /** The tab's view id without the package prefix, from the configuration in force (`views.tabs`). */
    val viewId: String get() = Config.current.views.tabs.getValue(this)

    companion object {
        /** The tab behind a view id, with or without the package prefix; null for anything else. */
        fun fromViewId(viewId: String?): Tab? {
            val bare = ViewIds.bare(viewId) ?: return null
            return entries.firstOrNull { it.viewId == bare }
        }
    }
}
