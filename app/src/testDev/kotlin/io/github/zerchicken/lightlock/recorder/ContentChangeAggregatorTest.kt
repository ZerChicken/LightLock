package io.github.zerchicken.lightlock.recorder

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ContentChangeAggregatorTest {
    private val lines = ArrayList<String>()
    private val agg = ContentChangeAggregator { lines.add(it) }

    private fun parsed() = lines.map { Json.parseToJsonElement(it).jsonObject }

    @Test
    fun countsPerSecondAndSourceAndEmitsOnRollover() {
        agg.add(100, "a")
        agg.add(500, "a")
        agg.add(900, "b")
        assertEquals(0, lines.size)
        agg.add(1_200, "a") // new second: previous one is written
        val first = parsed()
        assertEquals(2, first.size)
        assertEquals("cc", first[0]["k"]!!.jsonPrimitive.content)
        assertEquals(0L, first[0]["t"]!!.jsonPrimitive.long)
        assertEquals("a", first[0]["id"]!!.jsonPrimitive.content)
        assertEquals(2, first[0]["c"]!!.jsonPrimitive.int)
        assertEquals(1, first[1]["c"]!!.jsonPrimitive.int)

        agg.flush()
        val all = parsed()
        assertEquals(3, all.size)
        assertEquals(1_000L, all[2]["t"]!!.jsonPrimitive.long)
    }

    @Test
    fun sourceWithoutIdHasNoIdKey() {
        agg.add(10, null)
        agg.flush()
        assertFalse(parsed().single().containsKey("id"))
    }

    @Test
    fun flushOnEmptyAggregatorWritesNothing() {
        agg.flush()
        assertEquals(0, lines.size)
    }

    @Test
    fun flushTwiceDoesNotRepeatLines() {
        agg.add(10, "a")
        agg.flush()
        agg.flush()
        assertEquals(1, lines.size)
    }
}
