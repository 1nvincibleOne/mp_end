package com.example.frontdesk.data.remote

import com.google.gson.annotations.SerializedName

// Response of GET https://open.er-api.com/v6/latest/{base}.
// Only the fields the app uses. Everything is nullable because Gson
// puts null into any field (or map value) the server leaves out
data class RatesResponse(
    val result: String?,
    @SerializedName("base_code") val baseCode: String?,
    @SerializedName("time_last_update_unix") val lastUpdateUnix: Long?,
    val rates: Map<String, Double?>?,
)
