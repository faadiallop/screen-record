package com.kitsumed.shizucallrecorder.ui.common

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.services.recording.microphone.AppMicrophoneFeed
import com.kitsumed.shizucallrecorder.services.recording.microphone.MicrophoneAccessService

/** FORK: walks the user through the two steps that keep their own voice in a recording of a browser video chat. */
@Composable
fun MicrophoneSharingSetup(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(AppMicrophoneFeed.hasPermission(context)) }
    var isTurnedOn by remember { mutableStateOf(MicrophoneAccessService.isTurnedOn(context)) }

    // Both can change in the system settings while this screen is in the background.
    LifecycleResumeEffect(context) {
        hasPermission = AppMicrophoneFeed.hasPermission(context)
        isTurnedOn = MicrophoneAccessService.isTurnedOn(context)
        onPauseOrDispose { }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPermission = it
    }

    Column(modifier) {
        if (!hasPermission) {
            OutlinedButton(
                onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.microphone_sharing_allow)) }
        } else if (!isTurnedOn) {
            OutlinedButton(
                onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.microphone_sharing_turn_on)) }
        }
        Text(
            text = stringResource(
                if (hasPermission && isTurnedOn) R.string.microphone_sharing_ready else R.string.microphone_sharing_needed
            ),
            style = MaterialTheme.typography.bodySmall
        )
    }
}
