package io.github.zerchicken.lightlock.export

import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Packs session files into one zip, entries named `sessions/<file name>`, sorted by name. */
object SessionZip {
    fun write(files: List<File>, out: OutputStream) {
        ZipOutputStream(out).use { zip ->
            for (file in files.sortedBy { it.name }) {
                val entry = ZipEntry("sessions/${file.name}").apply { time = file.lastModified() }
                zip.putNextEntry(entry)
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }
}
