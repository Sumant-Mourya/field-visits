package com.ganakya.fieldvisits.ui.common

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.RemoveShoppingCart
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ganakya.fieldvisits.data.Outcome
import com.ganakya.fieldvisits.data.SyncStatus
import com.ganakya.fieldvisits.data.VisitLocation
import com.ganakya.fieldvisits.team.Place
import com.ganakya.fieldvisits.team.place
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToInt

val Outcome.label: String
    get() = when (this) {
        Outcome.ORDER_PLACED -> "Order placed"
        Outcome.FOLLOW_UP -> "Follow-up"
        Outcome.NO_ORDER -> "No order"
        Outcome.SHOP_CLOSED -> "Shop closed"
    }

/** "2 orders", "1 follow-up", "3 no order" */
fun Outcome.countLabel(count: Int): String = "$count " + when (this) {
    Outcome.ORDER_PLACED -> if (count == 1) "order" else "orders"
    Outcome.FOLLOW_UP -> if (count == 1) "follow-up" else "follow-ups"
    Outcome.NO_ORDER -> "no order"
    Outcome.SHOP_CLOSED -> "closed"
}

val Outcome.icon: ImageVector
    get() = when (this) {
        Outcome.ORDER_PLACED -> Icons.Rounded.ShoppingCart
        Outcome.FOLLOW_UP -> Icons.Rounded.Update
        Outcome.NO_ORDER -> Icons.Rounded.RemoveShoppingCart
        Outcome.SHOP_CLOSED -> Icons.Rounded.Block
    }

val SyncStatus.label: String
    get() = when (this) {
        SyncStatus.PENDING -> "Waiting to sync"
        SyncStatus.SYNCING -> "Syncing"
        SyncStatus.SYNCED -> "Synced"
        SyncStatus.FAILED -> "Not sent, will retry"
        SyncStatus.REJECTED -> "Rejected by server"
    }

private val SyncStatus.icon: ImageVector
    get() = when (this) {
        SyncStatus.PENDING -> Icons.Rounded.CloudQueue
        SyncStatus.SYNCING -> Icons.Rounded.Sync
        SyncStatus.SYNCED -> Icons.Rounded.CloudDone
        SyncStatus.FAILED -> Icons.Rounded.ErrorOutline
        SyncStatus.REJECTED -> Icons.Rounded.ReportProblem
    }

@Immutable
data class StatusColors(val container: Color, val content: Color)

@Composable
fun SyncStatus.colors(): StatusColors {
    val dark = isSystemInDarkTheme()
    return when (this) {
        SyncStatus.SYNCED ->
            if (dark) StatusColors(Color(0xFF0F3D26), Color(0xFF86EFAC)) else StatusColors(Color(0xFFDCFCE7), Color(0xFF166534))
        SyncStatus.PENDING ->
            if (dark) StatusColors(Color(0xFF45300A), Color(0xFFFCD34D)) else StatusColors(Color(0xFFFEF3C7), Color(0xFF92400E))
        SyncStatus.SYNCING ->
            if (dark) StatusColors(Color(0xFF172B4D), Color(0xFF93C5FD)) else StatusColors(Color(0xFFDBEAFE), Color(0xFF1E40AF))
        SyncStatus.FAILED ->
            if (dark) StatusColors(Color(0xFF4A1414), Color(0xFFFCA5A5)) else StatusColors(Color(0xFFFEE2E2), Color(0xFF991B1B))
        SyncStatus.REJECTED ->
            if (dark) StatusColors(Color(0xFF4A1230), Color(0xFFF9A8D4)) else StatusColors(Color(0xFFFCE7F3), Color(0xFF9D174D))
    }
}

