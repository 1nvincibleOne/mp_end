package com.example.frontdesk.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

// Cached exchange rate. updatedAt is when the provider published it, fetchedAt is when this phone downloaded it
@Entity(tableName = "rates")
data class RateEntity(
    @PrimaryKey val code: String,
    val perKzt: Double,
    val updatedAt: Long?,
    val fetchedAt: Long,
)
