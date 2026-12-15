package com.example.frontdesk

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.frontdesk.ui.FrontDeskApp
import com.example.frontdesk.ui.theme.FrontDeskTheme
import com.example.frontdesk.work.Notifications

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Set when the app is opened from a check-out reminder
        val openStayId = intent.getLongExtra(Notifications.EXTRA_STAY_ID, -1).takeIf { it > 0 && savedInstanceState == null }
        setContent {
            FrontDeskTheme {
                FrontDeskApp(openStayId = openStayId)
            }
        }
    }
}
