package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.DownloadRecord
import com.example.data.model.FavoriteWallpaper
import com.example.data.model.ThemeMode
import com.example.data.model.UserProfile
import com.example.data.model.UserTier
import com.example.data.model.Wallpaper
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class UserDataRepository(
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

    private fun sanitizeDocId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        return cleaned.ifBlank { "wp_${System.currentTimeMillis()}" }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val docRef = db.collection("users").document(userId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    fun observeFavorites(userId: String): Flow<List<FavoriteWallpaper>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val colRef = db.collection("users").document(userId).collection("favorites")
        emitAll(
            colRef
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FavoriteWallpaper::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, colRef.path)
                    }
                    throw error
                }
        )
    }

    fun observeDownloads(userId: String): Flow<List<DownloadRecord>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val colRef = db.collection("users").document(userId).collection("downloads")
        emitAll(
            colRef
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DownloadRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, colRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(user: FirebaseUser, initialThemeMode: ThemeMode): Result<Unit> {
        val docPath = "users/${user.uid}"
        return try {
            val uid = requireUserId()
            check(uid == user.uid) { "Authenticated user mismatch" }
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            val safeName = (user.displayName ?: "Wallify Explorer").trim().take(80).ifBlank { "Wallify Explorer" }
            val safeEmail = (user.email ?: "").trim().take(160)
            val safePhoto = user.photoUrl?.toString()?.take(500)?.takeIf { it.isNotBlank() }

            if (!snapshot.exists()) {
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", safeName)
                    put("email", safeEmail)
                    if (safePhoto != null) put("photoUrl", safePhoto)
                    put("tier", UserTier.FREE.name)
                    put("themeMode", initialThemeMode.name)
                    put("dailyDownloadsCount", 0L)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
            } else {
                val updatePayload = buildMap<String, Any> {
                    put("displayName", safeName)
                    put("email", safeEmail)
                    if (safePhoto != null) put("photoUrl", safePhoto)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateTier(userId: String, tier: UserTier): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user tier update" }
            db.collection("users").document(uid).update(
                mapOf(
                    "tier" to tier.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateThemeMode(userId: String, mode: ThemeMode): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user theme update" }
            db.collection("users").document(uid).update(
                mapOf(
                    "themeMode" to mode.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleFavorite(
        userId: String,
        wallpaper: Wallpaper,
        currentlyFavorite: Boolean,
    ): Result<Boolean> {
        val docId = sanitizeDocId(wallpaper.id)
        val docPath = "users/$userId/favorites/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user favorite write" }
            val docRef = db.collection("users").document(uid).collection("favorites").document(docId)
            if (currentlyFavorite) {
                docRef.delete().await()
                Result.success(false)
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "wallpaperId" to wallpaper.id.take(128),
                    "title" to wallpaper.title.trim().take(140).ifBlank { "Untitled Wallpaper" },
                    "category" to wallpaper.category.trim().take(60).ifBlank { "Featured" },
                    "thumbnailUrl" to wallpaper.thumbnailUrl.take(600),
                    "fullUrl" to wallpaper.fullUrl.take(600),
                    "resolution" to wallpaper.resolution.take(40).ifBlank { "1080 × 1920" },
                    "creator" to wallpaper.creator.take(100).ifBlank { "Wallify Artist" },
                    "premium" to wallpaper.premium,
                    "amoled" to wallpaper.amoled,
                    "viewsCount" to wallpaper.viewsCount.coerceIn(0L, 1_000_000_000L),
                    "likesCount" to wallpaper.likesCount.coerceIn(0L, 1_000_000_000L),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (currentlyFavorite) OperationType.DELETE else OperationType.CREATE,
                docPath,
            )
            Result.failure(e)
        }
    }

    suspend fun removeFavorite(userId: String, favoriteDocId: String): Result<Unit> {
        val docId = sanitizeDocId(favoriteDocId)
        val docPath = "users/$userId/favorites/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user favorite delete" }
            db.collection("users").document(uid).collection("favorites").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordDownload(userId: String, wallpaper: Wallpaper): Result<Unit> {
        val docId = sanitizeDocId("${wallpaper.id}_${System.currentTimeMillis() / 1000}")
        val docPath = "users/$userId/downloads/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user download write" }
            val userRef = db.collection("users").document(uid)
            val downloadRef = userRef.collection("downloads").document(docId)
            val payload = mapOf(
                "userId" to uid,
                "wallpaperId" to wallpaper.id.take(128),
                "title" to wallpaper.title.trim().take(140).ifBlank { "Untitled Wallpaper" },
                "category" to wallpaper.category.trim().take(60).ifBlank { "Featured" },
                "thumbnailUrl" to wallpaper.thumbnailUrl.take(600),
                "fullUrl" to wallpaper.fullUrl.take(600),
                "resolution" to wallpaper.resolution.take(40).ifBlank { "1080 × 1920" },
                "creator" to wallpaper.creator.take(100).ifBlank { "Wallify Artist" },
                "premium" to wallpaper.premium,
                "amoled" to wallpaper.amoled,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            db.runBatch { batch ->
                batch.set(downloadRef, payload)
                batch.update(
                    userRef,
                    mapOf(
                        "dailyDownloadsCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeDownloadRecord(userId: String, downloadId: String): Result<Unit> {
        val docId = sanitizeDocId(downloadId)
        val docPath = "users/$userId/downloads/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user download delete" }
            db.collection("users").document(uid).collection("downloads").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
