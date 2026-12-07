package io.github.zerchicken.lightlock.engine

/** What the YouTube engine asks of its host: nothing, or one press of the system Back button. */
enum class ShortsMove { NONE, BACK }

/**
 * The decisions for YouTube's Shorts, pure logic with explicit time like [Engine]: the host tells it what it
 * sees (a click, a window, a look for the Shorts player, a scroll in the player) and carries out what it answers.
 *
 * Two rules, both ending in a single Back (which returns to Home, or to wherever the short was opened from):
 *  - [Rule.SHORTS_TAB]: a player that shows up just after a tap on the bottom bar is the Shorts tab, and is closed;
 *  - [Rule.ONE_SHORT]: any other way in (a shelf of Home, a link, a message) lets one short be watched, and going
 *    on to the next one closes the player.
 * If the way in cannot be told, the second rule is what remains: the first swipe ends it.
 *
 * Nothing is read but view ids; the engine never learns what the screen says. Not measured on a real
 * YouTube yet: the host's ids and thresholds are the first guess, and the development edition traces what it saw.
 */
class ShortsEngine(
    /** A player that came with a tap on the bar must still be there this long before the tab rule closes it. */
    private val confirmMs: Long = 250,
    /** A tap on the bottom bar counts as the way in for this long. */
    private val tabWindowMs: Long = 2_500,
    /** Scrolls this soon after the player opened are the pager settling, not the user. */
    private val settleMs: Long = 700,
    /** After a Back, what the closing player still sends is ignored for this long. */
    private val guardMs: Long = 2_000,
    /** A Back that left the player on screen is repeated once, after this long. */
    private val retryMs: Long = 900,
    /** Time between two looks for the player while the host is looking. */
    val probeIntervalMs: Long = 250,
    /** How long the host keeps looking after a click or a window change. */
    private val probeWindowMs: Long = 2_500,
    /** Scrolls of other lists, in a row, after which the host checks that the player is still there. */
    private val strayLimit: Int = 3,
    private val breaker: CircuitBreaker = CircuitBreaker(),
) {
    /** The rules in force; the host swaps in the new set whenever the user changes one. */
    @Volatile
    var rules: BlockingRules = BlockingRules()

    private var barTapAt: Long? = null
    private var probeUntil: Long? = null
    private var firstSeenAt: Long? = null
    private var openedAt = 0L
    private var backAt: Long? = null
    private var retriesLeft = 0
    private var guardUntil: Long? = null
    private var strays = 0
    private var pausePending = false

    /** True from the moment a Shorts player was seen until it is seen gone. */
    var sessionOpen = false
        private set

    /** Whether any YouTube rule is on: with none, the host has nothing to ask. */
    fun active(): Boolean = rules.isOn(Rule.SHORTS_TAB) || rules.isOn(Rule.ONE_SHORT)

    /** Whether clicks are of interest. */
    fun wantsClicks(): Boolean = active()

    /** Whether scrolls are of interest: only while a player is known to be open. */
    fun wantsScrolls(): Boolean = sessionOpen && active()

    /** True while the host should be looking for the player every [probeIntervalMs]. */
    fun isProbing(now: Long): Boolean {
        val until = probeUntil ?: return false
        return now < until
    }

    /**
     * A click in YouTube; [onBar] says it was on the bottom bar. A tap on the bar is navigation: whatever
     * player was open is over or about to be, and one that shows up now is the tab's.
     */
    fun onClicked(onBar: Boolean, now: Long) {
        if (!active()) return
        if (onBar) {
            barTapAt = now
            sessionOpen = false
            firstSeenAt = null
            backAt = null
            retriesLeft = 0
            probeUntil = now + probeWindowMs
        } else if (!sessionOpen) {
            probeUntil = now + probeWindowMs
        }
    }

    /** A window of YouTube came to the front (opened from a link, a dialog...): a player may be showing. */
    fun onWindowShown(now: Long) {
        if (!active() || sessionOpen) return
        probeUntil = now + probeWindowMs
    }

    /** The host looked for the Shorts player: [visible] is what it found. */
    fun onProbe(visible: Boolean, now: Long): ShortsMove {
        if (!visible) {
            val closing = backAt != null
            playerGone()
            // After a Back there is nothing left to wait for; before a player has shown, the look goes on.
            if (closing) probeUntil = null
            return ShortsMove.NONE
        }
        if (!active()) return ShortsMove.NONE
        val sent = backAt
        if (sent != null) {
            // Still there after a Back: it may have been slow, or the Back went to something else. Once more.
            if (now - sent < retryMs || retriesLeft == 0) return ShortsMove.NONE
            retriesLeft--
            return sendBack(now, first = false)
        }
        if (sessionOpen) {
            probeUntil = null
            return ShortsMove.NONE
        }
        val tap = barTapAt
        val viaBar = tap != null && now - tap <= tabWindowMs && rules.isOn(Rule.SHORTS_TAB)
        if (!viaBar) {
            open(now)
            return ShortsMove.NONE
        }
        // Came with a tap on the bar: confirm that it stays (Home tapped from a player is still on screen for a moment).
        val first = firstSeenAt ?: now.also { firstSeenAt = it }
        if (now - first < confirmMs) {
            probeUntil = maxOf(probeUntil ?: 0L, now + probeIntervalMs * 2)
            return ShortsMove.NONE
        }
        open(first)
        return sendBack(now, first = true)
    }

    /**
     * A scroll of a list that looks like the Shorts pager, seen while a player is known to be open. [vertical]
     * is whether it went up or down; [fromIndex] and [toIndex] are the event's own values, -1 when it has none;
     * [playerVisible] is what the host just found when it looked. Going on to a second page closes the player.
     */
    fun onShortsScrolled(fromIndex: Int, toIndex: Int, vertical: Boolean, playerVisible: Boolean, now: Long): ShortsMove {
        if (!active()) return ShortsMove.NONE
        if (!playerVisible) {
            playerGone()
            return ShortsMove.NONE
        }
        strays = 0
        if (!sessionOpen) open(now)
        val guard = guardUntil
        if (guard != null && now < guard) return ShortsMove.NONE
        if (now - openedAt < settleMs) return ShortsMove.NONE
        if (!vertical) return ShortsMove.NONE
        val high = maxOf(fromIndex, toIndex)
        if (high in 0..0) return ShortsMove.NONE
        if (!rules.isOn(Rule.ONE_SHORT)) return ShortsMove.NONE
        return sendBack(now, first = true)
    }

    /**
     * A scroll of some other list while a player is believed open. After [strayLimit] in a row the host should look
     * for the player (and tell [onPlayerGone] if it is not there): the user may have left it unseen.
     */
    fun onStray(): Boolean {
        strays++
        if (strays < strayLimit) return false
        strays = 0
        return true
    }

    /** The player was looked for and is not there: the session is over. */
    fun onPlayerGone() = playerGone()

    /** True once after the breaker tripped, so that the user can be told why nothing happens for a while. */
    fun takePauseNotice(): Boolean {
        val pending = pausePending
        pausePending = false
        return pending
    }

    private fun open(at: Long) {
        sessionOpen = true
        openedAt = at
        firstSeenAt = null
        barTapAt = null
        probeUntil = null
        strays = 0
    }

    private fun playerGone() {
        sessionOpen = false
        firstSeenAt = null
        backAt = null
        retriesLeft = 0
        strays = 0
    }

    private fun sendBack(now: Long, first: Boolean): ShortsMove {
        if (!breaker.tryAct(now)) return ShortsMove.NONE
        if (breaker.isPaused(now)) pausePending = true
        if (first) retriesLeft = MAX_RETRIES
        backAt = now
        guardUntil = now + guardMs
        // Watch it go; if it does not, the look after [retryMs] asks again.
        probeUntil = now + retryMs + probeWindowMs
        return ShortsMove.BACK
    }

    private companion object {
        const val MAX_RETRIES = 1
    }
}
