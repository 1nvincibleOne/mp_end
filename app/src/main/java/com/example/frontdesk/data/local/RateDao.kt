package com.example.frontdesk.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface RateDao {
    @Query("SELECT * FROM rates")
    fun observeAll(): Flow<List<RateEntity>>

    @Query("SELECT * FROM rates WHERE code = :code")
    suspend fun get(code: String): RateEntity?

    @Query("SELECT MAX(fetchedAt) FROM rates")
    suspend fun lastFetchedAt(): Long?

    @Insert
    suspend fun insertAll(rates: List<RateEntity>)

    @Query("DELETE FROM rates")
    suspend fun deleteAll()

    // Old and new rates are never mixed: the screen sees either the full old set or the full new one
    @Transaction
    suspend fun replaceAll(rates: List<RateEntity>) {
        deleteAll()
        insertAll(rates)
    }
}
