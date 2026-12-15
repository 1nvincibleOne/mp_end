package com.example.frontdesk.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.compose.ui.platform.LocalContext
import com.example.frontdesk.work.Notifications
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

// Screens only signed-in staff may see
private val staffRoutes = setOf("dashboard", "checkin", "guest/{id}", "edit/{id}", "history", "profile")

@Composable
fun FrontDeskApp(
    openStayId: Long?,
    authViewModel: AuthViewModel = viewModel(factory = AuthViewModel.Factory),
    viewModel: FrontDeskViewModel = viewModel(factory = FrontDeskViewModel.Factory),
) {
    val navController = rememberNavController()
    val user by authViewModel.user.collectAsStateWithLifecycle()
    val authForm by authViewModel.form.collectAsStateWithLifecycle()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val notifications = rememberNotificationPermission()
    // A saved session opens the staff dashboard directly
    val startDestination = remember { if (authViewModel.user.value != null) "dashboard" else "lobby" }

    // Signed out (log out or an ended session) while on a staff screen: back to the lobby
    val context = LocalContext.current
    LaunchedEffect(user) {
        if (user == null) Notifications.clearAll(context)
        if (user == null && navController.currentDestination?.route in staffRoutes) {
            navController.navigate("lobby") { popUpTo(navController.graph.id) { inclusive = true } }
        }
    }

    // Staff get check-out reminders, so ask for the notification permission once after sign-in
    LaunchedEffect(user != null) {
        if (user != null) notifications.askOnce()
    }

    // Opened from a check-out reminder
    LaunchedEffect(Unit) {
        if (openStayId != null && user != null) navController.navigate("guest/$openStayId")
    }

    // Shows each message once. "Undo" after a check-out puts the guest back
    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = message.text,
            actionLabel = if (message.undoId != null) "Undo" else null,
            duration = SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed && message.undoId != null) {
            viewModel.restore(message.undoId)
        }
        viewModel.messageShown()
    }

    NavHost(navController = navController, startDestination = startDestination) {
        // Guest screens

        composable("lobby") {
            LobbyScreen(
                state = state,
                snackbarHostState = snackbarHostState,
                onSignInClick = {
                    authViewModel.clearForm()
                    navController.navigate(if (user != null) "dashboard" else "signin")
                },
                onRatesClick = { navController.navigate("rates") },
            )
        }
        composable("signin") {
            AuthScreen(
                signUp = false,
                form = authForm,
                onSubmit = { _, email, password, _ ->
                    authViewModel.signIn(email, password) { navController.openDashboard() }
                },
                onSwitch = {
                    authViewModel.clearForm()
                    navController.navigate("signup") { popUpTo("signin") { inclusive = true } }
                },
                onBack = { navController.navigateUp() },
            )
        }
        composable("signup") {
            AuthScreen(
                signUp = true,
                form = authForm,
                onSubmit = { name, email, password, confirm ->
                    authViewModel.signUp(name, email, password, confirm) {
                        viewModel.showInfo("Welcome! Your account is ready")
                        navController.openDashboard()
                    }
                },
                onSwitch = {
                    authViewModel.clearForm()
                    navController.navigate("signin") { popUpTo("signup") { inclusive = true } }
                },
                onBack = { navController.navigateUp() },
            )
        }
        // amount is optional: 0 means "just show the rates"
        composable(
            route = "rates?amount={amount}",
            arguments = listOf(navArgument("amount") { type = NavType.IntType; defaultValue = 0 }),
        ) { entry ->
            val amount = entry.arguments?.getInt("amount") ?: 0
            // Belongs to this screen, so visiting it checks whether the saved rates need a refresh
            val ratesViewModel: RatesViewModel = viewModel(factory = RatesViewModel.Factory)
            val ratesState by ratesViewModel.uiState.collectAsStateWithLifecycle()
            RatesScreen(
                state = ratesState,
                amount = amount.takeIf { it > 0 },
                onRefresh = { ratesViewModel.refresh() },
                onBack = { navController.navigateUp() },
            )
        }

        // Staff screens: drawn only while signed in

        composable("dashboard") {
            if (user == null) return@composable
            DashboardScreen(
                state = state,
                snackbarHostState = snackbarHostState,
                onFilterChange = viewModel::setFilter,
                onGuestClick = { id -> navController.navigate("guest/$id") },
                onCheckInClick = {
                    viewModel.startForm()
                    navController.navigate("checkin")
                },
                onHistoryClick = { navController.navigate("history") },
                onRatesClick = { navController.navigate("rates") },
                onProfileClick = { navController.navigate("profile") },
            )
        }
        composable("checkin") {
            if (user == null) return@composable
            GuestFormScreen(
                state = state,
                editing = null,
                onPlateChange = viewModel::setPlate,
                onScanPlate = viewModel::scanPlate,
                onSave = { name, nights, type, vehicleType ->
                    viewModel.saveGuest(null, name, nights, type, vehicleType) { navController.navigateUp() }
                },
                onBack = { navController.navigateUp() },
            )
        }
        composable(
            route = "guest/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { entry ->
            if (user == null) return@composable
            // Opened from a reminder on a cold start, the guests may not be read from Room yet
            if (!state.loaded) {
                LoadingState("Loading the guest…")
                return@composable
            }
            val id = entry.arguments?.getLong("id") ?: 0
            GuestScreen(
                record = state.guest(id),
                rates = state.rates,
                saving = state.saving,
                paymentError = state.paymentError,
                snackbarHostState = snackbarHostState,
                onEdit = { stay ->
                    viewModel.startForm(stay.plate.orEmpty())
                    navController.navigate("edit/$id")
                },
                onCheckOut = { viewModel.checkOut(id) { navController.navigateUp() } },
                onDelete = { stay ->
                    viewModel.delete(stay)
                    navController.navigateUp()
                },
                onStartPayment = viewModel::startPayment,
                onAddPayment = { amount, currency, method, onDone ->
                    viewModel.addPayment(id, amount, currency, method, onDone)
                },
                onDeletePayment = viewModel::deletePayment,
                onShowRates = { total -> navController.navigate("rates?amount=$total") },
                onBack = { navController.navigateUp() },
            )
        }
        composable(
            route = "edit/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { entry ->
            if (user == null) return@composable
            if (!state.loaded) {
                LoadingState("Loading the guest…")
                return@composable
            }
            val id = entry.arguments?.getLong("id") ?: 0
            val record = state.guest(id)
            if (record == null) {
                EmptyState("This guest is not checked in")
                return@composable
            }
            GuestFormScreen(
                state = state,
                editing = record.stay,
                onPlateChange = viewModel::setPlate,
                onScanPlate = viewModel::scanPlate,
                onSave = { name, nights, type, vehicleType ->
                    viewModel.saveGuest(id, name, nights, type, vehicleType) { navController.navigateUp() }
                },
                onBack = { navController.navigateUp() },
            )
        }
        composable("history") {
            if (user == null) return@composable
            HistoryScreen(
                state = state,
                snackbarHostState = snackbarHostState,
                onRestore = viewModel::restore,
                onDelete = viewModel::delete,
                onBack = { navController.navigateUp() },
            )
        }
        composable("profile") {
            if (user == null) return@composable
            // Created on each visit, so the profile is loaded again from Firestore
            val profileViewModel: ProfileViewModel = viewModel(factory = ProfileViewModel.Factory)
            val profileState by profileViewModel.uiState.collectAsStateWithLifecycle()
            ProfileScreen(
                state = profileState,
                notifications = notifications,
                snackbarHostState = snackbarHostState,
                onRetry = profileViewModel::load,
                onSave = profileViewModel::save,
                onCancelEdit = profileViewModel::clearFormError,
                onMessageShown = profileViewModel::messageShown,
                onSignOut = {
                    authViewModel.signOut()
                    viewModel.showInfo("You are logged out")
                },
                onBack = { navController.navigateUp() },
            )
        }
    }
}

// After sign-in or sign-up; Back from the dashboard then leaves the app instead of returning to the form
private fun NavHostController.openDashboard() {
    navigate("dashboard") { popUpTo(graph.id) { inclusive = true } }
}
