package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val OWNER_EMAIL = "godsredeemedwarrior@gmail.com"

enum class SubscriptionTier(
  val label: String,
  val priceDisplay: String,
  val monthlyExportLimit: Long,
  val audioQualityLabel: String,
  val perks: String,
) {
  SQUIRE_FREE(
    label = "Squire Free",
    priceDisplay = "$0 / mo",
    monthlyExportLimit = 5L,
    audioQualityLabel = "WAV 44.1kHz 16-bit",
    perks = "5 monthly WAV exports • Cloud Vault sync • Social sharing",
  ),
  VANGUARD_PRO(
    label = "Vanguard Pro",
    priceDisplay = "$14 / mo",
    monthlyExportLimit = 50L,
    audioQualityLabel = "WAV 48kHz 24-bit Master",
    perks = "50 monthly HD exports • Priority queue • Full neural telemetry",
  ),
  WARLORD_STUDIO(
    label = "Warlord Studio",
    priceDisplay = "$39 / mo",
    monthlyExportLimit = 500L,
    audioQualityLabel = "WAV + Multi-Track Stems",
    perks = "500 monthly stem exports • Commercial broadcast license",
  ),
  OWNER_FREE(
    label = "Owner Unlimited",
    priceDisplay = "ALWAYS FREE ($0.00)",
    monthlyExportLimit = 999999L,
    audioQualityLabel = "Master Lossless + Full Stems",
    perks = "Unlimited exports • Full tier & export governance • Forever free",
  );

  companion object {
    fun fromRaw(raw: String?): SubscriptionTier =
      entries.firstOrNull { it.name == raw } ?: SQUIRE_FREE
  }
}

enum class ExportFormat(val label: String, val extension: String) {
  WAV_16_44("WAV 44.1kHz / 16-bit", "wav"),
  WAV_24_48("WAV 48kHz / 24-bit Master", "wav"),
  STEMS_PACK("Battle Stems WAV Pack", "wav");

  companion object {
    fun fromRaw(raw: String?): ExportFormat =
      entries.firstOrNull { it.name == raw } ?: WAV_16_44
  }
}

enum class ExportStatus(val label: String) {
  PENDING("Pending Review"),
  PROCESSING("Mastering"),
  COMPLETED("Completed"),
  ARCHIVED("Archived");

  companion object {
    fun fromRaw(raw: String?): ExportStatus =
      entries.firstOrNull { it.name == raw } ?: PENDING
  }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val displayName: String = "Redeemed Warrior",
  val email: String = "",
  val subscriptionTier: String = SubscriptionTier.SQUIRE_FREE.name,
  val subscriptionStatus: String = "ACTIVE",
  val monthlyExportsLimit: Long = 5L,
  val exportsUsed: Long = 0L,
  val preferredGenre: String = "Orchestral War Drums",
  val preferredBpm: Long = 136L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun tierEnum(): SubscriptionTier = SubscriptionTier.fromRaw(subscriptionTier)
}

