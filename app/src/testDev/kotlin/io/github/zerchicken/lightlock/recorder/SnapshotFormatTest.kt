package io.github.zerchicken.lightlock.recorder

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SnapshotFormatTest {
    @Test
    fun lineIsValidJsonWithHeaderAndNodes() {
        val nodes = listOf(
            SnapshotNode(0, "android.widget.FrameLayout", null, "v", 0, 0, 1080, 2340, 2, null),
            SnapshotNode(
                1, "androidx.recyclerview.widget.RecyclerView", "com.instagram.android:id/list",
                "rvei", 0, 70, 1080, 2186, 12, CollectionDims(12, 1, false),
            ),
        )
        val o = Json.parseToJsonElement(SnapshotFormat.line(5000, 42, true, nodes)).jsonObject
        assertEquals("s", o["k"]!!.jsonPrimitive.content)
        assertEquals(5000L, o["t"]!!.jsonPrimitive.long)
        assertEquals(42L, o["ms"]!!.jsonPrimitive.long)
        assertEquals(2, o["n"]!!.jsonPrimitive.int)
        assertEquals(true, o["trunc"]!!.jsonPrimitive.boolean)

        val list = o["nodes"]!!.jsonArray
        assertEquals(2, list.size)
        val root = list[0].jsonObject
        assertFalse(root.containsKey("id"))
        assertFalse(root.containsKey("ci"))
        val recycler = list[1].jsonObject
        assertEquals("com.instagram.android:id/list", recycler["id"]!!.jsonPrimitive.content)
        assertEquals(1, recycler["d"]!!.jsonPrimitive.int)
        assertEquals(12, recycler["ci"]!!.jsonObject["r"]!!.jsonPrimitive.int)
        assertEquals(1080, recycler["b"]!!.jsonArray[2].jsonPrimitive.int)
    }

    @Test
    fun emptySnapshotStillParses() {
        val o = Json.parseToJsonElement(SnapshotFormat.line(0, 0, false, emptyList())).jsonObject
        assertEquals(0, o["nodes"]!!.jsonArray.size)
    }
}
