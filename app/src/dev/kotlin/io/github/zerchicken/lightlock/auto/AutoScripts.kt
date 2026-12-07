package io.github.zerchicken.lightlock.auto

import io.github.zerchicken.lightlock.engine.App
import io.github.zerchicken.lightlock.engine.Rule
import io.github.zerchicken.lightlock.engine.Tab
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

/**
 * A chain of scripted cases, recorded as one session named after [id], played in [app]. With [engine] the blocking
 * engine works during the route, and its decisions are written into the session (an engine test).
 */
data class AutoRoute(
    val id: String,
    val title: String,
    val steps: List<AutoStep>,
    val engine: Boolean = false,
    val app: App = App.INSTAGRAM,
) {
    /** The same chain as a [Route], so the recorder writes one marker per case. */
    fun toRoute(): Route = Route(id, title, "", steps.map { RouteStep(it.caseId, "") })
}

/**
 * Parses assets/auto.json. Actions are strings: `toMain`, `back`, `snapshot`, `click:<view id>`,
 * `wait:<ms>`, `tap:<x>,<y>` (fractions), `bar:<n>` (the n-th item of the bottom bar, YouTube), `swipe:<up|down|left|right>`, `setText:<view id>=<value>`, and for
 * the engine tests `await`, `launch`, `home`, `expect:<check>[@<ms>]` (checks: `tab=<TAB>`, `view=<id>`,
 * `noview=<id>`, `focus=<id>`, `out`) and `rules:<default,master=on|off,RULE=on|off,...>`.
 * `loop:<n>` ... `end` repeats the actions in between.
 * A route names its app with `"app": "youtube"` (Instagram when it does not). A view id without a package prefix
 * is an id of the route's app. Throws [IllegalArgumentException] on bad input.
 */
object AutoScripts {
    const val MAX_WAIT_MS = 15_000L
    const val MAX_TEXT_LENGTH = 40
    const val MAX_LOOP = 100
    const val MAX_BAR_INDEX = 6
    const val DEFAULT_EXPECT_MS = 3_000L
    const val MAX_EXPECT_MS = 20_000L

