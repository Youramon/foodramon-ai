package com.apoorvdarshan.calorietracker.ui.pantry

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apoorvdarshan.calorietracker.AppContainer
import com.apoorvdarshan.calorietracker.R
import com.apoorvdarshan.calorietracker.models.CookingPreferences
import com.apoorvdarshan.calorietracker.models.RecipeDetailLevel
import com.apoorvdarshan.calorietracker.ui.components.FudGlassSurface
import com.apoorvdarshan.calorietracker.ui.navigation.BottomNavScrollPadding
import com.apoorvdarshan.calorietracker.ui.theme.AppColors
import kotlinx.coroutines.launch

@get:StringRes
internal val RecipeDetailLevel.titleRes: Int
    get() = when (this) {
        RecipeDetailLevel.BRIEF -> R.string.cooking_detail_brief
        RecipeDetailLevel.STANDARD -> R.string.cooking_detail_standard
        RecipeDetailLevel.DETAILED -> R.string.cooking_detail_detailed
    }

@get:StringRes
internal val RecipeDetailLevel.subtitleRes: Int
    get() = when (this) {
        RecipeDetailLevel.BRIEF -> R.string.cooking_detail_brief_desc
        RecipeDetailLevel.STANDARD -> R.string.cooking_detail_standard_desc
        RecipeDetailLevel.DETAILED -> R.string.cooking_detail_detailed_desc
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CookingPreferencesScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val persistedStored by container.pantryRepository.cookingPreferences.collectAsState(initial = null)
    val stored = persistedStored ?: CookingPreferences()
    val profile by container.profileRepository.profile.collectAsState(initial = null)
    var notesDraft by remember { mutableStateOf("") }
    var notesInitialized by remember { mutableStateOf(false) }

    LaunchedEffect(persistedStored) {
        val loaded = persistedStored ?: return@LaunchedEffect
        if (!notesInitialized) {
            notesDraft = loaded.notes
            notesInitialized = true
        }
    }

    var customCuisineInput by remember { mutableStateOf("") }
    var customStyleInput by remember { mutableStateOf("") }
    var dislikeInput by remember { mutableStateOf("") }

    fun save(updated: CookingPreferences) {
        scope.launch {
            container.pantryRepository.savePreferences(updated)
        }
    }

    fun toggleTag(list: List<String>, tag: String): List<String> =
        if (list.any { it.equals(tag, ignoreCase = true) }) {
            list.filterNot { it.equals(tag, ignoreCase = true) }
        } else {
            list + tag
        }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 14.dp, bottom = BottomNavScrollPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onBack() }
                        .padding(horizontal = 2.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = AppColors.Calorie,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.back),
                        color = AppColors.Calorie,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            item {
                Text(
                    stringResource(R.string.cooking_prefs_title),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.cooking_prefs_subtitle),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                )
            }

            item {
                FudGlassSurface(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp, padding = 16.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            stringResource(R.string.cooking_detail_section_title),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        RecipeDetailLevel.entries.forEach { level ->
                            val selected = stored.recipeDetailLevel == level
                            Surface(
                                onClick = { save(stored.copy(recipeDetailLevel = level)) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) AppColors.Calorie.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    0.8.dp,
                                    if (selected) AppColors.Calorie.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            stringResource(level.titleRes),
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp,
                                            color = if (selected) AppColors.Calorie else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            stringResource(level.subtitleRes),
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                        )
                                    }
                                    if (selected) {
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = AppColors.Calorie,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                val allCuisines = (CookingPreferences.PresetCuisines + stored.preferredCuisines)
                    .distinctBy { it.lowercase() }
                TagPreferenceSection(
                    title = stringResource(R.string.cooking_cuisines_title),
                    tags = allCuisines,
                    selectedTags = stored.preferredCuisines,
                    input = customCuisineInput,
                    inputPlaceholder = stringResource(R.string.cooking_cuisines_add_placeholder),
                    onInputChange = { customCuisineInput = it },
                    onToggle = { tag -> save(stored.copy(preferredCuisines = toggleTag(stored.preferredCuisines, tag))) },
                    onAddCustom = {
                        val trimmed = customCuisineInput.trim()
                        if (trimmed.isNotEmpty()) {
                            customCuisineInput = ""
                            save(stored.mergedWith(addCuisines = listOf(trimmed)))
                        }
                    }
                )
            }

            item {
                val allStyles = (CookingPreferences.PresetFlavorStyles + stored.flavorAndStyleTags)
                    .distinctBy { it.lowercase() }
                TagPreferenceSection(
                    title = stringResource(R.string.cooking_styles_title),
                    tags = allStyles,
                    selectedTags = stored.flavorAndStyleTags,
                    input = customStyleInput,
                    inputPlaceholder = stringResource(R.string.cooking_styles_add_placeholder),
                    onInputChange = { customStyleInput = it },
                    onToggle = { tag -> save(stored.copy(flavorAndStyleTags = toggleTag(stored.flavorAndStyleTags, tag))) },
                    onAddCustom = {
                        val trimmed = customStyleInput.trim()
                        if (trimmed.isNotEmpty()) {
                            customStyleInput = ""
                            save(stored.mergedWith(addStyles = listOf(trimmed)))
                        }
                    }
                )
            }

            item {
                FudGlassSurface(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp, padding = 16.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.cooking_variety_title),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                stringResource(R.string.cooking_variety_subtitle),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                            )
                        }
                        Switch(
                            checked = stored.varietyPreference,
                            onCheckedChange = { enabled -> save(stored.copy(varietyPreference = enabled)) },
                            colors = SwitchDefaults.colors(checkedTrackColor = AppColors.Calorie)
                        )
                    }
                }
            }

            item {
                FudGlassSurface(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp, padding = 16.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            stringResource(R.string.cooking_dislikes_title),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (stored.dislikedIngredients.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                stored.dislikedIngredients.forEach { item ->
                                    Surface(
                                        onClick = {
                                            save(stored.mergedWith(removeDislikes = listOf(item)))
                                        },
                                        shape = RoundedCornerShape(16.dp),
                                        color = Color(0xFFD32F2F).copy(alpha = 0.10f),
                                        border = BorderStroke(0.6.dp, Color(0xFFD32F2F).copy(alpha = 0.3f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(item, fontSize = 13.sp, color = Color(0xFFD32F2F))
                                            Icon(Icons.Filled.Close, contentDescription = null, tint = Color(0xFFD32F2F), modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = dislikeInput,
                                onValueChange = { dislikeInput = it },
                                placeholder = { Text(stringResource(R.string.cooking_dislikes_placeholder)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = {
                                    val trimmed = dislikeInput.trim()
                                    if (trimmed.isNotEmpty()) {
                                        dislikeInput = ""
                                        save(stored.mergedWith(addDislikes = listOf(trimmed)))
                                    }
                                }),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    val trimmed = dislikeInput.trim()
                                    if (trimmed.isNotEmpty()) {
                                        dislikeInput = ""
                                        save(stored.mergedWith(addDislikes = listOf(trimmed)))
                                    }
                                }
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.coach_proposal_add), tint = AppColors.Calorie)
                            }
                        }
                        val allergens = profile?.allergenSensitivities.orEmpty()
                        if (allergens.isNotEmpty()) {
                            Text(
                                stringResource(R.string.cooking_allergens_note, allergens.joinToString(", ")),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                            )
                        }
                    }
                }
            }

            item {
                FudGlassSurface(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp, padding = 16.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.cooking_notes_title),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedTextField(
                            value = notesDraft,
                            onValueChange = {
                                notesDraft = it
                                save(stored.copy(notes = it))
                            },
                            placeholder = { Text(stringResource(R.string.cooking_notes_placeholder)) },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagPreferenceSection(
    title: String,
    tags: List<String>,
    selectedTags: List<String>,
    input: String,
    inputPlaceholder: String,
    onInputChange: (String) -> Unit,
    onToggle: (String) -> Unit,
    onAddCustom: () -> Unit
) {
    FudGlassSurface(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp, padding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tags.forEach { tag ->
                    val selected = selectedTags.any { it.equals(tag, ignoreCase = true) }
                    FilterPill(
                        label = tag,
                        selected = selected,
                        onClick = { onToggle(tag) }
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = onInputChange,
                    placeholder = { Text(inputPlaceholder) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onAddCustom() }),
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onAddCustom) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.coach_proposal_add), tint = AppColors.Calorie)
                }
            }
        }
    }
}
