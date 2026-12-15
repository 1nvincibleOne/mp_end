package com.example.frontdesk.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.frontdesk.model.UserProfile
import com.example.frontdesk.model.formatDate
import com.example.frontdesk.model.formatNumber
import com.example.frontdesk.model.staffPositions

@Composable
fun ProfileScreen(
    state: ProfileUiState,
    notifications: NotificationPermission,
    snackbarHostState: SnackbarHostState,
    onRetry: () -> Unit,
    onSave: (name: String, position: String, onSaved: () -> Unit) -> Unit,
    onCancelEdit: () -> Unit,
    onMessageShown: () -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        onMessageShown()
    }

    Scaffold(
        topBar = { BackTopBar(title = "Profile", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        val profile = state.profile
        when {
            // Log out stays reachable when the profile can't be loaded
            profile == null && state.error != null -> Column(modifier.padding(16.dp)) {
                ErrorState(state.error, onRetry, Modifier.weight(1f))
                LogOutButton(onClick = { confirmSignOut = true })
            }
            profile == null -> LoadingState("Loading your profile…", modifier)
            else -> Column(
                modifier = modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (editing) {
                    ProfileForm(
                        profile = profile,
                        saving = state.saving,
                        error = state.formError,
                        onSave = { name, position -> onSave(name, position) { editing = false } },
                        onCancel = {
                            onCancelEdit()
                            editing = false
                        },
                    )
                } else {
                    ProfileCard(profile = profile, onEdit = { editing = true })
                }
                StatsCard(
                    listOf(
                        "Payments taken" to "${state.totals.count}",
                        "Total, KZT" to formatNumber(state.totals.total),
                    )
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Notifications", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (notifications.allowed) "On: check-out reminders and rate updates" else "Off: you won't get check-out reminders",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (!notifications.allowed) {
                            TextButton(onClick = notifications.request) { Text("Turn on") }
                        }
                    }
                }
                LogOutButton(onClick = { confirmSignOut = true })
            }
        }

        if (confirmSignOut) {
            ConfirmDialog(
                title = "Log out?",
                text = "Guests and payments stay on this phone. You'll need to sign in again to manage them.",
                confirmText = "Log out",
                onConfirm = {
                    confirmSignOut = false
                    onSignOut()
                },
                onDismiss = { confirmSignOut = false },
            )
        }
    }
}

@Composable
fun ProfileCard(profile: UserProfile, onEdit: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(profile.name.take(1).uppercase(), style = MaterialTheme.typography.titleLarge)
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text(profile.name, style = MaterialTheme.typography.titleLarge)
                    Text(profile.position)
                }
            }
            Text(profile.email)
            profile.memberSince?.let { Text("Member since ${formatDate(it)}", style = MaterialTheme.typography.bodySmall) }
            if (profile.fromCache) {
                Text("Offline: showing the copy saved on this phone", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            TextButton(onClick = onEdit) { Text("Edit profile") }
        }
    }
}

@Composable
fun ProfileForm(profile: UserProfile, saving: Boolean, error: String?, onSave: (String, String) -> Unit, onCancel: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(profile.name) }
    var position by rememberSaveable { mutableStateOf(profile.position) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            ChipSelector(options = staffPositions, selected = position, onSelect = { position = it })
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onSave(name, position) }, enabled = !saving) { Text(if (saving) "Saving…" else "Save") }
                TextButton(onClick = onCancel, enabled = !saving) { Text("Cancel") }
            }
        }
    }
}

@Composable
private fun LogOutButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("Log out")
    }
}
