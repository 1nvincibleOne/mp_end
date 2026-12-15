# Front Desk

An Android app for the reception desk of a small hotel with its own parking lot. Staff check guests in, assign rooms and parking spots, take payments in several currencies and check guests out. Visitors without an account can see availability and prices and estimate the cost of a stay.

Built with Kotlin and Jetpack Compose. Hotel data is stored on the device with Room, staff accounts and profiles live in Firebase, and exchange rates come from a public REST API.

## Features

### Guest (no account)
- **Lobby:** free rooms per type and free parking spots, updated live from the local database.
- **Price estimate:** choose a room type, number of nights and whether you come by car; the total is shown in KZT and converted to USD, EUR, RUB or CNY.
- **Exchange rates:** full list of current rates against KZT.
- **Sign in / Create account:** staff registration with name, email and password.

### Staff (signed in)
- **Dashboard:** current guests with their balance, free rooms, free parking and revenue; filter by room type.
- **Check-in:** guest name, nights, room type and optional vehicle (car, motorcycle or truck); the plate is typed or read by a simulated camera scan. The bill is calculated before saving.
- **Guest details:** room, parking spot, check-in and check-out time, bill, payments and balance; an overdue stay is flagged.
- **Payments:** cash or card in KZT, USD, EUR, RUB or CNY. Foreign amounts are converted with the saved rate and recorded with the name of the staff member who took them. Payments can be deleted with confirmation.
- **Edit:** change name, nights or vehicle. A change that would make the bill lower than the amount already paid is rejected.
- **Check-out:** available once the bill is paid, with Undo in the snackbar.
- **History:** past stays with room and parking revenue. A stay can be restored if its room and parking spot are still free, or deleted.
- **Profile:** name, position and email stored in Firestore; name and position are editable. Number and total of payments taken by this staff member; notification status; log out.

### Business rules

| Item | Value |
|---|---|
| Rooms | 3 Single (15,000 KZT/night), 2 Double (22,000), 1 Suite (40,000) |
| Parking | 3 spots, billed for the full stay: car 300 KZT/h, motorcycle 150, truck 600 |
| Check-out time | 12:00 on the last day |
| Validation | Name must contain letters, 1–30 nights, plate of 4–10 letters or digits, one plate parked at a time |

## Screenshots

| Lobby | Price estimate | Sign in | Create account |
|---|---|---|---|
| ![Lobby](screenshots/lobby.png) | ![Estimate](screenshots/lobby-estimate.png) | ![Sign in](screenshots/signin.png) | ![Sign up](screenshots/signup.png) |

| Dashboard | Check-in | Guest details | Payment |
|---|---|---|---|
| ![Dashboard](screenshots/dashboard.png) | ![Check-in](screenshots/checkin.png) | ![Guest](screenshots/guest.png) | ![Payment](screenshots/payment.png) |

| Edit stay | History | Exchange rates | Rates offline |
|---|---|---|---|
| ![Edit](screenshots/edit.png) | ![History](screenshots/history.png) | ![Rates](screenshots/rates.png) | ![Rates offline](screenshots/rates-offline.png) |

| Profile | Notifications |
|---|---|
| ![Profile](screenshots/profile.png) | ![Notifications](screenshots/notifications.png) |

## Authentication and roles

Accounts use **Firebase Authentication** with email and password. Registration also creates a profile document in **Cloud Firestore** at `users/{uid}`. The security rules in [`firestore.rules`](firestore.rules) let each user read and write only their own profile.

The navigation graph is split by role:
- Guest routes: `lobby`, `signin`, `signup`, `rates`
- Staff routes: `dashboard`, `checkin`, `guest/{id}`, `edit/{id}`, `history`, `profile`

The start destination depends on the current session, which Firebase keeps across restarts. Staff screens render nothing without a signed-in user. Logging out returns to the lobby, clears the back stack and removes check-out reminders from the notification shade; reminders are not shown while nobody is signed in.

Hotel data is stored on the device, so the app models a shared reception phone: every staff account signed in on it works with the same guests, and each payment records who took it.

Authentication errors (wrong email or password, email already in use, weak password, no connection, too many attempts) are shown as readable messages on the form.

## Network and offline work

