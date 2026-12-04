package io.github.zerchicken.lightlock.engine

/**
 * Stops the engine from fighting Instagram in a loop: after [maxActions] actions within
 * [windowMs], it refuses any action for [pauseMs] (docs/DESIGN.md, ROB-02). Times are in
 * milliseconds on any steady clock, as long as the caller always uses the same one.
 *
 * Only actions nobody asked for should reach it: the engine does not count a redirect that follows
 * a tap or a swipe of the user, and takes it back with [forgive] when the tap turns up late.
 */
class CircuitBreaker(
    private val maxActions: Int = 4,
    private val windowMs: Long = 3_000,
    private val pauseMs: Long = 15_000,
) {
    private val recent = ArrayDeque<Long>()
    private var pausedUntil: Long? = null
    private var lastTripped = false

    init {
        require(maxActions > 0 && windowMs > 0 && pauseMs > 0)
    }

    /** True while actions are refused. */
    fun isPaused(now: Long): Boolean {
        val until = pausedUntil ?: return false
        if (now < until) return true
        pausedUntil = null
        return false
    }

    /** Asks leave to act. The action that reaches [maxActions] is allowed; the next ones are not. */
    fun tryAct(now: Long): Boolean {
        if (isPaused(now)) return false
        while (recent.isNotEmpty() && now - recent.first() > windowMs) recent.removeFirst()
        recent.addLast(now)
        lastTripped = recent.size >= maxActions
        if (lastTripped) pausedUntil = now + pauseMs
        return true
    }

    /**
     * Takes back the last allowed action: it turned out the user wanted it. If that action was the
     * one that tripped the breaker, the pause is lifted too.
     */
    fun forgive() {
        if (recent.isEmpty()) return
        recent.removeLast()
        if (lastTripped) {
            pausedUntil = null
            lastTripped = false
        }
    }
}
