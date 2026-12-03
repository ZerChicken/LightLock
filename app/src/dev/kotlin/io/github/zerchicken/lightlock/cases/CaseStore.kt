package io.github.zerchicken.lightlock.cases

import android.content.Context
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Local status and note per case, kept in one small JSON file in the app's private storage. */
object CaseStore {
    private lateinit var file: File
    private val mutableStates = MutableStateFlow<Map<String, CaseState>>(emptyMap())
    val states: StateFlow<Map<String, CaseState>> = mutableStates.asStateFlow()

    fun init(context: Context) {
        file = File(context.applicationContext.filesDir, "case_state.json")
        mutableStates.value = if (file.exists()) CaseStateCodec.decode(file.readText(Charsets.UTF_8)) else emptyMap()
    }

    fun stateOf(id: String): CaseState = mutableStates.value[id] ?: CaseState()

    fun update(id: String, change: (CaseState) -> CaseState) {
        val next = mutableStates.value + (id to change(stateOf(id)))
        mutableStates.value = next
        save(next)
    }

    /** Marks every listed case still "to test" as "in progress", with a single write. */
    fun markStarted(ids: List<String>) {
        var next = mutableStates.value
        for (id in ids) {
            val state = next[id] ?: CaseState()
            if (state.status == CaseStatus.TO_TEST) next = next + (id to state.copy(status = CaseStatus.IN_PROGRESS))
        }
        if (next === mutableStates.value) return
        mutableStates.value = next
        save(next)
    }

    private fun save(states: Map<String, CaseState>) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        try {
            tmp.writeText(CaseStateCodec.encode(states), Charsets.UTF_8)
            if (!tmp.renameTo(file)) tmp.copyTo(file, overwrite = true)
        } catch (e: IOException) {
            // Losing a status is annoying but never worth crashing the app for.
        }
    }
}