**Exchange rates** come from the [Exchange Rate API](https://www.exchangerate-api.com) (`GET https://open.er-api.com/v6/latest/KZT`) through Retrofit and coroutines.

- Rates are cached in Room and shown from the cache first. The network is used only when the cache is older than 6 hours or the user taps Refresh.
- Without a connection the screen keeps the saved rates and shows a banner with their date. A one-time download is queued and runs as soon as the device is back online.
- Network failures, HTTP errors, malformed JSON and empty responses become error messages with a Retry action. A bad response never replaces valid saved rates.
- Payments in foreign currencies use the saved rates, so they work offline.

**Hotel data** (stays and payments) is stored in Room, so every staff screen works offline. The profile is read through Firestore's offline cache, and the screen says when it shows the cached copy.

## Background work and notifications

WorkManager runs two kinds of jobs:

| Job | Schedule | Constraints |
|---|---|---|
| Exchange rate sync | Every 12 hours, and once when the connection returns after a failed refresh | Network required; retried with exponential backoff |
| Check-out reminder | 10:00 on each guest's check-out day; rescheduled when the stay is edited, cancelled on check-out or delete | None |

Notifications use two channels, **Check-out reminders** and **Exchange rates**. A reminder shows the guest, the room and the unpaid balance, and tapping it opens that guest's screen. On Android 13 and later the app asks for notification permission after sign-in; if it was declined, the profile screen offers to turn it on.

## Architecture

MVVM with a repository layer. Screens observe `StateFlow` from ViewModels with `collectAsStateWithLifecycle()` and pass user actions to ViewModel methods. ViewModels call repositories, and repositories are the only classes that access Room, Retrofit or Firebase.

```
Compose screens → ViewModels → Repositories → Room DAOs / Retrofit API / Firebase
                                    ↑
                           WorkManager workers
```

```
com.example.frontdesk
├── data
│   ├── local    Room entities, DAOs, database and migration
│   ├── remote   Retrofit API, network and Firestore DTOs
│   └── *.kt     HotelRepository, RatesRepository, AuthRepository, mappers
├── model        Domain classes: rooms, bills, vehicles, rates, staff profile, formatting
├── ui           Screens, ViewModels and shared composables
└── work         Workers, scheduling and notifications
```

### Data layer
- **Room database, version 2:** tables `stays`, `payments` and `rates`. `payments` references `stays` with a foreign key and cascade delete, and `StayWithPayments` loads a stay with its payments through `@Relation`. `MIGRATION_1_2` adds the new tables and keeps stays saved by version 1. Schemas are exported to `app/schemas`.
- **Reactive updates:** DAOs return `Flow`, so a change on one screen, such as a payment or a check-out, appears on every other screen without a refresh.
- **Consistency:** `HotelRepository` serializes writes with a `Mutex` and checks each change against the current state: free room, free parking spot, unique plate, paid balance before check-out.
- **Models per layer:** rates go from `RatesResponse` (network) to `RateEntity` (database) to `CurrencyRate` (domain). The profile goes from `UserDocument` (Firestore) to `UserProfile`.

### State
- ViewModels survive configuration changes. Form fields use `rememberSaveable`, and the plate being edited is kept in `SavedStateHandle` to survive process death.
- The database, Retrofit and the repositories are created once in `FrontDeskApplication` and passed to ViewModels through factories.

### Tests
`RatesRepositoryTest` covers response validation and caching with a fake API and DAO: empty body, empty or invalid rates, error results, saving and ordering, keeping old rates after a bad response, and skipping downloads while the cache is fresh.

## Technologies

| Area | Libraries |
|---|---|
| Language and UI | Kotlin 2.2, Jetpack Compose, Material 3 |
| Navigation | Navigation Compose |
| State | ViewModel, StateFlow, SavedStateHandle |
| Local storage | Room 2.8 with KSP |
| Network | Retrofit 3, Gson, Kotlin coroutines |
| Accounts | Firebase Authentication, Cloud Firestore |
| Background work | WorkManager 2.11 |

Minimum Android version 8.0 (API 26), target API 37.

## Installation and configuration

The Firebase configuration file is not included in the repository. To build the app, connect it to your own Firebase project:

1. Create a project in the [Firebase console](https://console.firebase.google.com).
2. In **Authentication → Sign-in method**, enable **Email/Password**.
3. Create a **Firestore** database and publish the rules from [`firestore.rules`](firestore.rules).
4. Add an Android app with the package name `com.example.frontdesk` and download `google-services.json` into the `app/` folder.
5. Open the project in Android Studio, wait for the Gradle sync, and run the `app` configuration on a device or emulator.

Staff accounts are created from the app's **Create account** screen.

Run the unit tests with `./gradlew testDebugUnitTest`.
