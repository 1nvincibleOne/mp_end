package com.example.frontdesk.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.frontdesk.FrontDeskApplication
import com.example.frontdesk.data.local.StayStatus

// Fires on the morning of a guest's check-out day
class CheckoutReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as FrontDeskApplication
        // Guest names and balances are only for signed-in staff
        if (app.authRepository.currentUser == null) return Result.success()
        val record = app.hotelRepository.getRecord(inputData.getLong(KEY_STAY_ID, -1))
        // The guest may have left early or been deleted since the reminder was planned
        if (record != null && record.stay.status == StayStatus.CHECKED_IN) {
            Notifications.showCheckoutReminder(applicationContext, record)
        }
        return Result.success()
    }

    companion object {
        const val KEY_STAY_ID = "stayId"
    }
}
