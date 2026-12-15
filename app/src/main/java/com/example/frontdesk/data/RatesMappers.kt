package com.example.frontdesk.data

import com.example.frontdesk.data.local.RateEntity
import com.example.frontdesk.data.remote.RatesResponse
import com.example.frontdesk.model.CurrencyRate
import com.example.frontdesk.model.ExchangeRates
import com.example.frontdesk.model.popularCurrencies

// Network DTO -> database rows. Throws IllegalStateException when the response can't be used
fun RatesResponse.toEntities(fetchedAt: Long): List<RateEntity> {
    check(result == "success" && baseCode == "KZT") { "The rates service returned an error" }
    val updatedAt = lastUpdateUnix?.let { it * 1000 }
    // Missing, zero or broken rates are skipped instead of shown as nonsense
    val entities = rates.orEmpty()
        .filterKeys { it != "KZT" }
        .mapNotNull { (code, perKzt) ->
            perKzt?.takeIf { it > 0 && it.isFinite() }?.let { RateEntity(code, it, updatedAt, fetchedAt) }
        }
    check(entities.isNotEmpty()) { "The rates service sent no rates" }
    return entities
}

// Database rows -> domain model, popular currencies first. null when nothing is saved yet
fun List<RateEntity>.toDomain(): ExchangeRates? {
    if (isEmpty()) return null
    val (popular, others) = map { CurrencyRate(it.code, it.perKzt) }.partition { it.code in popularCurrencies }
    return ExchangeRates(
        rates = popular.sortedBy { popularCurrencies.indexOf(it.code) } + others.sortedBy { it.code },
        updatedAt = first().updatedAt,
        fetchedAt = maxOf { it.fetchedAt },
    )
}
