package com.example.frontdesk.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.frontdesk.data.local.Stay
import com.example.frontdesk.model.CHECKOUT_HOUR
import java.time.ZoneId
import java.util.concurrent.TimeUnit

// Everything the app hands over to WorkManager
class BackgroundWork(context: Context) {
    private val workManager = WorkManager.getInstance(context)

    private val online = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    // Keeps the saved rates fresh even when nobody opens the rates screen
    fun scheduleRatesSync() {
        val request = PeriodicWorkRequestBuilder<RatesSyncWorker>(12, TimeUnit.HOURS)
            .setConstraints(online)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniquePeriodicWork(RATES_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    // After a refresh failed offline: runs as soon as the phone is online and notifies the result
    fun syncRatesWhenOnline() {
        val request = OneTimeWorkRequestBuilder<RatesSyncWorker>()
            .setConstraints(online)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setInputData(workDataOf(RatesSyncWorker.KEY_NOTIFY to true))
            .build()
        workManager.enqueueUniqueWork(RATES_ONCE, ExistingWorkPolicy.REPLACE, request)
    }

    // Reminder on the morning of the check-out day. Replaces the old one when the nights change.
    // atAppStart: only plan reminders still ahead and keep the ones already planned, so nobody is notified twice
    fun scheduleCheckoutReminder(stay: Stay, atAppStart: Boolean = false) {
        val remindAt = stay.checkoutDate.atTime(CHECKOUT_HOUR - 2, 0)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (atAppStart && remindAt <= System.currentTimeMillis()) return
        val request = OneTimeWorkRequestBuilder<CheckoutReminderWorker>()
            .setInitialDelay((remindAt - System.currentTimeMillis()).coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(CheckoutReminderWorker.KEY_STAY_ID to stay.id))
            .build()
        val policy = if (atAppStart) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.REPLACE
        workManager.enqueueUniqueWork(checkoutName(stay.id), policy, request)
    }

    fun cancelCheckoutReminder(stayId: Long) {
        workManager.cancelUniqueWork(checkoutName(stayId))
    }

    private fun checkoutName(stayId: Long) = "checkout-$stayId"

    companion object {
        const val RATES_PERIODIC = "rates-periodic"
        const val RATES_ONCE = "rates-once"
    }
}
