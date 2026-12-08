package com.apoorvdarshan.calorietracker.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.util.UUID

@Serializable
data class CoachMealIngredientUsage(
    val name: String,
    val amount: Double? = null,
    val unit: String? = null,
    val grams: Double? = null,
    val pantryItemId: String? = null
) {
    fun formattedSummary(): String {
        val qty = PantryUnits.formatQuantity(amount, unit)
            ?: grams?.takeIf { it.isFinite() && it > 0.0 }?.let { PantryUnits.formatQuantity(it, "g") }
        return if (qty != null) "$name ($qty)" else name
    }
}

@Serializable
data class CoachMealProposal(
    val id: String,
    val status: CoachExerciseProposal.Status = CoachExerciseProposal.Status.PENDING,
    val name: String,
    val mealType: MealType = MealType.OTHER,
    val servings: Double = 1.0,
    val prepTimeMinutes: Int? = null,
    val calories: Int,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val fiber: Double? = null,
    val sugar: Double? = null,
    val addedSugar: Double? = null,
    val saturatedFat: Double? = null,
    val sodium: Double? = null,
    val potassium: Double? = null,
    val calcium: Double? = null,
    val iron: Double? = null,
    val magnesium: Double? = null,
    val zinc: Double? = null,
    val vitaminA: Double? = null,
    val vitaminC: Double? = null,
    val vitaminD: Double? = null,
    val vitaminB12: Double? = null,
    val folate: Double? = null,
    val omega3: Double? = null,
    val pantryIngredients: List<CoachMealIngredientUsage> = emptyList(),
    val missingIngredients: List<CoachMealIngredientUsage> = emptyList(),
    val instructions: List<String> = emptyList(),
    val whyItFits: String? = null,
    val deductedFromPantry: Boolean = false,
    @Serializable(with = UuidSerializer::class)
    val foodEntryId: UUID = UUID.randomUUID()
) {
    fun suggestsSameChange(other: CoachMealProposal): Boolean =
        name.trim().equals(other.name.trim(), ignoreCase = true) &&
            calories == other.calories &&
            mealType == other.mealType

    val contextLine: String
        get() {
            val outcome = when (status) {
                CoachExerciseProposal.Status.PENDING -> "waiting for the user to log or dismiss"
                CoachExerciseProposal.Status.ADDED ->
                    if (deductedFromPantry) "cooked, logged to diary, and pantry ingredients deducted"
                    else "cooked and logged to diary"
                CoachExerciseProposal.Status.DISMISSED -> "dismissed by the user"
            }
            return "[Coach proposed meal \"$name\" ($calories kcal, ${protein.toInt()}g P / ${carbs.toInt()}g C / ${fat.toInt()}g F): $outcome]"
        }

    fun toFoodEntry(now: Instant = Instant.now()): FoodEntry {
        val mealIngredients = (pantryIngredients + missingIngredients).mapNotNull { usage ->
            val trimmed = usage.name.trim()
            if (trimmed.isEmpty()) return@mapNotNull null
            val grams = usage.grams?.takeIf { it.isFinite() && it > 0.0 }
                ?: when (PantryUnits.normalize(usage.unit)) {
                    "g" -> usage.amount
                    "kg" -> usage.amount?.let { it * 1_000.0 }
                    "oz" -> usage.amount?.let { it * 28.3495 }
                    "lb" -> usage.amount?.let { it * 453.592 }
                    else -> null
                }
                ?: return@mapNotNull null
            MealIngredient(
                name = trimmed,
                grams = grams,
                calories = 0,
                protein = 0.0,
                carbs = 0.0,
                fat = 0.0
            )
        }
        val totalGrams = mealIngredients.sumOf { it.grams }.takeIf { it > 0.0 }
        return FoodEntry(
            id = foodEntryId,
            name = name.trim(),
            calories = calories.coerceAtLeast(0),
            protein = protein.coerceAtLeast(0.0),
            carbs = carbs.coerceAtLeast(0.0),
            fat = fat.coerceAtLeast(0.0),
            timestamp = now,
            source = FoodSource.TEXT_INPUT,
            mealType = mealType,
            sugar = sugar,
            addedSugar = addedSugar,
            fiber = fiber,
            saturatedFat = saturatedFat,
            sodium = sodium,
            potassium = potassium,
            calcium = calcium,
            iron = iron,
            magnesium = magnesium,
            zinc = zinc,
            vitaminA = vitaminA,
            vitaminC = vitaminC,
            vitaminD = vitaminD,
            vitaminB12 = vitaminB12,
            folate = folate,
            omega3 = omega3,
            servingSizeGrams = totalGrams,
            selectedServingQuantity = servings.takeIf { it.isFinite() && it > 0.0 } ?: 1.0,
            selectedServingUnit = if (totalGrams == null) "serving" else null,
            customNote = whyItFits?.trim()?.takeIf { it.isNotEmpty() },
            ingredients = mealIngredients
        )
    }
}

@Serializable
data class CoachPantryProposalItem(
    val name: String,
    val quantity: Double? = null,
    val unit: String? = null,
    val location: PantryLocation = PantryLocation.PANTRY,
    val category: PantryCategory = PantryCategory.OTHER,
    val expiresOn: String? = null,
    val notes: String? = null
) {
    fun toDraft(): PantryItemDraft = PantryItemDraft(
        name = name,
        quantity = quantity,
        unit = unit,
        location = location,
        category = category,
        expiresOn = expiresOn,
        notes = notes
    )
}

