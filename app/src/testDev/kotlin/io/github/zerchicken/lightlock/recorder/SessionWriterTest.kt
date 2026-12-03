package io.github.zerchicken.lightlock.recorder

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SessionWriterTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun newFile(): File = File(tmp.root, "session.jsonl")

    @Test
    fun writesLinesInOrderAndFinalLine() {
        val file = newFile()
        val writer = SessionWriter(file, maxBytes = 1_000_000)
        writer.append("one")
        writer.append("two")
        writer.close("end")
        assertEquals(listOf("one", "two", "end"), file.readLines())
        assertEquals(0L, writer.dropped)
    }

    @Test
    fun stopsAtTheSizeCapButStillWritesTheFinalLine() {
        val file = newFile()
        val writer = SessionWriter(file, maxBytes = 50)
        // 20 characters + newline = 21 bytes per line: the cap is crossed by the third line.
        val lines = (0 until 10).map { "L" + it.toString().padStart(2, '0') + "x".repeat(17) }
        lines.forEach { writer.append(it) }
        writer.close("end")

        val read = file.readLines()
        assertEquals(lines.take(3) + "{\"k\":\"cap\",\"bytes\":63}" + "end", read)
    }
}
