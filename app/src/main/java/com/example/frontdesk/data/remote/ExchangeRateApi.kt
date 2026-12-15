package com.example.frontdesk.data.remote

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path

interface ExchangeRateApi {
    // Response gives access to the status code and to an empty body (for example 204)
    @GET("v6/latest/{base}")
    suspend fun getLatest(@Path("base") base: String): Response<RatesResponse>
}
