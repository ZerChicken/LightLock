package io.github.zerchicken.lightlock.accessibility

import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo

/** Structural helpers shared by event extraction and snapshots. Nothing here reads displayed text. */
internal object NodeSupport {
    /**
     * One letter per true flag: c clickable, l long-clickable, s selected, f focused,
     * F focusable, r scrollable, v visible-to-user, e enabled, k checked, i important.
     */
    fun flags(node: AccessibilityNodeInfo): String {
        val sb = StringBuilder()
        if (node.isClickable) sb.append('c')
        if (node.isLongClickable) sb.append('l')
        if (node.isSelected) sb.append('s')
        if (node.isFocused) sb.append('f')
        if (node.isFocusable) sb.append('F')
        if (node.isScrollable) sb.append('r')
        if (node.isVisibleToUser) sb.append('v')
        if (node.isEnabled) sb.append('e')
        if (node.isChecked) sb.append('k')
        if (node.isImportantForAccessibility) sb.append('i')
        return sb.toString()
    }

    fun bounds(node: AccessibilityNodeInfo): Rect = Rect().also { node.getBoundsInScreen(it) }

    /** Nodes must be recycled below API 33; from 33 on the call is a no-op and deprecated. */
    @Suppress("DEPRECATION")
    fun recycle(node: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) node.recycle()
    }
}
