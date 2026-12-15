package com.example.frontdesk.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// Version 1: stays (Task 3). Version 2: payments linked to stays, and cached exchange rates
@Database(entities = [Stay::class, Payment::class, RateEntity::class], version = 2, exportSchema = true)
abstract class HotelDatabase : RoomDatabase() {
    abstract fun stayDao(): StayDao
    abstract fun paymentDao(): PaymentDao
    abstract fun rateDao(): RateDao
}

// Adds the new tables and keeps every existing stay
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `payments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`stayId` INTEGER NOT NULL, `amountKzt` INTEGER NOT NULL, `currency` TEXT NOT NULL, " +
                "`amountPaid` REAL NOT NULL, `method` TEXT NOT NULL, `receivedById` TEXT NOT NULL, " +
                "`receivedByName` TEXT NOT NULL, `paidAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`stayId`) REFERENCES `stays`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_stayId` ON `payments` (`stayId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `rates` (`code` TEXT NOT NULL, `perKzt` REAL NOT NULL, " +
                "`updatedAt` INTEGER, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`code`))"
        )
    }
}
