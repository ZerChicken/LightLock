package io.github.zerchicken.lightlock.recorder

import android.content.Context
import android.os.SystemClock
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The last decisions of the blocking engine, kept in memory while the development edition's service runs: the
 * events it heard (view ids and window classes), the moves it asked for, how its clicks ended. It shows what
 * happens when Instagram is used for real, with no test running and no recording (the engine log is the only
 * record then). Codes only, never anything Instagram displays. Saved on request as a session (`MOTEUR_...`).
 */
object EngineLog {
    private class Entry(val uptime: Long, val wall: Long, val what: String, val detail: String)

    private const val MAX_ENTRIES = 600

    private val entries = ArrayDeque<Entry>()
    private val mutableCount = MutableStateFlow(0)

    /** How many decisions the log holds now. */
    val count: StateFlow<Int> = mutableCount.asStateFlow()

    /** Main thread only, like the engine host that calls it. */
    fun add(what: String, detail: String) {
        if (entries.size >= MAX_ENTRIES) entries.removeFirst()
        entries.addLast(Entry(SystemClock.uptimeMillis(), System.currentTimeMillis(), what, detail))
        mutableCount.value = entries.size
    }

    fun clear() {
        entries.clear()
        mutableCount.value = 0
    }

    /** Writes the log as a session file in [dir] and returns it; null if it is empty or cannot be written. */
    fun saveAsSession(context: Context, dir: File): File? {
        if (entries.isEmpty()) return null
        val first = entries.first()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        dir.mkdirs()
        val file = File(dir, "MOTEUR_$stamp.jsonl")
        val device = DeviceInfo.collect(context)
        val header = JsonObj().str("k", "hdr").int("fmt", 1).str("case", "MOTEUR").long("wallMs", first.wall)
            .str("model", device.model).int("sdk", device.sdk)
            .str("app", device.appVersionName).long("appCode", device.appVersionCode)
            .bool("engineLog", true)
        device.instagramCode?.let { code -> header.str("igName", device.instagramName).long("igCode", code) }
        device.youtubeCode?.let { code -> header.str("ytName", device.youtubeName).long("ytCode", code) }
        return try {
            file.bufferedWriter(Charsets.UTF_8).use { out ->
                out.write(header.toString())
                out.write("\n")
                for (entry in entries) {
                    val line = JsonObj().str("k", "eng").long("t", entry.uptime - first.uptime)
                        .long("wall", entry.wall).str("w", entry.what).str("d", entry.detail)
                    out.write(line.toString())
                    out.write("\n")
                }
                val duration = entries.last().uptime - first.uptime
                out.write(JsonObj().str("k", "end").long("t", duration).str("reason", "engine_log").toString())
                out.write("\n")
            }
            file
        } catch (e: IOException) {
            null
        }
    }
}
