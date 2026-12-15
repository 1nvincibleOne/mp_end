package com.example.frontdesk

import android.app.Application
import androidx.room.Room
import com.example.frontdesk.data.AuthRepository
import com.example.frontdesk.data.HotelRepository
import com.example.frontdesk.data.RatesRepository
import com.example.frontdesk.data.local.HotelDatabase
import com.example.frontdesk.data.local.MIGRATION_1_2
import com.example.frontdesk.data.remote.ExchangeRateApi
import com.example.frontdesk.work.BackgroundWork
import com.example.frontdesk.work.Notifications
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

// Creates the database, the API clients and the repositories once for the whole app
class FrontDeskApplication : Application() {
    // Work that outlives any screen
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val database: HotelDatabase by lazy {
        Room.databaseBuilder(this, HotelDatabase::class.java, "hotel.db")
            .addMigrations(MIGRATION_1_2)
            .build()
    }

    val backgroundWork: BackgroundWork by lazy { BackgroundWork(this) }

    val ratesRepository: RatesRepository by lazy {
        val api = Retrofit.Builder()
            .baseUrl("https://open.er-api.com/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ExchangeRateApi::class.java)
        RatesRepository(api, database.rateDao())
    }

    val hotelRepository: HotelRepository by lazy {
        HotelRepository(database.stayDao(), database.paymentDao(), ratesRepository, backgroundWork)
    }

    val authRepository: AuthRepository by lazy {
        AuthRepository(FirebaseAuth.getInstance(), FirebaseFirestore.getInstance())
    }

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        backgroundWork.scheduleRatesSync()
        appScope.launch { hotelRepository.scheduleReminders() }
    }
}
