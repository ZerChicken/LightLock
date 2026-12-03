package io.github.zerchicken.lightlock.recorder

enum class KeyCommand { MARKER, SNAPSHOT }

/**
 * Decides what a hardware key press means while a session records: Volume down puts a marker,
 * Volume up asks for a snapshot. A press is swallowed (so the system does not change the volume)
 * only if it started while Instagram was in the foreground; its repeats and its release are then
 * swallowed too. Pure logic, no Android types, so it is unit-tested on the JVM.
 */
class VolumeKeyMapper {
    class Decision(val consume: Boolean, val command: KeyCommand?)

    private val swallowed = HashSet<Int>()

    /** [foreground] is only evaluated for the first press of a key (it costs an IPC call). */
    fun onKey(keyCode: Int, action: Int, repeatCount: Int, foreground: () -> Boolean): Decision {
        if (keyCode != KEYCODE_VOLUME_UP && keyCode != KEYCODE_VOLUME_DOWN) return PASS
        return when {
            action == ACTION_DOWN && repeatCount == 0 ->
                if (foreground()) {
                    swallowed.add(keyCode)
                    Decision(true, if (keyCode == KEYCODE_VOLUME_DOWN) KeyCommand.MARKER else KeyCommand.SNAPSHOT)
                } else {
                    swallowed.remove(keyCode)
                    PASS
                }
            action == ACTION_DOWN -> Decision(keyCode in swallowed, null)
            action == ACTION_UP -> Decision(swallowed.remove(keyCode), null)
            else -> PASS
        }
    }

    fun reset() = swallowed.clear()

    private companion object {
        // Values of android.view.KeyEvent constants, duplicated to keep this class free of Android types.
        const val KEYCODE_VOLUME_UP = 24
        const val KEYCODE_VOLUME_DOWN = 25
        const val ACTION_DOWN = 0
        const val ACTION_UP = 1

        val PASS = Decision(false, null)
    }
}
