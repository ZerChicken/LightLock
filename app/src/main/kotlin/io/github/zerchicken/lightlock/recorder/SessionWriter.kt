package io.github.zerchicken.lightlock.recorder

import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStreamWriter
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Appends JSON lines to a session file from a single background thread, so that the
 * accessibility callback (main thread) never waits for disk. Once [maxBytes] is reached,
 * further lines are dropped (and counted) and a `cap` line is written.
 */
class SessionWriter(val file: File, private val maxBytes: Long) {
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "lightlock-writer").apply { isDaemon = true }
    }
    private val out = BufferedWriter(OutputStreamWriter(FileOutputStream(file), Charsets.UTF_8), BUFFER_CHARS)

    @Volatile
    private var written = 0L

    @Volatile
    private var capped = false

    private var sinceFlush = 0

    /** Lines refused because the size cap was reached. Touched by the caller's thread only. */
    var dropped = 0L
        private set

    val bytesWritten: Long get() = written

    fun append(line: String, forceFlush: Boolean = false) {
        if (capped) {
            dropped++
            return
        }
        executor.execute {
            if (capped) return@execute
            try {
                out.write(line)
                out.write("\n")
                written += line.length + 1
                sinceFlush++
                if (forceFlush || sinceFlush >= FLUSH_EVERY_LINES) {
                    out.flush()
                    sinceFlush = 0
                }
                if (written >= maxBytes) {
                    capped = true
                    out.write("{\"k\":\"cap\",\"bytes\":$written}\n")
                    out.flush()
                }
            } catch (e: IOException) {
                capped = true
            }
        }
    }

    /** Writes the final line (even if capped), flushes and closes the file. */
    fun close(finalLine: String) {
        executor.execute {
            try {
                out.write(finalLine)
                out.write("\n")
                out.flush()
                out.close()
            } catch (e: IOException) {
                // The file is already unusable; nothing more to do.
            }
        }
        executor.shutdown()
        executor.awaitTermination(CLOSE_WAIT_SECONDS, TimeUnit.SECONDS)
    }

    private companion object {
        const val BUFFER_CHARS = 32 * 1024
        const val FLUSH_EVERY_LINES = 100
        const val CLOSE_WAIT_SECONDS = 3L
    }
}
