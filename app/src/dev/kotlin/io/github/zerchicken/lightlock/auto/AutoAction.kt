package io.github.zerchicken.lightlock.auto

enum class Direction { UP, DOWN, LEFT, RIGHT }

/**
 * One scripted gesture of the automatic test run. Targets are view ids or screen fractions, never
 * displayed text: the run does not read anything Instagram shows.
 */
sealed interface AutoAction {
    /** Short name written in the session's action lines. */
    val kind: String

    /** Goes back to a screen with the bottom tab bar (presses Back while it is missing, up to 6 times). */
    data object ToMain : AutoAction {
        override val kind get() = "toMain"
    }

    /** Clicks the view with this id (or its nearest clickable ancestor, or taps its centre). */
    data class Click(val id: String) : AutoAction {
        override val kind get() = "click"
    }

    /** Taps at a position given as fractions of the screen width and height. */
    data class Tap(val x: Float, val y: Float) : AutoAction {
        override val kind get() = "tap"
    }

    data class Swipe(val direction: Direction) : AutoAction {
        override val kind get() = "swipe"
    }

    data object Back : AutoAction {
        override val kind get() = "back"
    }

    data class Wait(val ms: Long) : AutoAction {
        override val kind get() = "wait"
    }

    /** Takes a snapshot of the current screen (same as Volume up in a manual session). */
    data object Snapshot : AutoAction {
        override val kind get() = "snapshot"
    }

    /** Sets the content of an input field by id. [value] is written, never read back. */
    data class SetText(val id: String, val value: String) : AutoAction {
        override val kind get() = "setText"
    }
}
