package com.fieldvisits.app.ui.log

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.SavedStateHandleSaveableApi
import androidx.lifecycle.viewmodel.compose.saveable
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fieldvisits.app.FieldVisitsApp
import com.fieldvisits.app.data.Outcome
import com.fieldvisits.app.data.PhotoStore
import com.fieldvisits.app.data.VisitLocation
import com.fieldvisits.app.data.VisitRepository
import com.fieldvisits.app.location.LocationProblem
import com.fieldvisits.app.location.LocationReader
import com.fieldvisits.app.location.LocationResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * The form's state lives in [SavedStateHandle], so a half-filled visit survives Android killing
 * the app in the background, which is common when the camera app is opened on a low-end phone.
 *
 * The photo must come from the camera, and a fresh GPS fix is taken each time one is taken, so the
 * visit records where the agent was when they photographed the shop.
 */
@OptIn(SavedStateHandleSaveableApi::class)
class LogVisitViewModel(
    savedStateHandle: SavedStateHandle,
    private val repository: VisitRepository,
    private val photos: PhotoStore,
    private val locations: LocationReader,
) : ViewModel() {

    var shopName by savedStateHandle.saveable { mutableStateOf("") }
        private set
    var outcome by savedStateHandle.saveable { mutableStateOf<Outcome?>(null) }
        private set
    var note by savedStateHandle.saveable { mutableStateOf("") }
        private set
    var photoPath by savedStateHandle.saveable { mutableStateOf<String?>(null) }
        private set
    var location by savedStateHandle.saveable { mutableStateOf<VisitLocation?>(null) }
        private set
    var locationProblem by savedStateHandle.saveable { mutableStateOf<LocationProblem?>(null) }
        private set
    var isLocating by mutableStateOf(false)
        private set
    private var locateJob: Job? = null

    /** Errors appear after the first save attempt, not while the agent is still typing. */
    var showErrors by savedStateHandle.saveable { mutableStateOf(false) }
        private set
    var isSaving by mutableStateOf(false)
        private set

    /** The file the camera app is writing into, while it is open. */
    private var captureInProgress by savedStateHandle.saveable { mutableStateOf<String?>(null) }

    private val savedEvents = Channel<Unit>(Channel.BUFFERED)
    val saved: Flow<Unit> = savedEvents.receiveAsFlow()

    init {
        // Android killed the app while a fix was being taken: start it again.
        if (photoPath != null && location == null && locationProblem == null) locate()
    }

    val errors: VisitFormErrors
        get() = VisitFormValidator.validate(shopName, outcome, note, photoPath, location, locationProblem)

    val hasChanges: Boolean
        get() = shopName.isNotBlank() || outcome != null || note.isNotBlank() || photoPath != null

    fun onShopNameChange(value: String) {
        shopName = value.take(VisitFormValidator.MAX_SHOP_NAME)
    }

    fun onOutcomeSelected(value: Outcome) {
        outcome = value
    }

    fun onNoteChange(value: String) {
        note = value.take(VisitFormValidator.MAX_NOTE)
    }

    fun newCaptureUri(): Uri {
        val (file, uri) = photos.newCaptureTarget()
        captureInProgress = file.absolutePath
        return uri
    }

    fun onPhotoCaptured(success: Boolean) {
        val path = captureInProgress ?: return
        captureInProgress = null
        if (success && File(path).length() > 0) {
            replacePhoto(path)
            locate()
        } else {
            photos.delete(path)
        }
    }

    /** Takes a fresh fix for the current photo. Also the "Try again" action. */
    fun locate() {
        if (photoPath == null) return
        locateJob?.cancel()
        location = null
        locationProblem = null
        isLocating = true
        locateJob = viewModelScope.launch {
            when (val result = locations.current()) {
                is LocationResult.Found -> location = result.location
                is LocationResult.Failed -> locationProblem = result.problem
            }
            isLocating = false
        }
    }

    /**
     * The agent may have come back from settings having allowed location or switched it on, or
     * answered the permission dialog: try again if that was what was missing.
     */
    fun onLocationSettingsMayHaveChanged() {
        val problem = locationProblem
        if (problem == LocationProblem.NO_PERMISSION || problem == LocationProblem.LOCATION_OFF) locate()
    }

    fun hasLocationPermission(): Boolean = locations.hasPermission()

    private fun removePhoto() {
        locateJob?.cancel()
        isLocating = false
        location = null
        locationProblem = null
        photos.delete(photoPath)
        photoPath = null
    }

    fun save() {
        if (isSaving) return
        showErrors = true
        val chosenOutcome = outcome
        val photo = photoPath
        val where = location
        if (!errors.isValid || chosenOutcome == null || photo == null || where == null) return
        isSaving = true
        viewModelScope.launch {
            repository.logVisit(shopName, chosenOutcome, note, photo, where)
            savedEvents.send(Unit)
        }
    }

    /** The agent left without saving: don't leave an orphan photo behind. */
    fun discard() {
        removePhoto()
    }

    private fun replacePhoto(path: String) {
        photos.delete(photoPath)
        photoPath = path
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as FieldVisitsApp).container
                LogVisitViewModel(
                    createSavedStateHandle(),
                    container.repository,
                    container.photoStore,
                    container.locationReader,
                )
            }
        }
    }
}
