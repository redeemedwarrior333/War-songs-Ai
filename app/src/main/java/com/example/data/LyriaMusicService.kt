package com.example.data

import android.content.Context
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.model.BattleTrack
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Studio Vocal Engine: generates Suno-caliber full songs (real vocals + instruments)
 * through Google's Lyria 3 music model on the Gemini API.
 *
 * Falls back silently to the built-in BattleAudioEngine synthesizer whenever the
 * API key is missing, a network/API error occurs, or no cached audio exists.
 */
data class StudioAudioResult(
  val audioFile: File,
  val mimeType: String,
  val generatedLyrics: String,
)

class LyriaMusicService(private val appContext: Context) {

  val isStudioEngineAvailable: Boolean
    get() = BuildConfig.GEMINI_API_KEY.isNotBlank()

  private val studioDir: File
    get() = File(appContext.filesDir, "studio_audio").apply { mkdirs() }

  /** Returns the previously generated studio audio for a track, if cached on this device. */
  fun cachedAudioFor(trackId: String): File? {
    if (trackId.isBlank()) return null
    val safeId = trackId.replace(Regex("[^A-Za-z0-9_-]"), "")
    if (safeId.isBlank()) return null
    return studioDir
      .listFiles()
      ?.firstOrNull { it.isFile && it.nameWithoutExtension.endsWith(safeId) }
      ?.takeIf { it.length() > 0L }
  }

  fun buildStudioPrompt(track: BattleTrack, fullSong: Boolean): String = buildString {
    append("Create a ")
    if (fullSong) {
      append("full-length (about 2 minute) ")
    } else {
      append("30-second ")
    }
    append(track.genre.ifBlank { "cinematic battle anthem" })
    append(" track. ")
    if (track.styleTags.isNotBlank()) {
      append("Production style: ${track.styleTags.take(200)}. ")
    }
    if (track.musicalKey.isNotBlank()) {
      append("Key: ${track.musicalKey}. ")
    }
    if (track.bpm > 0L) {
      append("Tempo: ${track.bpm} BPM. ")
    }
    val mood = track.subtitle.ifBlank { track.warCryTagline }
    if (mood.isNotBlank()) {
      append("Mood and theme: ${mood.take(200)}. ")
    }
    if (track.instrumentalOnly) {
      append("Instrumental only, no vocals. ")
    } else if (track.lyrics.isNotBlank()) {
      append("Sing these lyrics with powerful anthemic vocals:\n")
      append(track.lyrics.take(1500))
    }
    append(" Studio-quality mix, wide stereo image, radio-ready mastering.")
  }

  /**
   * Generates studio audio for [track]. Full songs use lyria-3-pro-preview;
   * clips use lyria-3-clip-preview. Audio is cached on disk per track id so the
   * same track is only ever paid for once.
   */
  suspend fun generateStudioAudio(
    track: BattleTrack,
    fullSong: Boolean = true,
  ): Result<StudioAudioResult> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (!isStudioEngineAvailable) {
          error("Studio engine unavailable: GEMINI_API_KEY is not configured.")
        }
        if (track.id.isBlank()) {
          error("Studio engine requires a saved track id.")
        }
        cachedAudioFor(track.id)?.let { cached ->
          return@runCatching StudioAudioResult(cached, mimeTypeFor(cached), "")
        }

        val model = if (fullSong) MODEL_FULL_SONG else MODEL_CLIP
        val requestBody =
          JSONObject()
            .put("model", model)
            .put("input", buildStudioPrompt(track, fullSong))

        val connection = URL("$BASE_URL/interactions").openConnection() as HttpURLConnection
        try {
          connection.requestMethod = "POST"
          connection.connectTimeout = CONNECT_TIMEOUT_MS
          connection.readTimeout = READ_TIMEOUT_MS
          connection.doOutput = true
          connection.setRequestProperty("Content-Type", "application/json")
          connection.setRequestProperty("x-goog-api-key", BuildConfig.GEMINI_API_KEY)

          connection.outputStream.use { out ->
            out.write(requestBody.toString().toByteArray(Charsets.UTF_8))
            out.flush()
          }

          val code = connection.responseCode
          val body =
            if (code in 200..299) {
              connection.inputStream.bufferedReader().use { it.readText() }
            } else {
              connection.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
            }
          if (code !in 200..299) {
            error("Studio engine HTTP $code: ${body.take(300)}")
          }

          val response = JSONObject(body)
          val parsed =
            parseAudioPayload(response)
              ?: error("Studio engine returned no audio (response: ${body.take(200)})")
          val (audioBytes, mimeType) = parsed

          val safeId = track.id.replace(Regex("[^A-Za-z0-9_-]"), "").ifBlank { "track" }
          val extension = if (mimeType.contains("wav", ignoreCase = true)) "wav" else "mp3"
          // Remove any stale cached file for this track (e.g. different extension).
          studioDir.listFiles()?.forEach { f ->
            if (f.isFile && f.nameWithoutExtension.endsWith(safeId)) f.delete()
          }
          val audioFile = File(studioDir, "lyria_track_$safeId.$extension")
          audioFile.writeBytes(audioBytes)

          Log.i(TAG, "Studio audio generated: ${audioFile.name} (${audioFile.length()} bytes)")
          StudioAudioResult(
            audioFile = audioFile,
            mimeType = mimeType,
            generatedLyrics = response.optString("output_text", ""),
          )
        } finally {
          connection.disconnect()
        }
      }
    }

  private fun mimeTypeFor(file: File): String =
    if (file.extension.equals("wav", ignoreCase = true)) "audio/wav" else "audio/mpeg"

  /**
   * Parses the generated audio defensively across the API response shapes:
   * output_audio{data,mimeType}, predictions[].audioContent (Vertex style), or
   * candidates[].content.parts[].inlineData (Generative Language style).
   */
  private fun parseAudioPayload(response: JSONObject): Pair<ByteArray, String>? {
    val audio = response.optJSONObject("output_audio")
    if (audio != null) {
      val data = audio.optString("data", "")
      if (data.isNotBlank()) {
        val mime = audio.optString("mimeType", "").ifBlank { "audio/mpeg" }
        return Base64.decode(data, Base64.DEFAULT) to mime
      }
    }
    val predictions = response.optJSONArray("predictions")
    if (predictions != null) {
      for (i in 0 until predictions.length()) {
        val prediction = predictions.optJSONObject(i) ?: continue
        val data = prediction.optString("audioContent", "")
        if (data.isNotBlank()) {
          val mime = prediction.optString("mimeType", "").ifBlank { "audio/wav" }
          return Base64.decode(data, Base64.DEFAULT) to mime
        }
      }
    }
    val candidates = response.optJSONArray("candidates")
    if (candidates != null) {
      for (i in 0 until candidates.length()) {
        val content = candidates.optJSONObject(i)?.optJSONObject("content") ?: continue
        val parts = content.optJSONArray("parts") ?: continue
        for (j in 0 until parts.length()) {
          val inline = parts.optJSONObject(j)?.optJSONObject("inlineData") ?: continue
          val data = inline.optString("data", "")
          if (data.isNotBlank()) {
            val mime = inline.optString("mimeType", "").ifBlank { "audio/mpeg" }
            return Base64.decode(data, Base64.DEFAULT) to mime
          }
        }
      }
    }
    return null
  }

    companion object {
    private const val TAG = "LyriaMusicService"
    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
    private const val MODEL_CLIP = "lyria-3-clip-preview"
    private const val MODEL_FULL_SONG = "lyria-3-pro-preview"
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 180_000
  }
}
