package com.ganakya.fieldvisits.ui.log

import com.ganakya.fieldvisits.data.Outcome
import com.ganakya.fieldvisits.data.VisitLocation
import com.ganakya.fieldvisits.location.LocationProblem

data class VisitFormErrors(
    val shopName: String? = null,
    val outcome: String? = null,
    val note: String? = null,
    val photo: String? = null,
    val location: String? = null,
    /** Faking was detected on the phone (fake-GPS app, changed clock): nothing can be saved. */
    val device: String? = null,
) {
    val isValid: Boolean
        get() = shopName == null && outcome == null && note == null && photo == null && location == null &&
            device == null
}

/**
 * The form rules, kept apart from the UI so they are tested on their own (VisitFormValidatorTest).
 *
 * A shop-front photo from the camera and the location where it was taken are both required: they
 * are what shows the agent was really at the shop.
 */
object VisitFormValidator {
    const val MAX_SHOP_NAME = 80
    const val MAX_NOTE = 500

    fun validate(
        shopName: String,
        outcome: Outcome?,
        note: String,
        photoPath: String?,
        location: VisitLocation?,
        locationProblem: LocationProblem?,
        deviceProblem: LocationProblem? = null,
    ) = VisitFormErrors(
        shopName = when {
            shopName.isBlank() -> "Enter the shop name"
            shopName.trim().length < 2 -> "Shop name is too short"
            shopName.length > MAX_SHOP_NAME -> "Keep it under $MAX_SHOP_NAME characters"
            else -> null
        },
        outcome = if (outcome == null) "Choose how the visit went" else null,
        note = if (note.length > MAX_NOTE) "Keep the note under $MAX_NOTE characters" else null,
        photo = if (photoPath == null) "Take a photo of the shop front" else null,
        // The location is taken with the photo, so until there is a photo the photo error says it all.
        location = when {
            photoPath == null || location != null -> null
            locationProblem != null -> locationProblem.message
            else -> "Still getting your location"
        },
        device = deviceProblem?.message,
    )
}

val LocationProblem.message: String
    get() = when (this) {
        LocationProblem.NO_PERMISSION -> "Allow location access to log this visit"
        LocationProblem.LOCATION_OFF -> "Turn on location to log this visit"
        LocationProblem.PRECISE_NEEDED -> "Allow precise location to log this visit"
        LocationProblem.NO_FIX -> "Couldn't get your location. Move near a window or step outside, then try again."
        LocationProblem.NOT_PRECISE -> "Location isn't precise enough. Move near a window or step outside, then try again."
        LocationProblem.MOCKED -> "A fake GPS app is on. Turn it off in Developer options to log visits."
        LocationProblem.CLOCK_WRONG -> "The phone's clock doesn't match GPS time. Turn on automatic date and time."
    }
