package com.apoorvdarshan.calorietracker.data

import com.apoorvdarshan.calorietracker.models.CoachMealIngredientUsage
import com.apoorvdarshan.calorietracker.models.CoachPantryProposalItem
import com.apoorvdarshan.calorietracker.models.CoachPreferenceProposal
import com.apoorvdarshan.calorietracker.models.CookingPreferences
import com.apoorvdarshan.calorietracker.models.PantryItem
import com.apoorvdarshan.calorietracker.models.PantryItemDraft
import com.apoorvdarshan.calorietracker.models.PantryUnits
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import kotlin.math.round

interface PantryStore {
    val pantryItems: Flow<List<PantryItem>>
    val cookingPreferences: Flow<CookingPreferences>

    suspend fun updatePantryItems(transform: (List<PantryItem>) -> List<PantryItem>): List<PantryItem>
    suspend fun updateCookingPreferences(transform: (CookingPreferences) -> CookingPreferences): CookingPreferences
}

class PantryRepository(
    private val store: PantryStore,
    private val clock: Clock = Clock.systemDefaultZone()
) {
    val items: Flow<List<PantryItem>> = store.pantryItems
    val cookingPreferences: Flow<CookingPreferences> = store.cookingPreferences

    suspend fun snapshot(): List<PantryItem> = store.pantryItems.first()

    suspend fun currentPreferences(): CookingPreferences = store.cookingPreferences.first()

    suspend fun addItem(item: PantryItem, mergeIfMatching: Boolean = true): List<PantryItem> {
        val now = clock.instant()
        val normalized = item.copy(
            name = item.name.trim(),
            unit = PantryUnits.normalize(item.unit),
            quantity = item.quantity?.takeIf { it.isFinite() && it > 0.0 },
            addedAt = now,
            updatedAt = now
        )
        if (normalized.name.isEmpty()) return snapshot()
        return store.updatePantryItems { current ->
            mergeSingle(current, normalized, mergeIfMatching, now)
        }
    }

    suspend fun addItems(drafts: List<PantryItemDraft>, mergeIfMatching: Boolean = true): List<PantryItem> {
        val now = clock.instant()
        val itemsToAdd = drafts
            .filter { it.selected && it.name.isNotBlank() }
            .map { it.toPantryItem(now) }
        if (itemsToAdd.isEmpty()) return snapshot()
        return store.updatePantryItems { current ->
            var acc = current
            for (incoming in itemsToAdd) {
                acc = mergeSingle(acc, incoming, mergeIfMatching, now)
            }
            acc
        }
    }

    suspend fun updateItem(item: PantryItem) {
        val now = clock.instant()
        val sanitized = item.copy(
            name = item.name.trim(),
            unit = PantryUnits.normalize(item.unit),
            quantity = item.quantity?.takeIf { it.isFinite() && it >= 0.0 },
            expiresOn = item.expiresOn?.trim()?.takeIf { it.isNotEmpty() },
            notes = item.notes?.trim()?.takeIf { it.isNotEmpty() },
            barcode = item.barcode?.trim()?.takeIf { it.isNotEmpty() },
            updatedAt = now
        )
        if (sanitized.name.isEmpty()) return
        store.updatePantryItems { current ->
            val idx = current.indexOfFirst { it.id == sanitized.id }
            if (idx >= 0) {
                current.toMutableList().also { it[idx] = sanitized }
            } else {
                current + sanitized
            }
        }
    }

    suspend fun adjustQuantity(id: UUID, delta: Double) {
        val now = clock.instant()
        store.updatePantryItems { current ->
            val idx = current.indexOfFirst { it.id == id }
            if (idx < 0) return@updatePantryItems current
            val existing = current[idx]
            val base = existing.quantity ?: 0.0
            val next = maxOf(0.0, round((base + delta) * 100.0) / 100.0)
            current.toMutableList().also {
                it[idx] = existing.copy(quantity = next, updatedAt = now)
            }
        }
    }

    suspend fun deleteItem(id: UUID) {
        store.updatePantryItems { current -> current.filterNot { it.id == id } }
    }

    suspend fun clearAll() {
        store.updatePantryItems { emptyList() }
    }

    suspend fun removeItems(itemsToRemove: List<CoachPantryProposalItem>): Int {
        if (itemsToRemove.isEmpty()) return 0
        val now = clock.instant()
        var affected = 0
        store.updatePantryItems { current ->
            val mutable = current.toMutableList()
            for (target in itemsToRemove) {
                val idx = findMatchIndex(mutable, pantryItemId = null, rawName = target.name)
                if (idx < 0) continue
                val existing = mutable[idx]
                if (target.quantity == null) {
                    mutable.removeAt(idx)
                    affected++
                    continue
                }
                when (val sub = PantryUnits.subtractQuantity(
                    existing.quantity,
                    existing.unit,
                    target.quantity,
                    target.unit ?: existing.unit
                )) {
                    is PantryUnits.SubtractionResult.Remaining -> {
                        mutable[idx] = existing.copy(
                            quantity = sub.quantity,
                            unit = sub.unit,
                            updatedAt = now
                        )
                        affected++
                    }
                    PantryUnits.SubtractionResult.Depleted -> {
                        mutable.removeAt(idx)
                        affected++
                    }
                    PantryUnits.SubtractionResult.Incompatible -> Unit
                }
            }
            mutable
        }
        return affected
    }

    suspend fun deductIngredients(usages: List<CoachMealIngredientUsage>): Int {
        if (usages.isEmpty()) return 0
        val now = clock.instant()
        var modified = 0
        store.updatePantryItems { current ->
            val mutable = current.toMutableList()
            for (usage in usages) {
                val idx = findMatchIndex(mutable, usage.pantryItemId, usage.name)
                if (idx < 0) continue
                val existing = mutable[idx]
                if (existing.quantity == null) continue

                val primaryResult = if (usage.amount != null && usage.amount > 0.0) {
                    PantryUnits.subtractQuantity(
                        existing.quantity,
                        existing.unit,
                        usage.amount,
                        usage.unit ?: existing.unit
                    )
                } else {
                    PantryUnits.SubtractionResult.Incompatible
                }

                val result = if (primaryResult != PantryUnits.SubtractionResult.Incompatible) {
                    primaryResult
                } else if (usage.grams != null && usage.grams > 0.0) {
                    PantryUnits.subtractQuantity(
                        existing.quantity,
                        existing.unit,
                        usage.grams,
                        "g"
                    )
                } else {
                    PantryUnits.SubtractionResult.Incompatible
                }

                when (result) {
                    is PantryUnits.SubtractionResult.Remaining -> {
                        mutable[idx] = existing.copy(
                            quantity = result.quantity,
                            unit = result.unit,
                            updatedAt = now
                        )
                        modified++
                    }
                    PantryUnits.SubtractionResult.Depleted -> {
                        mutable.removeAt(idx)
                        modified++
                    }
                    PantryUnits.SubtractionResult.Incompatible -> Unit
                }
            }
            mutable
        }
        return modified
    }

    suspend fun savePreferences(preferences: CookingPreferences) {
        store.updateCookingPreferences { preferences.sanitized() }
    }

    suspend fun applyPreferenceProposal(proposal: CoachPreferenceProposal): CookingPreferences =
        store.updateCookingPreferences { current ->
            current.mergedWith(
                addCuisines = proposal.addCuisines,
                addStyles = proposal.addStyles,
                addDislikes = proposal.addDislikes,
                removeDislikes = proposal.removeDislikes,
                recipeDetailLevel = proposal.recipeDetailLevel,
                notes = proposal.notes
            )
        }

    private fun mergeSingle(
        current: List<PantryItem>,
        incoming: PantryItem,
        mergeIfMatching: Boolean,
        now: java.time.Instant
    ): List<PantryItem> {
        if (!mergeIfMatching) return current + incoming
        val incomingName = incoming.normalizedName()
        val matchIdx = current.indexOfFirst { existing ->
            val barcodeMatch = !incoming.barcode.isNullOrBlank() &&
                !existing.barcode.isNullOrBlank() &&
                existing.barcode == incoming.barcode
            val nameMatch = existing.normalizedName() == incomingName
            if (!barcodeMatch && !nameMatch) return@indexOfFirst false
            existing.quantity == null ||
                incoming.quantity == null ||
                PantryUnits.combineQuantities(existing.quantity, existing.unit, incoming.quantity, incoming.unit) != null
        }
        if (matchIdx < 0) return current + incoming

        val existing = current[matchIdx]
        val combinedQty = when {
            existing.quantity != null && incoming.quantity != null ->
                PantryUnits.combineQuantities(existing.quantity, existing.unit, incoming.quantity, incoming.unit)
            existing.quantity != null -> existing.quantity to (existing.unit ?: "")
            incoming.quantity != null -> incoming.quantity to (incoming.unit ?: "")
            else -> null
        }
        val mergedExpiry = earlierExpiry(existing.expiresOn, incoming.expiresOn)
        val merged = existing.copy(
            quantity = combinedQty?.first ?: existing.quantity ?: incoming.quantity,
            unit = combinedQty?.second?.takeIf { it.isNotEmpty() } ?: existing.unit ?: incoming.unit,
            expiresOn = mergedExpiry,
            notes = existing.notes ?: incoming.notes,
            barcode = existing.barcode ?: incoming.barcode,
            caloriesPer100g = existing.caloriesPer100g ?: incoming.caloriesPer100g,
            proteinPer100g = existing.proteinPer100g ?: incoming.proteinPer100g,
            carbsPer100g = existing.carbsPer100g ?: incoming.carbsPer100g,
            fatPer100g = existing.fatPer100g ?: incoming.fatPer100g,
            updatedAt = now
        )
        return current.toMutableList().also { it[matchIdx] = merged }
    }

    private fun earlierExpiry(a: String?, b: String?): String? {
        val da = a?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val db = b?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        return when {
            da != null && db != null -> if (da.isBefore(db)) a else b
            da != null -> a
            db != null -> b
            else -> a ?: b
        }
    }

    private fun findMatchIndex(
        items: List<PantryItem>,
        pantryItemId: String?,
        rawName: String
    ): Int {
        if (!pantryItemId.isNullOrBlank()) {
            val byId = items.indexOfFirst { it.id.toString() == pantryItemId.trim() }
            if (byId >= 0) return byId
        }
        val wanted = PantryItem.normalizeIngredientName(rawName)
        if (wanted.isEmpty()) return -1
        val exact = items.indexOfFirst { it.normalizedName() == wanted }
        if (exact >= 0) return exact

        val wantedVariants = nameVariants(wanted)
        val variantMatch = items.indexOfFirst { item ->
            val candidate = item.normalizedName()
            candidate in wantedVariants || wanted in nameVariants(candidate)
        }
        if (variantMatch >= 0) return variantMatch

        if (wanted.length >= 4) {
            return items.indexOfFirst { item ->
                val candidate = item.normalizedName()
                candidate.length >= 4 && (candidate.contains(wanted) || wanted.contains(candidate))
            }
        }
        return -1
    }

    private fun nameVariants(name: String): Set<String> = buildSet {
        add(name)
        if (name.endsWith("es") && name.length > 4) add(name.dropLast(2))
        if (name.endsWith("en") && name.length > 4) add(name.dropLast(2))
        if (name.endsWith("s") && name.length > 3) add(name.dropLast(1))
        if (name.endsWith("n") && name.length > 4) add(name.dropLast(1))
    }
}
