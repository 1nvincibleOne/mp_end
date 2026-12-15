package com.example.frontdesk.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.frontdesk.FrontDeskApplication
import com.google.gson.JsonParseException
import retrofit2.HttpException
import java.io.IOException

// Downloads the exchange rates into Room. Runs only with a network connection (see BackgroundWork)
class RatesSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as FrontDeskApplication
        return try {
            val rates = app.ratesRepository.refresh()
            if (inputData.getBoolean(KEY_NOTIFY, false)) {
                Notifications.showRatesUpdated(applicationContext, rates)
            }
            Result.success()
        } catch (e: IOException) {
            // The connection dropped during the request: try again later, with a growing delay
            if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        } catch (e: HttpException) {
            // Server errors are often temporary, other statuses won't fix themselves
            if (e.code() >= 500 && runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        } catch (e: JsonParseException) {
            Result.failure()
        } catch (e: IllegalStateException) {
            Result.failure()
        }
    }

    companion object {
        const val KEY_NOTIFY = "notify"
        private const val MAX_ATTEMPTS = 3
    }
}
