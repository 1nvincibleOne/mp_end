package com.example.frontdesk.data

import com.example.frontdesk.data.local.Payment
import com.example.frontdesk.data.local.PaymentDao
import com.example.frontdesk.data.local.PaymentMethod
import com.example.frontdesk.data.local.PaymentTotals
import com.example.frontdesk.data.local.Stay
import com.example.frontdesk.data.local.StayDao
import com.example.frontdesk.data.local.StayStatus
import com.example.frontdesk.data.local.StayWithPayments
import com.example.frontdesk.model.Hotel
import com.example.frontdesk.model.RoomType
import com.example.frontdesk.model.StaffUser
import com.example.frontdesk.model.formatKzt
import com.example.frontdesk.work.BackgroundWork
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.ceil
import kotlin.math.roundToInt

sealed class StayResult {
    data class Success(val stay: Stay) : StayResult()
    data class Error(val message: String) : StayResult()
}

sealed class PaymentResult {
    data class Success(val payment: Payment, val balance: Int) : PaymentResult()
    data class Error(val message: String) : PaymentResult()
}

class HotelRepository(
    private val stayDao: StayDao,
    private val paymentDao: PaymentDao,
    private val ratesRepository: RatesRepository,
    private val work: BackgroundWork,
) {
    val records: Flow<List<StayWithPayments>> = stayDao.observeAllWithPayments()

    // One change at a time. Without it two quick saves could both see room 101 as free
    private val lock = Mutex()

    private suspend fun hotel() = Hotel(stayDao.getAll())

    suspend fun getRecord(id: Long): StayWithPayments? = stayDao.getWithPayments(id)

    // Plans missing reminders at app start, for example for stays saved before reminders existed
    suspend fun scheduleReminders() {
        stayDao.getAll().filter { it.status == StayStatus.CHECKED_IN }.forEach { work.scheduleCheckoutReminder(it, atAppStart = true) }
    }

    fun paymentTotalsFor(userId: String): Flow<PaymentTotals> = paymentDao.observeTotalsFor(userId)

    suspend fun checkIn(name: String, nights: Int, type: RoomType, vehicleType: String?, plate: String?): StayResult = lock.withLock {
        val hotel = hotel()
        val room = hotel.findFreeRoom(type) ?: return@withLock StayResult.Error("No free ${type.label} rooms")

        var spot: Int? = null
        if (vehicleType != null && plate != null) {
            if (hotel.isParked(plate)) return@withLock StayResult.Error("$plate is already parked")
            spot = hotel.findFreeSpot() ?: return@withLock StayResult.Error("The parking lot is full")
        }

        val stay = Stay(
            guestName = name,
            nights = nights,
            roomNumber = room.number,
            roomType = type,
            vehicleType = vehicleType,
            plate = plate,
            parkingSpot = spot,
        )
        val saved = stay.copy(id = stayDao.insert(stay))
        work.scheduleCheckoutReminder(saved)
        StayResult.Success(saved)
    }

    // The room stays the same; name, nights and the car can change
    suspend fun update(id: Long, name: String, nights: Int, vehicleType: String?, plate: String?): StayResult = lock.withLock {
        val old = stayDao.getWithPayments(id)
        if (old == null || old.stay.status != StayStatus.CHECKED_IN) return@withLock StayResult.Error("This guest is not checked in")
        val hotel = hotel()

        var spot: Int? = null
        if (vehicleType != null && plate != null) {
            if (hotel.isParked(plate, exceptId = id)) return@withLock StayResult.Error("$plate is already parked")
            spot = old.stay.parkingSpot ?: hotel.findFreeSpot() ?: return@withLock StayResult.Error("The parking lot is full")
        }

        val stay = old.stay.copy(guestName = name, nights = nights, vehicleType = vehicleType, plate = plate, parkingSpot = spot)
        if (stay.bill.total < old.paid) {
            return@withLock StayResult.Error("The guest already paid ${formatKzt(old.paid)}, more than the new bill")
        }
        stayDao.update(stay)
        work.scheduleCheckoutReminder(stay) // nights may have changed
        StayResult.Success(stay)
    }

    suspend fun checkOut(id: Long): StayResult = lock.withLock {
        val record = stayDao.getWithPayments(id)
        if (record == null || record.stay.status != StayStatus.CHECKED_IN) return@withLock StayResult.Error("This guest is not checked in")
        if (record.balance > 0) return@withLock StayResult.Error("${formatKzt(record.balance)} is still unpaid")
        val done = record.stay.copy(status = StayStatus.CHECKED_OUT, checkedOutAt = System.currentTimeMillis())
        stayDao.update(done)
        work.cancelCheckoutReminder(id)
        StayResult.Success(done)
    }

    // Undo a check-out. Works only if the room and a parking spot are still free
    suspend fun restore(id: Long): StayResult = lock.withLock {
        val stay = stayDao.getById(id)
        if (stay == null || stay.status != StayStatus.CHECKED_OUT) return@withLock StayResult.Error("This stay is not in the history")
        val hotel = hotel()
        if (!hotel.isRoomFree(stay.roomNumber)) {
            return@withLock StayResult.Error("Room ${stay.roomNumber} is taken by another guest")
        }

        var spot: Int? = null
        if (stay.plate != null) {
            if (hotel.isParked(stay.plate)) return@withLock StayResult.Error("${stay.plate} is already parked")
            spot = stay.parkingSpot?.takeIf { hotel.isSpotFree(it) }
                ?: hotel.findFreeSpot()
                ?: return@withLock StayResult.Error("The parking lot is full")
        }

        val restored = stay.copy(status = StayStatus.CHECKED_IN, checkedOutAt = null, parkingSpot = spot)
        stayDao.update(restored)
        work.scheduleCheckoutReminder(restored)
        StayResult.Success(restored)
    }

    // Deletes the stay and, through the foreign key, its payments
    suspend fun delete(stay: Stay) {
        lock.withLock {
            stayDao.delete(stay)
            work.cancelCheckoutReminder(stay.id)
        }
    }

    // amount is in `currency`. Foreign money is converted with the saved rates, so this works offline
    suspend fun addPayment(
        stayId: Long,
        amount: Double,
        currency: String,
        method: PaymentMethod,
        staff: StaffUser,
    ): PaymentResult = lock.withLock {
        val record = stayDao.getWithPayments(stayId)
        if (record == null || record.stay.status != StayStatus.CHECKED_IN) {
            return@withLock PaymentResult.Error("This guest is not checked in")
        }
        val balance = record.balance
        if (balance <= 0) return@withLock PaymentResult.Error("The bill is already paid")

        var amountKzt: Int
        // A foreign amount rarely converts to the exact tenge. Short by less than one cent of
        // that currency counts as the full balance, so rounding never leaves a few tenge unpaid
        var roundingGap = 0
        if (currency == "KZT") {
            amountKzt = amount.roundToInt()
        } else {
            val rate = ratesRepository.rate(currency)
                ?: return@withLock PaymentResult.Error("No saved $currency rate. Open Exchange rates while online first")
            amountKzt = (amount / rate.perKzt).roundToInt()
            roundingGap = ceil(0.01 / rate.perKzt).toInt()
        }
        if (amountKzt <= 0) return@withLock PaymentResult.Error("The amount is too small")
        if (amountKzt < balance && balance - amountKzt <= roundingGap) amountKzt = balance
        if (amountKzt > balance) {
            // A foreign amount rarely converts to the exact tenge; up to 1% over counts as the full balance
            if (currency != "KZT" && amountKzt <= balance * 1.01) {
                amountKzt = balance
            } else {
                return@withLock PaymentResult.Error("That is more than the balance of ${formatKzt(balance)}")
            }
        }

        val payment = Payment(
            stayId = stayId,
            amountKzt = amountKzt,
            currency = currency,
            amountPaid = amount,
            method = method,
            receivedById = staff.uid,
            receivedByName = staff.name,
        )
        val saved = payment.copy(id = paymentDao.insert(payment))
        PaymentResult.Success(saved, balance - amountKzt)
    }

    // Returns an error message, or null when the payment was deleted
    suspend fun deletePayment(payment: Payment): String? = lock.withLock {
        val stay = stayDao.getById(payment.stayId)
        if (stay == null || stay.status != StayStatus.CHECKED_IN) return@withLock "Payments of checked-out guests can't be changed"
        paymentDao.delete(payment)
        null
    }
}
