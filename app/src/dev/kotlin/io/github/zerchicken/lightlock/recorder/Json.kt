package io.github.zerchicken.lightlock.recorder

import java.util.Locale

/**
 * Minimal JSON object builder for JSON Lines output.
 *
 * Keys must be plain ASCII identifiers (they are not escaped). Null strings are skipped,
 * so callers can chain optional values without branching.
 */
class JsonObj {
    private val sb = StringBuilder("{")
    private var empty = true

    private fun key(name: String) {
        if (!empty) sb.append(',')
        empty = false
        sb.append('"').append(name).append("\":")
    }

    fun str(name: String, value: String?): JsonObj {
        if (value == null) return this
        key(name)
        appendQuoted(sb, value)
        return this
    }

    fun int(name: String, value: Int): JsonObj {
        key(name)
        sb.append(value)
        return this
    }

    fun long(name: String, value: Long): JsonObj {
        key(name)
        sb.append(value)
        return this
    }

    fun bool(name: String, value: Boolean): JsonObj {
        key(name)
        sb.append(value)
        return this
    }

    /** Appends an already valid JSON value (object, array, number). */
    fun raw(name: String, json: String): JsonObj {
        key(name)
        sb.append(json)
        return this
    }

    fun ints(name: String, values: IntArray): JsonObj =
        raw(name, values.joinToString(",", "[", "]"))

    fun strings(name: String, values: List<String>): JsonObj {
        key(name)
        sb.append('[')
        values.forEachIndexed { i, v ->
            if (i > 0) sb.append(',')
            appendQuoted(sb, v)
        }
        sb.append(']')
        return this
    }

    override fun toString(): String = sb.toString() + "}"

    companion object {
        fun array(items: List<JsonObj>): String = items.joinToString(",", "[", "]")

        fun appendQuoted(sb: StringBuilder, value: String) {
            sb.append('"')
            for (ch in value) {
                when {
                    ch == '"' -> sb.append("\\\"")
                    ch == '\\' -> sb.append("\\\\")
                    ch < ' ' -> sb.append("\\u").append(String.format(Locale.ROOT, "%04x", ch.code))
                    else -> sb.append(ch)
                }
            }
            sb.append('"')
        }
    }
}
