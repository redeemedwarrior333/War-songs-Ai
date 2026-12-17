package com.example.data

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.model.BattleTrack
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Suno Studio Engine: generates full songs with real vocals through the Suno V6
 * API (Muzeec REST wrapper). Takes priority over the Lyria engine when a
 * SUNO_API_KEY is configured; the app falls back to Lyria, then the built-in
 * synthesizer, whenever Suno is unavailable.
 *
 * Flow: POST /api/v1/task -> poll /api/v1/task/{id} -> download audio_url.
 * Audio is cached per track id so each song is only paid for once.
 */
class SunoMusicService(private val appContext: Context) {

  val isSunoAvailable: Boolean
    get() = BuildConfig.SUNO_API_KEY.isNotBlank()

  private val studioDir: File
    get() = File(appContext.filesDir, "studio_audio").apply { mkdirs() }

  /** Returns the previously generated Suno audio for a track, if cached on this device. */
  fun cachedAudioFor(trackId: String): File? {
    if (trackId.isBlank()) return null
    val safeId = trackId.replace(Regex("[^A-Za-z0-9_-]"), "")
    if (safeId.isBlank()) return null
    return studioDir
      .listFiles()
      ?.firstOrNull { it.isFile && it.nameWithoutExtension.endsWith(safeId) }
      ?.takeIf { it.length() > 0L }
  }

  private fun buildTaskInput(track: BattleTrack): JSONObject {
    val tags =
      listOfNotNull(
        track.genre.take(50).ifBlank { null },
        track.styleTags.take(150).ifBlank { null },
      ).joinToString(", ")
    val input = JSONObject()
    input.put("title", track.title.take(80).ifBlank { track.genre.take(60) })
    if (tags.isNotBlank()) {
      input.put("tags", tags)
    }
    if (track.instrumentalOnly || track.lyrics.isBlank()) {
      // Inspiration mode: describe the song; Suno writes/handles the rest.
      val description = buildString {
        append(track.subtitle.ifBlank { track.warCryTagline }.ifBlank { "Epic battle anthem" }.take(200))
        if (track.musicalKey.isNotBlank()) append(". Key: " + track.musicalKey)
        if (track.bpm > 0L) append(". Tempo: " + track.bpm + " BPM")
      }
      input.put("gpt_description_prompt", description)
      if (track.instrumentalOnly) {
        input.put("make_instrumental", true)
      }
    } else {
      // Custom mode: our lyrics + style tags give full control.
      input.put("prompt", track.lyrics.take(1500))
    }
    return input
  }

  suspend fun generateStudioAudio(track: BattleTrack): Result<StudioAudioResult> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (!isSunoAvailable) {
          error("Suno engine unavailable: SUNO_API_KEY is not configured.")
        }
        if (track.id.isBlank()) {
          error("Suno engine requires a saved track id.")
        }
        cachedAudioFor(track.id)?.let { cached ->
          return@runCatching StudioAudioResult(cached, "audio/mpeg", "")
        }

        val requestBody =
          JSONObject()
            .put("model", "suno")
            .put("task_type", "music")
            .put("input", buildTaskInput(track))
            .put("audio_format", "mp3")

        val taskId = submitTask(requestBody)
        val audioUrl = pollForAudioUrl(taskId)
        val audioBytes = downloadAudio(audioUrl)

        val safeId = track.id.replace(Regex("[^A-Za-z0-9_-]"), "").ifBlank { "track" }
        studioDir.listFiles()?.forEach { f ->
          if (f.isFile && f.nameWithoutExtension.endsWith(safeId)) f.delete()
        }
        val audioFile = File(studioDir, "suno_track_" + safeId + ".mp3")
        audioFile.writeBytes(audioBytes)
        Log.i(TAG, "Suno audio generated: " + audioFile.name + " (" + audioFile.length() + " bytes)")
        StudioAudioResult(audioFile = audioFile, mimeType = "audio/mpeg", generatedLyrics = "")
      }
    }

  private fun submitTask(requestBody: JSONObject): String {
    val connection = URL(BASE_URL + "/task").openConnection() as HttpURLConnection
    try {
      connection.requestMethod = "POST"
      connection.connectTimeout = CONNECT_TIMEOUT_MS
      connection.readTimeout = READ_TIMEOUT_MS
      connection.doOutput = true
      connection.setRequestProperty("Content-Type", "application/json")
      connection.setRequestProperty("x-api-key", BuildConfig.SUNO_API_KEY)
      connection.outputStream.use { out ->
        out.write(requestBody.toString().toByteArray(Charsets.UTF_8))
        out.flush()
      }
      val code = connection.responseCode
      val body = readBody(connection, code)
      if (code != 200 && code != 202) {
        error("Suno task submission HTTP " + code + ": " + body.take(300))
      }
      val taskId = JSONObject(body).optJSONObject("data")?.optString("task_id", "") ?: ""
      if (taskId.isBlank()) {
        error("Suno task submission returned no task_id: " + body.take(200))
      }
      return taskId
    } finally {
      connection.disconnect()
    }
  }

  private suspend fun pollForAudioUrl(taskId: String): String {
    var attempts = 0
    while (attempts < MAX_POLL_ATTEMPTS) {
      attempts++
      val connection = URL(BASE_URL + "/task/" + taskId).openConnection() as HttpURLConnection
      try {
        connection.requestMethod = "GET"
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.setRequestProperty("x-api-key", BuildConfig.SUNO_API_KEY)
        val code = connection.responseCode
        val body = readBody(connection, code)
        if (code != 200) {
          error("Suno task status HTTP " + code + ": " + body.take(300))
        }
        val data = JSONObject(body).optJSONObject("data")
        val status = data?.optString("status", "") ?: ""
        when (status) {
          "success" -> {
            val clips: JSONArray? = data?.optJSONObject("output")?.optJSONArray("result")
            val first = clips?.optJSONObject(0)
            val audioUrl = first?.optString("audio_url", "") ?: ""
            if (audioUrl.isBlank()) {
              error("Suno task succeeded but returned no audio_url.")
            }
            return audioUrl
          }
          "failure", "timeout" -> {
            error("Suno task " + status + ": " + (data?.optString("error", "") ?: "").take(200))
          }
          else -> {
            // pending or running: keep polling.
          }
        }
      } finally {
        connection.disconnect()
      }
      delay(POLL_INTERVAL_MS)
    }
    error("Suno task timed out after " + attempts + " polls.")
  }

  private fun downloadAudio(audioUrl: String): ByteArray {
    val connection = URL(audioUrl).openConnection() as HttpURLConnection
    try {
      connection.connectTimeout = CONNECT_TIMEOUT_MS
      connection.readTimeout = DOWNLOAD_TIMEOUT_MS
      val code = connection.responseCode
      if (code != 200) {
        error("Suno audio download HTTP " + code)
      }
      return connection.inputStream.use { it.readBytes() }
    } finally {
      connection.disconnect()
    }
  }

  private fun readBody(connection: HttpURLConnection, code: Int): String =
    if (code in 200..299) {
      connection.inputStream.bufferedReader().use { it.readText() }
    } else {
      connection.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
    }

  companion object {
    private const val TAG = "SunoMusicService"
    private const val BASE_URL = "https://muzeec.ai/api/v1"
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val DOWNLOAD_TIMEOUT_MS = 120_000
    private const val POLL_INTERVAL_MS = 5_000L
    private const val MAX_POLL_ATTEMPTS = 48
  }
}
