package com.example.frontdesk.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.frontdesk.data.local.Payment
import com.example.frontdesk.data.local.PaymentMethod
import com.example.frontdesk.data.local.Stay
import com.example.frontdesk.data.local.StayWithPayments
import com.example.frontdesk.model.CHECKOUT_HOUR
import com.example.frontdesk.model.ExchangeRates
import com.example.frontdesk.model.formatDay
import com.example.frontdesk.model.formatKzt
import com.example.frontdesk.model.formatMoney
import com.example.frontdesk.model.formatTime

@Composable
fun GuestScreen(
    record: StayWithPayments?,
    rates: ExchangeRates?,
    saving: Boolean,
    paymentError: String?,
    snackbarHostState: SnackbarHostState,
    onEdit: (Stay) -> Unit,
    onCheckOut: () -> Unit,
    onDelete: (Stay) -> Unit,
    onStartPayment: () -> Unit,
    onAddPayment: (amount: String, currency: String, method: PaymentMethod, onDone: () -> Unit) -> Unit,
    onDeletePayment: (Payment) -> Unit,
    onShowRates: (total: Int) -> Unit,
    onBack: () -> Unit,
) {
    var confirmCheckOut by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var addingPayment by rememberSaveable { mutableStateOf(false) }
    var deletePaymentId by rememberSaveable { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = { BackTopBar(title = record?.let { "Room ${it.stay.roomNumber}" } ?: "Guest", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        if (record == null) {
            EmptyState("This guest is not checked in", modifier = Modifier.padding(padding))
            return@Scaffold
        }
        val stay = record.stay
        val bill = stay.bill
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoomIcon(type = stay.roomType, roomNumber = stay.roomNumber)
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(stay.guestName, style = MaterialTheme.typography.titleLarge)
                        Text("${stay.roomType.label} room · ${stay.nights} nights")
                        val car = stay.vehicleType?.let { "$it ${stay.plate} · spot ${stay.parkingSpot}" }
                        Text(car ?: "No car")
                        Text("Checked in ${formatTime(stay.checkedInAt)}", style = MaterialTheme.typography.bodySmall)
                        val overdue = stay.isOverdue
                        Text(
                            "Check-out ${formatDay(stay.checkoutDate)}, $CHECKOUT_HOUR:00" + if (overdue) " (overdue)" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            BillCard(bill = bill, nights = stay.nights, nightlyRate = stay.roomType.nightlyRate)
            PaymentsCard(
                record = record,
                onAdd = {
                    onStartPayment()
                    addingPayment = true
                },
                onDelete = { deletePaymentId = it.id },
            )
            OutlinedButton(onClick = { onShowRates(bill.total) }, modifier = Modifier.fillMaxWidth()) {
                Text("Bill in other currencies")
            }
            Button(
                onClick = { confirmCheckOut = true },
                enabled = record.balance <= 0,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (record.balance > 0) "Check out after the bill is paid" else "Check out")
            }
            OutlinedButton(onClick = { onEdit(stay) }, modifier = Modifier.fillMaxWidth()) {
                Text("Edit")
            }
            TextButton(
                onClick = { confirmDelete = true },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Delete stay")
            }
        }

        if (addingPayment) {
            PaymentDialog(
                balance = record.balance,
                rates = rates,
                saving = saving,
                error = paymentError,
                onConfirm = { amount, currency, method ->
                    onAddPayment(amount, currency, method) { addingPayment = false }
                },
                onDismiss = { addingPayment = false },
            )
        }
        record.payments.find { it.id == deletePaymentId }?.let { payment ->
            ConfirmDialog(
                title = "Remove this payment?",
                text = "${formatKzt(payment.amountKzt)} goes back to the balance.",
                confirmText = "Remove",
                onConfirm = {
                    deletePaymentId = null
                    onDeletePayment(payment)
                },
                onDismiss = { deletePaymentId = null },
            )
        }
        if (confirmCheckOut) {
            ConfirmDialog(
                title = "Check out ${stay.guestName}?",
                text = "The bill of ${formatKzt(bill.total)} is paid and room ${stay.roomNumber} is freed.",
                confirmText = "Check out",
                onConfirm = {
                    confirmCheckOut = false
                    onCheckOut()
                },
                onDismiss = { confirmCheckOut = false },
            )
        }
        if (confirmDelete) {
            ConfirmDialog(
                title = "Delete this stay?",
                text = "${stay.guestName} and all their payments are removed. This can't be undone.",
                confirmText = "Delete",
                onConfirm = {
                    confirmDelete = false
                    onDelete(stay)
                },
                onDismiss = { confirmDelete = false },
            )
        }
    }
}

@Composable
fun PaymentsCard(record: StayWithPayments, onAdd: () -> Unit, onDelete: (Payment) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Payments", style = MaterialTheme.typography.titleMedium)
            if (record.payments.isEmpty()) {
                Text("No payments yet", style = MaterialTheme.typography.bodyMedium)
            }
            record.payments.sortedBy { it.paidAt }.forEach { payment ->
                PaymentRow(payment = payment, onDelete = { onDelete(payment) })
            }
            HorizontalDivider()
            BillLine("Paid", record.paid)
            BillLine("Balance", record.balance.coerceAtLeast(0), bold = true)
            Button(onClick = onAdd, enabled = record.balance > 0, modifier = Modifier.fillMaxWidth()) {
                Text("Add payment")
            }
        }
    }
}

@Composable
fun PaymentRow(payment: Payment, onDelete: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            val foreign = if (payment.currency != "KZT") " (${formatMoney(payment.amountPaid)} ${payment.currency})" else ""
            Text(formatKzt(payment.amountKzt) + foreign)
            Text(
                "${payment.method.label} · ${formatTime(payment.paidAt)} · ${payment.receivedByName}",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Filled.Delete, contentDescription = "Remove payment")
        }
    }
}
