package com.fieldvisits.app.ui.common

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
import com.fieldvisits.app.data.Outcome
import com.fieldvisits.app.data.SyncStatus
import com.fieldvisits.app.data.VisitLocation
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

@Composable
fun OutcomeLabel(outcome: Outcome, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(outcome.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        Text(outcome.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** The shop photo, or a shop icon when there is none. */
@Composable
fun ShopThumbnail(photoPath: String?, size: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    if (photoPath != null) {
        AsyncImage(
            model = File(photoPath),
            contentDescription = "Shop front",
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

fun formatTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(timeFormat)

fun formatToday(): String = LocalDate.now().format(dayFormat)

/** 5 decimal places is about 1 m, finer than any phone GPS fix. */
fun VisitLocation.coordinates(): String = String.format(Locale.US, "%.5f, %.5f", latitude, longitude)

fun VisitLocation.accuracyLabel(): String = "±${accuracyMeters.roundToInt()} m"
