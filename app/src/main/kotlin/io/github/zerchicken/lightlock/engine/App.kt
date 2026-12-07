package io.github.zerchicken.lightlock.engine

/**
 * The apps LightLock limits. Each has its own switch and its own groups of rules ([Group.app]), and the
 * service listens to the package of an app only while that app's switch is on.
 */
enum class App(val packageName: String) {
    INSTAGRAM("com.instagram.android"),
    YOUTUBE("com.google.android.youtube"),
    ;

    companion object {
        /** The app with this package name, or null for any other. */
        fun fromPackage(packageName: String?): App? = entries.firstOrNull { it.packageName == packageName }
    }
}
