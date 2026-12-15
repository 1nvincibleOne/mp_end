package com.example.frontdesk.ui

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.gson.JsonParseException
import retrofit2.HttpException
import java.io.IOException

// Turns exceptions from Firebase and Retrofit into text for the user

fun authErrorMessage(e: Exception): String = when (e) {
    is FirebaseAuthWeakPasswordException -> "The password is too weak. Use at least 6 characters"
    is FirebaseAuthUserCollisionException -> "An account with this email already exists"
    is FirebaseAuthInvalidUserException -> "No account with this email, or it was disabled"
    is FirebaseAuthInvalidCredentialsException -> "Wrong email or password"
    is FirebaseNetworkException -> "No internet connection. Signing in needs the internet"
    is FirebaseTooManyRequestsException -> "Too many attempts. Wait a little and try again"
    else -> "Something went wrong: ${e.message}"
}

fun profileErrorMessage(e: Exception): String = when {
    e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.UNAVAILABLE ->
        "No internet connection, and there is no saved copy of the profile yet"
    e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
        "You don't have access to this profile"
    e is FirebaseNetworkException -> "No internet connection"
    else -> "Couldn't load the profile: ${e.message}"
}

fun ratesErrorMessage(e: Exception): String = when (e) {
    is IOException -> "No internet connection"
    is HttpException -> "The rates server answered with error ${e.code()}"
    is JsonParseException -> "The rates server sent data the app can't read"
    else -> e.message ?: "The rates service returned an error"
}
