package com.example.audio

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.model.BattleTrack
import com.example.model.ExportFormat
import java.io.File

enum class SocialPlatform(
  val label: String,
  val packageName: String?,
  val hashtags: String,
) {
  YOUTUBE(
    label = "YouTube",
    packageName = "com.google.android.youtube",
    hashtags = "#RedeemedWarrior #EpicBattleMusic #AIOrchestral #Soundtrack",
  ),
  SPOTIFY(
    label = "Spotify",
    packageName = "com.spotify.music",
    hashtags = "#RedeemedWarrior #BattleSoundtrack #NeuralMusic",
  ),
  INSTAGRAM(
    label = "Instagram",
    packageName = "com.instagram.android",
    hashtags = "#RedeemedWarrior #BattleMusic #AIComposer",
  ),
  GENERAL(
    label = "Share All",
    packageName = null,
    hashtags = "#RedeemedWarrior #BattleSoundtrack #AIMusic",
  ),
}

object SocialShareHelper {
  suspend fun shareTrackToPlatform(
    context: Context,
    audioEngine: BattleAudioEngine,
    track: BattleTrack,
    platform: SocialPlatform,
  ): Result<Unit> {
    return try {
      val (wavFile, _) =
        audioEngine.exportTrackToWavFile(
          context = context,
          track = track,
          format = ExportFormat.WAV_16_44,
        )
      launchAudioShareIntent(context, wavFile, track, platform)
      Result.success(Unit)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  private fun launchAudioShareIntent(
    context: Context,
    wavFile: File,
    track: BattleTrack,
    platform: SocialPlatform,
  ) {
    val uri =
      FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        wavFile,
      )
    val caption =
      buildString {
        append("⚔️ ${track.title} — ${track.genre}\n")
        if (track.warCryTagline.isNotBlank()) {
          append("\"${track.warCryTagline}\"\n")
        }
        append("BPM: ${track.bpm} | Key: ${track.musicalKey} | Neural Engine: ${track.neuralAlgorithm}\n")
        append("Target Platform: ${platform.label}\n")
        append(platform.hashtags)
      }

    val shareIntent =
      Intent(Intent.ACTION_SEND).apply {
        type = "audio/wav"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "${track.title} — Redeemed Warrior Soundtrack")
        putExtra(Intent.EXTRA_TEXT, caption)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }

    if (platform.packageName != null) {
      val targeted = Intent(shareIntent).apply { setPackage(platform.packageName) }
      try {
        context.startActivity(targeted)
        return
      } catch (_: ActivityNotFoundException) {
        // Gracefully fall back to system chooser if target app isn't installed
      }
    }

    val chooser = Intent.createChooser(shareIntent, "Post \"${track.title}\" to ${platform.label}")
    chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(chooser)
  }
}
