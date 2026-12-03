package io.github.zerchicken.lightlock.engine

/**
 * The five bottom tabs of Instagram's current layout (seen on the A23, Instagram 457), told apart
 * by view id and never by label, which changes with the language.
 */
enum class Tab(val viewId: String, val allowed: Boolean) {
    HOME("feed_tab", allowed = false),
    REELS("clips_tab", allowed = false),
    MESSAGES("direct_tab", allowed = true),
    SEARCH("search_tab", allowed = true),
    PROFILE("profile_tab", allowed = true),
    ;

    companion object {
        private const val PACKAGE_PREFIX = "com.instagram.android:id/"

        /** The tab behind a view id, with or without the package prefix; null for anything else. */
        fun fromViewId(viewId: String?): Tab? {
            if (viewId == null) return null
            val bare = viewId.removePrefix(PACKAGE_PREFIX)
            return entries.firstOrNull { it.viewId == bare }
        }
    }
}
