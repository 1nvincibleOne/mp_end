package com.example.frontdesk.model

// The signed-in staff member, as Firebase Authentication knows them
data class StaffUser(val uid: String, val email: String, val name: String)

// The staff profile stored in Firestore. fromCache is true when it came from the phone's copy (offline)
data class UserProfile(
    val uid: String,
    val name: String,
    val email: String,
    val position: String,
    val memberSince: Long?,
    val fromCache: Boolean,
)

val staffPositions = listOf("Receptionist", "Manager", "Night auditor")
