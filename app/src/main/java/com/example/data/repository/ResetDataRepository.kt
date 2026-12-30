package com.example.data.repository

import com.example.data.firestore.OperationType
import com.example.data.firestore.handleFirestoreError
import com.example.data.model.DeepFocusSessionRecord
import com.example.data.model.DeepFocusStatus
import com.example.data.model.FitnessLog
import com.example.data.model.FitnessType
import com.example.data.model.Habit
import com.example.data.model.HabitCompletion
import com.example.data.model.MindsetEntry
import com.example.data.model.MoodOption
import com.example.data.model.PendingDeepFocusSyncRecord
import com.example.data.model.SleepLog
import com.example.data.model.StudySession
import com.example.data.model.StudySource
import java.util.Date
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

data class CollectionChunk<T>(
    val items: List<T>,
    val isFromCache: Boolean,
    val hasPendingWrites: Boolean,
)

class ResetDataRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUid(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google first.")
        check(uid == expectedUserId) { "Signed-in account changed." }
        return uid
    }

    private fun userRoot(uid: String) = db.collection("users").document(uid)

    private inline fun <reified T> observeCollectionChunk(
        userId: String,
        collectionName: String,
    ): Flow<CollectionChunk<T>> = flow {
        val uid = requireUid(userId)
        val path = "users/$uid/$collectionName"
        emitAll(
            userRoot(uid).collection(collectionName)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    CollectionChunk(
                        items = snapshot.toObjects(
                            T::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        ),
                        isFromCache = snapshot.metadata.isFromCache,
                        hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path, auth)
                    }
                    throw error
                }
        )
    }

    // ---- Realtime streams with metadata ----

    fun observeHabits(userId: String): Flow<CollectionChunk<Habit>> =
        observeCollectionChunk(userId, "habits")

    fun observeHabitCompletions(userId: String): Flow<CollectionChunk<HabitCompletion>> =
        observeCollectionChunk(userId, "habit_completions")

    fun observeMindsetEntries(userId: String): Flow<CollectionChunk<MindsetEntry>> =
        observeCollectionChunk(userId, "mindset_entries")

    fun observeStudySessions(userId: String): Flow<CollectionChunk<StudySession>> =
        observeCollectionChunk(userId, "study_sessions")

    fun observeFitnessLogs(userId: String): Flow<CollectionChunk<FitnessLog>> =
        observeCollectionChunk(userId, "fitness_logs")

    fun observeSleepLogs(userId: String): Flow<CollectionChunk<SleepLog>> =
        observeCollectionChunk(userId, "sleep_logs")

    fun observeDeepFocusSessions(userId: String): Flow<CollectionChunk<DeepFocusSessionRecord>> =
        observeCollectionChunk(userId, "deep_focus_sessions")

    // ---- Habits ----

    suspend fun saveHabit(
        userId: String,
        habitId: String?,
        title: String,
        notes: String?,
        scheduleDays: List<Int>,
        active: Boolean = true,
    ): Result<Unit> {
        val cleanTitle = title.trim()
        val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }
        val cleanDays = scheduleDays.filter { it in 1..7 }.distinct().sorted()
        val path = "users/$userId/habits${if (habitId != null) "/$habitId" else ""}"
        return try {
            val uid = requireUid(userId)
            require(cleanTitle.length in 1..80) { "Habit name must be 1 to 80 characters." }
            require(cleanNotes == null || cleanNotes.length <= 300) { "Notes must be 300 characters or fewer." }
            require(cleanDays.isNotEmpty()) { "Select at least one scheduled day." }

            val col = userRoot(uid).collection("habits")
            if (habitId.isNullOrBlank()) {
                val payload = buildMap<String, Any> {
                    put("title", cleanTitle)
                    if (cleanNotes != null) put("notes", cleanNotes)
                    put("scheduleDays", cleanDays)
                    put("active", active)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                col.document().set(payload).await()
            } else {
                require(VALID_ID_REGEX.matches(habitId)) { "Invalid habit ID." }
                val updates = mutableMapOf<String, Any>(
                    "title" to cleanTitle,
                    "scheduleDays" to cleanDays,
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                updates["notes"] = cleanNotes ?: FieldValue.delete()
                col.document(habitId).update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (habitId == null) OperationType.CREATE else OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    /**
     * Deletes the habit and cleans up its historical completion documents in bounded batches
     * so no orphaned habit_completions records remain in Firestore.
     */
    suspend fun deleteHabit(userId: String, habitId: String): Result<Unit> {
        val path = "users/$userId/habits/$habitId"
        return try {
            val uid = requireUid(userId)
            require(VALID_ID_REGEX.matches(habitId)) { "Invalid habit ID." }
            val root = userRoot(uid)
            val completions = root.collection("habit_completions")
                .whereEqualTo("habitId", habitId)
                .get()
                .await()
            val refsToDelete = completions.documents.map { it.reference } +
                root.collection("habits").document(habitId)
            commitDeletesInBatches(refsToDelete)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun setHabitCompleted(
        userId: String,
        habitId: String,
        dateKey: String,
        completed: Boolean,
    ): Result<Unit> {
        val completionId = "${habitId}_${dateKey}"
        val path = "users/$userId/habit_completions/$completionId"
        return try {
            val uid = requireUid(userId)
            require(VALID_ID_REGEX.matches(habitId)) { "Invalid habit ID." }
            require(DATE_KEY_REGEX.matches(dateKey)) { "Invalid date key." }
            val docRef = userRoot(uid).collection("habit_completions").document(completionId)
            if (completed) {
                docRef.set(
                    mapOf(
                        "habitId" to habitId,
                        "dateKey" to dateKey,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (completed) OperationType.CREATE else OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    // ---- Mindset (transactional upsert preserves createdAt under concurrent edits) ----

    suspend fun saveMindsetEntry(
        userId: String,
        dateKey: String,
        mood: MoodOption,
        confidenceScore: Int,
        overthinkingNote: String?,
        comparisonNote: String?,
        wentWellNote: String?,
        improvementNote: String?,
        reflectionNote: String?,
    ): Result<Unit> {
        val path = "users/$userId/mindset_entries/$dateKey"
        return try {
            val uid = requireUid(userId)
            require(DATE_KEY_REGEX.matches(dateKey)) { "Invalid date key." }
            require(confidenceScore in 1..10) { "Confidence must be between 1 and 10." }

            val docRef = userRoot(uid).collection("mindset_entries").document(dateKey)
            val over = overthinkingNote?.trim()?.takeIf { it.isNotEmpty() }?.take(1500)
            val comp = comparisonNote?.trim()?.takeIf { it.isNotEmpty() }?.take(1500)
            val well = wentWellNote?.trim()?.takeIf { it.isNotEmpty() }?.take(1500)
            val impr = improvementNote?.trim()?.takeIf { it.isNotEmpty() }?.take(1500)
            val refl = reflectionNote?.trim()?.takeIf { it.isNotEmpty() }?.take(2000)

            db.runTransaction { tx ->
                val snapshot = tx.get(docRef)
                if (!snapshot.exists()) {
                    val payload = buildMap<String, Any> {
                        put("dateKey", dateKey)
                        put("mood", mood.name)
                        put("confidenceScore", confidenceScore)
                        if (over != null) put("overthinkingNote", over)
                        if (comp != null) put("comparisonNote", comp)
                        if (well != null) put("wentWellNote", well)
                        if (impr != null) put("improvementNote", impr)
                        if (refl != null) put("reflectionNote", refl)
                        put("createdAt", FieldValue.serverTimestamp())
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                    tx.set(docRef, payload)
                } else {
                    val updates = mutableMapOf<String, Any>(
                        "mood" to mood.name,
                        "confidenceScore" to confidenceScore,
                        "overthinkingNote" to (over ?: FieldValue.delete()),
                        "comparisonNote" to (comp ?: FieldValue.delete()),
                        "wentWellNote" to (well ?: FieldValue.delete()),
                        "improvementNote" to (impr ?: FieldValue.delete()),
                        "reflectionNote" to (refl ?: FieldValue.delete()),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    tx.update(docRef, updates)
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    // ---- DevOps Study Sessions ----

    suspend fun addStudySession(
        userId: String,
        dateKey: String,
        topic: String,
        durationMinutes: Int,
        notes: String?,
        lessonCompleted: Boolean,
        source: StudySource,
    ): Result<Unit> {
        val cleanTopic = topic.trim()
        val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(2000)
        val path = "users/$userId/study_sessions"
        return try {
            val uid = requireUid(userId)
            require(DATE_KEY_REGEX.matches(dateKey)) { "Invalid date key." }
            require(cleanTopic.length in 1..120) { "Topic must be 1 to 120 characters." }
            require(durationMinutes in 1..720) { "Duration must be between 1 and 720 minutes." }

            val payload = buildMap<String, Any> {
                put("dateKey", dateKey)
                put("topic", cleanTopic)
                put("durationMinutes", durationMinutes)
                if (cleanNotes != null) put("notes", cleanNotes)
                put("lessonCompleted", lessonCompleted)
                put("source", source.name)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            userRoot(uid).collection("study_sessions").document().set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteStudySession(userId: String, sessionId: String): Result<Unit> {
        val path = "users/$userId/study_sessions/$sessionId"
        return try {
            val uid = requireUid(userId)
            require(VALID_ID_REGEX.matches(sessionId)) { "Invalid session ID." }
            userRoot(uid).collection("study_sessions").document(sessionId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    // ---- Fitness ----

    suspend fun addFitnessLog(
        userId: String,
        dateKey: String,
        activityType: FitnessType,
        title: String,
        durationMinutes: Int,
        distanceKm: Double?,
        notes: String?,
    ): Result<Unit> {
        val cleanTitle = title.trim()
        val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500)
        val path = "users/$userId/fitness_logs"
        return try {
            val uid = requireUid(userId)
            require(DATE_KEY_REGEX.matches(dateKey)) { "Invalid date key." }
            require(cleanTitle.length in 1..80) { "Activity title must be 1 to 80 characters." }
            require(durationMinutes in 1..480) { "Duration must be between 1 and 480 minutes." }
            require(distanceKm == null || distanceKm in 0.0..200.0) { "Distance must be between 0 and 200 km." }

            val payload = buildMap<String, Any> {
                put("dateKey", dateKey)
                put("activityType", activityType.name)
                put("title", cleanTitle)
                put("durationMinutes", durationMinutes)
                if (distanceKm != null) put("distanceKm", distanceKm)
                if (cleanNotes != null) put("notes", cleanNotes)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            userRoot(uid).collection("fitness_logs").document().set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteFitnessLog(userId: String, logId: String): Result<Unit> {
        val path = "users/$userId/fitness_logs/$logId"
        return try {
            val uid = requireUid(userId)
            require(VALID_ID_REGEX.matches(logId)) { "Invalid activity ID." }
            userRoot(uid).collection("fitness_logs").document(logId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    // ---- Sleep (transactional upsert preserves createdAt under concurrent edits) ----

    suspend fun saveSleepLog(
        userId: String,
        dateKey: String,
        bedtimeHour: Int,
        bedtimeMinute: Int,
        wakeHour: Int,
        wakeMinute: Int,
        durationMinutes: Int,
        notes: String?,
    ): Result<Unit> {
        val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500)
        val path = "users/$userId/sleep_logs/$dateKey"
        return try {
            val uid = requireUid(userId)
            require(DATE_KEY_REGEX.matches(dateKey)) { "Invalid date key." }
            require(bedtimeHour in 0..23 && bedtimeMinute in 0..59) { "Invalid bedtime." }
            require(wakeHour in 0..23 && wakeMinute in 0..59) { "Invalid wake time." }
            require(durationMinutes in 1..1200) { "Sleep duration must be between 1 and 1200 minutes." }

            val docRef = userRoot(uid).collection("sleep_logs").document(dateKey)
            db.runTransaction { tx ->
                val snapshot = tx.get(docRef)
                if (!snapshot.exists()) {
                    val payload = buildMap<String, Any> {
                        put("dateKey", dateKey)
                        put("bedtimeHour", bedtimeHour)
                        put("bedtimeMinute", bedtimeMinute)
                        put("wakeHour", wakeHour)
                        put("wakeMinute", wakeMinute)
                        put("durationMinutes", durationMinutes)
                        if (cleanNotes != null) put("notes", cleanNotes)
                        put("createdAt", FieldValue.serverTimestamp())
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                    tx.set(docRef, payload)
                } else {
                    val updates = mutableMapOf<String, Any>(
                        "bedtimeHour" to bedtimeHour,
                        "bedtimeMinute" to bedtimeMinute,
                        "wakeHour" to wakeHour,
                        "wakeMinute" to wakeMinute,
                        "durationMinutes" to durationMinutes,
                        "notes" to (cleanNotes ?: FieldValue.delete()),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    tx.update(docRef, updates)
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteSleepLog(userId: String, dateKey: String): Result<Unit> {
        val path = "users/$userId/sleep_logs/$dateKey"
        return try {
            val uid = requireUid(userId)
            require(DATE_KEY_REGEX.matches(dateKey)) { "Invalid date key." }
            userRoot(uid).collection("sleep_logs").document(dateKey).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    // ---- Deep Focus Sessions (idempotent by sessionId, immutable once saved) ----

    suspend fun saveDeepFocusSession(
        userId: String,
        record: PendingDeepFocusSyncRecord,
    ): Result<Unit> {
        val path = "users/$userId/deep_focus_sessions/${record.sessionId}"
        return try {
            val uid = requireUid(userId)
            require(VALID_ID_REGEX.matches(record.sessionId)) { "Invalid session ID." }
            require(DATE_KEY_REGEX.matches(record.dateKey)) { "Invalid date key." }
            val safeDuration = record.durationMinutes.coerceIn(1, 720)
            val safeTarget = record.targetDurationMinutes.coerceIn(1, 720)
            val safePkgs = record.selectedPackages.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(200)
            val safeStatus = when (record.status) {
                DeepFocusStatus.COMPLETED.name,
                DeepFocusStatus.INTERRUPTED.name,
                DeepFocusStatus.CANCELLED.name,
                -> record.status
                else -> DeepFocusStatus.COMPLETED.name
            }
            val startMs = record.startWallMs.coerceAtLeast(1L)
            val endMs = record.endWallMs.coerceAtLeast(startMs)

            val docRef = userRoot(uid).collection("deep_focus_sessions").document(record.sessionId)
            // Immutable create-if-absent prevents duplicate session writes across offline retries
            val existing = docRef.get().await()
            if (existing.exists()) {
                return Result.success(Unit)
            }
            val payload = mapOf(
                "sessionId" to record.sessionId,
                "userId" to uid,
                "dateKey" to record.dateKey,
                "startTimestamp" to Timestamp(Date(startMs)),
                "endTimestamp" to Timestamp(Date(endMs)),
                "durationMinutes" to safeDuration,
                "targetDurationMinutes" to safeTarget,
                "selectedAppCount" to safePkgs.size,
                "selectedPackages" to safePkgs,
                "status" to safeStatus,
                "callsOnlyEnabled" to record.callsOnlyEnabled,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteDeepFocusSession(userId: String, sessionId: String): Result<Unit> {
        val path = "users/$userId/deep_focus_sessions/$sessionId"
        return try {
            val uid = requireUid(userId)
            require(VALID_ID_REGEX.matches(sessionId)) { "Invalid session ID." }
            userRoot(uid).collection("deep_focus_sessions").document(sessionId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    // ---- Privacy: Export & Recursive Account Deletion ----

    suspend fun exportAllUserDataJson(userId: String): Result<String> {
        val path = "users/$userId"
        return try {
            val uid = requireUid(userId)
            val root = userRoot(uid)
            val exportObj = JSONObject()
            exportObj.put("exportedAtEpochMs", System.currentTimeMillis())

            val profileSnap = root.get().await()
            if (profileSnap.exists()) {
                exportObj.put("profile", docSnapshotToJson(profileSnap))
            }
            for (name in USER_SUBCOLLECTIONS) {
                val snap = root.collection(name).get().await()
                val arr = JSONArray()
                snap.documents.forEach { doc -> arr.put(docSnapshotToJson(doc)) }
                exportObj.put(name, arr)
            }
            Result.success(exportObj.toString(2))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path, auth)
            Result.failure(e)
        }
    }

    /**
     * Deletes every document inside all 6 user subcollections in safe bounded batches,
     * then deletes the parent users/{uid} document. Must only be called after explicit
     * confirmation and recent Google re-authentication.
     */
    suspend fun deleteAllUserData(userId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUid(userId)
            val root = userRoot(uid)
            for (name in USER_SUBCOLLECTIONS) {
                val snap = root.collection(name).get().await()
                commitDeletesInBatches(snap.documents.map { it.reference })
            }
            root.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    private suspend fun commitDeletesInBatches(refs: List<DocumentReference>) {
        refs.chunked(MAX_BATCH_OPS).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { batch.delete(it) }
            batch.commit().await()
        }
    }

    private fun docSnapshotToJson(doc: DocumentSnapshot): JSONObject {
        val obj = JSONObject()
        obj.put("_id", doc.id)
        doc.data.orEmpty().forEach { (key, value) ->
            obj.put(key, toJsonValue(value))
        }
        return obj
    }

    private fun toJsonValue(value: Any?): Any = when (value) {
        null -> JSONObject.NULL
        is Timestamp -> value.toDate().time
        is List<*> -> JSONArray(value.map { toJsonValue(it) })
        is Map<*, *> -> JSONObject().apply {
            value.forEach { (k, v) -> if (k is String) put(k, toJsonValue(v)) }
        }
        else -> value
    }

    private companion object {
        val DATE_KEY_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{1,128}$")
        const val MAX_BATCH_OPS = 400
        val USER_SUBCOLLECTIONS = listOf(
            "habits",
            "habit_completions",
            "mindset_entries",
            "study_sessions",
            "fitness_logs",
            "sleep_logs",
            "deep_focus_sessions",
        )
    }
}
