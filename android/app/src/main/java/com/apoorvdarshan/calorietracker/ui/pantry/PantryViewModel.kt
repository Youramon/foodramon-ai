package com.apoorvdarshan.calorietracker.ui.pantry

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.apoorvdarshan.calorietracker.AppContainer
import com.apoorvdarshan.calorietracker.R
import com.apoorvdarshan.calorietracker.models.CookingPreferences
import com.apoorvdarshan.calorietracker.models.PantryBarcodeMapper
import com.apoorvdarshan.calorietracker.models.PantryFreshness
import com.apoorvdarshan.calorietracker.models.PantryItem
import com.apoorvdarshan.calorietracker.models.PantryItemDraft
import com.apoorvdarshan.calorietracker.models.PantryLocation
import com.apoorvdarshan.calorietracker.models.PantryUnits
import com.apoorvdarshan.calorietracker.services.BarcodeProductLookup
import com.apoorvdarshan.calorietracker.services.FoodDataCentralService
import com.apoorvdarshan.calorietracker.services.OpenFoodFactsService
import com.apoorvdarshan.calorietracker.services.ai.AiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

enum class PantryFilter {
    ALL,
    FRIDGE,
    FREEZER,
    PANTRY,
    EXPIRING
}

data class PantryUiState(
    val items: List<PantryItem> = emptyList(),
    val cookingPreferences: CookingPreferences = CookingPreferences(),
    val filter: PantryFilter = PantryFilter.ALL,
    val searchQuery: String = "",
    val parsing: Boolean = false,
    val pendingDrafts: List<PantryItemDraft>? = null,
    val error: String? = null,
    val errorRes: Int? = null
) {
    val expiringCount: Int
        get() = items.count {
            val f = it.freshness()
            f == PantryFreshness.EXPIRED || f == PantryFreshness.EXPIRING_SOON
        }

    val filteredItems: List<PantryItem>
        get() {
            val q = searchQuery.trim().lowercase()
            return items
                .asSequence()
                .filter { item ->
                    when (filter) {
                        PantryFilter.ALL -> true
                        PantryFilter.FRIDGE -> item.location == PantryLocation.FRIDGE
                        PantryFilter.FREEZER -> item.location == PantryLocation.FREEZER
                        PantryFilter.PANTRY -> item.location == PantryLocation.PANTRY
                        PantryFilter.EXPIRING -> {
                            val f = item.freshness()
                            f == PantryFreshness.EXPIRED || f == PantryFreshness.EXPIRING_SOON
                        }
                    }
                }
                .filter { item ->
                    if (q.isEmpty()) true
                    else item.name.lowercase().contains(q) ||
                        item.notes?.lowercase()?.contains(q) == true
                }
                .sortedWith(
                    compareBy<PantryItem> { it.daysUntilExpiry() ?: Long.MAX_VALUE }
                        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
                )
                .toList()
        }
}

class PantryViewModel(private val container: AppContainer) : ViewModel() {
    private val _ui = MutableStateFlow(PantryUiState())
    val ui: StateFlow<PantryUiState> = _ui.asStateFlow()

    init {
        combine(
            container.pantryRepository.items,
            container.pantryRepository.cookingPreferences
        ) { items, prefs -> items to prefs }
            .onEach { (items, prefs) ->
                _ui.value = _ui.value.copy(items = items, cookingPreferences = prefs)
            }
            .launchIn(viewModelScope)
    }

    fun setFilter(filter: PantryFilter) {
        _ui.value = _ui.value.copy(filter = filter)
    }

    fun setSearchQuery(query: String) {
        _ui.value = _ui.value.copy(searchQuery = query)
    }

    fun dismissError() {
        _ui.value = _ui.value.copy(error = null, errorRes = null)
    }

    fun parseText(input: String) {
        val trimmed = input.trim()
        if (trimmed.isEmpty() || _ui.value.parsing) return
        viewModelScope.launch {
            _ui.value = _ui.value.copy(parsing = true, error = null, errorRes = null)
            try {
                val drafts = container.foodAnalysis.parsePantryFromText(trimmed)
                _ui.value = _ui.value.copy(parsing = false, pendingDrafts = drafts)
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiError) {
                val routed = container.hostedUi.handle(e)
                _ui.value = _ui.value.copy(
                    parsing = false,
                    error = if (routed) null else e.userMessage(container.appContext)
                )
            } catch (e: Throwable) {
                ensureActive()
                _ui.value = _ui.value.copy(
                    parsing = false,
                    error = e.localizedMessage,
                    errorRes = if (e.localizedMessage.isNullOrBlank()) R.string.pantry_parse_failed else null
                )
            }
        }
    }

