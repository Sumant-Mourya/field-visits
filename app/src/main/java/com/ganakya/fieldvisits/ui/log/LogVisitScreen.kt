package com.ganakya.fieldvisits.ui.log

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.ganakya.fieldvisits.data.Outcome
import com.ganakya.fieldvisits.data.SyncStatus
import com.ganakya.fieldvisits.data.VisitLocation
import com.ganakya.fieldvisits.location.LocationProblem
import com.ganakya.fieldvisits.team.Place
import com.ganakya.fieldvisits.team.Shop
import com.ganakya.fieldvisits.team.distanceTo
import com.ganakya.fieldvisits.team.formatDistance
import com.ganakya.fieldvisits.team.place
import com.ganakya.fieldvisits.ui.common.accuracyLabel
import com.ganakya.fieldvisits.ui.common.colors
import com.ganakya.fieldvisits.ui.common.coordinates
import com.ganakya.fieldvisits.ui.common.icon
import com.ganakya.fieldvisits.ui.common.label
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

@Composable
fun LogVisitRoute(
    onDone: (saved: Boolean) -> Unit,
    viewModel: LogVisitViewModel = viewModel(factory = LogVisitViewModel.Factory),
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.saved.collect { onDone(true) }
    }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        viewModel.onPhotoCaptured(ok)
    }

    // Location is asked for as soon as the form opens: every visit needs it.
    val activity = LocalActivity.current
    val context = LocalContext.current
    var locationBlocked by rememberSaveable { mutableStateOf(false) }
    var askedForLocation by rememberSaveable { mutableStateOf(false) }
    val askForLocation = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result.values.any { it }) {
            viewModel.onLocationSettingsMayHaveChanged()
        } else if (activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_FINE_LOCATION)
        ) {
            // "Don't ask again": only the app's settings page can grant it now.
            locationBlocked = true
        }
    }
    val locationPermissions = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )
    LaunchedEffect(Unit) {
        if (!askedForLocation && !viewModel.hasLocationPermission()) {
            askedForLocation = true
            askForLocation.launch(locationPermissions)
        }
    }
    // Back from the settings app, location may now be allowed or switched on.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onLocationSettingsMayHaveChanged() }

    val openSettings = { action: String ->
        try {
            context.startActivity(Intent(action))
        } catch (e: ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }
    val fixLocation = { problem: LocationProblem ->
        when (problem) {
            LocationProblem.NO_PERMISSION, LocationProblem.PRECISE_NEEDED -> if (locationBlocked) {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            } else {
                askForLocation.launch(locationPermissions)
            }
            LocationProblem.LOCATION_OFF -> openSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            LocationProblem.MOCKED -> openSettings(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            LocationProblem.CLOCK_WRONG -> openSettings(Settings.ACTION_DATE_SETTINGS)
            LocationProblem.NO_FIX, LocationProblem.NOT_PRECISE -> viewModel.locate()
        }
    }

    val leave = { if (viewModel.hasChanges) confirmDiscard = true else onDone(false) }
    BackHandler(enabled = viewModel.hasChanges) { confirmDiscard = true }

    val errors = if (viewModel.showErrors) viewModel.errors else VisitFormErrors()

    LogVisitScreen(
        shopName = viewModel.shopName,
        shopSuggestions = viewModel.shopSuggestions,
        distanceFromShop = viewModel.distanceFromShop,
        outcome = viewModel.outcome,
        note = viewModel.note,
        photoPath = viewModel.photoPath,
        location = viewModel.location,
        locationProblem = viewModel.locationProblem,
        isLocating = viewModel.isLocating,
        deviceProblem = viewModel.deviceProblem,
        isCheckingDevice = viewModel.isCheckingDevice,
        errors = errors,
        isSaving = viewModel.isSaving,
        saveFailures = viewModel.saveFailures,
        snackbarHostState = snackbarHostState,
        onShopNameChange = viewModel::onShopNameChange,
        onOutcomeSelected = viewModel::onOutcomeSelected,
        onNoteChange = viewModel::onNoteChange,
        onTakePhoto = onTakePhoto@{
            if (viewModel.deviceProblem != null) return@onTakePhoto
            try {
                takePicture.launch(viewModel.newCaptureUri())
            } catch (e: ActivityNotFoundException) {
                viewModel.onPhotoCaptured(false)
                scope.launch { snackbarHostState.showSnackbar("No camera app on this phone") }
            }
        },
        onFixLocation = fixLocation,
        onCheckDeviceAgain = viewModel::checkDevice,
        onSave = viewModel::save,
        onClose = leave,
    )

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard this visit?") },
            text = { Text("What you've entered so far will be lost.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    viewModel.discard()
                    onDone(false)
                }) { Text("Discard") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogVisitScreen(
    shopName: String,
    shopSuggestions: List<Shop>,
    distanceFromShop: Double?,
    outcome: Outcome?,
    note: String,
    photoPath: String?,
    location: VisitLocation?,
    locationProblem: LocationProblem?,
    isLocating: Boolean,
    deviceProblem: LocationProblem?,
    isCheckingDevice: Boolean,
    errors: VisitFormErrors,
    isSaving: Boolean,
    saveFailures: Int,
    snackbarHostState: SnackbarHostState,
    onShopNameChange: (String) -> Unit,
    onOutcomeSelected: (Outcome) -> Unit,
    onNoteChange: (String) -> Unit,
    onTakePhoto: () -> Unit,
    onFixLocation: (LocationProblem) -> Unit,
    onCheckDeviceAgain: () -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
) {
    // A tap outside the text fields, or leaving for the camera, puts the keyboard and cursor away.
    val focusManager = LocalFocusManager.current

    // After a Save that found problems, bring the first one into view: the photo comes first, so
    // a problem lower down could otherwise go unseen.
    val photoSection = remember { BringIntoViewRequester() }
    val shopSection = remember { BringIntoViewRequester() }
    val outcomeSection = remember { BringIntoViewRequester() }
    val noteSection = remember { BringIntoViewRequester() }
    LaunchedEffect(saveFailures) {
        if (saveFailures == 0) return@LaunchedEffect
        when {
            errors.photo != null || errors.location != null -> photoSection.bringIntoView()
            errors.shopName != null -> shopSection.bringIntoView()
            errors.outcome != null -> outcomeSection.bringIntoView()
            errors.note != null -> noteSection.bringIntoView()
        }
    }

    // While the shop's name is being typed, its card moves to the top, which leaves the most room
    // for the suggestions under it. Otherwise the keyboard and Save bar cover them on a small phone.
    val scrollState = rememberScrollState()
    var shopSectionTop by remember { mutableIntStateOf(0) }
    var isTypingShop by remember { mutableStateOf(false) }
    LaunchedEffect(isTypingShop, scrollState.viewportSize) {
        if (isTypingShop) scrollState.animateScrollTo(shopSectionTop)
    }

    val photoDone = photoPath != null && location != null
    val stepsDone = listOf(photoDone, shopName.isNotBlank(), outcome != null).count { it }
    val background = MaterialTheme.colorScheme.surfaceContainerLow

    Scaffold(
        containerColor = background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Log a visit", style = MaterialTheme.typography.titleLarge)
                        Text(
                            if (stepsDone == 3) "Ready to save" else "$stepsDone of 3 steps done",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = background, scrolledContainerColor = background),
            )
        },
        bottomBar = {
            SaveBar(
                isSaving = isSaving,
                onSave = {
                    focusManager.clearFocus()
                    onSave()
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures(onTap = { focusManager.clearFocus() }) }
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            if (deviceProblem != null) {
                BlockedBanner(
                    problem = deviceProblem,
                    isChecking = isCheckingDevice,
                    onOpenSettings = { onFixLocation(deviceProblem) },
                    onCheckAgain = onCheckDeviceAgain,
                )
            }

            StepCard(
                step = 1,
                title = "Shop front photo",
                done = photoDone,
                error = errors.photo,
                modifier = Modifier.bringIntoViewRequester(photoSection),
            ) {
                PhotoField(
                    photoPath = photoPath,
                    location = location,
                    isLocating = isLocating,
                    enabled = deviceProblem == null,
                    isError = errors.photo != null,
                    onTakePhoto = {
                        focusManager.clearFocus()
                        onTakePhoto()
                    },
                )
                // Problems with the location get a row of their own, with the way to fix them.
                if (photoPath != null && location == null && !isLocating) {
                    LocationProblemRow(problem = locationProblem, isError = errors.location != null, onFix = onFixLocation)
                }
            }

            StepCard(
                step = 2,
                title = "Shop",
                done = shopName.isNotBlank(),
                error = null,
                modifier = Modifier
                    .bringIntoViewRequester(shopSection)
                    .onPlaced { shopSectionTop = it.positionInParent().y.roundToInt() },
            ) {
                OutlinedTextField(
                    value = shopName,
                    onValueChange = onShopNameChange,
                    label = { Text("Shop name") },
                    placeholder = { Text("e.g. Sharma General Store") },
                    leadingIcon = { Icon(Icons.Rounded.Storefront, contentDescription = null) },
                    isError = errors.shopName != null,
                    supportingText = errors.shopName?.let { message -> { Text(message) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isTypingShop = it.isFocused },
                )
                if (shopSuggestions.isNotEmpty()) {
                    ShopSuggestions(
                        shops = shopSuggestions,
                        at = location?.place(),
                        title = if (shopName.isBlank()) "Near you" else "Shops your team visits",
                        onPick = {
                            focusManager.clearFocus()
                            onShopNameChange(it.name)
                        },
                    )
                }
                if (distanceFromShop != null) FarFromShopNote(shopName.trim(), distanceFromShop)
            }

            StepCard(
                step = 3,
                title = "How did it go?",
                done = outcome != null,
                error = errors.outcome,
                modifier = Modifier.bringIntoViewRequester(outcomeSection),
            ) {
                OutcomeGrid(selected = outcome, isError = errors.outcome != null, onSelect = onOutcomeSelected)
            }

            StepCard(
                step = null,
                title = "Note",
                done = false,
                error = null,
                optional = true,
                modifier = Modifier.bringIntoViewRequester(noteSection),
            ) {
                OutlinedTextField(
                    value = note,
                    onValueChange = onNoteChange,
                    placeholder = { Text("Stock levels, who you met, what to do next…") },
                    isError = errors.note != null,
                    supportingText = {
                        Text(
                            errors.note ?: "${note.length}/${VisitFormValidator.MAX_NOTE}",
                            textAlign = TextAlign.End,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    minLines = 3,
                    maxLines = 8,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

/** Shops to tap instead of typing, with how far away they are once the location is known. */
@Composable
private fun ShopSuggestions(shops: List<Shop>, at: Place?, title: String, onPick: (Shop) -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        shops.forEach { shop ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClickLabel = "Use this shop") { onPick(shop) }
                    .heightIn(min = 48.dp),
            ) {
                Icon(
                    Icons.Rounded.Storefront,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    shop.name,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                )
                if (at != null && shop.place != null) {
                    Text(
                        formatDistance(shop.place.distanceTo(at)),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** A heads-up, not a block: shops move, and the first visit may have been saved in the wrong place. */
@Composable
private fun FarFromShopNote(shopName: String, meters: Double) {
    val colors = SyncStatus.PENDING.colors()
    Surface(color = colors.container, contentColor = colors.content, shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(
                "You're ${formatDistance(meters)} from where $shopName is saved. Check that it's the right shop. " +
                    "You can still save, and the owner will see the distance.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** One step of the form on its own card, with a number that turns into a tick once it's done. */
@Composable
private fun StepCard(
    step: Int?,
    title: String,
    done: Boolean,
    error: String?,
    modifier: Modifier = Modifier,
    optional: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainerLowest,
        border = BorderStroke(1.dp, if (error != null) colors.error else colors.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.semantics(mergeDescendants = true) {
                    heading()
                    if (done) stateDescription = "Done"
                },
            ) {
                if (step != null) {
                    StepMarker(step = step, done = done, isError = error != null)
                    Spacer(Modifier.width(10.dp))
                }
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (optional) {
                    Spacer(Modifier.width(8.dp))
                    Text("Optional", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                }
            }
            content()
            if (error != null) {
                Text(error, style = MaterialTheme.typography.bodySmall, color = colors.error)
            }
        }
    }
}

@Composable
private fun StepMarker(step: Int, done: Boolean, isError: Boolean) {
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (done) colors.primary else Color.Transparent, label = "step")
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(fill)
            .border(
                width = 1.5.dp,
                color = when {
                    done -> colors.primary
                    isError -> colors.error
                    else -> colors.outline
                },
                shape = CircleShape,
            ),
    ) {
        if (done) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
        } else {
            Text(
                "$step",
                style = MaterialTheme.typography.labelLarge,
                color = if (isError) colors.error else colors.onSurfaceVariant,
            )
        }
    }
}

/** The four outcomes as a 2 x 2 grid of large buttons: quick to hit outdoors, one hand, in the sun. */
@Composable
private fun OutcomeGrid(selected: Outcome?, isError: Boolean, onSelect: (Outcome) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.selectableGroup()) {
        Outcome.entries.chunked(2).forEach { row ->
            // Both buttons in a row take the taller one's height when large text wraps a label.
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                row.forEach { option ->
                    OutcomeOption(
                        option = option,
                        selected = option == selected,
                        isError = isError,
                        onClick = { onSelect(option) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }
    }
}

/** Picked, an outcome takes the colour it has on the visit cards. */
@Composable
private fun OutcomeOption(
    option: Outcome,
    selected: Boolean,
    isError: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val tone = option.colors()
    val shape = RoundedCornerShape(16.dp)
    val container by animateColorAsState(if (selected) tone.container else scheme.surfaceContainerLow, label = "fill")
    Surface(
        shape = shape,
        color = container,
        contentColor = if (selected) tone.content else scheme.onSurface,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = when {
                selected -> tone.content
                isError -> scheme.error
                else -> scheme.outlineVariant.copy(alpha = 0.6f)
            },
        ),
        modifier = modifier
            .heightIn(min = 60.dp)
            .clip(shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Icon(
                option.icon,
                contentDescription = null,
                tint = if (selected) tone.content else scheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
            Text(option.label, style = MaterialTheme.typography.labelLarge, maxLines = 2, modifier = Modifier.weight(1f))
            if (selected) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/**
 * Camera only: a picture from the gallery could be old, or of a shop the agent never visited.
 * Once taken, where it was taken shows on the photo itself.
 */
@Composable
private fun PhotoField(
    photoPath: String?,
    location: VisitLocation?,
    isLocating: Boolean,
    enabled: Boolean,
    isError: Boolean,
    onTakePhoto: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    if (photoPath == null) {
        val dash = if (isError) scheme.error else scheme.primary.copy(alpha = if (enabled) 0.55f else 0.25f)
        Surface(
            onClick = onTakePhoto,
            enabled = enabled,
            shape = shape,
            color = scheme.primaryContainer.copy(alpha = if (enabled) 0.35f else 0.15f),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 176.dp) // grows with large text rather than clipping it
                .drawBehind {
                    val stroke = 1.5.dp.toPx()
                    drawRoundRect(
                        color = dash,
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = Size(size.width - stroke, size.height - stroke),
                        cornerRadius = CornerRadius(16.dp.toPx()),
                        style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f))),
                    )
                },
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(16.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (enabled) scheme.primary else scheme.onSurface.copy(alpha = 0.12f),
                    contentColor = if (enabled) scheme.onPrimary else scheme.onSurface.copy(alpha = 0.38f),
                ) {
                    Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.padding(16.dp).size(28.dp))
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Take photo",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (enabled) Color.Unspecified else scheme.onSurface.copy(alpha = 0.38f),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (enabled) "Camera only. Your location is saved with it." else "Blocked until the problem above is fixed",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    } else {
        Box(Modifier.clip(shape)) {
            AsyncImage(
                model = File(photoPath),
                contentDescription = "Shop front photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .background(scheme.surfaceVariant),
            )
            Surface(
                onClick = onTakePhoto,
                enabled = enabled,
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .semantics { contentDescription = "Retake photo" },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                ) {
                    Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Retake", style = MaterialTheme.typography.labelLarge)
                }
            }
            if (location != null || isLocating) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
                        .padding(start = 14.dp, end = 14.dp, top = 28.dp, bottom = 12.dp),
                ) {
                    if (isLocating) {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = Color.White, modifier = Modifier.size(18.dp))
                    } else {
                        Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            if (location != null) "Location saved with the photo" else "Getting your location…",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                        )
                        Text(
                            location?.let { "${it.coordinates()}  ·  ${it.accuracyLabel()}" } ?: "Works without mobile signal",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Shown while faking is detected on the phone. The camera and Save stay blocked until a clean
 * check, so nothing taken under a fake location can be submitted.
 */
@Composable
private fun BlockedBanner(
    problem: LocationProblem,
    isChecking: Boolean,
    onOpenSettings: () -> Unit,
    onCheckAgain: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.GppBad, contentDescription = null)
                Column(Modifier.weight(1f)) {
                    Text("Visits are blocked on this phone", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(2.dp))
                    Text(problem.message, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Row(
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                TextButton(onClick = onOpenSettings) { Text("Open settings") }
                TextButton(onClick = onCheckAgain, enabled = !isChecking) {
                    if (isChecking) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Check again")
                }
            }
        }
    }
}

/** The photo is there but its location isn't: why, and the way to fix it. */
@Composable
private fun LocationProblemRow(problem: LocationProblem?, isError: Boolean, onFix: (LocationProblem) -> Unit) {
    val strong = problem != null || isError
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (strong) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = if (strong) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        ) {
            Icon(Icons.Rounded.LocationOff, contentDescription = null)
            Text(
                problem?.message ?: "Location not taken yet",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 6.dp),
            )
            if (problem != null) {
                TextButton(onClick = { onFix(problem) }) {
                    Text(
                        when (problem) {
                            LocationProblem.NO_PERMISSION, LocationProblem.PRECISE_NEEDED -> "Allow"
                            LocationProblem.LOCATION_OFF -> "Turn on"
                            LocationProblem.NO_FIX, LocationProblem.NOT_PRECISE -> "Try again"
                            LocationProblem.MOCKED, LocationProblem.CLOCK_WRONG -> "Settings"
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SaveBar(isSaving: Boolean, onSave: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = 12.dp,
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Button(
                onClick = onSave,
                enabled = !isSaving,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    Icon(Icons.Rounded.Check, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save visit", style = MaterialTheme.typography.titleMedium)
                }
            }
            Text(
                "Saved on this phone first. It syncs by itself when there's signal.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            )
        }
    }
}
