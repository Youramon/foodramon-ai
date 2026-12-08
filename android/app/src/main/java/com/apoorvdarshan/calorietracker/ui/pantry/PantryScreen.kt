package com.apoorvdarshan.calorietracker.ui.pantry

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apoorvdarshan.calorietracker.AppContainer
import com.apoorvdarshan.calorietracker.R
import com.apoorvdarshan.calorietracker.models.PantryFreshness
import com.apoorvdarshan.calorietracker.models.PantryItem
import com.apoorvdarshan.calorietracker.models.PantryUnits
import com.apoorvdarshan.calorietracker.ui.components.FudGlassSurface
import com.apoorvdarshan.calorietracker.ui.components.InAppCameraCaptureDialog
import com.apoorvdarshan.calorietracker.ui.home.BarcodeScannerSheet
import com.apoorvdarshan.calorietracker.ui.home.VoiceInputSheet
import com.apoorvdarshan.calorietracker.ui.navigation.BottomNavScrollPadding
import com.apoorvdarshan.calorietracker.ui.theme.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class PantryCameraTarget {
    BARCODE,
    PHOTO
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PantryScreen(
    container: AppContainer,
    showBackButton: Boolean = false,
    onBack: () -> Unit = {},
    onOpenPreferences: () -> Unit,
    onAskCoach: (String) -> Unit
) {
    val vm: PantryViewModel = viewModel(factory = PantryViewModel.Factory(container))
    val ui by vm.ui.collectAsState()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    var quickInput by remember { mutableStateOf("") }
    var showVoiceSheet by remember { mutableStateOf(false) }
    var showBarcodeSheet by remember { mutableStateOf(false) }
    var showPhotoSourceDialog by remember { mutableStateOf(false) }
    var showCameraCapture by remember { mutableStateOf(false) }
    var showManualEditor by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<PantryItem?>(null) }
    var pendingCameraTarget by remember { mutableStateOf<PantryCameraTarget?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val cameraPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val target = pendingCameraTarget
        pendingCameraTarget = null
        if (granted) {
            when (target) {
                PantryCameraTarget.BARCODE -> showBarcodeSheet = true
                PantryCameraTarget.PHOTO -> showCameraCapture = true
                null -> Unit
            }
        }
    }

    fun launchWithCameraPermission(target: PantryCameraTarget) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            when (target) {
                PantryCameraTarget.BARCODE -> showBarcodeSheet = true
                PantryCameraTarget.PHOTO -> showCameraCapture = true
            }
        } else {
            pendingCameraTarget = target
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(3)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val images = withContext(Dispatchers.IO) {
                    uris.mapNotNull { uri ->
                        ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    }
                }
                if (images.isNotEmpty()) vm.parseImages(images)
            }
        }
    }

    val cookGeneralPrompt = stringResource(R.string.pantry_ask_coach_prompt)
    val cookExpiringPrompt = stringResource(R.string.pantry_ask_coach_expiring_prompt)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        stringResource(R.string.pantry_title),
                        fontWeight = FontWeight.SemiBold
                    )
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.back),
                                tint = AppColors.Calorie
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onOpenPreferences) {
                        Icon(
                            Icons.Filled.Tune,
                            contentDescription = stringResource(R.string.pantry_preferences_a11y),
                            tint = AppColors.Calorie
                        )
                    }
                    IconButton(onClick = { onAskCoach(cookGeneralPrompt) }) {
                        Icon(
                            Icons.Filled.AutoAwesome,
                            contentDescription = stringResource(R.string.pantry_ask_coach_a11y),
                            tint = AppColors.Calorie
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("pantry.list"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = BottomNavScrollPadding
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "quick_add") {
                FudGlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    padding = 14.dp
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            stringResource(R.string.pantry_quick_add_title),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = quickInput,
                                onValueChange = { quickInput = it },
                                placeholder = {
                                    Text(
                                        stringResource(R.string.pantry_quick_add_placeholder),
                                        fontSize = 14.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = {
                                    if (quickInput.isNotBlank() && !ui.parsing) {
                                        val text = quickInput
                                        quickInput = ""
                                        keyboard?.hide()
                                        focusManager.clearFocus()
                                        vm.parseText(text)
                                    }
                                }),
                                maxLines = 3,
                                modifier = Modifier.weight(1f).testTag("pantry.quickInput")
                            )
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (quickInput.isNotBlank() && !ui.parsing) AppColors.Calorie
                                        else AppColors.Calorie.copy(alpha = 0.25f)
                                    )
                                    .clickable(enabled = quickInput.isNotBlank() && !ui.parsing) {
                                        val text = quickInput
                                        quickInput = ""
                                        keyboard?.hide()
                                        focusManager.clearFocus()
                                        vm.parseText(text)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (ui.parsing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = Color.White,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        Icons.Filled.ArrowUpward,
                                        contentDescription = stringResource(R.string.pantry_parse_action),
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            InputActionChip(
                                icon = Icons.Filled.Mic,
                                label = stringResource(R.string.pantry_action_voice),
                                enabled = !ui.parsing,
                                onClick = { showVoiceSheet = true }
                            )
                            InputActionChip(
                                icon = Icons.Filled.QrCodeScanner,
                                label = stringResource(R.string.pantry_action_barcode),
                                enabled = !ui.parsing,
                                onClick = { launchWithCameraPermission(PantryCameraTarget.BARCODE) }
                            )
                            InputActionChip(
                                icon = Icons.Filled.CameraAlt,
                                label = stringResource(R.string.pantry_action_photo),
                                enabled = !ui.parsing,
                                onClick = { showPhotoSourceDialog = true }
                            )
                            InputActionChip(
                                icon = Icons.Filled.Add,
                                label = stringResource(R.string.pantry_action_manual),
                                enabled = !ui.parsing,
                                onClick = { showManualEditor = true }
                            )
                        }
                    }
                }
            }

            if (ui.error != null || ui.errorRes != null) {
                item(key = "error") {
                    val resolvedError = ui.error ?: stringResource(ui.errorRes!!)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFFD32F2F).copy(alpha = 0.08f))
                            .border(0.6.dp, Color(0xFFD32F2F).copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.Warning,
                            contentDescription = null,
                            tint = Color(0xFFD32F2F),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            resolvedError,
                            fontSize = 13.sp,
                            color = Color(0xFFD32F2F),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = vm::dismissError, modifier = Modifier.size(28.dp)) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_cancel),
                                tint = Color(0xFFD32F2F),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            if (ui.expiringCount > 0) {
                item(key = "expiring_banner") {
                    FudGlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 18.dp,
                        padding = 14.dp
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Filled.Warning,
                                contentDescription = null,
                                tint = Color(0xFFFF9500),
                                modifier = Modifier.size(22.dp)
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.pantry_expiring_banner_title, ui.expiringCount),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    stringResource(R.string.pantry_expiring_banner_subtitle),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                )
                            }
                            TextButton(onClick = { onAskCoach(cookExpiringPrompt) }) {
                                Text(
                                    stringResource(R.string.pantry_cook_now),
                                    color = AppColors.Calorie,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            if (ui.items.isNotEmpty()) {
                item(key = "filters_search") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterPill(
                                label = stringResource(R.string.pantry_filter_all, ui.items.size),
                                selected = ui.filter == PantryFilter.ALL,
                                onClick = { vm.setFilter(PantryFilter.ALL) }
                            )
                            FilterPill(
                                label = stringResource(R.string.pantry_location_fridge),
                                selected = ui.filter == PantryFilter.FRIDGE,
                                onClick = { vm.setFilter(PantryFilter.FRIDGE) }
                            )
                            FilterPill(
                                label = stringResource(R.string.pantry_location_freezer),
                                selected = ui.filter == PantryFilter.FREEZER,
                                onClick = { vm.setFilter(PantryFilter.FREEZER) }
                            )
                            FilterPill(
                                label = stringResource(R.string.pantry_location_pantry),
                                selected = ui.filter == PantryFilter.PANTRY,
                                onClick = { vm.setFilter(PantryFilter.PANTRY) }
                            )
                            if (ui.expiringCount > 0) {
                                FilterPill(
                                    label = stringResource(R.string.pantry_filter_expiring, ui.expiringCount),
                                    selected = ui.filter == PantryFilter.EXPIRING,
                                    onClick = { vm.setFilter(PantryFilter.EXPIRING) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = ui.searchQuery,
                            onValueChange = vm::setSearchQuery,
                            placeholder = { Text(stringResource(R.string.pantry_search_placeholder)) },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (ui.searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { vm.setSearchQuery("") }) {
                                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.clear_search))
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            val visibleItems = ui.filteredItems
            if (ui.items.isEmpty()) {
                item(key = "empty_pantry") {
                    FudGlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 22.dp,
                        padding = 24.dp
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Filled.Kitchen,
                                contentDescription = null,
                                tint = AppColors.Calorie,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                stringResource(R.string.pantry_empty_title),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                stringResource(R.string.pantry_empty_subtitle),
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = { showManualEditor = true },
                                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Calorie, contentColor = Color.White),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text(stringResource(R.string.pantry_action_manual))
                            }
                        }
                    }
                }
            } else if (visibleItems.isEmpty()) {
                item(key = "no_matches") {
                    FudGlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 20.dp,
                        padding = 20.dp
                    ) {
                        Text(
                            stringResource(R.string.pantry_no_matches),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                        )
                    }
                }
            } else {
                items(visibleItems, key = { it.id }) { item ->
                    PantryItemCard(
                        item = item,
                        onAdjust = { delta -> vm.adjustQuantityBy(item, delta) },
                        onClick = { editingItem = item },
                        onDelete = { vm.deleteItem(item) }
                    )
                }

                item(key = "footer_actions") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { onAskCoach(cookGeneralPrompt) },
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = AppColors.Calorie, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.pantry_ask_coach_cta), color = AppColors.Calorie)
                        }
                        TextButton(onClick = { showClearConfirm = true }) {
                            Text(stringResource(R.string.pantry_clear_all), color = Color(0xFFD32F2F))
                        }
                    }
                }
            }
        }
    }

    if (showVoiceSheet) {
        VoiceInputSheet(
            container = container,
            placeholderRes = R.string.pantry_voice_placeholder,
            onDismiss = { showVoiceSheet = false },
            onSubmit = { transcript ->
                showVoiceSheet = false
                vm.parseText(transcript)
            }
        )
    }

    if (showBarcodeSheet) {
        BarcodeScannerSheet(
            onBarcode = { code ->
                showBarcodeSheet = false
                vm.lookupBarcode(code)
            },
            onDismiss = { showBarcodeSheet = false }
        )
    }

    if (showPhotoSourceDialog) {
        AlertDialog(
            onDismissRequest = { showPhotoSourceDialog = false },
            title = { Text(stringResource(R.string.pantry_photo_dialog_title)) },
            text = { Text(stringResource(R.string.pantry_photo_dialog_message)) },
            confirmButton = {
                TextButton(onClick = {
                    showPhotoSourceDialog = false
                    launchWithCameraPermission(PantryCameraTarget.PHOTO)
                }) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.pantry_photo_take))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showPhotoSourceDialog = false
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.pantry_photo_gallery))
                }
            }
        )
    }

    if (showCameraCapture) {
        InAppCameraCaptureDialog(
            onCapture = { bytes ->
                showCameraCapture = false
                vm.parseImages(listOf(bytes))
            },
            onDismiss = { showCameraCapture = false }
        )
    }

    ui.pendingDrafts?.let { drafts ->
        PantryReviewSheet(
            drafts = drafts,
            onToggleSelected = vm::toggleDraftSelected,
            onUpdateDraft = vm::updateDraft,
            onConfirm = vm::confirmDrafts,
            onDismiss = vm::dismissDrafts
        )
    }

    if (showManualEditor || editingItem != null) {
        val current = editingItem
        PantryItemEditorSheet(
            existing = current,
            onSave = { updated ->
                vm.saveItem(updated, isNew = current == null)
                showManualEditor = false
                editingItem = null
            },
            onDelete = current?.let { target ->
                {
                    vm.deleteItem(target)
                    editingItem = null
                }
            },
            onDismiss = {
                showManualEditor = false
                editingItem = null
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(stringResource(R.string.pantry_clear_dialog_title)) },
            text = { Text(stringResource(R.string.pantry_clear_dialog_message)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.clearAll()
                    showClearConfirm = false
                }) { Text(stringResource(R.string.pantry_clear_all), color = Color(0xFFD32F2F)) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
private fun InputActionChip(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = AppColors.Calorie.copy(alpha = 0.10f),
        border = BorderStroke(0.6.dp, AppColors.Calorie.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = AppColors.Calorie, modifier = Modifier.size(16.dp))
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = AppColors.Calorie)
        }
    }
}

