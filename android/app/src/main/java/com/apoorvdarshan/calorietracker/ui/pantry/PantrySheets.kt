package com.apoorvdarshan.calorietracker.ui.pantry

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apoorvdarshan.calorietracker.R
import com.apoorvdarshan.calorietracker.models.PantryCategory
import com.apoorvdarshan.calorietracker.models.PantryItem
import com.apoorvdarshan.calorietracker.models.PantryItemDraft
import com.apoorvdarshan.calorietracker.models.PantryLocation
import com.apoorvdarshan.calorietracker.models.PantryUnits
import com.apoorvdarshan.calorietracker.ui.components.FudGlassSurface
import com.apoorvdarshan.calorietracker.ui.theme.AppColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@get:StringRes
internal val PantryLocation.labelRes: Int
    get() = when (this) {
        PantryLocation.FRIDGE -> R.string.pantry_location_fridge
        PantryLocation.FREEZER -> R.string.pantry_location_freezer
        PantryLocation.PANTRY -> R.string.pantry_location_pantry
    }

internal val PantryLocation.icon: ImageVector
    get() = when (this) {
        PantryLocation.FRIDGE -> Icons.Filled.Kitchen
        PantryLocation.FREEZER -> Icons.Filled.AcUnit
        PantryLocation.PANTRY -> Icons.Filled.Inventory2
    }

@get:StringRes
internal val PantryCategory.labelRes: Int
    get() = when (this) {
        PantryCategory.PRODUCE -> R.string.pantry_category_produce
        PantryCategory.PROTEIN -> R.string.pantry_category_protein
        PantryCategory.DAIRY -> R.string.pantry_category_dairy
        PantryCategory.GRAINS -> R.string.pantry_category_grains
        PantryCategory.CANNED_DRY -> R.string.pantry_category_canned_dry
        PantryCategory.SPICES_CONDIMENTS -> R.string.pantry_category_spices_condiments
        PantryCategory.BEVERAGES -> R.string.pantry_category_beverages
        PantryCategory.SNACKS -> R.string.pantry_category_snacks
        PantryCategory.OTHER -> R.string.pantry_category_other
    }

private val QuickUnits = listOf("g", "kg", "ml", "l", "pcs", "cans", "pack")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantryReviewSheet(
    drafts: List<PantryItemDraft>,
    onToggleSelected: (Int) -> Unit,
    onUpdateDraft: (Int, PantryItemDraft) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectedCount = drafts.count { it.selected && it.name.isNotBlank() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                stringResource(R.string.pantry_review_title),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                stringResource(R.string.pantry_review_subtitle),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                drafts.forEachIndexed { index, draft ->
                    androidx.compose.runtime.key(index, draft.barcode) {
                        DraftReviewRow(
                            draft = draft,
                            onToggle = { onToggleSelected(index) },
                            onUpdate = { onUpdateDraft(index, it) }
                        )
                    }
                }
            }

            Button(
                onClick = onConfirm,
                enabled = selectedCount > 0,
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Calorie, contentColor = Color.White),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text(
                    stringResource(R.string.pantry_review_add_count, selectedCount),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp
                )
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
            }
        }
    }
}

