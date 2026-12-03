package io.github.zerchicken.lightlock.routes

/**
 * Where a recording is in its route. The first step starts with the session; each "next" press
 * (Volume down) starts the following one, and the press after the last step marks the end.
 */
class RouteRun(val route: Route) {
    /** Index of the step being played; equals the step count once the route is finished. */
    var index = 0
        private set

    val finished: Boolean get() = index >= route.steps.size

    val currentCaseId: String? get() = route.steps.getOrNull(index)?.caseId

    /** Steps started so far, the current one included. */
    val reached: Int get() = minOf(index + 1, route.steps.size)

    /** Moves to the next step (or to "finished"). Returns false if the route was already finished. */
    fun advance(): Boolean {
        if (finished) return false
        index++
        return true
    }
}
