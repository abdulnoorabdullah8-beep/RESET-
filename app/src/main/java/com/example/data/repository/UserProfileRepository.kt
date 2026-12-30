package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firestore.OperationType
import com.example.data.firestore.handleFirestoreError
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class UserProfileRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch while observing profile." }
        val docRef = db.collection("users").document(uid)
        val path = docRef.path
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val signedInUid = requireUserId()
            check(signedInUid == uid) { "Signed-in user changed before profile sync." }

            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            val cleanName = user.displayName
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.take(UserProfile.MAX_DISPLAY_NAME_LENGTH)
                ?: user.email?.substringBefore("@")?.trim()?.takeIf { it.isNotEmpty() }?.take(UserProfile.MAX_DISPLAY_NAME_LENGTH)
                ?: "RESET User"
            val cleanEmail = user.email
                ?.trim()
                ?.takeIf { it.length in 3..UserProfile.MAX_EMAIL_LENGTH && EMAIL_REGEX.matches(it) }
            val cleanPhoto = user.photoUrl
                ?.toString()
                ?.trim()
                ?.takeIf { it.length in 8..UserProfile.MAX_PHOTO_URL_LENGTH && HTTPS_URL_REGEX.matches(it) }

            if (!snapshot.exists()) {
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", cleanName)
                    if (cleanEmail != null) put("email", cleanEmail)
                    if (cleanPhoto != null) put("photoUrl", cleanPhoto)
                    put("sleepGoalMinutes", UserProfile.DEFAULT_SLEEP_GOAL_MINUTES)
                    put("dailyStudyGoalMinutes", UserProfile.DEFAULT_STUDY_GOAL_MINUTES)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
            } else {
                val hasStoredPhoto = snapshot.contains("photoUrl") && snapshot.getString("photoUrl") != null
                val updates = mutableMapOf<String, Any>(
                    "displayName" to cleanName,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (cleanEmail != null) {
                    updates["email"] = cleanEmail
                }
                if (cleanPhoto != null) {
                    updates["photoUrl"] = cleanPhoto
                } else if (hasStoredPhoto) {
                    updates["photoUrl"] = FieldValue.delete()
                }
                val needsSync = snapshot.getString("displayName") != cleanName ||
                    (cleanEmail != null && snapshot.getString("email") != cleanEmail) ||
                    (cleanPhoto != null && snapshot.getString("photoUrl") != cleanPhoto) ||
                    (cleanPhoto == null && hasStoredPhoto)
                if (needsSync) {
                    docRef.update(updates).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateGoals(
        userId: String,
        sleepGoalMinutes: Long,
        dailyStudyGoalMinutes: Long,
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch while updating goals." }
            require(
                sleepGoalMinutes in UserProfile.MIN_SLEEP_GOAL_MINUTES..UserProfile.MAX_SLEEP_GOAL_MINUTES
            ) { "Sleep goal must be between 60 and 960 minutes." }
            require(
                dailyStudyGoalMinutes in UserProfile.MIN_STUDY_GOAL_MINUTES..UserProfile.MAX_STUDY_GOAL_MINUTES
            ) { "Study goal must be between 0 and 720 minutes." }

            val docRef = db.collection("users").document(uid)
            docRef.update(
                mapOf(
                    "sleepGoalMinutes" to sleepGoalMinutes,
                    "dailyStudyGoalMinutes" to dailyStudyGoalMinutes,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private companion object {
        val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
        val HTTPS_URL_REGEX = Regex("^https://[^\\s]+$")
    }
}
