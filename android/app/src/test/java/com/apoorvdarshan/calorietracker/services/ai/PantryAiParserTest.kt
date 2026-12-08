package com.apoorvdarshan.calorietracker.services.ai

import com.apoorvdarshan.calorietracker.models.FoodProductMetadata
import com.apoorvdarshan.calorietracker.models.PantryBarcodeMapper
import com.apoorvdarshan.calorietracker.models.PantryCategory
import com.apoorvdarshan.calorietracker.models.PantryLocation
import com.apoorvdarshan.calorietracker.models.ServingUnitOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

class PantryAiParserTest {
    private val today = LocalDate.of(2026, 10, 17)

    @Test
    fun parsesRawJsonObjectAndResolvesExpiresInDays() {
        val raw = """
            {"items":[
              {"name":"Chicken breast","quantity":500,"unit":"g","location":"fridge","category":"protein","expires_in_days":4,"notes":"organic"},
              {"name":"Chickpeas","quantity":2,"unit":"cans","location":"pantry","category":"canned_dry","expires_in_days":null}
            ]}
        """.trimIndent()

        val items = PantryAiParser.parseItems(raw, today)
        assertEquals(2, items.size)

        val chicken = items[0]
        assertEquals("Chicken breast", chicken.name)
        assertEquals(500.0, chicken.quantity!!, 0.001)
        assertEquals("g", chicken.unit)
        assertEquals(PantryLocation.FRIDGE, chicken.location)
        assertEquals(PantryCategory.PROTEIN, chicken.category)
        assertEquals("2026-10-21", chicken.expiresOn)
        assertEquals("organic", chicken.notes)

        val chickpeas = items[1]
        assertEquals(2.0, chickpeas.quantity!!, 0.001)
        assertEquals("cans", chickpeas.unit)
        assertEquals(PantryLocation.PANTRY, chickpeas.location)
        assertEquals(PantryCategory.CANNED_DRY, chickpeas.category)
        assertNull(chickpeas.expiresOn)
    }

    @Test
    fun parsesMarkdownFencesAndGermanReceiptUnits() {
        val raw = """
            Here are your groceries:
            ```json
            [
              {"name":"Hähnchenbrust","quantity":600,"unit":"gramm","location":"kühlschrank","category":"protein","expires_on":"2026-10-20"},
              {"name":"Tiefkühl-Erbsen","quantity":1,"unit":"packung","location":"gefrierfach","category":"produce"},
              {"name":"Eier","quantity":6,"unit":"stück","location":"fridge","category":"dairy"}
            ]
            ```
        """.trimIndent()

        val items = PantryAiParser.parseItems(raw, today)
        assertEquals(3, items.size)
        assertEquals(PantryLocation.FRIDGE, items[0].location)
        assertEquals("g", items[0].unit)
        assertEquals("2026-10-20", items[0].expiresOn)

        assertEquals(PantryLocation.FREEZER, items[1].location)
        assertEquals("pack", items[1].unit)
        assertEquals(PantryCategory.PRODUCE, items[1].category)

        assertEquals("pcs", items[2].unit)
        assertEquals(PantryCategory.DAIRY, items[2].category)
    }

    @Test
    fun rejectsMalformedOrEmptyResponses() {
        assertThrows(AiError.InvalidResponse::class.java) {
            PantryAiParser.parseItems("""{"items":[]}""", today)
        }
        assertThrows(AiError.InvalidResponse::class.java) {
            PantryAiParser.parseItems("not json at all", today)
        }
    }

    @Test
    fun barcodeMapperInfersPackageWeightLocationCategoryAndPer100gMacros() {
        val analysis = FoodAnalysis(
            name = "Bio Skyr Natur",
            calories = 62,
            protein = 11.0,
            carbs = 4.0,
            fat = 0.2,
            servingSizeGrams = 100.0,
            servingUnitOptions = listOf(ServingUnitOption(unit = "package", gramsPerUnit = 450.0)),
            productMetadata = FoodProductMetadata(
                barcode = "4012345678901",
                packageQuantity = "450 g",
                categories = listOf("Dairy", "Fermented milk products")
            )
        )

        val draft = PantryBarcodeMapper.fromFoodAnalysis(analysis, "4012345678901")
        assertEquals("Bio Skyr Natur", draft.name)
        assertEquals(450.0, draft.quantity!!, 0.001)
        assertEquals("g", draft.unit)
        assertEquals(PantryLocation.FRIDGE, draft.location)
        assertEquals(PantryCategory.DAIRY, draft.category)
        assertEquals("4012345678901", draft.barcode)
        assertEquals(62.0, draft.caloriesPer100g!!, 0.1)
        assertEquals(11.0, draft.proteinPer100g!!, 0.1)

        val multipack = PantryBarcodeMapper.parsePackageQuantity("6 x 330 ml")
        assertEquals(1.98, multipack!!.first, 0.001)
        assertEquals("l", multipack.second)
    }
}