@Keep
@IgnoreExtraProperties
data class BattleTrack(
  @DocumentId val id: String = "",
  val userId: String = "",
  val authorName: String = "",
  val title: String = "",
  val subtitle: String = "",
  val warCryTagline: String = "",
  val genre: String = "Orchestral War Drums",
  val neuralAlgorithm: String = "Transformer-Harmony v4",
  val musicalKey: String = "D Minor",
  val bpm: Long = 136L,
  val durationSeconds: Long = 24L,
  val rootMidiNote: Long = 38L,
  val brassIntensity: Double = 0.85,
  val choirPadDepth: Double = 0.70,
  val subBassWeight: Double = 0.90,
  val distortionDrive: Double = 0.30,
  val scaleIntervals: List<Long> = listOf(0, 2, 3, 5, 7, 8, 10),
  val chordProgression: List<Long> = listOf(0, 5, 3, 4),
  val drumKickPattern: List<Long> = listOf(100, 0, 40, 0, 95, 0, 50, 0, 100, 0, 40, 0, 95, 60, 80, 0),
  val drumSnarePattern: List<Long> = listOf(0, 0, 0, 0, 100, 0, 0, 30, 0, 0, 0, 0, 100, 0, 50, 70),
  val drumHatPattern: List<Long> = listOf(70, 50, 80, 50, 70, 50, 85, 50, 70, 50, 80, 50, 70, 60, 90, 60),
  val melodyNotes: List<Long> = listOf(0, -1, 2, 4, 7, -1, 5, 4, 3, -1, 2, 0, 4, 5, 7, -1),
  val arpNotes: List<Long> = listOf(0, 2, 4, 7, 0, 2, 4, 7, 5, 7, 9, 12, 4, 6, 7, 11),
  val neuralSummary: String = "",
  val lyrics: String = "",
  val styleTags: String = "",
  val instrumentalOnly: Boolean = false,
  val coverArtKey: String = "obsidian",
  val audioFormat: String = "WAV 44.1kHz 16-bit",
  val visibility: String = "PUBLIC",
  val exportStatus: String = "READY",
  val playCount: Long = 0L,
  val shareCount: Long = 0L,
  val exportCount: Long = 0L,
  val youtubeShares: Long = 0L,
  val spotifyShares: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun toCreateMap(uid: String): Map<String, Any> =
    mapOf(
      "userId" to uid,
      "authorName" to authorName.take(80).ifBlank { "Warrior Composer" },
      "title" to title.take(100).ifBlank { "Untitled Battle Hymn" },
      "subtitle" to subtitle.take(160),
      "warCryTagline" to warCryTagline.take(200),
      "genre" to genre.take(50).ifBlank { "Orchestral War Drums" },
      "neuralAlgorithm" to neuralAlgorithm.take(60).ifBlank { "Transformer-Harmony v4" },
      "musicalKey" to musicalKey.take(30).ifBlank { "D Minor" },
      "bpm" to bpm.coerceIn(50L, 220L),
      "durationSeconds" to durationSeconds.coerceIn(8L, 180L),
      "rootMidiNote" to rootMidiNote.coerceIn(24L, 72L),
      "brassIntensity" to brassIntensity.coerceIn(0.0, 1.0),
      "choirPadDepth" to choirPadDepth.coerceIn(0.0, 1.0),
      "subBassWeight" to subBassWeight.coerceIn(0.0, 1.0),
      "distortionDrive" to distortionDrive.coerceIn(0.0, 1.0),
      "scaleIntervals" to scaleIntervals.take(12).ifEmpty { listOf(0L, 2L, 3L, 5L, 7L, 8L, 10L) },
      "chordProgression" to chordProgression.take(16).ifEmpty { listOf(0L, 5L, 3L, 4L) },
      "drumKickPattern" to normalizePattern16(drumKickPattern),
      "drumSnarePattern" to normalizePattern16(drumSnarePattern),
      "drumHatPattern" to normalizePattern16(drumHatPattern),
      "melodyNotes" to normalizePattern16(melodyNotes),
      "arpNotes" to normalizePattern16(arpNotes),
      "neuralSummary" to neuralSummary.take(600),
      "lyrics" to lyrics.take(1500),
      "styleTags" to styleTags.take(200),
      "instrumentalOnly" to instrumentalOnly,
      "coverArtKey" to if (coverArtKey in listOf("obsidian", "valkyrie", "forge")) coverArtKey else "obsidian",
      "audioFormat" to audioFormat.take(50).ifBlank { "WAV 44.1kHz 16-bit" },
      "visibility" to if (visibility in listOf("PUBLIC", "PRIVATE")) visibility else "PUBLIC",
      "exportStatus" to if (exportStatus in listOf("READY", "CLOUD_ARCHIVED", "EXPORTED")) exportStatus else "READY",
      "playCount" to 0L,
      "shareCount" to 0L,
      "exportCount" to 0L,
      "youtubeShares" to 0L,
      "spotifyShares" to 0L,
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp(),
    )

  companion object {
    fun normalizePattern16(list: List<Long>): List<Long> {
      if (list.size == 16) return list
      val padded = MutableList(16) { idx -> list.getOrElse(idx) { 0L } }
      return padded
    }
  }
}

@Keep
@IgnoreExtraProperties
data class ExportJob(
  @DocumentId val id: String = "",
  val userId: String = "",
  val userEmail: String = "",
  val trackId: String = "",
  val trackTitle: String = "",
  val format: String = ExportFormat.WAV_16_44.name,
  val status: String = ExportStatus.COMPLETED.name,
  val ownerComplimentary: Boolean = false,
  val fileSizeKb: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun formatEnum(): ExportFormat = ExportFormat.fromRaw(format)
  fun statusEnum(): ExportStatus = ExportStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class AnalyticsEvent(
  @DocumentId val id: String = "",
  val userId: String = "",
  val trackId: String = "",
  val trackTitle: String = "",
  val genre: String = "",
  val eventType: String = "PLAY",
  val platform: String = "In-App",
  @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ListeningHistoryEntry(
  @DocumentId val id: String = "",
  val trackId: String = "",
  val trackTitle: String = "",
  val genre: String = "",
  val musicalKey: String = "",
  val bpm: Long = 136L,
  val intensity: Double = 0.8,
  @ServerTimestamp val playedAt: Timestamp? = null,
)

data class AiRecommendation(
  val title: String,
  val subtitle: String,
  val genre: String,
  val neuralAlgorithm: String,
  val recommendedBpm: Int,
  val musicalKey: String,
  val reason: String,
  val promptSeed: String,
  val intensity: Double,
)
