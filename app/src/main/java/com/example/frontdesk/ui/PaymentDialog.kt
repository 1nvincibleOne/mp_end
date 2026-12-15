package com.example.frontdesk.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.frontdesk.data.local.PaymentMethod
import com.example.frontdesk.model.ExchangeRates
import com.example.frontdesk.model.formatKzt
import com.example.frontdesk.model.formatMoney
import com.example.frontdesk.model.paymentCurrencies
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

// Foreign currencies use the rates saved on the phone, so payments work offline
@Composable
fun PaymentDialog(
    balance: Int,
    rates: ExchangeRates?,
    saving: Boolean,
    error: String?,
    onConfirm: (amount: String, currency: String, method: PaymentMethod) -> Unit,
    onDismiss: () -> Unit,
) {
    var amount by rememberSaveable { mutableStateOf("") }
    var currency by rememberSaveable { mutableStateOf("KZT") }
    var method by rememberSaveable { mutableStateOf(PaymentMethod.CASH) }

    val currencies = listOf("KZT") + paymentCurrencies.filter { rates?.find(it) != null }
    val rate = rates?.find(currency)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add payment") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val balanceText = if (rate != null) {
                    "${formatKzt(balance)} ≈ ${formatMoney(rate.fromKzt(balance))} $currency"
                } else {
                    formatKzt(balance)
                }
                Text("Balance: $balanceText")
                ChipSelector(options = currencies, selected = currency, onSelect = { currency = it })
                if (rates == null) {
                    Text(
                        "Other currencies appear after the exchange rates are downloaded once",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Amount in $currency") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                // Preview of what a foreign amount is worth in tenge
                val typed = amount.replace(',', '.').toDoubleOrNull()
                if (rate != null && typed != null && typed > 0) {
                    Text("≈ ${formatKzt((typed / rate.perKzt).roundToInt())}", style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = {
                    // Rounded up to the cent, so the payment never falls short of the balance
                    amount = if (rate == null) "$balance" else String.format(Locale.US, "%.2f", ceil(rate.fromKzt(balance) * 100) / 100)
                }) {
                    Text("Fill in the full balance")
                }
                ChipSelector(
                    options = PaymentMethod.entries.map { it.label },
                    selected = method.label,
                    onSelect = { label -> method = PaymentMethod.entries.first { it.label == label } },
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(amount, currency, method) }, enabled = !saving) { Text("Save payment") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
