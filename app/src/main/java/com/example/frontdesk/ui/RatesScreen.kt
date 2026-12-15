package com.example.frontdesk.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.example.frontdesk.model.CurrencyRate
import com.example.frontdesk.model.formatKzt
import com.example.frontdesk.model.formatMoney
import com.example.frontdesk.model.formatTime

private const val ONLINE_HINT = "The rates download automatically once the phone is back online"

// amount is a bill in KZT to convert, or null when the screen is opened from the menu
@Composable
fun RatesScreen(state: RatesUiState, amount: Int?, onRefresh: () -> Unit, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            BackTopBar(title = "Exchange rates", onBack = onBack) {
                IconButton(onClick = onRefresh, enabled = !state.refreshing) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
                }
            }
        },
    ) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        val rates = state.rates
        when {
            // Nothing saved yet: the screen depends on the first download
            rates == null && state.error != null -> ErrorState(
                message = state.error,
                onRetry = onRefresh,
                hint = if (state.syncWhenOnline) ONLINE_HINT else null,
                modifier = modifier,
            )

            rates == null -> LoadingState("Loading exchange rates…", modifier)

            else -> Column(modifier = modifier) {
                if (state.refreshing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.error != null) {
                        item { OfflineBanner(error = state.error, savedAt = rates.fetchedAt, syncWhenOnline = state.syncWhenOnline) }
                    }
                    if (amount != null) {
                        item { StatsCard(listOf("Bill to convert" to formatKzt(amount))) }
                    }
                    item { RatesCredit(updatedAt = rates.updatedAt) }
                    items(rates.rates, key = { it.code }) { rate ->
                        RateCard(rate = rate, amount = amount)
                    }
                }
            }
        }
    }
}

// Shown above saved rates when the last refresh failed
@Composable
fun OfflineBanner(error: String, savedAt: Long, syncWhenOnline: Boolean) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("$error. Showing rates saved ${formatTime(savedAt)}", style = MaterialTheme.typography.bodyMedium)
            if (syncWhenOnline) Text(ONLINE_HINT, style = MaterialTheme.typography.bodySmall)
        }
    }
}

// The provider's free plan requires a link to its site where the rates are shown
@Composable
fun RatesCredit(updatedAt: Long?) {
    val linkStyle = TextLinkStyles(
        SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline),
    )
    val text = buildAnnotatedString {
        if (updatedAt != null) append("Updated ${formatTime(updatedAt)} · ")
        withLink(LinkAnnotation.Url("https://www.exchangerate-api.com", linkStyle)) {
            append("Rates by Exchange Rate API")
        }
    }
    Text(text, style = MaterialTheme.typography.bodySmall)
}

@Composable
fun RateCard(rate: CurrencyRate, amount: Int?) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(rate.code, style = MaterialTheme.typography.titleMedium)
                Text("1 ${rate.code} = ${formatMoney(rate.kztPerUnit)} KZT", style = MaterialTheme.typography.bodyMedium)
            }
            if (amount != null) {
                Text("${formatMoney(rate.fromKzt(amount))} ${rate.code}", fontWeight = FontWeight.Bold)
            }
        }
    }
}
