package com.example.frontdesk

import com.example.frontdesk.data.RatesRepository
import com.example.frontdesk.data.local.RateDao
import com.example.frontdesk.data.local.RateEntity
import com.example.frontdesk.data.remote.ExchangeRateApi
import com.example.frontdesk.data.remote.RatesResponse
import com.google.gson.Gson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

private const val VALID = """{"result":"success","base_code":"KZT","time_last_update_unix":1765756801,"rates":{"KZT":1,"EUR":0.0017,"USD":0.002}}"""

// In-memory stand-in for the Room table
private class FakeRateDao : RateDao {
    val rows = MutableStateFlow<List<RateEntity>>(emptyList())
    override fun observeAll(): Flow<List<RateEntity>> = rows
    override suspend fun get(code: String) = rows.value.find { it.code == code }
    override suspend fun lastFetchedAt() = rows.value.maxOfOrNull { it.fetchedAt }
    override suspend fun insertAll(rates: List<RateEntity>) { rows.value += rates }
    override suspend fun deleteAll() { rows.value = emptyList() }
}

class RatesRepositoryTest {
    private val dao = FakeRateDao()
    private var calls = 0
    private var now = 1_000_000L

    private fun repo(json: String?) = RatesRepository(
        api = object : ExchangeRateApi {
            override suspend fun getLatest(base: String): Response<RatesResponse> {
                calls++
                return if (json == null) Response.success<RatesResponse>(204, null) else Response.success(Gson().fromJson(json, RatesResponse::class.java))
            }
        },
        dao = dao,
        now = { now },
    )

    private fun errorOf(json: String?): String? = try {
        runBlocking { repo(json).refresh() }
        null
    } catch (e: IllegalStateException) {
        e.message
    }

    @Test fun emptyBody() = assertEquals("The rates service sent an empty response", errorOf(null))

    @Test fun emptyRates() = assertEquals("The rates service sent no rates", errorOf("""{"result":"success","base_code":"KZT","rates":{}}"""))

    @Test fun errorResult() = assertEquals("The rates service returned an error", errorOf("""{"result":"error","error-type":"unsupported-code"}"""))

    @Test fun nullRateSkippedAndNoTimestamp() = runBlocking {
        val rates = repo("""{"result":"success","base_code":"KZT","rates":{"KZT":1,"USD":null,"EUR":0.002,"XXX":0}}""").refresh()
        assertEquals(listOf("EUR"), rates.rates.map { it.code })
        assertNull(rates.updatedAt)
        assertTrue(rates.rates.first().kztPerUnit > 0)
    }

    @Test fun refreshSavesRatesPopularFirst() = runBlocking {
        val repository = repo(VALID)
        repository.refresh()
        val saved = repository.rates.first()!!
        assertEquals(listOf("USD", "EUR"), saved.rates.map { it.code })
        assertEquals(1765756801000L, saved.updatedAt)
        assertEquals(now, saved.fetchedAt)
    }

    @Test fun badResponseKeepsOldRates() = runBlocking {
        repo(VALID).refresh()
        errorOf("""{"result":"success","base_code":"KZT","rates":{}}""")
        assertEquals(2, dao.rows.value.size)
    }

    @Test fun recentRatesAreNotDownloadedAgain() = runBlocking {
        val repository = repo(VALID)
        assertTrue(repository.refreshIfOlderThan(RatesRepository.MAX_AGE_MILLIS))
        now += 60_000
        assertFalse(repository.refreshIfOlderThan(RatesRepository.MAX_AGE_MILLIS))
        now += RatesRepository.MAX_AGE_MILLIS
        assertTrue(repository.refreshIfOlderThan(RatesRepository.MAX_AGE_MILLIS))
        assertEquals(2, calls)
    }
}
