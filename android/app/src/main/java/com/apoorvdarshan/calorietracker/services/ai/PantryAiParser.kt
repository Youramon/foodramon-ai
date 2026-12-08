package com.apoorvdarshan.calorietracker.services.ai

import com.apoorvdarshan.calorietracker.models.PantryCategory
import com.apoorvdarshan.calorietracker.models.PantryItemDraft
import com.apoorvdarshan.calorietracker.models.PantryLocation
import com.apoorvdarshan.calorietracker.models.PantryUnits
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate
import java.time.format.DateTimeFormatter

object PantryAiParser {

    fun textPrompt(description: String, today: LocalDate = LocalDate.now()): String = """
        Extract all purchased or available grocery/food items from the user's message so they can be saved in a local Pantry / Fridge inventory.
        Today's date is ${today.format(DateTimeFormatter.ISO_LOCAL_DATE)}.

        User message:
        $description

        Respond ONLY with JSON in this exact structure:
        {"items":[{"name":"Chicken breast","quantity":500,"unit":"g","location":"fridge","category":"protein","expires_in_days":4,"notes":null}]}

        Rules:
        - Keep item names concise and in the same language the user used (e.g. German if the user wrote in German, English if English).
        - quantity must be a positive number or null if unknown.
        - unit should be a standard short unit when clear (e.g. "g", "kg", "ml", "l", "pcs", "cans", "pack", "bottle", "jar", "bunch", "oz", "lb") or null.
        - location must be one of: "fridge", "freezer", "pantry". Infer sensibly (e.g. meat/dairy/fresh greens -> "fridge", frozen food -> "freezer", oats/pasta/canned/spices -> "pantry").
        - category must be one of: "produce", "protein", "dairy", "grains", "canned_dry", "spices_condiments", "beverages", "snacks", "other".
        - expires_in_days: optional integer estimate (1..3650) ONLY for perishable fresh/chilled items or when the user states an expiry; use null for shelf-stable pantry items or if unsure. Alternatively you may omit it.
        - notes: optional short note (e.g. "canned", "organic", "cooked leftovers") or null.
        - Ignore non-food items if mentioned incidentally unless clearly edible kitchen supplies.
        - If nothing edible is found, return {"items":[]}.
    """.trimIndent()

    fun imagePrompt(note: String?, today: LocalDate = LocalDate.now()): String = buildString {
        append(
            """
            Analyze these image(s) for a local Pantry / Fridge inventory.
            The image(s) may show:
            1) A supermarket / grocery receipt (Kassenbon / Einkaufszettel), OR
            2) Groceries, packaged foods, or an open fridge/pantry shelf.
            Today's date is ${today.format(DateTimeFormatter.ISO_LOCAL_DATE)}.

            Respond ONLY with JSON in this exact structure:
            {"items":[{"name":"Whole Milk","quantity":1,"unit":"l","location":"fridge","category":"dairy","expires_in_days":7,"notes":null}]}

            Rules:
            - For receipts: extract ONLY food and beverage items. Skip non-food items (bags, Pfand/bottle deposit, cleaning supplies, toiletries), store headers, taxes, discounts, subtotals, and payment lines. Expand abbreviated receipt names into clear readable food names (keep the receipt's language when clear).
            - For grocery/fridge photos: list each distinct visible food item once.
            - quantity: positive number if visible/stated on receipt or label (e.g. weight/volume or item count like 2x), or null if unclear.
            - unit: standard short unit ("g", "kg", "ml", "l", "pcs", "cans", "pack", "bottle", "jar", "bunch", "oz", "lb") or null.
            - location must be one of: "fridge", "freezer", "pantry".
            - category must be one of: "produce", "protein", "dairy", "grains", "canned_dry", "spices_condiments", "beverages", "snacks", "other".
            - expires_in_days: optional integer (1..3650) for fresh/perishable items when reasonable, otherwise null.
            - If no food items are recognizable, return {"items":[]}.
            """.trimIndent()
        )
        if (!note.isNullOrBlank()) {
            append("\n\nAdditional note from the user: ${note.trim()}")
        }
    }

