package io.github.zerchicken.lightlock.auto

import io.github.zerchicken.lightlock.engine.Rule
import io.github.zerchicken.lightlock.engine.Tab

enum class Direction { UP, DOWN, LEFT, RIGHT }

/** What an [AutoAction.Expect] looks for. The view ids are Instagram's, never a displayed text. */
sealed interface Check {
    /** How the check is written in a script and in the session's `a` line, e.g. `tab=MESSAGES`. */
    val spec: String

    /** The tab with this value is the selected one. */
    data class TabIs(val tab: Tab) : Check {
        override val spec get() = "tab=${tab.name}"
    }

    /** A view with this id is showing. */
    data class ViewShown(val id: String) : Check {
        override val spec get() = "view=$id"
    }

    /** No view with this id is showing (Instagram is on screen). */
    data class ViewGone(val id: String) : Check {
        override val spec get() = "noview=$id"
    }

    /** The view with this id is showing and has the focus. */
    data class Focused(val id: String) : Check {
        override val spec get() = "focus=$id"
    }

    /** Instagram is no longer on screen. */
    data object Out : Check {
        override val spec get() = "out"
    }
}

/**
 * One scripted gesture of the automatic test run. Targets are view ids or screen fractions, never
 * displayed text: the run does not read anything Instagram shows.
 */
sealed interface AutoAction {
    /** Short name written in the session's action lines. */
    val kind: String

    /** What the report says when the action failed: the kind, and for a check what it looked for. */
    val label: String get() = kind

    /** Goes back to a screen with the bottom tab bar (presses Back while it is missing, up to 6 times). */
    data object ToMain : AutoAction {
        override val kind get() = "toMain"
    }

    /** Clicks the view with this id (or its nearest clickable ancestor, or taps its centre). */
    data class Click(val id: String) : AutoAction {
        override val kind get() = "click"
    }

    /**
     * Taps the item of the app's bottom bar at this position, counted from the left (YouTube: 0 Home, 1 Shorts,
     * 2 Create, 3 Subscriptions, 4 You). The item is found by the bar's own view id; if the bar is not found, the tap
     * goes where the item would be in a bar of five.
     */
    data class BarItem(val index: Int) : AutoAction {
        override val kind get() = "bar"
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

    /** Waits (20 s at most) until Instagram is on screen: it was just opened by the run's button. */
    data object Await : AutoAction {
        override val kind get() = "await"
    }

    /** Makes sure Instagram is on screen: nothing if it is, otherwise opens it (from the service) and waits. */
    data object Launch : AutoAction {
        override val kind get() = "launch"
    }

    /** Goes to the phone's home screen, which sends Instagram to the background. */
    data object Home : AutoAction {
        override val kind get() = "home"
    }

    /** Passes when [check] holds within [timeoutMs]; fails with what was seen instead. Engine tests use it. */
    data class Expect(val check: Check, val timeoutMs: Long) : AutoAction {
        override val kind get() = "expect"
        override val label get() = "expect ${check.spec}"
    }

    /**
     * Sets the blocking rules for the following actions: [reset] puts every rule back on first, then each
     * of [changes] switches a rule, and [master], if given, the master switch. [spec] is the text it was
     * written as. The run restores the user's own rules and master switch at its end.
     */
    data class Rules(
        val spec: String,
        val reset: Boolean,
        val changes: List<Pair<Rule, Boolean>>,
        val master: Boolean? = null,
    ) : AutoAction {
        override val kind get() = "rules"
    }
}