    fun parse(json: String): List<AutoRoute> =
        Json.parseToJsonElement(json).jsonArray.map { element ->
            val o = element.jsonObject
            val id = o.string("id")
            require(id.isNotEmpty()) { "auto route without id" }
            val steps = o["steps"]?.jsonArray?.map { step ->
                val s = step.jsonObject
                val caseId = s.string("case")
                require(caseId.isNotEmpty()) { "step without case in $id" }
                val actions = expandLoops(
                    s["actions"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList(),
                    "$id/$caseId",
                )
                require(actions.isNotEmpty()) { "no actions for $caseId" }
                AutoStep(caseId, actions)
            } ?: emptyList()
            require(steps.isNotEmpty()) { "auto route $id has no steps" }
            val appName = o["app"]?.jsonPrimitive?.contentOrNull
            val app = if (appName == null) {
                App.INSTAGRAM
            } else {
                App.entries.firstOrNull { it.name.equals(appName, ignoreCase = true) }
                    ?: throw IllegalArgumentException("unknown app '$appName' in $id")
            }
            AutoRoute(id, o.string("title"), steps, engine = o["engine"]?.jsonPrimitive?.contentOrNull == "true", app = app)
        }

    /**
     * Writes out `loop:<n>` ... `end` (no nesting): the actions in between are played n times. The player
     * itself only ever sees a flat list.
     */
    private fun expandLoops(specs: List<String>, where: String): List<AutoAction> {
        val out = ArrayList<AutoAction>()
        var body: ArrayList<AutoAction>? = null
        var times = 0
        for (spec in specs) {
            when {
                spec.startsWith("loop:") -> {
                    require(body == null) { "loops do not nest ($where)" }
                    times = spec.substringAfter(':').toIntOrNull() ?: 0
                    require(times in 1..MAX_LOOP) { "loop must repeat 1..$MAX_LOOP times ($where)" }
                    body = ArrayList()
                }
                spec == "end" -> {
                    val done = body ?: throw IllegalArgumentException("end without loop ($where)")
                    repeat(times) { out.addAll(done) }
                    body = null
                }
                else -> (body ?: out).add(action(spec, where))
            }
        }
        require(body == null) { "loop without end ($where)" }
        return out
    }

    fun action(spec: String, where: String = ""): AutoAction {
        val verb = spec.substringBefore(':')
        val arg = if (spec.contains(':')) spec.substringAfter(':') else ""
        val at = if (where.isEmpty()) spec else "$where: $spec"
        return when (verb) {
            "toMain" -> AutoAction.ToMain
            "back" -> AutoAction.Back
            "snapshot" -> AutoAction.Snapshot
            "await" -> AutoAction.Await
            "launch" -> AutoAction.Launch
            "home" -> AutoAction.Home
            "expect" -> expect(arg, at)
            "rules" -> rules(arg, at)
            "click" -> AutoAction.Click(arg.also { require(it.isNotEmpty()) { "click needs an id ($at)" } })
            "wait" -> {
                val ms = arg.toLongOrNull()
                require(ms != null && ms in 1..MAX_WAIT_MS) { "wait must be 1..$MAX_WAIT_MS ms ($at)" }
                AutoAction.Wait(ms)
            }
            "bar" -> {
                val index = arg.toIntOrNull()
                require(index != null && index in 0..MAX_BAR_INDEX) { "bar needs an item from 0 to $MAX_BAR_INDEX ($at)" }
                AutoAction.BarItem(index)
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

    private fun expect(arg: String, at: String): AutoAction.Expect {
        val timeout = if (arg.contains('@')) arg.substringAfterLast('@').toLongOrNull() else DEFAULT_EXPECT_MS
        require(timeout != null && timeout in 1..MAX_EXPECT_MS) { "expect timeout must be 1..$MAX_EXPECT_MS ms ($at)" }
        val check = arg.substringBeforeLast('@')
        val value = check.substringAfter('=', "")
        val parsed = when (check.substringBefore('=')) {
            "tab" -> Check.TabIs(
                Tab.entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
                    ?: throw IllegalArgumentException("unknown tab '$value' ($at)"),
            )
            "view" -> Check.ViewShown(value.also { require(it.isNotEmpty()) { "view needs an id ($at)" } })
            "noview" -> Check.ViewGone(value.also { require(it.isNotEmpty()) { "noview needs an id ($at)" } })
            "focus" -> Check.Focused(value.also { require(it.isNotEmpty()) { "focus needs an id ($at)" } })
            "out" -> Check.Out
            else -> throw IllegalArgumentException("unknown check '$check' ($at)")
        }
        return AutoAction.Expect(parsed, timeout)
    }

    private fun rules(arg: String, at: String): AutoAction.Rules {
        var reset = false
        var master: Boolean? = null
        val changes = ArrayList<Pair<Rule, Boolean>>()
        for (part in arg.split(',').map { it.trim() }.filter { it.isNotEmpty() }) {
            if (part == "default") {
                reset = true
                continue
            }
            val on = when (part.substringAfter('=', "")) {
                "on" -> true
                "off" -> false
                else -> throw IllegalArgumentException("rule needs =on or =off in '$part' ($at)")
            }
            val name = part.substringBefore('=')
            if (name == "master") {
                master = on
                continue
            }
            val rule = Rule.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
                ?: throw IllegalArgumentException("unknown rule in '$part' ($at)")
            changes.add(rule to on)
        }
        require(reset || master != null || changes.isNotEmpty()) { "rules needs default, master or RULE=on|off ($at)" }
        return AutoAction.Rules(arg, reset, changes, master)
    }

    /** Rough run time: the waits plus about 0.4 s of overhead per action (measured on the A23). */
    fun estimatedMs(steps: List<AutoStep>): Long =
        steps.sumOf { step -> step.actions.sumOf { cost(it) } + step.actions.size * 400L }

    private fun cost(action: AutoAction): Long = when (action) {
        is AutoAction.Wait -> action.ms
        is AutoAction.Expect -> minOf(action.timeoutMs, 1_500L)
        AutoAction.Launch, AutoAction.Await -> 3_000L
        else -> 0L
    }

    private fun JsonObject.string(key: String): String = get(key)?.jsonPrimitive?.contentOrNull.orEmpty()
}
