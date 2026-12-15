package com.example.frontdesk.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface StayDao {
    // Emits again every time the stays or payments tables change
    @Transaction
    @Query("SELECT * FROM stays ORDER BY id")
    fun observeAllWithPayments(): Flow<List<StayWithPayments>>

    @Query("SELECT * FROM stays")
    suspend fun getAll(): List<Stay>

    @Query("SELECT * FROM stays WHERE id = :id")
    suspend fun getById(id: Long): Stay?

    @Transaction
    @Query("SELECT * FROM stays WHERE id = :id")
    suspend fun getWithPayments(id: Long): StayWithPayments?

    @Insert
    suspend fun insert(stay: Stay): Long

    @Update
    suspend fun update(stay: Stay)

    @Delete
    suspend fun delete(stay: Stay)
}
