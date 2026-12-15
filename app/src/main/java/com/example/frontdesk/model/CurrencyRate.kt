package com.example.frontdesk.model

// Currencies guests ask about most, shown first and offered for payments
val popularCurrencies = listOf("USD", "EUR", "RUB", "CNY", "GBP", "TRY", "KGS", "UZS", "AED", "KRW", "JPY")

val paymentCurrencies = listOf("USD", "EUR", "RUB", "CNY")

// perKzt is how much of this currency 1 KZT buys
data class CurrencyRate(val code: String, val perKzt: Double) {
    val kztPerUnit: Double
        get() = 1 / perKzt

    fun fromKzt(amount: Int): Double = amount * perKzt
}

// updatedAt: when the provider published the rates (null if it didn't say).
// fetchedAt: when this phone downloaded them
data class ExchangeRates(val rates: List<CurrencyRate>, val updatedAt: Long?, val fetchedAt: Long) {
    fun find(code: String): CurrencyRate? = rates.find { it.code == code }
}