    fun parseImages(images: List<ByteArray>, note: String? = null) {
        if (images.isEmpty() || _ui.value.parsing) return
        viewModelScope.launch {
            _ui.value = _ui.value.copy(parsing = true, error = null, errorRes = null)
            try {
                val drafts = container.foodAnalysis.parsePantryFromImages(images, note)
                _ui.value = _ui.value.copy(parsing = false, pendingDrafts = drafts)
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiError) {
                val routed = container.hostedUi.handle(e)
                _ui.value = _ui.value.copy(
                    parsing = false,
                    error = if (routed) null else e.userMessage(container.appContext)
                )
            } catch (e: Throwable) {
                ensureActive()
                _ui.value = _ui.value.copy(
                    parsing = false,
                    error = e.localizedMessage,
                    errorRes = if (e.localizedMessage.isNullOrBlank()) R.string.pantry_parse_failed else null
                )
            }
        }
    }

    fun lookupBarcode(barcode: String) {
        if (barcode.isBlank() || _ui.value.parsing) return
        viewModelScope.launch {
            _ui.value = _ui.value.copy(parsing = true, error = null, errorRes = null)
            try {
                val outcome = BarcodeProductLookup.lookup(
                    barcode = barcode,
                    usdaApiKey = container.keyStore.usdaFoodDataCentralApiKey(),
                    savedLabelEntries = { container.foodRepository.entries.first() },
                    openFoodFacts = { code ->
                        OpenFoodFactsService.LookupResult(OpenFoodFactsService.lookup(code), null)
                    }
                )
                ensureActive()
                val draft = PantryBarcodeMapper.fromFoodAnalysis(outcome.analysis, barcode)
                _ui.value = _ui.value.copy(parsing = false, pendingDrafts = listOf(draft))
            } catch (e: CancellationException) {
                throw e
            } catch (e: OpenFoodFactsService.LookupException) {
                ensureActive()
                _ui.value = _ui.value.copy(parsing = false, errorRes = barcodeErrorRes(e.failure))
            } catch (_: FoodDataCentralService.LookupException) {
                ensureActive()
                _ui.value = _ui.value.copy(parsing = false, errorRes = R.string.error_barcode_usda_key_rejected)
            } catch (_: Throwable) {
                ensureActive()
                _ui.value = _ui.value.copy(parsing = false, errorRes = R.string.error_barcode_lookup_failed)
            }
        }
    }

    fun toggleDraftSelected(index: Int) {
        val current = _ui.value.pendingDrafts ?: return
        if (index !in current.indices) return
        _ui.value = _ui.value.copy(
            pendingDrafts = current.toMutableList().also {
                it[index] = it[index].copy(selected = !it[index].selected)
            }
        )
    }

    fun updateDraft(index: Int, updated: PantryItemDraft) {
        val current = _ui.value.pendingDrafts ?: return
        if (index !in current.indices) return
        _ui.value = _ui.value.copy(
            pendingDrafts = current.toMutableList().also { it[index] = updated }
        )
    }

    fun confirmDrafts() {
        val drafts = _ui.value.pendingDrafts ?: return
        _ui.value = _ui.value.copy(pendingDrafts = null)
        viewModelScope.launch {
            container.pantryRepository.addItems(drafts)
        }
    }

    fun dismissDrafts() {
        _ui.value = _ui.value.copy(pendingDrafts = null)
    }

    fun saveItem(item: PantryItem, isNew: Boolean) {
        viewModelScope.launch {
            if (isNew) {
                container.pantryRepository.addItem(item, mergeIfMatching = false)
            } else {
                container.pantryRepository.updateItem(item)
            }
        }
    }

    fun adjustQuantity(item: PantryItem) {
        val step = PantryUnits.stepFor(item.unit)
        adjustQuantityBy(item, step)
    }

    fun adjustQuantityBy(item: PantryItem, delta: Double) {
        viewModelScope.launch {
            container.pantryRepository.adjustQuantity(item.id, delta)
        }
    }

    fun deleteItem(item: PantryItem) {
        viewModelScope.launch {
            container.pantryRepository.deleteItem(item.id)
        }
    }

    fun clearAll() {
        viewModelScope.launch {
            container.pantryRepository.clearAll()
        }
    }

    private fun barcodeErrorRes(failure: OpenFoodFactsService.LookupFailure): Int = when (failure) {
        OpenFoodFactsService.LookupFailure.INVALID_BARCODE -> R.string.error_barcode_invalid
        OpenFoodFactsService.LookupFailure.PRODUCT_NOT_FOUND -> R.string.error_barcode_product_not_found
        OpenFoodFactsService.LookupFailure.MISSING_NUTRITION -> R.string.error_barcode_missing_nutrition
        OpenFoodFactsService.LookupFailure.RATE_LIMITED -> R.string.error_barcode_rate_limited
        OpenFoodFactsService.LookupFailure.SERVICE_UNAVAILABLE -> R.string.error_barcode_service_unavailable
        OpenFoodFactsService.LookupFailure.UNEXPECTED_RESPONSE -> R.string.error_barcode_unexpected_response
        OpenFoodFactsService.LookupFailure.OFFLINE -> R.string.error_barcode_offline
        OpenFoodFactsService.LookupFailure.TIMEOUT -> R.string.error_barcode_timeout
        OpenFoodFactsService.LookupFailure.NETWORK -> R.string.error_barcode_network
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            PantryViewModel(container) as T
    }
}
