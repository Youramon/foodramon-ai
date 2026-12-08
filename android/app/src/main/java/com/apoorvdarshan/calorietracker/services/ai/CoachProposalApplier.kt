package com.apoorvdarshan.calorietracker.services.ai

import com.apoorvdarshan.calorietracker.data.ExerciseItem
import com.apoorvdarshan.calorietracker.data.FoodRepository
import com.apoorvdarshan.calorietracker.data.PantryRepository
import com.apoorvdarshan.calorietracker.data.WorkoutRepository
import com.apoorvdarshan.calorietracker.models.CoachExerciseProposal
import com.apoorvdarshan.calorietracker.models.CoachMealProposal
import com.apoorvdarshan.calorietracker.models.CoachPantryProposal
import com.apoorvdarshan.calorietracker.models.CoachPreferenceProposal
import com.apoorvdarshan.calorietracker.models.ExerciseTimer
import com.apoorvdarshan.calorietracker.models.PlannedExercise
import com.apoorvdarshan.calorietracker.models.PlannedSet
import com.apoorvdarshan.calorietracker.models.UserExerciseDraft
import com.apoorvdarshan.calorietracker.services.FoodImageStore
import kotlinx.coroutines.flow.first
import java.util.UUID

/**
 * Performs a confirmed Coach proposal through the repositories. Writes use ids fixed
 * when the proposal was made, so repeating an apply leaves the diary and library unchanged.
 * Mirrors iOS CoachExerciseProposalApplier.
 */
object CoachProposalApplier {
    enum class Outcome { APPLIED, EXERCISE_MISSING, NAME_TAKEN, SAVE_FAILED }
    enum class MealOutcome { APPLIED, ACTIVE_FAST, SAVE_FAILED }

    suspend fun applyMeal(
        proposal: CoachMealProposal,
        deductFromPantry: Boolean,
        foods: FoodRepository,
        pantry: PantryRepository
    ): MealOutcome {
        val existingEntries = foods.entries.first()
        if (existingEntries.any { it.id == proposal.foodEntryId }) {
            return MealOutcome.APPLIED
        }
        val logged = foods.addEntry(proposal.toFoodEntry())
        if (!logged) {
            return MealOutcome.ACTIVE_FAST
        }
        if (deductFromPantry && proposal.pantryIngredients.isNotEmpty()) {
            pantry.deductIngredients(proposal.pantryIngredients)
        }
        return MealOutcome.APPLIED
    }

    suspend fun applyPantry(
        proposal: CoachPantryProposal,
        pantry: PantryRepository
    ): Boolean {
        if (proposal.items.isEmpty()) return false
        when (proposal.action) {
            CoachPantryProposal.Action.ADD -> pantry.addItems(proposal.items.map { it.toDraft() })
            CoachPantryProposal.Action.REMOVE -> pantry.removeItems(proposal.items)
        }
        return true
    }

    suspend fun applyPreferences(
        proposal: CoachPreferenceProposal,
        pantry: PantryRepository
    ): Boolean {
        pantry.applyPreferenceProposal(proposal)
        return true
    }

    /**
     * [library] is the merged catalog and custom exercises: an add-to-day proposal is looked up in
     * it, and a custom exercise is refused when its name is already there.
     */
    suspend fun apply(
        proposal: CoachExerciseProposal,
        workouts: WorkoutRepository,
        imageStore: FoodImageStore,
        library: List<ExerciseItem>
    ): Outcome = when (proposal.kind) {
        CoachExerciseProposal.Kind.CUSTOM_EXERCISE -> {
            val state = workouts.snapshot()
            when {
                // Already saved under the card's own id, so a repeated Add is a no-op.
                state.userExercises.any { it.itemId == proposal.itemId } -> Outcome.APPLIED
                // The name was free when Coach proposed it, but another card or the user may have
                // saved it while this card waited.
                nameTaken(
                    proposal.name,
                    library.map { it.name } + (state.userExercises + state.customActivities).map { it.name }
                ) -> Outcome.NAME_TAKEN
                else -> {
                    val draft = UserExerciseDraft(
                        name = proposal.name,
                        instructions = proposal.instructions.joinToString("\n"),
                        category = proposal.category ?: "Strength",
                        equipment = proposal.equipment ?: "Unspecified",
                        primaryMuscles = proposal.primaryMuscles,
                        secondaryMuscles = proposal.secondaryMuscles
                    )
                    if (workouts.saveUserExercise(draft, imageStore, proposal.itemId) != null) Outcome.APPLIED else Outcome.SAVE_FAILED
                }
            }
        }
        CoachExerciseProposal.Kind.ADD_TO_DAY -> {
            val item = library.firstOrNull { it.id == proposal.itemId }
            val dateKey = proposal.dateKey
            val entryId = proposal.entryId
            when {
                item == null -> Outcome.EXERCISE_MISSING
                dateKey == null || entryId == null -> Outcome.SAVE_FAILED
                else -> {
                    workouts.addPlannedExercise(plannedExercise(proposal, item, entryId), dateKey)
                    Outcome.APPLIED
                }
            }
        }
    }

    /** The same case-insensitive match CoachTools uses when the proposal is made. */
    private fun nameTaken(name: String, names: List<String>): Boolean {
        val wanted = name.trim()
        return names.any { it.trim().equals(wanted, ignoreCase = true) }
    }

    /**
     * The diary entry an add-to-day proposal creates: its sets (each with the proposed reps) and,
     * for timed work, a saved timer like a quick cardio log.
     */
    fun plannedExercise(proposal: CoachExerciseProposal, item: ExerciseItem, entryId: UUID): PlannedExercise {
        val reps = proposal.reps?.toString().orEmpty()
        val sets = when {
            proposal.sets != null -> List(proposal.sets) { PlannedSet(reps = reps) }
            proposal.reps != null -> listOf(PlannedSet(reps = reps))
            proposal.durationMinutes != null -> emptyList()
            else -> listOf(PlannedSet())
        }
        val timer = proposal.durationMinutes?.let { minutes ->
            val seconds = minutes * 60.0
            ExerciseTimer(accumulatedSeconds = seconds, savedDurationSeconds = seconds)
        }
        return PlannedExercise.from(item).copy(id = entryId, sets = sets, timer = timer)
    }
}
