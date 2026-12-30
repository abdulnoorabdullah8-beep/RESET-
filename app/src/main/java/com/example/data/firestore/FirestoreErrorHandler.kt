package com.example.data.firestore

import android.util.Log
import com.example.BuildConfig
import com.example.data.model.SyncFailureKind
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun classifySyncFailure(exception: Throwable): SyncFailureKind {
    val causes = generateSequence(exception) { it.cause }
    val firestoreError = causes.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
    return when (firestoreError?.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> SyncFailureKind.PERMISSION_DENIED
        FirebaseFirestoreException.Code.UNAUTHENTICATED -> SyncFailureKind.AUTH_EXPIRED
        FirebaseFirestoreException.Code.UNAVAILABLE,
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> SyncFailureKind.NETWORK_OFFLINE
        else -> if (exception is IllegalStateException &&
            exception.message?.contains("sign in", ignoreCase = true) == true
        ) {
            SyncFailureKind.AUTH_EXPIRED
        } else {
            SyncFailureKind.UNKNOWN
        }
    }
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
    auth: FirebaseAuth? = runCatching { FirebaseAuth.getInstance() }.getOrNull(),
): String {
    val causes = generateSequence(exception) { it.cause }
    val firestoreError = causes.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
    val rootError = firestoreError
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    // Redact PII (email, full UID, provider metadata) in release builds.
    val errorInfoJson = if (BuildConfig.DEBUG) {
        val currentUser = auth?.currentUser
        val providerInfoList = currentUser?.providerData?.map { provider ->
            JSONObject().apply {
                put("providerId", provider.providerId)
            }
        } ?: emptyList()

        val authInfoJson = JSONObject().apply {
            put("userId", currentUser?.uid)
            put("emailVerified", currentUser?.isEmailVerified)
            put("providerInfo", JSONArray(providerInfoList))
        }

        JSONObject().apply {
            put("error", rootError.message ?: rootError.javaClass.simpleName)
            put("operationType", operationType.value)
            put("path", path)
            put("authInfo", authInfoJson)
        }
    } else {
        JSONObject().apply {
            put("errorCode", firestoreError?.code?.name ?: rootError.javaClass.simpleName)
            put("operationType", operationType.value)
        }
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}
