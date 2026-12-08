package com.apoorvdarshan.calorietracker.services.ai

import com.apoorvdarshan.calorietracker.data.PantryRepository
import com.apoorvdarshan.calorietracker.data.PantryStore
import com.apoorvdarshan.calorietracker.models.ChatMessage
import com.apoorvdarshan.calorietracker.models.CoachExerciseProposal
import com.apoorvdarshan.calorietracker.models.CoachProposalCollector
import com.apoorvdarshan.calorietracker.models.CookingPreferences
import com.apoorvdarshan.calorietracker.models.FoodEntry
import com.apoorvdarshan.calorietracker.models.FoodSource
import com.apoorvdarshan.calorietracker.models.MealType
import com.apoorvdarshan.calorietracker.models.OptionalNutrientGoals
import com.apoorvdarshan.calorietracker.models.PantryCategory
import com.apoorvdarshan.calorietracker.models.PantryItem
import com.apoorvdarshan.calorietracker.models.PantryLocation
import com.apoorvdarshan.calorietracker.models.RecipeDetailLevel
import com.apoorvdarshan.calorietracker.models.UserProfile
import com.apoorvdarshan.calorietracker.models.resolvingMealProposal
import com.apoorvdarshan.calorietracker.models.resolvingPantryProposal
import com.apoorvdarshan.calorietracker.models.resolvingPreferenceProposal
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class CoachPantryToolsTest {
    private class MemoryPantryStore : PantryStore {
        private val itemsFlow = MutableStateFlow<List<PantryItem>>(emptyList())
        private val prefsFlow = MutableStateFlow(CookingPreferences())
        override val pantryItems: Flow<List<PantryItem>> = itemsFlow
        override val cookingPreferences: Flow<CookingPreferences> = prefsFlow

        override suspend fun updatePantryItems(transform: (List<PantryItem>) -> List<PantryItem>): List<PantryItem> {
            return transform(itemsFlow.value).also { itemsFlow.value = it }
        }

        override suspend fun updateCookingPreferences(transform: (CookingPreferences) -> CookingPreferences): CookingPreferences {
            return transform(prefsFlow.value).also { prefsFlow.value = it }
        }
    }

    private val now = Instant.parse("2026-10-17T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    @Test
    fun getPantryInventoryFiltersByLocationExpiryAndIncludesSummary() {
        val chicken = PantryItem(
            id = UUID.fromString("11111111-1111-1111-1111-111111111111"),
            name = "Chicken Breast",
            quantity = 500.0,
            unit = "g",
            location = PantryLocation.FRIDGE,
            category = PantryCategory.PROTEIN,
            expiresOn = "2026-10-19"
        )
        val oats = PantryItem(
            id = UUID.fromString("22222222-2222-2222-2222-222222222222"),
            name = "Rolled Oats",
            quantity = 1.0,
            unit = "kg",
            location = PantryLocation.PANTRY,
            category = PantryCategory.GRAINS,
            expiresOn = "2027-01-15"
        )

        val tools = CoachTools(
            weights = emptyList(),
            bodyFats = emptyList(),
            foods = emptyList(),
            clock = clock,
            pantryItems = listOf(oats, chicken)
        )

        val summary = json(tools.execute("get_data_summary"))
        val pantrySummary = summary.getAsJsonObject("pantry")
        assertEquals(2, pantrySummary["count"].asInt)
        assertEquals(1, pantrySummary["expiring_soon_count"].asInt)

        val fridgeOnly = json(tools.execute("get_pantry_inventory", mapOf("location" to "fridge")))
        assertEquals(1, fridgeOnly["count"].asInt)
        assertEquals("Chicken Breast", fridgeOnly.getAsJsonArray("items")[0].asJsonObject["name"].asString)

        val expiringOnly = json(tools.execute("get_pantry_inventory", mapOf("expiring_within_days" to 3)))
        assertEquals(1, expiringOnly["count"].asInt)
        val expItem = expiringOnly.getAsJsonArray("items")[0].asJsonObject
        assertEquals("expiring_soon", expItem["freshness"].asString)
        assertEquals(2L, expItem["days_until_expiry"].asLong)
    }

    @Test
    fun getCookingPreferencesAndNutritionGapsReflectUserState() {
        val profile = UserProfile(
            customCalories = 2200,
            customProtein = 160,
            customCarbs = 230,
            customFat = 70,
            allergenSensitivities = listOf("Peanuts")
        )
        val cookingPrefs = CookingPreferences(
            preferredCuisines = listOf("Argentinian", "Mediterranean"),
            flavorAndStyleTags = listOf("Spicy", "High-protein"),
            dislikedIngredients = listOf("Mushrooms"),
            recipeDetailLevel = RecipeDetailLevel.DETAILED,
            notes = "Cast-iron skillet available"
        )
        val loggedToday = FoodEntry(
            name = "Oatmeal",
            calories = 450,
            protein = 25.0,
            carbs = 60.0,
            fat = 10.0,
            fiber = 8.0,
            iron = 2.0,
            timestamp = now.minusSeconds(3600),
            source = FoodSource.TEXT_INPUT
        )
        val goals = OptionalNutrientGoals(
            sugar = 0,
            addedSugar = 0,
            fiber = 32,
            saturatedFat = 0,
            cholesterol = 0,
            caffeine = 0,
            sodium = 0,
            potassium = 0,
            transFat = 0,
            calcium = 0,
            iron = 18,
            magnesium = 0,
            zinc = 0,
            vitaminA = 0,
            vitaminC = 0,
            vitaminD = 0,
            vitaminB12 = 0,
            vitaminE = 0,
            vitaminK = 0,
            folate = 0,
            omega3 = 0
        )

        val tools = CoachTools(
            weights = emptyList(),
            bodyFats = emptyList(),
            foods = listOf(loggedToday),
            clock = clock,
            cookingPreferences = cookingPrefs,
            profile = profile,
            optionalNutrientGoals = goals
        )

        val prefsPayload = json(tools.execute("get_cooking_preferences"))
        assertTrue(prefsPayload["configured"].asBoolean)
        assertEquals("detailed", prefsPayload["recipe_detail_level"].asString)
        assertEquals(listOf("Peanuts"), prefsPayload.getAsJsonArray("allergen_sensitivities").map { it.asString })
        assertEquals(listOf("Mushrooms"), prefsPayload.getAsJsonArray("disliked_ingredients").map { it.asString })

        val gapsPayload = json(tools.execute("get_daily_nutrition_gaps"))
        val macros = gapsPayload.getAsJsonObject("macros")
        assertEquals(1750, macros.getAsJsonObject("calories")["remaining"].asInt)
        assertEquals(135.0, macros.getAsJsonObject("protein_g")["remaining"].asDouble, 0.1)
        val micros = gapsPayload.getAsJsonObject("micronutrients")
        assertEquals(16.0, micros.getAsJsonObject("iron_mg")["remaining"].asDouble, 0.1)
        assertEquals(24.0, micros.getAsJsonObject("fiber_g")["remaining"].asDouble, 0.1)
        val notableNames = gapsPayload.getAsJsonArray("notable_gaps").map { it.asJsonObject["nutrient"].asString }
        assertTrue("iron_mg" in notableNames)
        assertTrue("fiber_g" in notableNames)
    }

    @Test
    fun proposeMealRecipeViaJsonObjectLinksPantryItemAndEnforcesValidation() {
        val chickenId = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa")
        val chicken = PantryItem(
            id = chickenId,
            name = "Chicken Breast",
            quantity = 500.0,
            unit = "g",
            location = PantryLocation.FRIDGE
        )
        val collector = CoachProposalCollector()
        val tools = CoachTools(
            weights = emptyList(),
            bodyFats = emptyList(),
            foods = emptyList(),
            proposals = collector,
            clock = clock,
            pantryItems = listOf(chicken)
        )

        val invalid = json(tools.execute("propose_meal_recipe", mapOf("name" to "Empty Meal", "calories" to 400)))
        assertEquals("instructions needs at least one step.", invalid["error"].asString)
        assertTrue(collector.mealProposals.isEmpty())

        val argsJson = JSONObject().apply {
            put("name", "Spicy Argentinian Chimichurri Chicken")
            put("meal_type", "dinner")
            put("prep_time_minutes", 20)
            put("calories", 540)
            put("protein_g", 52.0)
            put("carbs_g", 28.0)
            put("fat_g", 22.0)
            put(
                "pantry_ingredients",
                JSONArray().put(
                    JSONObject().apply {
                        put("name", "Chicken Breast")
                        put("amount", 250.0)
                        put("unit", "g")
                        put("grams", 250.0)
                    }
                )
            )
            put(
                "missing_ingredients",
                JSONArray().put(
                    JSONObject().apply {
                        put("name", "Fresh parsley")
                        put("amount", 1.0)
                        put("unit", "bunch")
                    }
                )
            )
            put(
                "instructions",
                JSONArray()
                    .put("Season chicken breast generously with chili flakes and oregano.")
                    .put("Sear in a hot skillet 5 minutes per side until internal temp reaches 74°C.")
            )
            put("why_it_fits", "High protein dinner matching your spicy Argentinian taste.")
        }

        val accepted = json(tools.execute("propose_meal_recipe", argsJson))
        assertEquals("pending_user_confirmation", accepted["status"].asString)
        assertFalse(accepted["saved"].asBoolean)

        val proposal = collector.mealProposals.single()
        assertEquals(chickenId.toString(), proposal.pantryIngredients.single().pantryItemId)
        assertEquals(MealType.DINNER, proposal.mealType)
        val foodEntry = proposal.toFoodEntry(now)
        assertEquals(proposal.foodEntryId, foodEntry.id)
        assertEquals(540, foodEntry.calories)
        assertEquals(250.0, foodEntry.servingSizeGrams!!, 0.01)

        // Calling again with identical meal proposal deduplicates on collector.
        tools.execute("propose_meal_recipe", argsJson)
        assertEquals(1, collector.mealProposals.size)
    }

    @Test
    fun pantryAndPreferenceProposalsApplyThroughCoachProposalApplierAndResolveOnce() = runBlocking {
        val store = MemoryPantryStore()
        val pantryRepo = PantryRepository(store, clock)
        val collector = CoachProposalCollector()
        val tools = CoachTools(
            weights = emptyList(),
            bodyFats = emptyList(),
            foods = emptyList(),
            proposals = collector,
            clock = clock
        )

        val pantryArgs = JSONObject().apply {
            put("action", "add")
            put(
                "items",
                JSONArray().put(
                    JSONObject().apply {
                        put("name", "Greek Yogurt")
                        put("quantity", 500.0)
                        put("unit", "g")
                        put("location", "fridge")
                        put("category", "dairy")
                    }
                )
            )
        }
        val prefArgs = mapOf(
            "add_cuisines" to listOf("Argentinian"),
            "add_styles" to listOf("Spicy"),
            "recipe_detail_level" to "detailed"
        )

        tools.execute("propose_pantry_update", pantryArgs)
        tools.execute("propose_cooking_preferences", prefArgs)

        val pantryProp = collector.pantryProposals.single()
        val prefProp = collector.preferenceProposals.single()
        val message = ChatMessage(
            role = ChatMessage.Role.ASSISTANT,
            content = "Added your items and saved preferences proposal.",
            pantryProposals = collector.pantryProposals,
            preferenceProposals = collector.preferenceProposals
        )

        val afterPantry = listOf(message).resolvingPantryProposal(
            messageId = message.id,
            proposalId = pantryProp.id,
            status = CoachExerciseProposal.Status.ADDED
        ) { CoachProposalApplier.applyPantry(it, pantryRepo) }!!

        // Second confirmation tap on the already-resolved card is rejected (returns null).
        assertNull(
            afterPantry.resolvingPantryProposal(
                messageId = message.id,
                proposalId = pantryProp.id,
                status = CoachExerciseProposal.Status.ADDED
            ) { CoachProposalApplier.applyPantry(it, pantryRepo) }
        )

        val afterPref = afterPantry.resolvingPreferenceProposal(
            messageId = message.id,
            proposalId = prefProp.id,
            status = CoachExerciseProposal.Status.ADDED
        ) { CoachProposalApplier.applyPreferences(it, pantryRepo) }!!

        assertEquals(1, pantryRepo.snapshot().size)
        assertEquals("Greek Yogurt", pantryRepo.snapshot().single().name)
        assertEquals(RecipeDetailLevel.DETAILED, pantryRepo.currentPreferences().recipeDetailLevel)
        assertTrue(afterPref.single().contextContent.contains("added to pantry by user"))
        assertTrue(afterPref.single().contextContent.contains("saved to cooking preferences by user"))
    }

    @Test
    fun resolvingMealProposalTracksDeductedFlagAndBlocksDoubleConfirm() = runBlocking {
        val collector = CoachProposalCollector()
        val tools = CoachTools(
            weights = emptyList(),
            bodyFats = emptyList(),
            foods = emptyList(),
            proposals = collector,
            clock = clock
        )
        tools.execute(
            "propose_meal_recipe",
            mapOf(
                "name" to "Quick Oats",
                "calories" to 380,
                "protein_g" to 20.0,
                "carbs_g" to 55.0,
                "fat_g" to 8.0,
                "pantry_ingredients" to listOf(mapOf("name" to "Oats", "amount" to 80, "unit" to "g")),
                "instructions" to listOf("Cook oats with water for 4 minutes.")
            )
        )
        val meal = collector.mealProposals.single()
        val msg = ChatMessage(role = ChatMessage.Role.ASSISTANT, content = "Try this:", mealProposals = listOf(meal))

        val resolved = listOf(msg).resolvingMealProposal(
            messageId = msg.id,
            proposalId = meal.id,
            status = CoachExerciseProposal.Status.ADDED,
            deductedFromPantry = true
        ) { true }!!

        assertTrue(resolved.single().mealProposals.single().deductedFromPantry)
        assertTrue(resolved.single().contextContent.contains("pantry ingredients deducted"))
        assertNull(
            resolved.resolvingMealProposal(
                messageId = msg.id,
                proposalId = meal.id,
                status = CoachExerciseProposal.Status.ADDED
            ) { true }
        )
    }

    private fun json(raw: String): JsonObject = JsonParser.parseString(raw).asJsonObject
}
