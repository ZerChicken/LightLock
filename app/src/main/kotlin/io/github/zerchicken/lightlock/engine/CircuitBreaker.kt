package io.github.zerchicken.lightlock.engine

/**
 * Stops the engine from fighting Instagram in a loop: after [maxActions] actions within
 * [windowMs], it refuses any action for [pauseMs] (docs/DESIGN.md, ROB-02). Times are in
 * milliseconds on any steady clock, as long as the caller always uses the same one.
 */
class CircuitBreaker(
    private val maxActions: Int = 3,
    private val windowMs: Long = 2_000,
    private val pauseMs: Long = 60_000,
) {
    private val recent = ArrayDeque<Long>()
    private var pausedUntil: Long? = null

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
        if (recent.size >= maxActions) {
            pausedUntil = now + pauseMs
            recent.clear()
        }
        return true
    }
}
