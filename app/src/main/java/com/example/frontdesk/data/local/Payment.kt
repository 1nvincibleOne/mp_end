package com.example.frontdesk.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

enum class PaymentMethod(val label: String) { CASH("Cash"), CARD("Card") }

// A payment towards a stay. Deleting the stay deletes its payments
@Entity(
    tableName = "payments",
    foreignKeys = [
        ForeignKey(entity = Stay::class, parentColumns = ["id"], childColumns = ["stayId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("stayId")],
)
data class Payment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val stayId: Long,
    val amountKzt: Int,
    val currency: String,
    val amountPaid: Double,
    val method: PaymentMethod,
    val receivedById: String,
    val receivedByName: String,
    val paidAt: Long = System.currentTimeMillis(),
)

// One-to-many relation: a stay with all of its payments
data class StayWithPayments(
    @Embedded val stay: Stay,
    @Relation(parentColumn = "id", entityColumn = "stayId") val payments: List<Payment>,
) {
    val paid: Int
        get() = payments.sumOf { it.amountKzt }

    val balance: Int
        get() = stay.bill.total - paid
}

data class PaymentTotals(val count: Int, val total: Int)
