package com.example.frontdesk.data.remote

import com.google.firebase.Timestamp

// Firestore document users/{uid}. Default values give Firestore the empty constructor it needs
data class UserDocument(
    val name: String? = null,
    val email: String? = null,
    val position: String? = null,
    val createdAt: Timestamp? = null,
)
