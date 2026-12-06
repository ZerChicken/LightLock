package io.github.zerchicken.lightlock.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class MiniJsonTest {
    private fun refused(text: String) {
        try {
            MiniJson.parse(text)
            fail("should have been refused: $text")
        } catch (_: MiniJson.JsonException) {
        }
    }

    @Test
    fun readsEveryKindOfValue() {
        val v = MiniJson.parse("""{"a": [1, -2, 3.5, 1e2, true, false, null, "x"], "b": {"c": "d"}}""") as Map<*, *>
        assertEquals(listOf(1L, -2L, 3.5, 100.0, true, false, null, "x"), v["a"])
        assertEquals(mapOf("c" to "d"), v["b"])
    }

    @Test
    fun readsEscapes() {
        assertEquals("a\"b\\c/d\n\t\u00e9", MiniJson.parse("\"a\\\"b\\\\c\\/d\\n\\t\\u00e9\""))
    }

    @Test
    fun readsEmptyContainersAndSpaces() {
        assertEquals(emptyMap<String, Any?>(), MiniJson.parse(" {\n} "))
        assertEquals(emptyList<Any?>(), MiniJson.parse("[ ]"))
        assertNull(MiniJson.parse("null"))
    }

    @Test
    fun refusesWhatIsNotJson() {
        refused("")
        refused("{")
        refused("[1,]")
        refused("{\"a\":1,}")
        refused("{'a':1}")
        refused("{\"a\":1} x")
        refused("01")
        refused("1.")
        refused("-")
        refused("tru")
        refused("\"a\nb\"")
        refused("\"\\x\"")
        refused("\"\\u12\"")
    }

    @Test
    fun refusesDuplicateKeys() = refused("""{"a":1,"a":2}""")

    @Test
    fun refusesTooDeepNesting() {
        refused("[".repeat(MiniJson.MAX_DEPTH + 2) + "]".repeat(MiniJson.MAX_DEPTH + 2))
        assertTrue(MiniJson.parse("[".repeat(MiniJson.MAX_DEPTH) + "]".repeat(MiniJson.MAX_DEPTH)) is List<*>)
    }

    @Test
    fun refusesAnIntegerThatDoesNotFit() = refused("99999999999999999999")
}
