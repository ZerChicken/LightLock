package io.github.zerchicken.lightlock.routes

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Parses routes.json. Routes without an id or without any valid step are skipped. */
object RouteLoader {
    fun parse(json: String): List<Route> =
        Json.parseToJsonElement(json).jsonArray.mapNotNull { element ->
            val o = element.jsonObject
            val id = o.string("id")
            val steps = (o["steps"]?.jsonArray ?: emptyList()).mapNotNull { step ->
                val s = step.jsonObject
                val caseId = s.string("case")
                if (caseId.isEmpty()) null else RouteStep(caseId, s.string("hint"))
            }
            if (id.isEmpty() || steps.isEmpty()) null else Route(id, o.string("title"), o.string("prep"), steps)
        }

    private fun JsonObject.string(key: String): String = get(key)?.jsonPrimitive?.contentOrNull.orEmpty()
}
