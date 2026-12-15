package com.example.frontdesk.work

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.frontdesk.MainActivity
import com.example.frontdesk.R
import com.example.frontdesk.data.local.StayWithPayments
import com.example.frontdesk.model.CHECKOUT_HOUR
import com.example.frontdesk.model.ExchangeRates
import com.example.frontdesk.model.formatDay
import com.example.frontdesk.model.formatKzt
import com.example.frontdesk.model.formatMoney

object Notifications {
    private const val CHANNEL_CHECKOUT = "checkout"
    private const val CHANNEL_RATES = "rates"
    private const val RATES_ID = Int.MAX_VALUE

    const val EXTRA_STAY_ID = "stayId"

    // Called once at app start; Android ignores channels that already exist
    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val checkout = NotificationChannel(CHANNEL_CHECKOUT, "Check-out reminders", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = "Guests who leave today and what they still owe" }
        val rates = NotificationChannel(CHANNEL_RATES, "Exchange rates", NotificationManager.IMPORTANCE_LOW)
            .apply { description = "Rates downloaded in the background" }
        manager.createNotificationChannels(listOf(checkout, rates))
    }

    // On Android 13+ the user must allow notifications; without it they are skipped
    fun canNotify(context: Context): Boolean {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun showCheckoutReminder(context: Context, record: StayWithPayments) {
        val stay = record.stay
        val payment = if (record.balance > 0) "${formatKzt(record.balance)} still unpaid" else "The bill is paid"
        // Also used for guests who stayed past their date, for example after a restore
        val overdue = stay.isOverdue
        val notification = NotificationCompat.Builder(context, CHANNEL_CHECKOUT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Check-out ${if (overdue) "overdue" else "today"}: ${stay.guestName}, room ${stay.roomNumber}")
            .setContentText(if (overdue) "Was due ${formatDay(stay.checkoutDate)} at $CHECKOUT_HOUR:00. $payment" else "Leaves at $CHECKOUT_HOUR:00. $payment")
            .setContentIntent(openApp(context, stay.id))
            .setAutoCancel(true)
            .build()
        show(context, stay.id.toInt(), notification)
    }

    fun showRatesUpdated(context: Context, rates: ExchangeRates) {
        val text = listOf("USD", "EUR").mapNotNull { rates.find(it) }
            .joinToString(" · ") { "1 ${it.code} = ${formatMoney(it.kztPerUnit)} KZT" }
        val notification = NotificationCompat.Builder(context, CHANNEL_RATES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Exchange rates updated")
            .setContentText(text)
            .setContentIntent(openApp(context, null))
            .setAutoCancel(true)
            .build()
        show(context, RATES_ID, notification)
    }

    // After log out: reminders show guest names and balances
    fun clearAll(context: Context) {
        NotificationManagerCompat.from(context).cancelAll()
    }

    @SuppressLint("MissingPermission") // checked in canNotify
    private fun show(context: Context, id: Int, notification: android.app.Notification) {
        if (canNotify(context)) NotificationManagerCompat.from(context).notify(id, notification)
    }

    private fun openApp(context: Context, stayId: Long?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            if (stayId != null) putExtra(EXTRA_STAY_ID, stayId)
        }
        return PendingIntent.getActivity(
            context,
            stayId?.toInt() ?: 0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
