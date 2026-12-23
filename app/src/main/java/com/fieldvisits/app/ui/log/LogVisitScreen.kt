package com.fieldvisits.app.ui.log

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.fieldvisits.app.data.Outcome
import com.fieldvisits.app.data.VisitLocation
import com.fieldvisits.app.location.LocationProblem
import com.fieldvisits.app.ui.common.accuracyLabel
import com.fieldvisits.app.ui.common.coordinates
import com.fieldvisits.app.ui.common.icon
import com.fieldvisits.app.ui.common.label
import kotlinx.coroutines.launch
import java.io.File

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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun LogVisitScreen(
    shopName: String,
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
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Log a visit") },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
                },
            )
        },
        bottomBar = { SaveBar(isSaving = isSaving, onSave = onSave) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(24.dp),
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            if (deviceProblem != null) {
                BlockedBanner(
                    problem = deviceProblem,
                    isChecking = isCheckingDevice,
                    onOpenSettings = { onFixLocation(deviceProblem) },
                    onCheckAgain = onCheckDeviceAgain,
                )
            }
            FormSection(title = "Shop") {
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
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            FormSection(title = "How did it go?", error = errors.outcome) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Outcome.entries.forEach { option ->
                        val selected = outcome == option
                        FilterChip(
                            selected = selected,
                            onClick = { onOutcomeSelected(option) },
                            label = { Text(option.label) },
                            leadingIcon = {
                                Icon(
                                    if (selected) Icons.Rounded.Check else option.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(40.dp),
                        )
                    }
                }
            }

            FormSection(title = "Note", optional = true) {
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
                    minLines = 4,
                    maxLines = 8,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            FormSection(title = "Shop front photo", error = errors.photo) {
                PhotoField(
                    photoPath = photoPath,
                    enabled = deviceProblem == null,
                    isError = errors.photo != null,
                    onTakePhoto = onTakePhoto,
                )
                if (photoPath != null) {
                    LocationRow(
                        location = location,
                        problem = locationProblem,
                        isLocating = isLocating,
                        isError = errors.location != null,
                        onFix = onFixLocation,
                    )
                }
            }
        }
    }
}

@Composable
private fun FormSection(
    title: String,
    optional: Boolean = false,
    error: String? = null,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (optional) {
                Spacer(Modifier.width(8.dp))
                Text("Optional", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        content()
        if (error != null) {
            Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

/** Camera only: a picture from the gallery could be old, or of a shop the agent never visited. */
@Composable
private fun PhotoField(photoPath: String?, enabled: Boolean, isError: Boolean, onTakePhoto: () -> Unit) {
    if (photoPath == null) {
        OutlinedButton(
            onClick = onTakePhoto,
            enabled = enabled,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(
                1.dp,
                if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(28.dp))
                Spacer(Modifier.height(6.dp))
                Text("Take photo", style = MaterialTheme.typography.titleSmall)
                Text(
                    if (enabled) "Camera only. Your location is saved with it." else "Blocked until the problem above is fixed",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    } else {
        Box {
            AsyncImage(
                model = File(photoPath),
                contentDescription = "Shop front photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(16.dp)),
            )
            FilledTonalIconButton(
                onClick = onTakePhoto,
                enabled = enabled,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp),
            ) {
                Icon(Icons.Rounded.PhotoCamera, contentDescription = "Retake photo")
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
        shape = RoundedCornerShape(16.dp),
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

/** Where the photo was taken: a fresh GPS fix, which works without mobile signal. */
@Composable
private fun LocationRow(
    location: VisitLocation?,
    problem: LocationProblem?,
    isLocating: Boolean,
    isError: Boolean,
    onFix: (LocationProblem) -> Unit,
) {
    val failed = problem != null && !isLocating
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (failed) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = if (failed) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            when {
                isLocating -> CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                location != null -> Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                else -> Icon(Icons.Rounded.LocationOff, contentDescription = null)
            }
            Column(Modifier.weight(1f)) {
                val title = when {
                    isLocating -> "Getting your location…"
                    location != null -> "Location saved with the photo"
                    problem != null -> problem.message
                    else -> "Location not taken yet"
                }
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isError && !failed && location == null) MaterialTheme.colorScheme.error else Color.Unspecified,
                )
                val detail = when {
                    isLocating -> "GPS works without mobile signal"
                    location != null -> "${location.coordinates()}  ·  ${location.accuracyLabel()}"
                    else -> null
                }
                if (detail != null) {
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (failed && problem != null) {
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
        tonalElevation = 2.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Button(
                onClick = onSave,
                enabled = !isSaving,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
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
                    Text("Save visit", style = MaterialTheme.typography.titleSmall)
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
