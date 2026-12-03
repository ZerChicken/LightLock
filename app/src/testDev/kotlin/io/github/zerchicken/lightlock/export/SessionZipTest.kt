package io.github.zerchicken.lightlock.export

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SessionZipTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun unzip(bytes: ByteArray): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                result[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
            }
        }
        return result
    }

    @Test
    fun packsFilesUnderSessionsSortedByName() {
        val b = File(folder.root, "B-2_20261202-210000.jsonl").apply { writeText("{\"k\":\"hdr\"}\n{\"k\":\"end\"}\n") }
        val a = File(folder.root, "A-1_20261202-205208.jsonl").apply { writeText("{\"k\":\"hdr\"}\n") }
        val out = ByteArrayOutputStream()
        SessionZip.write(listOf(b, a), out)
        val entries = unzip(out.toByteArray())
        assertEquals(listOf("sessions/A-1_20261202-205208.jsonl", "sessions/B-2_20261202-210000.jsonl"), entries.keys.toList())
        assertEquals("{\"k\":\"hdr\"}\n", entries["sessions/A-1_20261202-205208.jsonl"])
        assertEquals("{\"k\":\"hdr\"}\n{\"k\":\"end\"}\n", entries["sessions/B-2_20261202-210000.jsonl"])
    }

    @Test
    fun emptyListGivesAValidEmptyZip() {
        val out = ByteArrayOutputStream()
        SessionZip.write(emptyList(), out)
        assertEquals(emptyMap<String, String>(), unzip(out.toByteArray()))
    }
}
