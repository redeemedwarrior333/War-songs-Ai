package com.example.data

import android.content.Context
import com.example.R
import com.example.audio.SocialPlatform
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.AnalyticsEvent
import com.example.model.BattleTrack
import com.example.model.ExportFormat
import com.example.model.ExportJob
import com.example.model.ExportStatus
import com.example.model.ListeningHistoryEntry
import com.example.model.OWNER_EMAIL
import com.example.model.SubscriptionTier
import com.example.model.UserProfile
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

class WarriorRepository(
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

  fun isOwnerUser(user: FirebaseUser? = auth.currentUser): Boolean {
    return user != null &&
      user.isEmailVerified &&
      user.email?.equals(OWNER_EMAIL, ignoreCase = true) == true
  }

  suspend fun ensureUserProfile(user: FirebaseUser): Result<UserProfile> {
    val uid = user.uid
    val path = "users/$uid"
    return try {
      val docRef = db.collection("users").document(uid)
      val snap = docRef.get().await()
      if (snap.exists()) {
        val profile =
          snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: UserProfile(userId = uid)
        // Ensure Owner is always upgraded to OWNER_FREE if verified owner email signs in
        if (isOwnerUser(user) && profile.subscriptionTier != SubscriptionTier.OWNER_FREE.name) {
          docRef.update(
            mapOf(
              "subscriptionTier" to SubscriptionTier.OWNER_FREE.name,
              "subscriptionStatus" to "ACTIVE",
              "monthlyExportsLimit" to SubscriptionTier.OWNER_FREE.monthlyExportLimit,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          ).await()
          return Result.success(
            profile.copy(
              subscriptionTier = SubscriptionTier.OWNER_FREE.name,
              monthlyExportsLimit = SubscriptionTier.OWNER_FREE.monthlyExportLimit,
            )
          )
        }
        Result.success(profile)
      } else {
        val owner = isOwnerUser(user)
        val tier = if (owner) SubscriptionTier.OWNER_FREE else SubscriptionTier.SQUIRE_FREE
        val displayName =
          user.displayName?.take(80)?.ifBlank { "Redeemed Warrior" } ?: "Redeemed Warrior"
        val payload =
          mapOf(
            "userId" to uid,
            "displayName" to displayName,
            "email" to (user.email ?: "").take(160),
            "subscriptionTier" to tier.name,
            "subscriptionStatus" to "ACTIVE",
            "monthlyExportsLimit" to tier.monthlyExportLimit,
            "exportsUsed" to 0L,
            "preferredGenre" to "Orchestral War Drums",
            "preferredBpm" to 136L,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ).filterValues { it != null }
        docRef.set(payload).await()
        Result.success(
          UserProfile(
            id = uid,
            userId = uid,
            displayName = displayName,
            email = user.email ?: "",
            subscriptionTier = tier.name,
            subscriptionStatus = "ACTIVE",
            monthlyExportsLimit = tier.monthlyExportLimit,
            exportsUsed = 0L,
          )
        )
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
    val path = "users/$userId"
    emitAll(
      db.collection("users").document(userId)
        .snapshots()
        .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        .catch { error ->
          logStreamErrorIfAuthenticated(error, userId, OperationType.GET, path)
          throw error
        }
    )
  }

  fun observeMyTracks(userId: String): Flow<List<BattleTrack>> = flow {
    val path = "tracks"
    emitAll(
      db.collection("tracks")
        .whereEqualTo("userId", userId)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(BattleTrack::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
        }
        .catch { error ->
          logStreamErrorIfAuthenticated(error, userId, OperationType.LIST, path)
          throw error
        }
    )
  }

  fun observePublicTracks(userId: String): Flow<List<BattleTrack>> = flow {
    val path = "tracks"
    emitAll(
      db.collection("tracks")
        .whereEqualTo("visibility", "PUBLIC")
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(BattleTrack::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
        }
        .catch { error ->
          logStreamErrorIfAuthenticated(error, userId, OperationType.LIST, path)
          throw error
        }
    )
  }

  fun observeAllTracksAsOwner(userId: String): Flow<List<BattleTrack>> = flow {
    val path = "tracks"
    emitAll(
      db.collection("tracks")
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(BattleTrack::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
        }
        .catch { error ->
          logStreamErrorIfAuthenticated(error, userId, OperationType.LIST, path)
          throw error
        }
    )
  }

  fun observeExportJobs(userId: String, asOwner: Boolean): Flow<List<ExportJob>> = flow {
    val path = "export_jobs"
    val query: Query =
      if (asOwner) db.collection("export_jobs")
      else db.collection("export_jobs").whereEqualTo("userId", userId)
    emitAll(
      query.snapshots()
        .map { snapshot ->
          snapshot.toObjects(ExportJob::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
        }
        .catch { error ->
          logStreamErrorIfAuthenticated(error, userId, OperationType.LIST, path)
          throw error
        }
    )
  }

  fun observeAllUsersAsOwner(userId: String): Flow<List<UserProfile>> = flow {
    val path = "users"
    emitAll(
      db.collection("users")
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
        }
        .catch { error ->
          logStreamErrorIfAuthenticated(error, userId, OperationType.LIST, path)
          throw error
        }
    )
  }

  fun observeAnalyticsEvents(userId: String, asOwner: Boolean): Flow<List<AnalyticsEvent>> = flow {
    val path = "analytics_events"
    val query: Query =
      if (asOwner) db.collection("analytics_events")
      else db.collection("analytics_events").whereEqualTo("userId", userId)
    emitAll(
      query.snapshots()
        .map { snapshot ->
          snapshot.toObjects(AnalyticsEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
        }
        .catch { error ->
          logStreamErrorIfAuthenticated(error, userId, OperationType.LIST, path)
          throw error
        }
    )
  }

  fun observeListeningHistory(userId: String): Flow<List<ListeningHistoryEntry>> = flow {
    val path = "users/$userId/listening_history"
    emitAll(
      db.collection("users").document(userId).collection("listening_history")
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            ListeningHistoryEntry::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          ).sortedByDescending { it.playedAt?.seconds ?: Long.MAX_VALUE }
        }
        .catch { error ->
          logStreamErrorIfAuthenticated(error, userId, OperationType.LIST, path)
          throw error
        }
    )
  }

  suspend fun saveComposedTrack(track: BattleTrack): Result<BattleTrack> {
    var docPath = "tracks"
    return try {
      val uid = requireUserId()
      val docRef = db.collection("tracks").document()
      docPath = docRef.path
      docRef.set(track.toCreateMap(uid)).await()

      // Log AI composition analytics event
      val evtRef = db.collection("analytics_events").document()
      evtRef.set(
        mapOf(
          "userId" to uid,
          "trackId" to docRef.id,
          "trackTitle" to track.title.take(100),
          "genre" to track.genre.take(50),
          "eventType" to "AI_COMPOSE",
          "platform" to track.neuralAlgorithm.take(40),
          "createdAt" to FieldValue.serverTimestamp(),
        )
      ).await()

      Result.success(track.copy(id = docRef.id, userId = uid))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun recordTrackPlay(track: BattleTrack): Result<Unit> {
    if (track.id.isBlank()) return Result.success(Unit)
    val trackPath = "tracks/${track.id}"
    return try {
      val uid = requireUserId()
      db.collection("tracks").document(track.id)
        .update(
          mapOf(
            "playCount" to FieldValue.increment(1L),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()

      // Record listening history for Personalized Recommendation Engine
      db.collection("users").document(uid).collection("listening_history").document()
        .set(
          mapOf(
            "trackId" to track.id,
            "trackTitle" to track.title.take(100).ifBlank { "Battle Track" },
            "genre" to track.genre.take(50).ifBlank { "Orchestral War Drums" },
            "musicalKey" to track.musicalKey.take(30).ifBlank { "D Minor" },
            "bpm" to track.bpm.coerceIn(50L, 220L),
            "intensity" to ((track.brassIntensity + track.subBassWeight) / 2.0).coerceIn(0.0, 1.0),
            "playedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()

      // Update user's learned preferences
      db.collection("users").document(uid)
        .update(
          mapOf(
            "preferredGenre" to track.genre.take(60),
            "preferredBpm" to track.bpm.coerceIn(50L, 220L),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()

      // Record engagement event
      db.collection("analytics_events").document()
        .set(
          mapOf(
            "userId" to uid,
            "trackId" to track.id,
            "trackTitle" to track.title.take(100),
            "genre" to track.genre.take(50),
            "eventType" to "PLAY",
            "platform" to "Studio Player",
            "createdAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()

      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, trackPath)
      Result.failure(e)
    }
  }

  suspend fun recordSocialShare(track: BattleTrack, platform: SocialPlatform): Result<Unit> {
    if (track.id.isBlank()) return Result.success(Unit)
    val trackPath = "tracks/${track.id}"
    return try {
      val uid = requireUserId()
      val updates =
        mutableMapOf<String, Any>(
          "shareCount" to FieldValue.increment(1L),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      when (platform) {
        SocialPlatform.YOUTUBE -> updates["youtubeShares"] = FieldValue.increment(1L)
        SocialPlatform.SPOTIFY -> updates["spotifyShares"] = FieldValue.increment(1L)
        SocialPlatform.INSTAGRAM, SocialPlatform.GENERAL -> Unit
      }
      db.collection("tracks").document(track.id).update(updates).await()

      val eventType =
        when (platform) {
          SocialPlatform.YOUTUBE -> "SHARE_YOUTUBE"
          SocialPlatform.SPOTIFY -> "SHARE_SPOTIFY"
          else -> "SHARE_SOCIAL"
        }
      db.collection("analytics_events").document()
        .set(
          mapOf(
            "userId" to uid,
            "trackId" to track.id,
            "trackTitle" to track.title.take(100),
            "genre" to track.genre.take(50),
            "eventType" to eventType,
            "platform" to platform.label.take(40),
            "createdAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()

      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, trackPath)
      Result.failure(e)
    }
  }

  suspend fun createExportJob(
    track: BattleTrack,
    format: ExportFormat,
    fileSizeKb: Long,
    profile: UserProfile?,
  ): Result<String> {
    var path = "export_jobs"
    return try {
      val user = auth.currentUser ?: error("User must be signed in.")
      val uid = user.uid
      val owner = isOwnerUser(user)
      if (!owner && profile != null && profile.exportsUsed >= profile.monthlyExportsLimit) {
        return Result.failure(
          IllegalStateException(
            "Monthly export limit reached (${profile.monthlyExportsLimit} exports on ${profile.tierEnum().label}). Contact the studio owner to upgrade."
          )
        )
      }

      val jobRef = db.collection("export_jobs").document()
      path = jobRef.path
      val status =
        if (owner || format == ExportFormat.WAV_16_44) ExportStatus.COMPLETED.name
        else ExportStatus.PENDING.name
      jobRef.set(
        mapOf(
          "userId" to uid,
          "userEmail" to (user.email ?: "").take(160),
          "trackId" to track.id,
          "trackTitle" to track.title.take(100),
          "format" to format.name,
          "status" to status,
          "ownerComplimentary" to owner,
          "fileSizeKb" to fileSizeKb.coerceIn(0L, 500000L),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()

      db.collection("tracks").document(track.id)
        .update(
          mapOf(
            "exportCount" to FieldValue.increment(1L),
            "exportStatus" to "EXPORTED",
            "audioFormat" to format.label.take(50),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()

      db.collection("users").document(uid)
        .update(
          mapOf(
            "exportsUsed" to FieldValue.increment(1L),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()

      db.collection("analytics_events").document()
        .set(
          mapOf(
            "userId" to uid,
            "trackId" to track.id,
            "trackTitle" to track.title.take(100),
            "genre" to track.genre.take(50),
            "eventType" to "EXPORT_WAV",
            "platform" to format.label.take(40),
            "createdAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()

      Result.success(jobRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateExportJobStatus(jobId: String, status: ExportStatus): Result<Unit> {
    val path = "export_jobs/$jobId"
    return try {
      requireUserId()
      require(jobId.isNotBlank()) { "Job ID cannot be blank" }
      db.collection("export_jobs").document(jobId)
        .update(
          mapOf(
            "status" to status.name,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateUserSubscriptionTier(
    targetUserId: String,
    tier: SubscriptionTier,
    status: String = "ACTIVE",
  ): Result<Unit> {
    val path = "users/$targetUserId"
    return try {
      requireUserId()
      require(targetUserId.isNotBlank()) { "Target user ID cannot be blank" }
      db.collection("users").document(targetUserId)
        .update(
          mapOf(
            "subscriptionTier" to tier.name,
            "subscriptionStatus" to status,
            "monthlyExportsLimit" to tier.monthlyExportLimit,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun toggleTrackVisibility(track: BattleTrack): Result<Unit> {
    val path = "tracks/${track.id}"
    return try {
      requireUserId()
      val nextVisibility = if (track.visibility == "PUBLIC") "PRIVATE" else "PUBLIC"
      db.collection("tracks").document(track.id)
        .update(
          mapOf(
            "visibility" to nextVisibility,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteTrack(trackId: String): Result<Unit> {
    val path = "tracks/$trackId"
    return try {
      requireUserId()
      db.collection("tracks").document(trackId).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  private fun logStreamErrorIfAuthenticated(
    error: Throwable,
    expectedUid: String,
    operationType: OperationType,
    path: String,
  ) {
    val firestoreError =
      generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    if (firestoreError == null && error is CancellationException) return
    val toLog = firestoreError ?: (error as? Exception)
    if (toLog != null && auth.currentUser?.uid == expectedUid) {
      handleFirestoreError(toLog, operationType, path)
    }
  }
}