    fun parseItems(raw: String, today: LocalDate = LocalDate.now()): List<PantryItemDraft> {
        val cleaned = stripMarkdownFences(raw)
        val array = extractItemsArray(cleaned) ?: throw AiError.InvalidResponse
        val drafts = array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val name = stringOrNull(obj["name"])?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val quantity = numberOrNull(obj["quantity"])?.takeIf { it > 0.0 }
            val unit = PantryUnits.normalize(stringOrNull(obj["unit"]))
            val location = PantryLocation.fromWire(stringOrNull(obj["location"]))
            val category = PantryCategory.fromWire(stringOrNull(obj["category"]))
            val explicitExpiresOn = stringOrNull(obj["expires_on"])?.let(::validIsoDateOrNull)
            val expiresInDays = numberOrNull(obj["expires_in_days"])?.toLong()?.takeIf { it in 1L..3_650L }
            val expiresOn = explicitExpiresOn ?: expiresInDays?.let {
                today.plusDays(it).format(DateTimeFormatter.ISO_LOCAL_DATE)
            }
            val notes = stringOrNull(obj["notes"])?.trim()?.takeIf { it.isNotEmpty() }
            PantryItemDraft(
                name = name,
                quantity = quantity,
                unit = unit,
                location = location,
                category = category,
                expiresOn = expiresOn,
                notes = notes
            )
        }
        if (drafts.isEmpty()) throw AiError.InvalidResponse
        return drafts
    }

    private fun extractItemsArray(cleaned: String): JsonArray? {
        runCatching { Json.parseToJsonElement(cleaned) }.getOrNull()?.let { root ->
            when (root) {
                is JsonArray -> return root
                is JsonObject -> (root["items"] as? JsonArray)?.let { return it }
                else -> Unit
            }
        }
        val objStart = cleaned.indexOf('{')
        val objEnd = cleaned.lastIndexOf('}')
        if (objStart >= 0 && objEnd > objStart) {
            val slice = cleaned.substring(objStart, objEnd + 1)
            runCatching { Json.parseToJsonElement(slice) }.getOrNull()?.let { elem ->
                ((elem as? JsonObject)?.get("items") as? JsonArray)?.let { return it }
            }
        }
        val arrStart = cleaned.indexOf('[')
        val arrEnd = cleaned.lastIndexOf(']')
        if (arrStart >= 0 && arrEnd > arrStart) {
            val slice = cleaned.substring(arrStart, arrEnd + 1)
            runCatching { Json.parseToJsonElement(slice) }.getOrNull()?.let { elem ->
                (elem as? JsonArray)?.let { return it }
            }
        }
        return null
    }

    private fun stripMarkdownFences(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val firstNewline = trimmed.indexOf('\n')
        if (firstNewline < 0) return trimmed.trim('`').trim()
        val body = trimmed.substring(firstNewline + 1)
        val closing = body.lastIndexOf("```")
        return (if (closing >= 0) body.substring(0, closing) else body).trim()
    }

    private fun stringOrNull(element: JsonElement?): String? {
        val primitive = element as? JsonPrimitive ?: return null
        if (primitive is JsonNull) return null
        return primitive.content.takeIf { it.isNotBlank() && it != "null" }
    }

    private fun numberOrNull(element: JsonElement?): Double? {
        val primitive = element as? JsonPrimitive ?: return null
        if (primitive is JsonNull) return null
        return primitive.content.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    private fun validIsoDateOrNull(raw: String): String? =
        runCatching { LocalDate.parse(raw.trim(), DateTimeFormatter.ISO_LOCAL_DATE).format(DateTimeFormatter.ISO_LOCAL_DATE) }.getOrNull()
}
