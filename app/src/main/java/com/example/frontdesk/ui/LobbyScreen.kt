package com.example.frontdesk.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.frontdesk.model.Bill
import com.example.frontdesk.model.ExchangeRates
import com.example.frontdesk.model.RoomType
import com.example.frontdesk.model.createVehicle
import com.example.frontdesk.model.formatKzt
import com.example.frontdesk.model.formatMoney
import com.example.frontdesk.model.hotelRooms
import com.example.frontdesk.model.parkingCost
import com.example.frontdesk.model.paymentCurrencies

// Home screen for guests (not signed in): availability, prices and a stay estimate. No guest names
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LobbyScreen(
    state: FrontDeskUiState,
    snackbarHostState: SnackbarHostState,
    onSignInClick: () -> Unit,
    onRatesClick: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Front Desk") },
                actions = {
                    TextButton(onClick = onSignInClick) {
                        Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Staff sign in")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("Welcome", style = MaterialTheme.typography.headlineSmall)
                Text("Free rooms and parking right now, prices, and what your stay costs in your currency.")
            }
            items(RoomType.entries, key = { it.name }) { type ->
                RoomTypeCard(type = type, free = state.freeRooms[type] ?: 0, total = hotelRooms.count { it.type == type })
            }
            item { ParkingCard(free = state.freeParking, capacity = state.parkingCapacity) }
            item { EstimateCard(rates = state.rates) }
            item {
                OutlinedButton(onClick = onRatesClick, modifier = Modifier.fillMaxWidth()) {
                    Text("All exchange rates")
                }
            }
        }
    }
}

@Composable
fun RoomTypeCard(type: RoomType, free: Int, total: Int) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("${type.label} room", style = MaterialTheme.typography.titleMedium)
                Text("${formatKzt(type.nightlyRate)} per night")
            }
            Text(
                if (free > 0) "$free of $total free" else "Fully booked",
                color = if (free > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun ParkingCard(free: Int, capacity: Int) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Parking: $free of $capacity spots free", style = MaterialTheme.typography.titleMedium)
            val prices = vehicleTypes.joinToString(" · ") { "$it ${createVehicle(it, "", "").hourlyRate()} KZT/h" }
            Text(prices, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

// The estimate is UI-only state: nothing is saved
@Composable
fun EstimateCard(rates: ExchangeRates?) {
    var nights by rememberSaveable { mutableStateOf(1) }
    var roomType by rememberSaveable { mutableStateOf(RoomType.SINGLE) }
    var hasCar by rememberSaveable { mutableStateOf(false) }
    var vehicleType by rememberSaveable { mutableStateOf(vehicleTypes.first()) }
    var currency by rememberSaveable { mutableStateOf("KZT") }

    val vehicle = if (hasCar) createVehicle(vehicleType, "", "") else null
    val bill = Bill(nights * roomType.nightlyRate, parkingCost(vehicle, nights))
    val currencies = listOf("KZT") + paymentCurrencies.filter { rates?.find(it) != null }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Estimate your stay", style = MaterialTheme.typography.titleMedium)
            Stepper(label = "Nights", value = nights, onValueChange = { nights = it })
            ChipSelector(
                options = RoomType.entries.map { it.label },
                selected = roomType.label,
                onSelect = { label -> roomType = RoomType.entries.first { it.label == label } },
            )
            CheckboxRow(checked = hasCar, onCheckedChange = { hasCar = it }, text = "I come by car")
            if (hasCar) ChipSelector(options = vehicleTypes, selected = vehicleType, onSelect = { vehicleType = it })
            BillCard(bill = bill, nights = nights, nightlyRate = roomType.nightlyRate)
            ChipSelector(options = currencies, selected = currency, onSelect = { currency = it })
            val rate = rates?.find(currency)
            if (rate != null) {
                Text(
                    "≈ ${formatMoney(rate.fromKzt(bill.total))} $currency",
                    style = MaterialTheme.typography.titleLarge,
                )
            } else if (rates == null) {
                Text("Open the exchange rates to see the price in other currencies", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
