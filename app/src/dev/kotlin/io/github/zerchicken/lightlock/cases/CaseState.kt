package io.github.zerchicken.lightlock.cases

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Status and free note the user attached to a case. */
data class CaseState(val status: CaseStatus = CaseStatus.TO_TEST, val note: String = "") {
    val isDefault: Boolean get() = status == CaseStatus.TO_TEST && note.isEmpty()
}

/** JSON form of the local case states: {"DEM-01":{"s":"ok","n":"note"}, ...}. */
object CaseStateCodec {
    fun encode(states: Map<String, CaseState>): String {
        val entries = states.filterValues { !it.isDefault }.toSortedMap().mapValues { (_, state) ->
            JsonObject(
                buildMap {
                    put("s", JsonPrimitive(state.status.key))
                    if (state.note.isNotEmpty()) put("n", JsonPrimitive(state.note))
                },
            )
        }
        return JsonObject(entries).toString()
    }

    /** Never throws: unreadable content gives an empty map (the file is a convenience, not a record). */
    fun decode(text: String): Map<String, CaseState> = try {
        Json.parseToJsonElement(text).jsonObject.mapValues { (_, value) ->
            val o = value.jsonObject
            CaseState(
                status = CaseStatus.fromKey(o["s"]?.jsonPrimitive?.contentOrNull),
                note = o["n"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            )
        }
    } catch (e: Exception) {
        emptyMap()
    }
}
