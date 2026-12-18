package com.fieldvisits.app.ui.log

import com.fieldvisits.app.data.Outcome

data class VisitFormErrors(
    val shopName: String? = null,
    val outcome: String? = null,
    val note: String? = null,
) {
    val isValid: Boolean get() = shopName == null && outcome == null && note == null
}

/** The form rules, kept apart from the UI so they are tested on their own (VisitFormValidatorTest). */
object VisitFormValidator {
    const val MAX_SHOP_NAME = 80
    const val MAX_NOTE = 500

    fun validate(shopName: String, outcome: Outcome?, note: String) = VisitFormErrors(
        shopName = when {
            shopName.isBlank() -> "Enter the shop name"
            shopName.trim().length < 2 -> "Shop name is too short"
            shopName.length > MAX_SHOP_NAME -> "Keep it under $MAX_SHOP_NAME characters"
            else -> null
        },
        outcome = if (outcome == null) "Choose how the visit went" else null,
        note = if (note.length > MAX_NOTE) "Keep the note under $MAX_NOTE characters" else null,
    )
}
