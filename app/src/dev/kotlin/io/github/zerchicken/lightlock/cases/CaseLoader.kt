package io.github.zerchicken.lightlock.cases

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Parses the cases.json asset. Entries without an id are skipped; missing fields become "". */
object CaseLoader {
    fun parse(json: String): List<Case> =
        Json.parseToJsonElement(json).jsonArray.mapNotNull { element ->
            val o = element.jsonObject
            val id = o.string("id")
            if (id.isEmpty()) {
                null
            } else {
                Case(
                    id = id,
                    scenario = o.string("scenario"),
                    expected = o.string("expected"),
                    priority = o.string("priority"),
                    toValidate = o.string("toValidate"),
                    category = o.string("category"),
                    observed = o.string("observed"),
                )
            }
        }

    private fun JsonObject.string(key: String): String =
        get(key)?.jsonPrimitive?.contentOrNull.orEmpty()
}
