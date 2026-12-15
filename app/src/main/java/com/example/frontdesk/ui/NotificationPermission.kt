package com.example.frontdesk.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.frontdesk.work.Notifications

// askOnce: the automatic question after sign-in, shown once per install.
// request: the "Turn on" button, which falls back to the system settings
class NotificationPermission(val allowed: Boolean, val askOnce: () -> Unit, val request: () -> Unit)

private const val PREFS = "notifications"
private const val KEY_ASKED = "asked"

// Android 13+ asks the user before an app may show notifications
@Composable
fun rememberNotificationPermission(): NotificationPermission {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var allowed by remember { mutableStateOf(Notifications.canNotify(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = Notifications.canNotify(context)
    }
    // The user may turn notifications on or off in the system settings and come back
    LifecycleResumeEffect(Unit) {
        allowed = Notifications.canNotify(context)
        onPauseOrDispose { }
    }

    val canShowDialog = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    fun showDialog() {
        prefs.edit { putBoolean(KEY_ASKED, true) }
        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    return NotificationPermission(
        allowed = allowed,
        askOnce = {
            // Before Android 13 there is no dialog, and opening the settings unasked would be intrusive
            if (canShowDialog && !allowed && !prefs.getBoolean(KEY_ASKED, false)) showDialog()
        },
        request = {
            if (canShowDialog && !prefs.getBoolean(KEY_ASKED, false)) {
                showDialog()
            } else {
                // Android stops showing the dialog after it was declined, so open the app's settings instead
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            }
        },
    )
}
