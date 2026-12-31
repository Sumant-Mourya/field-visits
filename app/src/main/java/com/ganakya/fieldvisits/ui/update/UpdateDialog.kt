package com.ganakya.fieldvisits.ui.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ganakya.fieldvisits.update.AppUpdate
import com.ganakya.fieldvisits.update.UpdateRepository

/** Asks for the update that is waiting, if there is one. Shown over whatever screen is open. */
@Composable
fun UpdatePrompt(updates: UpdateRepository) {
    val offer by updates.offer.collectAsStateWithLifecycle()
    val update = offer ?: return
    val context = LocalContext.current
    if (update.isCompulsory) {
        CompulsoryUpdateDialog(update, onUpdate = { context.openUpdate(update) })
    } else {
        OptionalUpdateDialog(
            update = update,
            onUpdate = {
                updates.later(update) // so it doesn't ask again while the update downloads
                context.openUpdate(update)
            },
            onLater = { updates.later(update) },
        )
    }
}

@Composable
private fun OptionalUpdateDialog(update: AppUpdate, onUpdate: () -> Unit, onLater: () -> Unit) {
    AlertDialog(
        onDismissRequest = onLater,
        icon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null) },
        title = { Text("Update available") },
        text = { UpdateText("Version ${update.versionName} is ready. Update now, or keep working and do it later.", update.notes) },
        confirmButton = { Button(onClick = onUpdate) { Text("Update") } },
        dismissButton = { TextButton(onClick = onLater) { Text("Later") } },
    )
}

/** There is no way past this one. Back leaves the app, as it does on any first screen. */
@Composable
private fun CompulsoryUpdateDialog(update: AppUpdate, onUpdate: () -> Unit) {
    val activity = LocalActivity.current
    AlertDialog(
        onDismissRequest = { activity?.moveTaskToBack(true) },
        properties = DialogProperties(dismissOnClickOutside = false),
        icon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null) },
        title = { Text("This version is now old") },
        text = {
            UpdateText(
                "Please update to keep using Field Visits. Version ${update.versionName} fixes bugs, adds new features and " +
                    "makes the app smoother.\n\nEverything saved on this phone stays safe.",
                update.notes,
            )
        },
        confirmButton = { Button(onClick = onUpdate) { Text("Update now") } },
    )
}

@Composable
private fun UpdateText(text: String, notes: String) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        Text(text)
        if (notes.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("What's new", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(notes)
            }
        }
    }
}

/** Opens the app's page on Google Play, or the update's own link if it has one. */
private fun Context.openUpdate(update: AppUpdate) {
    val pages = if (update.link != null) {
        listOf(update.link)
    } else {
        // The second is for phones without the Play Store app.
        listOf("market://details?id=$packageName", "https://play.google.com/store/apps/details?id=$packageName")
    }
    for (page in pages) {
        try {
            return startActivity(Intent(Intent.ACTION_VIEW, page.toUri()))
        } catch (_: ActivityNotFoundException) {
            continue
        }
    }
}