@Composable
private fun PantryItemCard(
    item: PantryItem,
    onAdjust: (Double) -> Unit,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val freshness = item.freshness()
    val days = item.daysUntilExpiry()
    val step = PantryUnits.stepFor(item.unit)

    FudGlassSurface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        cornerRadius = 18.dp,
        padding = 14.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(AppColors.Calorie.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    item.location.icon,
                    contentDescription = null,
                    tint = AppColors.Calorie,
                    modifier = Modifier.size(19.dp)
                )
            }

            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    item.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${stringResource(item.location.labelRes)} · ${stringResource(item.category.labelRes)}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                if (freshness != PantryFreshness.NONE && days != null) {
                    val (badgeColor, badgeText) = when (freshness) {
                        PantryFreshness.EXPIRED -> Color(0xFFD32F2F) to stringResource(R.string.pantry_badge_expired)
                        PantryFreshness.EXPIRING_SOON -> Color(0xFFFF9500) to if (days == 0L) {
                            stringResource(R.string.pantry_badge_expires_today)
                        } else {
                            stringResource(R.string.pantry_badge_expires_in_days, days.toInt())
                        }
                        PantryFreshness.FRESH -> Color(0xFF34C759) to stringResource(R.string.pantry_badge_fresh_days, days.toInt())
                        PantryFreshness.NONE -> Color.Unspecified to ""
                    }
                    if (badgeText.isNotEmpty()) {
                        Text(
                            badgeText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeColor
                        )
                    }
                }
                item.notes?.let { note ->
                    Text(
                        note,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (item.quantity != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = { onAdjust(-step) },
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        item.formattedQuantity().orEmpty(),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(
                        onClick = { onAdjust(step) },
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(AppColors.Calorie.copy(alpha = 0.12f))
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = AppColors.Calorie, modifier = Modifier.size(16.dp))
                    }
                }
            } else {
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
