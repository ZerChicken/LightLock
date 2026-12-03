package io.github.zerchicken.lightlock.auto

import io.github.zerchicken.lightlock.routes.Route
import io.github.zerchicken.lightlock.routes.RouteStep
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The actions that play one case. */
data class AutoStep(val caseId: String, val actions: List<AutoAction>)

/** A chain of scripted cases, recorded as one session named after [id]. */
data class AutoRoute(val id: String, val title: String, val steps: List<AutoStep>) {
    /** The same chain as a [Route], so the recorder writes one marker per case. */
    fun toRoute(): Route = Route(id, title, "", steps.map { RouteStep(it.caseId, "") })
}

/**
 * Parses assets/auto.json. Actions are strings: `toMain`, `back`, `snapshot`, `click:<view id>`,
 * `wait:<ms>`, `tap:<x>,<y>` (fractions), `swipe:<up|down|left|right>`, `setText:<view id>=<value>`.
 * A view id without a package prefix is an Instagram id. Throws [IllegalArgumentException] on bad input.
 */
object AutoScripts {
    const val MAX_WAIT_MS = 15_000L
    const val MAX_TEXT_LENGTH = 40

    fun parse(json: String): List<AutoRoute> =
        Json.parseToJsonElement(json).jsonArray.map { element ->
            val o = element.jsonObject
            val id = o.string("id")
            require(id.isNotEmpty()) { "auto route without id" }
            val steps = o["steps"]?.jsonArray?.map { step ->
                val s = step.jsonObject
                val caseId = s.string("case")
                require(caseId.isNotEmpty()) { "step without case in $id" }
                val actions = s["actions"]?.jsonArray?.map { action(it.jsonPrimitive.content, "$id/$caseId") }
                    ?: emptyList()
                require(actions.isNotEmpty()) { "no actions for $caseId" }
                AutoStep(caseId, actions)
            } ?: emptyList()
            require(steps.isNotEmpty()) { "auto route $id has no steps" }
            AutoRoute(id, o.string("title"), steps)
        }

    fun action(spec: String, where: String = ""): AutoAction {
        val verb = spec.substringBefore(':')
        val arg = if (spec.contains(':')) spec.substringAfter(':') else ""
        val at = if (where.isEmpty()) spec else "$where: $spec"
        return when (verb) {
            "toMain" -> AutoAction.ToMain
            "back" -> AutoAction.Back
            "snapshot" -> AutoAction.Snapshot
            "click" -> AutoAction.Click(arg.also { require(it.isNotEmpty()) { "click needs an id ($at)" } })
            "wait" -> {
                val ms = arg.toLongOrNull()
                require(ms != null && ms in 1..MAX_WAIT_MS) { "wait must be 1..$MAX_WAIT_MS ms ($at)" }
                AutoAction.Wait(ms)
            }
            "tap" -> {
                val parts = arg.split(',')
                val x = parts.getOrNull(0)?.toFloatOrNull()
                val y = parts.getOrNull(1)?.toFloatOrNull()
                require(parts.size == 2 && x != null && y != null && x in 0f..1f && y in 0f..1f) {
                    "tap needs x,y between 0 and 1 ($at)"
                }
                AutoAction.Tap(x, y)
            }
            "swipe" -> AutoAction.Swipe(
                Direction.entries.firstOrNull { it.name.equals(arg, ignoreCase = true) }
                    ?: throw IllegalArgumentException("swipe needs up, down, left or right ($at)"),
            )
            "setText" -> {
                val id = arg.substringBefore('=')
                val value = arg.substringAfter('=', "")
                require(id.isNotEmpty() && arg.contains('=') && value.length <= MAX_TEXT_LENGTH) {
                    "setText needs <id>=<short value> ($at)"
                }
                AutoAction.SetText(id, value)
            }
            else -> throw IllegalArgumentException("unknown action '$verb' ($at)")
        }
    }

    /** Rough run time: the waits plus about 0.4 s of overhead per action (measured on the A23). */
    fun estimatedMs(steps: List<AutoStep>): Long =
        steps.sumOf { step -> step.actions.sumOf { (it as? AutoAction.Wait)?.ms ?: 0L } + step.actions.size * 400L }

    private fun JsonObject.string(key: String): String = get(key)?.jsonPrimitive?.contentOrNull.orEmpty()
}
