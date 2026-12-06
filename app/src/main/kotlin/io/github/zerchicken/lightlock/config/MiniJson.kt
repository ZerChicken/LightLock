package io.github.zerchicken.lightlock.config

/**
 * A small, strict JSON reader for the files LightLock downloads (configuration, update manifest). Not a
 * library on purpose: pure Kotlin, a few dozen lines to audit, and it refuses anything it does not need
 * (nesting beyond [MAX_DEPTH], control characters in strings, trailing text, duplicate keys).
 *
 * Gives `Map<String, Any?>`, `List<Any?>`, `String`, `Long`, `Double`, `Boolean` and null.
 */
object MiniJson {
    const val MAX_DEPTH = 8

    class JsonException(message: String) : Exception(message)

    fun parse(text: String): Any? {
        val reader = Reader(text)
        reader.skipSpace()
        val value = reader.value(0)
        reader.skipSpace()
        if (!reader.atEnd()) reader.fail("trailing text")
        return value
    }

    private class Reader(private val s: String) {
        private var i = 0

        fun atEnd() = i >= s.length

        fun fail(why: String): Nothing = throw JsonException("$why at $i")

        fun skipSpace() {
            while (i < s.length && (s[i] == ' ' || s[i] == '\n' || s[i] == '\r' || s[i] == '\t')) i++
        }

        private fun peek(): Char = if (i < s.length) s[i] else fail("unexpected end")

        private fun expect(c: Char) {
            if (peek() != c) fail("expected '$c'")
            i++
        }

        fun value(depth: Int): Any? {
            if (depth > MAX_DEPTH) fail("nested too deep")
            return when (val c = peek()) {
                '{' -> obj(depth)
                '[' -> array(depth)
                '"' -> string()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> if (c == '-' || c in '0'..'9') number() else fail("unexpected '$c'")
            }
        }

        private fun literal(word: String, result: Any?): Any? {
            if (!s.startsWith(word, i)) fail("bad literal")
            i += word.length
            return result
        }

        private fun obj(depth: Int): Map<String, Any?> {
            expect('{')
            val map = LinkedHashMap<String, Any?>()
            skipSpace()
            if (peek() == '}') {
                i++
                return map
            }
            while (true) {
                skipSpace()
                val key = string()
                skipSpace()
                expect(':')
                skipSpace()
                if (map.containsKey(key)) fail("duplicate key")
                map[key] = value(depth + 1)
                skipSpace()
                when (peek()) {
                    ',' -> i++
                    '}' -> {
                        i++
                        return map
                    }
                    else -> fail("expected ',' or '}'")
                }
            }
        }

        private fun array(depth: Int): List<Any?> {
            expect('[')
            val list = ArrayList<Any?>()
            skipSpace()
            if (peek() == ']') {
                i++
                return list
            }
            while (true) {
                skipSpace()
                list.add(value(depth + 1))
                skipSpace()
                when (peek()) {
                    ',' -> i++
                    ']' -> {
                        i++
                        return list
                    }
                    else -> fail("expected ',' or ']'")
                }
            }
        }

        private fun string(): String {
            expect('"')
            val sb = StringBuilder()
            while (true) {
                val c = peek()
                i++
                when {
                    c == '"' -> return sb.toString()
                    c < ' ' -> fail("control character in string")
                    c == '\\' -> {
                        when (val e = peek()) {
                            '"', '\\', '/' -> sb.append(e)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000c')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (i + 5 > s.length) fail("short \\u escape")
                                val hex = s.substring(i + 1, i + 5)
                                if (!hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) fail("bad \\u escape")
                                sb.append(hex.toInt(16).toChar())
                                i += 4
                            }
                            else -> fail("bad escape")
                        }
                        i++
                    }
                    else -> sb.append(c)
                }
            }
        }

        private fun number(): Any {
            val start = i
            if (peek() == '-') i++
            if (atEnd()) fail("bad number")
            if (peek() == '0') i++ else digits()
            var whole = true
            if (i < s.length && s[i] == '.') {
                whole = false
                i++
                digits()
            }
            if (i < s.length && (s[i] == 'e' || s[i] == 'E')) {
                whole = false
                i++
                if (i < s.length && (s[i] == '+' || s[i] == '-')) i++
                digits()
            }
            val text = s.substring(start, i)
            return if (whole) text.toLongOrNull() ?: fail("number out of range") else text.toDouble()
        }

        private fun digits() {
            val start = i
            while (i < s.length && s[i] in '0'..'9') i++
            if (i == start) fail("digits expected")
        }
    }
}
