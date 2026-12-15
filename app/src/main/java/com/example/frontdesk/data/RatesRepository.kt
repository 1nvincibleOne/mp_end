package com.example.frontdesk.data

import com.example.frontdesk.data.local.RateDao
import com.example.frontdesk.data.remote.ExchangeRateApi
import com.example.frontdesk.model.CurrencyRate
import com.example.frontdesk.model.ExchangeRates
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import retrofit2.HttpException

// The screens read rates from Room only. The network is used to refresh that copy
class RatesRepository(
    private val api: ExchangeRateApi,
    private val dao: RateDao,
    private val now: () -> Long = System::currentTimeMillis,
) {
    val rates: Flow<ExchangeRates?> = dao.observeAll().map { it.toDomain() }

    // Downloads the latest rates and replaces the saved ones.
    // Throws IOException (no connection), HttpException (bad status) or IllegalStateException (unusable data)
    suspend fun refresh(): ExchangeRates {
        val http = api.getLatest("KZT")
        if (!http.isSuccessful) throw HttpException(http)
        val response = checkNotNull(http.body()) { "The rates service sent an empty response" }
        val entities = response.toEntities(fetchedAt = now())
        dao.replaceAll(entities)
        return checkNotNull(entities.toDomain())
    }

    // Skips the request when the saved rates are recent. Returns true if it downloaded new ones
    suspend fun refreshIfOlderThan(maxAgeMillis: Long): Boolean {
        val last = dao.lastFetchedAt()
        if (last != null && now() - last < maxAgeMillis) return false
        refresh()
        return true
    }

    suspend fun rate(code: String): CurrencyRate? = dao.get(code)?.let { CurrencyRate(it.code, it.perKzt) }

    companion object {
        // The provider publishes new rates once a day
        const val MAX_AGE_MILLIS = 6 * 60 * 60 * 1000L
    }
}
