package com.ganakya.fieldvisits.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ganakya.fieldvisits.account.Member
import com.ganakya.fieldvisits.ui.common.MainButton
import com.ganakya.fieldvisits.ui.theme.LightStatusBarIcons
import com.ganakya.fieldvisits.ui.theme.heroColors
import kotlinx.coroutines.delay

/** While the account is looked up. Normally gone at once; with no signal it says what it's waiting for. */
@Composable
fun LoadingScreen(onSignOut: () -> Unit) {
    var isSlow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(6_000)
        isSlow = true
    }
    LightStatusBarIcons()
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().background(heroColors().brush)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            CircularProgressIndicator(color = Color.White)
            if (isSlow) {
                Text(
                    "Loading your account. The first time, this needs a signal.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 24.dp),
                )
                TextButton(onClick = onSignOut, modifier = Modifier.padding(top = 8.dp)) {
                    Text("Use another account", color = Color.White)
                }
            }
        }
    }
}

/** For an agent the owner has removed. */
@Composable
fun RemovedScreen(member: Member, onSignOut: () -> Unit) {
    AccountPage(
        title = "You're no longer on this team",
        body = "The owner has removed ${member.email} from it.",
    ) {
        Text(
            "Visits you sent are still with the company. Any that weren't sent yet stay on this phone, and go out if " +
                "the owner lets you back in.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            "If this is a mistake, ask the owner to let you back in. This screen changes by itself when they do.",
            style = MaterialTheme.typography.bodyLarge,
        )
        MainButton("Sign out", isBusy = false, onClick = onSignOut)
    }
}