@Serializable
data class CoachPantryProposal(
    val id: String,
    val action: Action = Action.ADD,
    val status: CoachExerciseProposal.Status = CoachExerciseProposal.Status.PENDING,
    val items: List<CoachPantryProposalItem>
) {
    @Serializable
    enum class Action {
        @SerialName("add") ADD,
        @SerialName("remove") REMOVE
    }

    fun suggestsSameChange(other: CoachPantryProposal): Boolean =
        action == other.action &&
            items.map { it.name.trim().lowercase() to it.quantity } ==
            other.items.map { it.name.trim().lowercase() to it.quantity }

    val contextLine: String
        get() {
            val outcome = when (status) {
                CoachExerciseProposal.Status.PENDING -> "waiting for the user to confirm"
                CoachExerciseProposal.Status.ADDED -> if (action == Action.ADD) "added to pantry by user" else "removed from pantry by user"
                CoachExerciseProposal.Status.DISMISSED -> "dismissed by the user"
            }
            val names = items.joinToString(", ") { it.name }
            return "[Coach proposed pantry ${action.name.lowercase()} ($names): $outcome]"
        }
}

@Serializable
data class CoachPreferenceProposal(
    val id: String,
    val status: CoachExerciseProposal.Status = CoachExerciseProposal.Status.PENDING,
    val addCuisines: List<String> = emptyList(),
    val addStyles: List<String> = emptyList(),
    val addDislikes: List<String> = emptyList(),
    val removeDislikes: List<String> = emptyList(),
    val recipeDetailLevel: RecipeDetailLevel? = null,
    val notes: String? = null
) {
    fun suggestsSameChange(other: CoachPreferenceProposal): Boolean =
        addCuisines == other.addCuisines &&
            addStyles == other.addStyles &&
            addDislikes == other.addDislikes &&
            removeDislikes == other.removeDislikes &&
            recipeDetailLevel == other.recipeDetailLevel &&
            notes == other.notes

    val contextLine: String
        get() {
            val outcome = when (status) {
                CoachExerciseProposal.Status.PENDING -> "waiting for the user to save"
                CoachExerciseProposal.Status.ADDED -> "saved to cooking preferences by user"
                CoachExerciseProposal.Status.DISMISSED -> "dismissed by the user"
            }
            return "[Coach proposed updating cooking preferences: $outcome]"
        }
}

suspend fun List<ChatMessage>.resolvingMealProposal(
    messageId: UUID,
    proposalId: String,
    status: CoachExerciseProposal.Status,
    deductedFromPantry: Boolean = false,
    apply: suspend (CoachMealProposal) -> Boolean = { true }
): List<ChatMessage>? {
    val message = firstOrNull { it.id == messageId } ?: return null
    val proposal = message.mealProposals.firstOrNull { it.id == proposalId } ?: return null
    if (proposal.status != CoachExerciseProposal.Status.PENDING || status == CoachExerciseProposal.Status.PENDING) return null
    if (status == CoachExerciseProposal.Status.ADDED && !apply(proposal)) return null
    return map { candidate ->
        if (candidate.id != messageId) {
            candidate
        } else {
            candidate.copy(mealProposals = candidate.mealProposals.map {
                if (it.id == proposalId) {
                    it.copy(
                        status = status,
                        deductedFromPantry = status == CoachExerciseProposal.Status.ADDED && deductedFromPantry
                    )
                } else it
            })
        }
    }
}

suspend fun List<ChatMessage>.resolvingPantryProposal(
    messageId: UUID,
    proposalId: String,
    status: CoachExerciseProposal.Status,
    apply: suspend (CoachPantryProposal) -> Boolean = { true }
): List<ChatMessage>? {
    val message = firstOrNull { it.id == messageId } ?: return null
    val proposal = message.pantryProposals.firstOrNull { it.id == proposalId } ?: return null
    if (proposal.status != CoachExerciseProposal.Status.PENDING || status == CoachExerciseProposal.Status.PENDING) return null
    if (status == CoachExerciseProposal.Status.ADDED && !apply(proposal)) return null
    return map { candidate ->
        if (candidate.id != messageId) {
            candidate
        } else {
            candidate.copy(pantryProposals = candidate.pantryProposals.map {
                if (it.id == proposalId) it.copy(status = status) else it
            })
        }
    }
}

suspend fun List<ChatMessage>.resolvingPreferenceProposal(
    messageId: UUID,
    proposalId: String,
    status: CoachExerciseProposal.Status,
    apply: suspend (CoachPreferenceProposal) -> Boolean = { true }
): List<ChatMessage>? {
    val message = firstOrNull { it.id == messageId } ?: return null
    val proposal = message.preferenceProposals.firstOrNull { it.id == proposalId } ?: return null
    if (proposal.status != CoachExerciseProposal.Status.PENDING || status == CoachExerciseProposal.Status.PENDING) return null
    if (status == CoachExerciseProposal.Status.ADDED && !apply(proposal)) return null
    return map { candidate ->
        if (candidate.id != messageId) {
            candidate
        } else {
            candidate.copy(preferenceProposals = candidate.preferenceProposals.map {
                if (it.id == proposalId) it.copy(status = status) else it
            })
        }
    }
}