@Composable
private fun DraftReviewRow(
    draft: PantryItemDraft,
    onToggle: () -> Unit,
    onUpdate: (PantryItemDraft) -> Unit
) {
    var qtyText by remember {
        mutableStateOf(
            draft.quantity?.let { q ->
                if (kotlin.math.abs(q - kotlin.math.round(q)) < 0.01) kotlin.math.round(q).toInt().toString()
                else String.format(Locale.US, "%.2f", q).trimEnd('0').trimEnd('.')
            }.orEmpty()
        )
    }

    FudGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        padding = 12.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = draft.selected,
                    onCheckedChange = { onToggle() },
                    colors = CheckboxDefaults.colors(checkedColor = AppColors.Calorie)
                )
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { onUpdate(draft.copy(name = it)) },
                    label = { Text(stringResource(R.string.pantry_field_name)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { raw ->
                        qtyText = raw
                        val parsed = raw.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
                        onUpdate(draft.copy(quantity = parsed))
                    },
                    label = { Text(stringResource(R.string.pantry_field_quantity)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = draft.unit.orEmpty(),
                    onValueChange = { raw ->
                        onUpdate(draft.copy(unit = raw.trim().takeIf { it.isNotEmpty() }))
                    },
                    label = { Text(stringResource(R.string.pantry_field_unit)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PantryLocation.entries.forEach { loc ->
                    val selected = draft.location == loc
                    FilterPill(
                        label = stringResource(loc.labelRes),
                        selected = selected,
                        onClick = { onUpdate(draft.copy(location = loc)) }
                    )
                }
                draft.expiresOn?.let { exp ->
                    FilterPill(
                        label = stringResource(R.string.pantry_expires_label, exp),
                        selected = false,
                        onClick = { onUpdate(draft.copy(expiresOn = null)) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PantryItemEditorSheet(
    existing: PantryItem?,
    onSave: (PantryItem) -> Unit,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var quantityText by remember(existing) {
        mutableStateOf(
            existing?.quantity?.let { q ->
                if (kotlin.math.abs(q - kotlin.math.round(q)) < 0.01) kotlin.math.round(q).toInt().toString()
                else String.format(Locale.US, "%.2f", q).trimEnd('0').trimEnd('.')
            }.orEmpty()
        )
    }
    var unit by remember(existing) { mutableStateOf(existing?.unit.orEmpty()) }
    var location by remember(existing) { mutableStateOf(existing?.location ?: PantryLocation.PANTRY) }
    var category by remember(existing) { mutableStateOf(existing?.category ?: PantryCategory.OTHER) }
    var expiresOn by remember(existing) { mutableStateOf(existing?.expiresOn) }
    var notes by remember(existing) { mutableStateOf(existing?.notes.orEmpty()) }
    var showDatePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    stringResource(if (existing == null) R.string.pantry_editor_add_title else R.string.pantry_editor_edit_title),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                if (existing != null && onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = Color(0xFFD32F2F), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.action_delete), color = Color(0xFFD32F2F))
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.pantry_field_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = quantityText,
                    onValueChange = { quantityText = it },
                    label = { Text(stringResource(R.string.pantry_field_quantity)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = unit,
                    onValueChange = { unit = it },
                    label = { Text(stringResource(R.string.pantry_field_unit)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QuickUnits.forEach { candidate ->
                    FilterPill(
                        label = candidate,
                        selected = PantryUnits.normalize(unit) == candidate,
                        onClick = { unit = candidate }
                    )
                }
            }

            Text(
                stringResource(R.string.pantry_field_location),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PantryLocation.entries.forEach { loc ->
                    FilterPill(
                        label = stringResource(loc.labelRes),
                        selected = location == loc,
                        onClick = { location = loc }
                    )
                }
            }

            Text(
                stringResource(R.string.pantry_field_category),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PantryCategory.entries.forEach { cat ->
                    FilterPill(
                        label = stringResource(cat.labelRes),
                        selected = category == cat,
                        onClick = { category = cat }
                    )
                }
            }

            Text(
                stringResource(R.string.pantry_field_expiry),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            val today = remember { LocalDate.now() }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterPill(
                    label = stringResource(R.string.pantry_expiry_none),
                    selected = expiresOn == null,
                    onClick = { expiresOn = null }
                )
                listOf(3L, 7L, 14L, 30L).forEach { days ->
                    val target = today.plusDays(days).format(DateTimeFormatter.ISO_LOCAL_DATE)
                    FilterPill(
                        label = stringResource(R.string.pantry_expiry_in_days, days.toInt()),
                        selected = expiresOn == target,
                        onClick = { expiresOn = target }
                    )
                }
                FilterPill(
                    label = expiresOn ?: stringResource(R.string.pantry_expiry_pick_date),
                    icon = Icons.Filled.CalendarToday,
                    selected = expiresOn != null && listOf(3L, 7L, 14L, 30L).none {
                        today.plusDays(it).format(DateTimeFormatter.ISO_LOCAL_DATE) == expiresOn
                    },
                    onClick = { showDatePicker = true }
                )
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(stringResource(R.string.pantry_field_notes)) },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    val parsedQty = quantityText.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
                    val item = (existing ?: PantryItem(name = name.trim())).copy(
                        name = name.trim(),
                        quantity = parsedQty,
                        unit = PantryUnits.normalize(unit),
                        location = location,
                        category = category,
                        expiresOn = expiresOn,
                        notes = notes.trim().takeIf { it.isNotEmpty() }
                    )
                    onSave(item)
                },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Calorie, contentColor = Color.White),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text(stringResource(R.string.action_save), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = expiresOn?.let { raw ->
            runCatching { LocalDate.parse(raw).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
        } ?: Instant.now().toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        expiresOn = picked.format(DateTimeFormatter.ISO_LOCAL_DATE)
                    }
                    showDatePicker = false
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
internal fun FilterPill(
    label: String,
    selected: Boolean,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Surface(
        onClick = onClick,
        shape = shape,
        color = if (selected) AppColors.Calorie.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            0.8.dp,
            if (selected) AppColors.Calorie.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (selected) AppColors.Calorie else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    modifier = Modifier.size(14.dp)
                )
            } else if (selected) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = AppColors.Calorie,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                label,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) AppColors.Calorie else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
            )
        }
    }
}
