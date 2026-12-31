package com.ganakya.fieldvisits.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ganakya.fieldvisits.team.PhotoSize
import com.ganakya.fieldvisits.team.TeamVisit
import com.ganakya.fieldvisits.team.VisitFlag
import com.ganakya.fieldvisits.team.formatDistance
import java.io.File
import kotlin.math.roundToInt

/** Fetches a visit's photo for whoever is signed in. */
val LocalVisitPhotos = staticCompositionLocalOf<suspend (visitId: String, size: PhotoSize) -> File?> { { _, _ -> null } }

private sealed interface PhotoState {
    data object Loading : PhotoState
    data object Missing : PhotoState
    data class Ready(val file: File) : PhotoState
}

@Composable
private fun photoState(visitId: String, size: PhotoSize): PhotoState {
    val load = LocalVisitPhotos.current
    val state by produceState<PhotoState>(PhotoState.Loading, visitId, size) {
        value = load(visitId, size)?.let(PhotoState::Ready) ?: PhotoState.Missing
    }
    return state
}

val VisitFlag.shortLabel: String
    get() = when (this) {
        is VisitFlag.FarFromShop -> "${formatDistance(meters)} from shop"
        VisitFlag.ClockAhead -> "Phone clock wrong"
        is VisitFlag.SamePhoto -> "Photo used twice"
    }

private val VisitFlag.explanation: String
    get() = when (this) {
        is VisitFlag.FarFromShop ->
            "The photo was taken ${formatDistance(meters)} from where this shop is saved. If the shop's saved place is wrong, " +
                "correct it from here."
        VisitFlag.ClockAhead -> "The visit says it was logged later than it reached the server, so the phone's clock was ahead."
        is VisitFlag.SamePhoto -> "Exactly the same photo is on another visit, to $otherShop."
    }

@Composable
private fun flagColors(): StatusColors =
    com.ganakya.fieldvisits.data.SyncStatus.PENDING.colors() // the same amber as "needs attention" elsewhere

@Composable
fun FlagPill(flag: VisitFlag) {
    val colors = flagColors()
    Surface(color = colors.container, contentColor = colors.content, shape = CircleShape) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(15.dp))
            Text(flag.shortLabel, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** A visit from the company's database. [showAgent] is off in an agent's own history. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeamVisitCard(
    visit: TeamVisit,
    flags: List<VisitFlag>,
    showAgent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth(),
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            ShopThumbnail(photoPath = (photoState(visit.id, PhotoSize.THUMB) as? PhotoState.Ready)?.file?.path, size = 72.dp)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        visit.shopName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        formatTime(visit.loggedAt),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val detail = listOfNotNull(visit.agentName.takeIf { showAgent }, visit.note.takeIf { it.isNotBlank() })
                if (detail.isNotEmpty()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        detail.joinToString("  ·  "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutcomePill(visit.outcome)
                    flags.forEach { FlagPill(it) }
                }
            }
        }
    }
}

/** Everything about one visit. [ownerActions] adds the owner's buttons at the bottom. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamVisitSheet(
    visit: TeamVisit,
    flags: List<VisitFlag>,
    showAgent: Boolean,
    onDismiss: () -> Unit,
    ownerActions: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(
            isAppearanceLightStatusBars = false,
            isAppearanceLightNavigationBars = !isSystemInDarkTheme(),
        ),
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
        ) {
            FullPhoto(visit)
            Spacer(Modifier.height(16.dp))
            Text(visit.shopName, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutcomePill(visit.outcome)
                Spacer(Modifier.width(10.dp))
                Text(
                    formatWhen(visit.loggedAt),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            flags.forEach { flag ->
                Spacer(Modifier.height(12.dp))
                val colors = flagColors()
                Surface(color = colors.container, contentColor = colors.content, shape = RoundedCornerShape(16.dp)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(20.dp))
                        Text(flag.explanation, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (visit.note.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Note", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        Text(visit.note, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedPanel {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    if (showAgent) DetailRow("Agent", visit.agentName)
                    DetailRow("Logged", formatWhen(visit.loggedAt))
                    DetailRow("Reached the server", formatWhen(visit.receivedAt))
                }
                PanelDivider()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                ) {
                    Icon(
                        Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(
                        Modifier
                            .weight(1f)
                            .padding(start = 10.dp),
                    ) {
                        Text("Location", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${visit.place.coordinates()}  ·  ±${visit.accuracyMeters.roundToInt()} m",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { context.openMap(visit.place.latitude, visit.place.longitude, visit.shopName) }) {
                        Text("Open map")
                    }
                }
            }
            ownerActions()
        }
    }
}

@Composable
private fun FullPhoto(visit: TeamVisit) {
    val modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(16f / 10f)
        .clip(RoundedCornerShape(20.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant)
    when (val photo = photoState(visit.id, PhotoSize.FULL)) {
        is PhotoState.Ready -> AsyncImage(
            model = photo.file,
            contentDescription = "Shop front",
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
        PhotoState.Loading -> Box(modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
        }
        PhotoState.Missing -> Column(
            modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.Storefront, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "Couldn't load the photo. Check your signal.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
fun DetailRow(label: String, value: String) {
    Row(Modifier.padding(vertical = 6.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End, modifier = Modifier.weight(1.4f))
    }
}
