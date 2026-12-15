package com.example.frontdesk.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PaymentDao {
    @Insert
    suspend fun insert(payment: Payment): Long

    @Delete
    suspend fun delete(payment: Payment)

    @Query("SELECT COUNT(*) AS count, COALESCE(SUM(amountKzt), 0) AS total FROM payments WHERE receivedById = :userId")
    fun observeTotalsFor(userId: String): Flow<PaymentTotals>
}