/** The pill on every visit that says whether it has reached the server. */
@Composable
fun SyncBadge(status: SyncStatus, modifier: Modifier = Modifier) {
    val colors = status.colors()
    Surface(color = colors.container, contentColor = colors.content, shape = CircleShape, modifier = modifier) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (status == SyncStatus.SYNCING) {
                val spin by rememberInfiniteTransition(label = "sync").animateFloat(
                    initialValue = 0f,
                    targetValue = -360f,
                    animationSpec = infiniteRepeatable(tween(durationMillis = 1_000, easing = LinearEasing)),
                    label = "spin",
                )
                Icon(status.icon, contentDescription = null, modifier = Modifier.size(15.dp).rotate(spin))
            } else {
                Icon(status.icon, contentDescription = null, modifier = Modifier.size(15.dp))
            }
            Text(status.label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Each outcome has its own colour, so a day's results read at a glance. */
@Composable
fun Outcome.colors(): StatusColors {
    val dark = isSystemInDarkTheme()
    return when (this) {
        Outcome.ORDER_PLACED ->
            if (dark) StatusColors(Color(0xFF12392D), Color(0xFF8FD5BC)) else StatusColors(Color(0xFFD5EFE4), Color(0xFF0F5A45))
        Outcome.FOLLOW_UP ->
            if (dark) StatusColors(Color(0xFF172B4D), Color(0xFF93C5FD)) else StatusColors(Color(0xFFDBEAFE), Color(0xFF1E40AF))
        Outcome.NO_ORDER ->
            if (dark) StatusColors(Color(0xFF43260F), Color(0xFFFDBA74)) else StatusColors(Color(0xFFFFEDD5), Color(0xFF9A3412))
        Outcome.SHOP_CLOSED ->
            if (dark) StatusColors(Color(0xFF2A3136), Color(0xFFB8C2C8)) else StatusColors(Color(0xFFE9EDF0), Color(0xFF3F4A52))
    }
}

/** The visit's outcome as a filled pill in its colour. */
@Composable
fun OutcomePill(outcome: Outcome, modifier: Modifier = Modifier) {
    val colors = outcome.colors()
    Surface(color = colors.container, contentColor = colors.content, shape = CircleShape, modifier = modifier) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(outcome.icon, contentDescription = null, modifier = Modifier.size(15.dp))
            Text(outcome.label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/**
 * Sync state on a visit card: a quiet "Synced" once it's on the server (the usual case), and the
 * full coloured badge while it still needs attention.
 */
@Composable
fun SyncIndicator(status: SyncStatus, modifier: Modifier = Modifier) {
    if (status == SyncStatus.SYNCED) {
        val color = status.colors().content
        Row(
            modifier = modifier.padding(vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(status.icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Text(status.label, style = MaterialTheme.typography.labelMedium, color = color)
        }
    } else {
        SyncBadge(status, modifier)
    }
}

/** The shop photo, or a shop icon when there is none. */
@Composable
fun ShopThumbnail(photoPath: String?, size: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    if (photoPath != null) {
        AsyncImage(
            model = File(photoPath),
            contentDescription = null, // decorative: the shop name is right next to it
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Storefront,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(size * 0.45f),
            )
        }
    }
}

private val timeFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
private val dayFormat = DateTimeFormatter.ofPattern("EEEE, d MMMM")
private val shortDayFormat = DateTimeFormatter.ofPattern("EEE d MMM")

fun formatTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(timeFormat)

/** The time alone for today, otherwise the day as well: "Tue 22 Dec, 5:40 pm". */
fun formatWhen(millis: Long): String {
    val time = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    return if (time.toLocalDate() == LocalDate.now()) {
        time.format(timeFormat)
    } else {
        "${time.format(shortDayFormat)}, ${time.format(timeFormat)}"
    }
}

fun formatDay(day: LocalDate): String = day.format(dayFormat)

/** 5 decimal places is about 1 m, finer than any phone GPS fix. */
fun VisitLocation.coordinates(): String = place().coordinates()

fun Place.coordinates(): String = String.format(Locale.US, "%.5f, %.5f", latitude, longitude)

fun VisitLocation.accuracyLabel(): String = "±${accuracyMeters.roundToInt()} m"
