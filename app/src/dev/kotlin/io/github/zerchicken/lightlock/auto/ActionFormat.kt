package io.github.zerchicken.lightlock.auto

import io.github.zerchicken.lightlock.recorder.JsonObj
import java.util.Locale

/** What happened when one scripted action was played. */
data class ActionRecord(
    val action: AutoAction,
    val ok: Boolean,
    /** How it was done: `action` (accessibility click), `tap` (gesture), `already`, `backN`... */
    val via: String? = null,
    /** Why it failed: `notFound`, `notInstagram`, `cancelled`, `rejected`... */
    val why: String? = null,
    /** Time the action took, in ms. */
    val ms: Long = 0,
)

/** The `a` line of a session: one scripted action, with its target and outcome. Never any text. */
object ActionFormat {
    fun line(t: Long, rec: ActionRecord): String {
        val o = JsonObj().str("k", "a").long("t", t).str("do", rec.action.kind)
        when (val a = rec.action) {
            is AutoAction.Click -> o.str("id", a.id)
            is AutoAction.SetText -> o.str("id", a.id).int("len", a.value.length)
            is AutoAction.Tap -> o.raw("x", fraction(a.x)).raw("y", fraction(a.y))
            is AutoAction.BarItem -> o.int("item", a.index)
            is AutoAction.Swipe -> o.str("dir", a.direction.name.lowercase(Locale.ROOT))
            is AutoAction.Wait -> o.long("wait", a.ms)
            is AutoAction.Expect -> o.str("exp", a.check.spec).long("to", a.timeoutMs)
            is AutoAction.Rules -> o.str("rules", a.spec)
            AutoAction.ToMain, AutoAction.Back, AutoAction.Snapshot,
            AutoAction.Await, AutoAction.Launch, AutoAction.Home,
            -> Unit
        }
        o.bool("ok", rec.ok).str("via", rec.via).str("why", rec.why).long("ms", rec.ms)
        return o.toString()
    }

    private fun fraction(v: Float): String = String.format(Locale.ROOT, "%.3f", v)
}
