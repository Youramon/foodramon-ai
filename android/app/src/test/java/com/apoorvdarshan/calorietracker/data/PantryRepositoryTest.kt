package com.apoorvdarshan.calorietracker.data

import com.apoorvdarshan.calorietracker.models.CoachMealIngredientUsage
import com.apoorvdarshan.calorietracker.models.CoachPantryProposalItem
import com.apoorvdarshan.calorietracker.models.CoachPreferenceProposal
import com.apoorvdarshan.calorietracker.models.CookingPreferences
import com.apoorvdarshan.calorietracker.models.PantryCategory
import com.apoorvdarshan.calorietracker.models.PantryFreshness
import com.apoorvdarshan.calorietracker.models.PantryItem
import com.apoorvdarshan.calorietracker.models.PantryItemDraft
import com.apoorvdarshan.calorietracker.models.PantryLocation
import com.apoorvdarshan.calorietracker.models.RecipeDetailLevel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class PantryRepositoryTest {
    private class MemoryPantryStore : PantryStore {
        private val itemsFlow = MutableStateFlow<List<PantryItem>>(emptyList())
        private val prefsFlow = MutableStateFlow(CookingPreferences())

        override val pantryItems: Flow<List<PantryItem>> = itemsFlow
        override val cookingPreferences: Flow<CookingPreferences> = prefsFlow

        override suspend fun updatePantryItems(transform: (List<PantryItem>) -> List<PantryItem>): List<PantryItem> {
            val next = transform(itemsFlow.value)
            itemsFlow.value = next
            return next
        }

        override suspend fun updateCookingPreferences(transform: (CookingPreferences) -> CookingPreferences): CookingPreferences {
            val next = transform(prefsFlow.value)
            prefsFlow.value = next
            return next
        }
    }

    private val now = Instant.parse("2026-10-17T10:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    @Test
    fun addingCompatibleUnitsMergesAndKeepsEarlierExpiry() = runBlocking {
        val repo = PantryRepository(MemoryPantryStore(), clock)

        repo.addItems(
            listOf(
                PantryItemDraft(
                    name = "Chicken breast",
                    quantity = 500.0,
                    unit = "gramm",
                    location = PantryLocation.FRIDGE,
                    category = PantryCategory.PROTEIN,
                    expiresOn = "2026-10-22"
                )
            )
        )
        repo.addItems(
            listOf(
                PantryItemDraft(
                    name = "  chicken breast ",
                    quantity = 0.5,
                    unit = "kg",
                    location = PantryLocation.FRIDGE,
                    category = PantryCategory.PROTEIN,
                    expiresOn = "2026-10-19"
                )
            )
        )

        val stored = repo.snapshot().single()
        assertEquals("Chicken breast", stored.name)
        assertEquals(1.0, stored.quantity!!, 0.001)
        assertEquals("kg", stored.unit)
        assertEquals("2026-10-19", stored.expiresOn)
    }

    @Test
    fun addingLitersCombinesMlAndMatchesByBarcode() = runBlocking {
        val repo = PantryRepository(MemoryPantryStore(), clock)

        repo.addItems(
            listOf(
                PantryItemDraft(
                    name = "Hafermilch",
                    quantity = 500.0,
                    unit = "ml",
                    barcode = "4001234567890",
                    location = PantryLocation.PANTRY,
                    category = PantryCategory.DAIRY
                ),
                PantryItemDraft(
                    name = "Oat Drink Barista",
                    quantity = 1.0,
                    unit = "L",
                    barcode = "4001234567890",
                    location = PantryLocation.PANTRY,
                    category = PantryCategory.DAIRY
                )
            )
        )

        val stored = repo.snapshot().single()
        assertEquals(1.5, stored.quantity!!, 0.001)
        assertEquals("l", stored.unit)
        assertEquals("4001234567890", stored.barcode)
    }

    @Test
    fun incompatibleUnitsStaySeparateInsteadOfCorruptingQuantity() = runBlocking {
        val repo = PantryRepository(MemoryPantryStore(), clock)

        repo.addItems(
            listOf(
                PantryItemDraft(name = "Tomatoes", quantity = 400.0, unit = "g"),
                PantryItemDraft(name = "Tomatoes", quantity = 3.0, unit = "pcs")
            )
        )

        val stored = repo.snapshot()
        assertEquals(2, stored.size)
        assertEquals(listOf("g", "pcs"), stored.map { it.unit })
    }

    @Test
    fun deductIngredientsSupportsIdNameVariantAndRemovesDepletedItems() = runBlocking {
        val repo = PantryRepository(MemoryPantryStore(), clock)
        repo.addItems(
            listOf(
                PantryItemDraft(name = "Chicken breast", quantity = 1.0, unit = "kg"),
                PantryItemDraft(name = "Eggs", quantity = 6.0, unit = "Stück"),
                PantryItemDraft(name = "Spinach", quantity = 200.0, unit = "g")
            )
        )
        val chickenId = repo.snapshot().first { it.name == "Chicken breast" }.id.toString()

        val modified = repo.deductIngredients(
            listOf(
                CoachMealIngredientUsage(name = "Hähnchen", amount = 300.0, unit = "g", pantryItemId = chickenId),
                CoachMealIngredientUsage(name = "egg", amount = 2.0, unit = "pcs"),
                CoachMealIngredientUsage(name = "Spinach", amount = 200.0, unit = "g")
            )
        )

        assertEquals(3, modified)
        val after = repo.snapshot()
        assertEquals(2, after.size)

        val chicken = after.first { it.name == "Chicken breast" }
        assertEquals(700.0, chicken.quantity!!, 0.01)
        assertEquals("g", chicken.unit)

        val eggs = after.first { it.name == "Eggs" }
        assertEquals(4.0, eggs.quantity!!, 0.01)
        assertEquals("pcs", eggs.unit)
    }

    @Test
    fun adjustQuantityClampsNonNegativeAndRemoveItemsWorksPartiallyAndFully() = runBlocking {
        val repo = PantryRepository(MemoryPantryStore(), clock)
        repo.addItems(
            listOf(
                PantryItemDraft(name = "Oats", quantity = 100.0, unit = "g"),
                PantryItemDraft(name = "Chickpeas", quantity = 2.0, unit = "Dosen")
            )
        )
        val oats = repo.snapshot().first { it.name == "Oats" }
        repo.adjustQuantity(oats.id, -250.0)
        assertEquals(0.0, repo.snapshot().first { it.id == oats.id }.quantity!!, 0.001)

        val affected = repo.removeItems(
            listOf(
                CoachPantryProposalItem(name = "Chickpeas", quantity = 1.0, unit = "can"),
                CoachPantryProposalItem(name = "Oats", quantity = null)
            )
        )
        assertEquals(2, affected)
        val remaining = repo.snapshot().single()
        assertEquals("Chickpeas", remaining.name)
        assertEquals(1.0, remaining.quantity!!, 0.001)
        assertEquals("cans", remaining.unit)
    }

    @Test
    fun itemFreshnessClassifiesExpiredExpiringSoonFreshAndNone() {
        val today = LocalDate.of(2026, 10, 17)
        assertEquals(PantryFreshness.EXPIRED, PantryItem(name = "A", expiresOn = "2026-10-16").freshness(today))
        assertEquals(PantryFreshness.EXPIRING_SOON, PantryItem(name = "B", expiresOn = "2026-10-17").freshness(today))
        assertEquals(PantryFreshness.EXPIRING_SOON, PantryItem(name = "C", expiresOn = "2026-10-20").freshness(today))
        assertEquals(PantryFreshness.FRESH, PantryItem(name = "D", expiresOn = "2026-10-21").freshness(today))
        assertEquals(PantryFreshness.NONE, PantryItem(name = "E", expiresOn = null).freshness(today))
        assertNull(PantryItem(name = "E").daysUntilExpiry(today))
    }

    @Test
    fun applyPreferenceProposalMergesDeduplicatesAndUpdatesDetailLevel() = runBlocking {
        val repo = PantryRepository(MemoryPantryStore(), clock)
        repo.savePreferences(
            CookingPreferences(
                preferredCuisines = listOf("Argentinian"),
                flavorAndStyleTags = listOf("Spicy"),
                dislikedIngredients = listOf("Cilantro", "Olives"),
                recipeDetailLevel = RecipeDetailLevel.BRIEF,
                notes = "Has cast-iron skillet"
            )
        )

        val merged = repo.applyPreferenceProposal(
            CoachPreferenceProposal(
                id = "pref-1",
                addCuisines = listOf("argentinian", "Mexican"),
                addStyles = listOf("High-protein"),
                addDislikes = listOf("Anchovies"),
                removeDislikes = listOf("cilantro"),
                recipeDetailLevel = RecipeDetailLevel.DETAILED,
                notes = "Prefers airfryer on weeknights"
            )
        )

        assertEquals(listOf("Argentinian", "Mexican"), merged.preferredCuisines)
        assertEquals(listOf("Spicy", "High-protein"), merged.flavorAndStyleTags)
        assertEquals(listOf("Olives", "Anchovies"), merged.dislikedIngredients)
        assertEquals(RecipeDetailLevel.DETAILED, merged.recipeDetailLevel)
        assertTrue(merged.notes.contains("Has cast-iron skillet"))
        assertTrue(merged.notes.contains("Prefers airfryer on weeknights"))
    }
}
