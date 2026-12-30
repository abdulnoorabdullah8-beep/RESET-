package com.example.data.model

/**
 * High-level error classification for Firestore operations so the UI never
 * disguises a failed request as an empty account.
 */
enum class SyncFailureKind {
    NETWORK_OFFLINE,
    PERMISSION_DENIED,
    AUTH_EXPIRED,
    UNKNOWN,
}

sealed interface SyncState<out T> {
    data object Loading : SyncState<Nothing>
    data object Empty : SyncState<Nothing>
    data class Loaded<T>(
        val data: T,
        val isFromCache: Boolean = false,
        val hasPendingWrites: Boolean = false,
    ) : SyncState<T>
    data class Error<T>(
        val kind: SyncFailureKind,
        val message: String,
        val cachedData: T? = null,
    ) : SyncState<T>
}

data class CollectionState<T>(
    val items: List<T> = emptyList(),
    val isLoading: Boolean = true,
    val isFromCache: Boolean = false,
    val hasPendingWrites: Boolean = false,
    val errorKind: SyncFailureKind? = null,
    val errorMessage: String? = null,
) {
    val isEmptyLoaded: Boolean
        get() = !isLoading && errorKind == null && items.isEmpty()
}

data class TrackerSyncBanner(
    val isLoading: Boolean = false,
    val isOfflineCache: Boolean = false,
    val hasPendingWrites: Boolean = false,
    val errorKind: SyncFailureKind? = null,
    val errorMessage: String? = null,
)
