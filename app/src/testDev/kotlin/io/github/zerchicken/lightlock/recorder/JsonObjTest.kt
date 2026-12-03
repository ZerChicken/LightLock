package io.github.zerchicken.lightlock.recorder

import org.junit.Assert.assertEquals
import org.junit.Test

class JsonObjTest {
    @Test
    fun emptyObject() {
        assertEquals("{}", JsonObj().toString())
    }

    @Test
    fun skipsNullStrings() {
        assertEquals("{\"n\":1}", JsonObj().str("s", null).int("n", 1).toString())
    }

    @Test
    fun escapesQuotesBackslashesAndControlCharacters() {
        val json = JsonObj().str("a", "x\"y\\z\n").toString()
        assertEquals("{\"a\":\"x\\\"y\\\\z\\u000a\"}", json)
    }

    @Test
    fun buildsNestedValues() {
        val inner = JsonObj().int("i", 2)
        val json = JsonObj()
            .raw("o", inner.toString())
            .ints("a", intArrayOf(1, 2, 3))
            .bool("b", true)
            .long("l", 5_000_000_000L)
            .toString()
        assertEquals("{\"o\":{\"i\":2},\"a\":[1,2,3],\"b\":true,\"l\":5000000000}", json)
    }

    @Test
    fun arrayOfObjects() {
        val array = JsonObj.array(listOf(JsonObj().int("a", 1), JsonObj().int("a", 2)))
        assertEquals("[{\"a\":1},{\"a\":2}]", array)
    }
}
