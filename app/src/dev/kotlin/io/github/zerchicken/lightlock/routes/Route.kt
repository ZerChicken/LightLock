package io.github.zerchicken.lightlock.routes

/** One case to play inside a route, with an optional practical hint for this step. */
data class RouteStep(val caseId: String, val hint: String)

/**
 * An ordered chain of related cases recorded in one session (assets/routes.json).
 * [prep] is what to set up before pressing Start.
 */
data class Route(val id: String, val title: String, val prep: String, val steps: List<RouteStep>) {
    val caseIds: List<String> get() = steps.map { it.caseId }
}
