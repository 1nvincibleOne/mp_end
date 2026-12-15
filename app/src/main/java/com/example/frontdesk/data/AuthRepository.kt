package com.example.frontdesk.data

import com.example.frontdesk.data.remote.UserDocument
import com.example.frontdesk.model.StaffUser
import com.example.frontdesk.model.UserProfile
import com.example.frontdesk.model.staffPositions
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.userProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

// Staff accounts (Firebase Authentication) and their profiles (Firestore, users/{uid})
class AuthRepository(private val auth: FirebaseAuth, private val firestore: FirebaseFirestore) {
    // Firebase keeps the session on the phone, so this is already set after an app restart
    val currentUser: StaffUser?
        get() = auth.currentUser?.toStaffUser()

    // Emits on sign-in, sign-out and when the session ends
    val user: Flow<StaffUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.toStaffUser()) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    private fun profileDoc(uid: String) = firestore.collection("users").document(uid)

    suspend fun signIn(email: String, password: String) {
        auth.signInWithEmailAndPassword(email, password).await()
    }

    suspend fun signUp(name: String, email: String, password: String) {
        val user = checkNotNull(auth.createUserWithEmailAndPassword(email, password).await().user)
        // The account exists and the user is signed in from here on, so the rest must not fail the sign-up.
        // Firestore saves the profile on the phone at once and uploads it when it can
        bestEffort { createProfile(user.uid, name, email) }
        bestEffort { user.updateProfile(userProfileChangeRequest { displayName = name }).await() }
    }

    fun signOut() = auth.signOut()

    private suspend fun createProfile(uid: String, name: String, email: String) {
        val data = mapOf(
            "name" to name,
            "email" to email,
            "position" to staffPositions.first(),
            "createdAt" to FieldValue.serverTimestamp(),
        )
        profileDoc(uid).set(data).await()
    }

    // Waits up to 8 s for the server. A slow or missing connection is not an error here
    private suspend fun bestEffort(block: suspend () -> Unit) {
        try {
            withTimeoutOrNull(8_000) { block() }
        } catch (e: FirebaseException) {
        }
    }

    // Reads the profile from Firestore. Offline, Firestore answers from its copy on the phone
    suspend fun loadProfile(): UserProfile {
        val user = auth.currentUser ?: throw IllegalStateException("You are signed out")
        val snapshot = profileDoc(user.uid).get().await()
        if (!snapshot.exists()) {
            // The account exists but the profile was never written (for example sign-up lost the connection)
            val name = user.displayName?.takeIf { it.isNotBlank() } ?: user.email.orEmpty()
            bestEffort { createProfile(user.uid, name, user.email.orEmpty()) }
            return UserProfile(
                uid = user.uid,
                name = name,
                email = user.email.orEmpty(),
                position = staffPositions.first(),
                memberSince = user.metadata?.creationTimestamp,
                fromCache = snapshot.metadata.isFromCache,
            )
        }
        val document = snapshot.toObject(UserDocument::class.java) ?: UserDocument()
        return UserProfile(
            uid = user.uid,
            name = document.name ?: user.displayName.orEmpty(),
            email = document.email ?: user.email.orEmpty(),
            position = document.position ?: staffPositions.first(),
            memberSince = document.createdAt?.toDate()?.time,
            fromCache = snapshot.metadata.isFromCache,
        )
    }

    // The name payments are signed with. Comes from the profile copy on the phone,
    // which already has a rename made offline; falls back to the account name
    suspend fun staffName(staff: StaffUser): String = try {
        profileDoc(staff.uid).get(Source.CACHE).await().getString("name") ?: staff.name
    } catch (e: FirebaseFirestoreException) {
        staff.name // no copy on the phone yet
    }

    // Returns false when there is no connection: Firestore keeps the change and uploads it later
    suspend fun updateProfile(name: String, position: String): Boolean {
        val user = auth.currentUser ?: throw IllegalStateException("You are signed out")
        val write = profileDoc(user.uid).update(mapOf("name" to name, "position" to position))
        // The account name is only a fallback (see staffName), so its update is not waited for
        user.updateProfile(userProfileChangeRequest { displayName = name })
        return withTimeoutOrNull(8_000) { write.await(); true } ?: false
    }

    private fun FirebaseUser.toStaffUser() =
        StaffUser(uid = uid, email = email.orEmpty(), name = displayName?.takeIf { it.isNotBlank() } ?: email.orEmpty())
}
