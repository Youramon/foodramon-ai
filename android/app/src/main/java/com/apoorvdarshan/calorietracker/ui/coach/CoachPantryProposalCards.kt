package com.apoorvdarshan.calorietracker.ui.coach

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apoorvdarshan.calorietracker.R
import com.apoorvdarshan.calorietracker.models.CoachExerciseProposal
import com.apoorvdarshan.calorietracker.models.CoachMealProposal
import com.apoorvdarshan.calorietracker.models.CoachPantryProposal
import com.apoorvdarshan.calorietracker.models.CoachPreferenceProposal
import com.apoorvdarshan.calorietracker.models.PantryUnits
import com.apoorvdarshan.calorietracker.ui.pantry.labelRes
import com.apoorvdarshan.calorietracker.ui.pantry.titleRes
import com.apoorvdarshan.calorietracker.ui.theme.AppColors
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MealRecipeProposalCard(
    proposal: CoachMealProposal,
    busy: Boolean,
    onLog: (deductFromPantry: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val onSurface = MaterialTheme.colorScheme.onSurface
    var deductFromPantry by remember(proposal.id) {
        mutableStateOf(proposal.pantryIngredients.isNotEmpty())
    }
    var instructionsExpanded by remember(proposal.id) {
        mutableStateOf(proposal.instructions.size <= 4)
    }

    Column(
        modifier = Modifier
            .widthIn(max = 320.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
            .background(AppColors.Calorie.copy(alpha = 0.045f))
            .border(0.6.dp, AppColors.Calorie.copy(alpha = 0.18f), shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Filled.Restaurant,
                    contentDescription = null,
                    tint = AppColors.Calorie,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    stringResource(R.string.coach_meal_proposal_title),
                    color = AppColors.Calorie,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (proposal.prepTimeMinutes != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        stringResource(R.string.coach_meal_prep_minutes, proposal.prepTimeMinutes),
                        color = onSurface.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        Text(proposal.name, color = onSurface, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)

        if (abs(proposal.servings - 1.0) > 0.05) {
            Text(
                stringResource(R.string.coach_meal_servings, formatNumber(proposal.servings)),
                color = onSurface.copy(alpha = 0.65f),
                fontSize = 12.sp
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MacroChip(stringResource(R.string.coach_meal_macro_kcal, proposal.calories), AppColors.Calorie)
            MacroChip(stringResource(R.string.coach_meal_macro_protein, formatNumber(proposal.protein)), AppColors.Protein)
            MacroChip(stringResource(R.string.coach_meal_macro_carbs, formatNumber(proposal.carbs)), AppColors.Carbs)
            MacroChip(stringResource(R.string.coach_meal_macro_fat, formatNumber(proposal.fat)), AppColors.Fat)
            proposal.fiber?.takeIf { it > 0.0 }?.let { fiber ->
                MacroChip(stringResource(R.string.coach_meal_macro_fiber, formatNumber(fiber)), onSurface.copy(alpha = 0.7f))
            }
        }

        proposal.whyItFits?.takeIf { it.isNotBlank() }?.let { reason ->
            Text(
                reason,
                color = onSurface.copy(alpha = 0.72f),
                fontSize = 12.5.sp,
                lineHeight = 17.sp
            )
        }

        if (proposal.pantryIngredients.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        Icons.Filled.Kitchen,
                        contentDescription = null,
                        tint = Color(0xFF34C759),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        stringResource(R.string.coach_meal_from_pantry),
                        color = onSurface.copy(alpha = 0.85f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                proposal.pantryIngredients.forEach { ingredient ->
                    Text(
                        "• ${ingredient.formattedSummary()}",
                        color = onSurface.copy(alpha = 0.75f),
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        }

        if (proposal.missingIngredients.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        Icons.Filled.ShoppingCart,
                        contentDescription = null,
                        tint = AppColors.Carbs,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        stringResource(R.string.coach_meal_to_buy),
                        color = onSurface.copy(alpha = 0.85f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                proposal.missingIngredients.forEach { ingredient ->
                    Text(
                        "• ${ingredient.formattedSummary()}",
                        color = onSurface.copy(alpha = 0.75f),
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        }

        if (proposal.instructions.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { instructionsExpanded = !instructionsExpanded }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        if (instructionsExpanded) {
                            stringResource(R.string.coach_meal_hide_steps)
                        } else {
                            stringResource(R.string.coach_meal_show_steps, proposal.instructions.size)
                        },
                        color = AppColors.Calorie,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        if (instructionsExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = AppColors.Calorie,
                        modifier = Modifier.size(16.dp)
                    )
                }
                if (instructionsExpanded) {
                    proposal.instructions.forEachIndexed { index, step ->
                        Text(
                            "${index + 1}. $step",
                            color = onSurface.copy(alpha = 0.78f),
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }

        when (proposal.status) {
            CoachExerciseProposal.Status.PENDING -> {
                if (proposal.pantryIngredients.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !busy) { deductFromPantry = !deductFromPantry }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Checkbox(
                            checked = deductFromPantry,
                            onCheckedChange = if (!busy) { checked -> deductFromPantry = checked } else null,
                            colors = CheckboxDefaults.colors(checkedColor = AppColors.Calorie)
                        )
                        Text(
                            stringResource(R.string.coach_meal_deduct_pantry),
                            color = onSurface.copy(alpha = 0.85f),
                            fontSize = 12.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onLog(deductFromPantry && proposal.pantryIngredients.isNotEmpty()) },
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.Calorie, contentColor = Color.White),
                        modifier = Modifier
                            .weight(1.3f)
                            .heightIn(min = 44.dp)
                    ) {
                        Text(
                            stringResource(R.string.coach_meal_cooked_log),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !busy,
                        modifier = Modifier
                            .weight(0.9f)
                            .heightIn(min = 44.dp)
                    ) {
                        Text(
                            stringResource(R.string.coach_proposal_dismiss),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
            CoachExerciseProposal.Status.ADDED -> ProposalOutcome(
                icon = Icons.Filled.CheckCircle,
                text = stringResource(
                    if (proposal.deductedFromPantry) R.string.coach_meal_logged_deducted
                    else R.string.coach_meal_logged
                ),
                color = Color(0xFF34C759)
            )
            CoachExerciseProposal.Status.DISMISSED -> ProposalOutcome(
                icon = Icons.Filled.Close,
                text = stringResource(R.string.coach_proposal_dismissed),
                color = onSurface.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
internal fun PantryUpdateProposalCard(
    proposal: CoachPantryProposal,
    busy: Boolean,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val onSurface = MaterialTheme.colorScheme.onSurface
    val isAdd = proposal.action == CoachPantryProposal.Action.ADD

    Column(
        modifier = Modifier
            .widthIn(max = 320.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
            .background(AppColors.Calorie.copy(alpha = 0.045f))
            .border(0.6.dp, AppColors.Calorie.copy(alpha = 0.18f), shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(
                Icons.Filled.Kitchen,
                contentDescription = null,
                tint = AppColors.Calorie,
                modifier = Modifier.size(14.dp)
            )
            Text(
                stringResource(
                    if (isAdd) R.string.coach_pantry_add_title
                    else R.string.coach_pantry_remove_title
                ),
                color = AppColors.Calorie,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        proposal.items.forEach { item ->
            val qty = PantryUnits.formatQuantity(item.quantity, item.unit)
            val loc = stringResource(item.location.labelRes)
            val line = buildString {
                append("• ").append(item.name)
                if (qty != null) append(" ($qty)")
                if (isAdd) append(" · $loc")
            }
            Text(line, color = onSurface.copy(alpha = 0.85f), fontSize = 13.sp, lineHeight = 18.sp)
        }

        Spacer(Modifier.height(4.dp))
        when (proposal.status) {
            CoachExerciseProposal.Status.PENDING -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onApply,
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Calorie, contentColor = Color.White),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                ) {
                    Text(
                        stringResource(
                            if (isAdd) R.string.coach_pantry_confirm_add
                            else R.string.coach_pantry_confirm_remove
                        ),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                ) {
                    Text(stringResource(R.string.coach_proposal_dismiss), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
            CoachExerciseProposal.Status.ADDED -> ProposalOutcome(
                icon = Icons.Filled.CheckCircle,
                text = stringResource(
                    if (isAdd) R.string.coach_pantry_added
                    else R.string.coach_pantry_removed
                ),
                color = Color(0xFF34C759)
            )
            CoachExerciseProposal.Status.DISMISSED -> ProposalOutcome(
                icon = Icons.Filled.Close,
                text = stringResource(R.string.coach_proposal_dismissed),
                color = onSurface.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
internal fun PreferenceUpdateProposalCard(
    proposal: CoachPreferenceProposal,
    busy: Boolean,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val onSurface = MaterialTheme.colorScheme.onSurface

    Column(
        modifier = Modifier
            .widthIn(max = 320.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
            .background(AppColors.Calorie.copy(alpha = 0.045f))
            .border(0.6.dp, AppColors.Calorie.copy(alpha = 0.18f), shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(
                Icons.Filled.Tune,
                contentDescription = null,
                tint = AppColors.Calorie,
                modifier = Modifier.size(14.dp)
            )
            Text(
                stringResource(R.string.coach_prefs_proposal_title),
                color = AppColors.Calorie,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (proposal.addCuisines.isNotEmpty()) {
            Text(
                stringResource(R.string.coach_prefs_cuisines_line, proposal.addCuisines.joinToString(", ")),
                color = onSurface.copy(alpha = 0.8f),
                fontSize = 13.sp
            )
        }
        if (proposal.addStyles.isNotEmpty()) {
            Text(
                stringResource(R.string.coach_prefs_styles_line, proposal.addStyles.joinToString(", ")),
                color = onSurface.copy(alpha = 0.8f),
                fontSize = 13.sp
            )
        }
        if (proposal.addDislikes.isNotEmpty()) {
            Text(
                stringResource(R.string.coach_prefs_add_dislikes_line, proposal.addDislikes.joinToString(", ")),
                color = onSurface.copy(alpha = 0.8f),
                fontSize = 13.sp
            )
        }
        if (proposal.removeDislikes.isNotEmpty()) {
            Text(
                stringResource(R.string.coach_prefs_remove_dislikes_line, proposal.removeDislikes.joinToString(", ")),
                color = onSurface.copy(alpha = 0.8f),
                fontSize = 13.sp
            )
        }
        proposal.recipeDetailLevel?.let { level ->
            Text(
                stringResource(R.string.coach_prefs_detail_line, stringResource(level.titleRes)),
                color = onSurface.copy(alpha = 0.8f),
                fontSize = 13.sp
            )
        }
        proposal.notes?.takeIf { it.isNotBlank() }?.let { note ->
            Text(
                stringResource(R.string.coach_prefs_notes_line, note),
                color = onSurface.copy(alpha = 0.8f),
                fontSize = 13.sp
            )
        }

        Spacer(Modifier.height(4.dp))
        when (proposal.status) {
            CoachExerciseProposal.Status.PENDING -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onApply,
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Calorie, contentColor = Color.White),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                ) {
                    Text(stringResource(R.string.coach_prefs_save), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                ) {
                    Text(stringResource(R.string.coach_proposal_dismiss), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
            CoachExerciseProposal.Status.ADDED -> ProposalOutcome(
                icon = Icons.Filled.CheckCircle,
                text = stringResource(R.string.coach_prefs_saved),
                color = Color(0xFF34C759)
            )
            CoachExerciseProposal.Status.DISMISSED -> ProposalOutcome(
                icon = Icons.Filled.Close,
                text = stringResource(R.string.coach_proposal_dismissed),
                color = onSurface.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
private fun MacroChip(label: String, tint: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(tint.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            label,
            color = tint,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private fun formatNumber(value: Double): String =
    if (abs(value - round(value)) < 0.05) {
        round(value).toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }
