package io.github.zerchicken.lightlock.update.core

/**
 * Notices when a downloaded configuration keeps tripping the circuit breaker, which is how a bad one
 * (a view id that no longer matches, a duration that makes the engine fight Instagram) would show.
 * [maxTrips] trips within [windowMs] while a downloaded configuration is in force, and it is given up:
 * the app goes back to the one built in, and that version is not taken again.
 *
 * The clock is explicit, as in the engine, so that this stays testable.
 */
class ConfigGuard(
    private val maxTrips: Int = 3,
    private val windowMs: Long = 10 * 60_000L,
) {
    private val trips = ArrayDeque<Long>()

    /** Records a trip at [now]; true when the downloaded configuration should be given up. */
    fun onTrip(now: Long, fromDownload: Boolean): Boolean {
        if (!fromDownload) {
            trips.clear()
            return false
        }
        trips.addLast(now)
        while (trips.isNotEmpty() && now - trips.first() > windowMs) trips.removeFirst()
        if (trips.size < maxTrips) return false
        trips.clear()
        return true
    }

    /** A new configuration came into force: what was counted belonged to the previous one. */
    fun reset() = trips.clear()
}
