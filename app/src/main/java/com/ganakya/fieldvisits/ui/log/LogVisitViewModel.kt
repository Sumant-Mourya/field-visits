package com.ganakya.fieldvisits.ui.log

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.ganakya.fieldvisits.FieldVisitsApp
import com.ganakya.fieldvisits.data.Outcome
import com.ganakya.fieldvisits.data.PhotoStore
import com.ganakya.fieldvisits.data.VisitLocation
import com.ganakya.fieldvisits.data.VisitRepository
import com.ganakya.fieldvisits.location.LocationProblem
import com.ganakya.fieldvisits.location.LocationReader
import com.ganakya.fieldvisits.location.LocationResult
import com.ganakya.fieldvisits.team.Shop
import com.ganakya.fieldvisits.team.farDistance
import com.ganakya.fieldvisits.team.place
import com.ganakya.fieldvisits.team.suggestShops
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * The form's state lives in [SavedStateHandle], so a half-filled visit survives Android killing
 * the app in the background, which is common when the camera app is opened on a low-end phone.
 *
 * The photo must come from the camera, and a fresh location fix is taken each time one is taken, so the
 * visit records where the agent was when they photographed the shop.
 */
@OptIn(SavedStateHandleSaveableApi::class)
class LogVisitViewModel(
    savedStateHandle: SavedStateHandle,
    private val repository: VisitRepository,
    private val photos: PhotoStore,
    private val locations: LocationReader,
    shops: Flow<List<Shop>>,
) : ViewModel() {

    /** The company's shops, for picking instead of typing. Also there with no signal. */
    private var knownShops by mutableStateOf<List<Shop>>(emptyList())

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

    /**
     * A fake-GPS app or a changed clock, seen at any point while the form is open. Until it is
     * cleared by a clean check, the camera and saving are blocked.
     */
    var deviceProblem by savedStateHandle.saveable { mutableStateOf<LocationProblem?>(null) }
        private set
    var isCheckingDevice by mutableStateOf(false)
        private set
    private var checkJob: Job? = null

    /** Shrinking the photo just taken. Saving waits for it, so the visit points at the final file. */
    private var shrinkJob: Job? = null

    /** Errors appear after the first save attempt, not while the agent is still typing. */
    var showErrors by savedStateHandle.saveable { mutableStateOf(false) }
        private set
    var isSaving by mutableStateOf(false)
        private set

    /** Counts Save taps that found a problem, so the form can scroll to the first one each time. */
    var saveFailures by mutableIntStateOf(0)
        private set

    /** The file the camera app is writing into, while it is open. */
    private var captureInProgress by savedStateHandle.saveable { mutableStateOf<String?>(null) }

    private val savedEvents = Channel<Unit>(Channel.BUFFERED)
    val saved: Flow<Unit> = savedEvents.receiveAsFlow()

    val shopSuggestions: List<Shop>
        get() = suggestShops(shopName, knownShops, location?.place())

    /** How far this is from where the shop is saved, if that's too far to be at the shop. */
    val distanceFromShop: Double?
        get() {
            val here = location ?: return null
            val shop = knownShops.firstOrNull { it.id == Shop.idFor(shopName) } ?: return null
            return shop.farDistance(here.place(), here.accuracyMeters)
        }

    init {
        viewModelScope.launch { shops.collect { knownShops = it } }
        // Android killed the app while a fix was being taken: start it again.
        if (photoPath != null && location == null && locationProblem == null) locate()
        checkDevice()
    }

    /**
     * Takes a fix as soon as the form opens, to catch a fake-GPS app or a changed clock before
     * the agent takes the photo. It also warms up GPS, so the fix with the photo comes faster.
     */
    fun checkDevice() {
        if (!locations.hasPermission()) return
        checkJob?.cancel()
        isCheckingDevice = true
        val wasBlocked = deviceProblem != null
        checkJob = viewModelScope.launch {
            val result = locations.current()
            val problem = (result as? LocationResult.Failed)?.problem
            when {
                problem?.isTampering == true -> {
                    deviceProblem = problem
                    if (photoPath != null && location == null) removePhoto()
                }
                // A clean fix clears an earlier block. Bad luck (no fix yet) neither sets nor clears it.
                result is LocationResult.Found -> deviceProblem = null
            }
            isCheckingDevice = false
            // Just unblocked with a photo still waiting for its location: get it now. Otherwise the
            // photo's own location request already has it in hand, or already gave its answer.
            if (wasBlocked && deviceProblem == null && photoPath != null && location == null && !isLocating) locate()
        }
    }

    val errors: VisitFormErrors
        get() = VisitFormValidator.validate(shopName, outcome, note, photoPath, location, locationProblem, deviceProblem)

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
            shrinkJob = viewModelScope.launch { photos.shrink(path) }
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
                is LocationResult.Found -> {
                    location = result.location
                    deviceProblem = null // a clean fix: no fake-GPS app is feeding the phone now
                }
                is LocationResult.Failed -> {
                    locationProblem = result.problem
                    if (result.problem.isTampering) {
                        deviceProblem = result.problem
                        // Taken while the phone's location was faked: it can't be trusted, so it
                        // has to be taken again once the phone is clean.
                        removePhoto()
                    }
                }
            }
            isLocating = false
        }
    }

    /**
     * The agent may have come back from settings having allowed location or switched it on, or
     * answered the permission dialog: try again if that was what was missing.
     */
    fun onLocationSettingsMayHaveChanged() {
        // While the photo's location is being taken, that request catches faking too.
        if (deviceProblem != null || (location == null && !isLocating)) checkDevice()
        val problem = locationProblem ?: return
        if (problem != LocationProblem.NO_FIX && problem != LocationProblem.NOT_PRECISE && !problem.isTampering) locate()
    }

    fun hasLocationPermission(): Boolean = locations.hasPermission()

    private fun removePhoto() {
        shrinkJob?.cancel()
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
        if (!errors.isValid || chosenOutcome == null || photo == null || where == null) {
            saveFailures++
            return
        }
        isSaving = true
        viewModelScope.launch {
            shrinkJob?.join()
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
                    container.accounts.member?.let { container.team.shops(it.companyId) } ?: emptyFlow(),
                )
            }
        }
    }
}
