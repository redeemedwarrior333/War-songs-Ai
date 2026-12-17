package com.example.data

import android.util.Log
import com.example.model.AiRecommendation
import com.example.model.BattleTrack
import com.example.model.ListeningHistoryEntry
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

class NeuralComposerService {

  private val compositionSchema =
    Schema.obj(
      properties =
        mapOf(
          "title" to Schema.string("Epic battle anthem title (2-5 words)"),
          "subtitle" to Schema.string("Atmospheric Suno-style studio subtitle (5-12 words)"),
          "warCryTagline" to Schema.string("Memorable chorus hook or heroic war-cry line"),
          "styleTags" to Schema.string("Comma-separated music production style tags (e.g. orchestral war drums, angelic choir, heroic brass, 138 bpm, dark cinematic)"),
          "lyrics" to Schema.string("Structured song sections using [Intro], [Verse 1], [Pre-Chorus], [Chorus], [Bridge], [Drop], [Outro] tags"),
          "musicalKey" to Schema.string("Musical key and mode, e.g. D Minor, F# Phrygian, or C Harmonic Minor"),
          "bpm" to Schema.integer("Tempo in BPM between 70 and 180"),
          "durationSeconds" to Schema.integer("Full multi-section duration in seconds between 28 and 44"),
          "rootMidiNote" to Schema.integer("Root MIDI note between 32 and 48"),
          "brassIntensity" to Schema.double("Brass/lead prominence 0.0 to 1.0"),
          "choirPadDepth" to Schema.double("Vocal choir pad depth 0.0 to 1.0"),
          "subBassWeight" to Schema.double("Sub-bass & kick weight 0.0 to 1.0"),
          "distortionDrive" to Schema.double("Harmonic saturation drive 0.0 to 1.0"),
          "scaleIntervals" to
            Schema.array(
              items = Schema.integer("Semitone offset from root, 0..11"),
              description = "7-note musical scale intervals starting with 0",
            ),
          "chordProgression" to
            Schema.array(
              items = Schema.integer("Scale degree root index 0..6"),
              description = "4-bar emotional chord progression as scale degrees",
            ),
          "drumKickPattern" to
            Schema.array(
              items = Schema.integer("Step velocity 0..100"),
              description = "Exactly 16 integers for taiko/808 kick velocity per 16th-note step",
            ),
          "drumSnarePattern" to
            Schema.array(
              items = Schema.integer("Step velocity 0..100"),
              description = "Exactly 16 integers for anvil snare velocity per 16th-note step",
            ),
          "drumHatPattern" to
            Schema.array(
              items = Schema.integer("Step velocity 0..100"),
              description = "Exactly 16 integers for hi-hat/shaker velocity per 16th-note step",
            ),
          "melodyNotes" to
            Schema.array(
              items = Schema.integer("Scale degree 0..14 or -1 for rest"),
              description = "Exactly 16 integers forming a memorable, singable heroic lead melody motif",
            ),
          "arpNotes" to
            Schema.array(
              items = Schema.integer("Scale degree 0..14 or -1 for rest"),
              description = "Exactly 16 integers for rhythmic ostinato string/synth arpeggio",
            ),
          "neuralSummary" to
            Schema.string("Concise 2-sentence studio arrangement & harmonic breakdown"),
          "coverArtKey" to
            Schema.enumeration(
              values = listOf("obsidian", "valkyrie", "forge"),
              description = "Best matching cover artwork theme",
            ),
        ),
    )

  private val recommendationSchema =
    Schema.obj(
      properties =
        mapOf(
          "recommendations" to
            Schema.array(
              items =
                Schema.obj(
                  properties =
                    mapOf(
                      "title" to Schema.string("Suggested song title"),
                      "subtitle" to Schema.string("Suno-style production concept"),
                      "genre" to Schema.string("Soundtrack genre"),
                      "neuralAlgorithm" to
                        Schema.enumeration(
                          values =
                            listOf(
                              "Transformer-Harmony v4",
                              "Diffusion-Percussion Net",
                              "LSTM-Brass Counterpoint",
                            ),
                        ),
                      "recommendedBpm" to Schema.integer("Recommended BPM 80..175"),
                      "musicalKey" to Schema.string("Key such as C# Minor"),
                      "reason" to Schema.string("Personalized explanation referencing listening history"),
                      "promptSeed" to Schema.string("Ready-to-compose prompt for the studio"),
                      "intensity" to Schema.double("Intensity 0.2 to 1.0"),
                    ),
                ),
              description = "Exactly 3 personalized soundtrack recommendations",
            ),
        ),
    )

  private fun createComposerConfig(level: ThinkingLevel) = generationConfig {
    responseMimeType = "application/json"
    responseSchema = compositionSchema
    maxOutputTokens = 4096
    thinkingConfig = thinkingConfig { thinkingLevel = level }
  }

  private fun createCuratorConfig(level: ThinkingLevel) = generationConfig {
    responseMimeType = "application/json"
    responseSchema = recommendationSchema
    maxOutputTokens = 4096
    thinkingConfig = thinkingConfig { thinkingLevel = level }
  }

  private fun createLyricsConfig(level: ThinkingLevel) = generationConfig {
    maxOutputTokens = 2048
    thinkingConfig = thinkingConfig { thinkingLevel = level }
  }

  private val primaryComposerModel by lazy {
    Firebase.ai.generativeModel(
      modelName = PRIMARY_MODEL,
      generationConfig = createComposerConfig(ThinkingLevel.LOW),
    )
  }

  private val fallbackComposerModel by lazy {
    Firebase.ai.generativeModel(
      modelName = FALLBACK_MODEL,
      generationConfig = createComposerConfig(ThinkingLevel.MINIMAL),
    )
  }

  private val primaryCuratorModel by lazy {
    Firebase.ai.generativeModel(
      modelName = PRIMARY_MODEL,
      generationConfig = createCuratorConfig(ThinkingLevel.LOW),
    )
  }

  private val fallbackCuratorModel by lazy {
    Firebase.ai.generativeModel(
      modelName = FALLBACK_MODEL,
      generationConfig = createCuratorConfig(ThinkingLevel.MINIMAL),
    )
  }

  private val primaryLyricsModel by lazy {
    Firebase.ai.generativeModel(
      modelName = PRIMARY_MODEL,
      generationConfig = createLyricsConfig(ThinkingLevel.LOW),
    )
  }

  private val fallbackLyricsModel by lazy {
    Firebase.ai.generativeModel(
      modelName = FALLBACK_MODEL,
      generationConfig = createLyricsConfig(ThinkingLevel.MINIMAL),
    )
  }

  private fun isTransientAiFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) {
      return true
    }
    if (e is ServerException) {
      val message = e.message.orEmpty().lowercase()
      if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
        return false
      }
      return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
        TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
    }
    return false
  }

  private suspend fun streamWithFallback(
    primary: GenerativeModel,
    fallback: GenerativeModel,
    prompt: String,
  ): String {
    suspend fun collectStream(model: GenerativeModel): String {
      val buffer = StringBuilder()
      model.generateContentStream(prompt).collect { chunk ->
        val delta = chunk.text
        if (!delta.isNullOrEmpty()) {
          buffer.append(delta)
        }
      }
      return buffer.toString()
    }

    try {
      return withTimeout(PRIMARY_TIMEOUT_MS) { collectStream(primary) }
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientAiFailure(e)) throw e
      Log.w(TAG, "Primary model transient failure; failing over", e)
    }

    return withTimeout(FALLBACK_TIMEOUT_MS) { collectStream(fallback) }
  }

  suspend fun generateSongLyrics(
    prompt: String,
    genre: String,
    styleTags: String,
  ): Result<String> {
    return try {
      val lyricPrompt =
        """
        Write anthemic, cinema-ready battle song lyrics in Suno structure format.
        Theme / Prompt: "$prompt"
        Genre: $genre
        Production Style Tags: $styleTags
        
        Format strictly using section headers:
        [Intro]
        [Verse 1]
        [Pre-Chorus]
        [Chorus]
        [Bridge]
        [Drop]
        [Outro]
        
        Keep lines rhythmic, vivid, singable, and under 1200 characters total. Return only the lyrics.
        """.trimIndent()

      val text = streamWithFallback(primaryLyricsModel, fallbackLyricsModel, lyricPrompt).trim()
      if (text.isBlank()) {
        Result.failure(IllegalStateException("Lyric generator returned empty output."))
      } else {
        Result.success(text.take(1500))
      }
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Lyric generation timed out", e)
      Result.failure(IllegalStateException("Lyric generation timed out. Please try again."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Lyric generation failed", e)
      Result.failure(e)
    }
  }

  suspend fun composeBattleTrack(
    userId: String,
    authorName: String,
    prompt: String,
    customTitle: String,
    customLyrics: String,
    styleTags: String,
    instrumentalOnly: Boolean,
    genre: String,
    neuralAlgorithm: String,
    targetBpm: Int,
    brassIntensity: Float,
    choirDepth: Float,
    subBassWeight: Float,
    visibility: String,
    audioFormatLabel: String,
    extendSourceTitle: String = "",
  ): Result<BattleTrack> {
    return try {
      val lyricsGuidance =
        when {
          instrumentalOnly ->
            "This is an INSTRUMENTAL track (instrumentalOnly=true). For lyrics, provide short atmospheric stage cues like [Intro - Horn Call], [Verse - War Drums], [Drop - Full Orchestra]."
          customLyrics.isNotBlank() ->
            "Use and polish the user's provided lyrics closely:\n$customLyrics"
          else ->
            "Write gripping anthem lyrics with [Intro], [Verse 1], [Pre-Chorus], [Chorus], [Bridge], [Drop], [Outro] tags matching the prompt."
        }
      val extendDirective =
        if (extendSourceTitle.isNotBlank()) {
          "Continuation Directive: This is a dramatic Part II / Extended Climax of \"$extendSourceTitle\". Escalate the energy, introduce a soaring counter-melody, and continue the lyrical narrative."
        } else {
          ""
        }

      val systemPrompt =
        """
        You are the Redeemed Warrior Studio Neural Music Engine ($neuralAlgorithm).
        Produce a Suno-caliber multi-section battle anthem specification in structured JSON.
        Creative Prompt: "$prompt"
        Preferred Title (optional): "${customTitle.ifBlank { "Auto-generate an iconic 2-4 word title" }}"
        Style Tags: "${styleTags.ifBlank { genre }}"
        Primary Genre: $genre
        Instrumental Only: $instrumentalOnly
        Target BPM: $targetBpm (stay within +/- 5 BPM)
        Brass Intensity: $brassIntensity
        Vocal Choir Depth: $choirDepth
        Sub-Bass Weight: $subBassWeight
        $extendDirective
        $lyricsGuidance
        
        Musical Rules:
        - scaleIntervals must be a 7-note minor, harmonic minor, Dorian, or Phrygian scale starting with 0.
        - chordProgression must be 4 integers between 0 and 6 that resolve dramatically (e.g. [0, 5, 3, 4] or [0, 6, 5, 4]).
        - drumKickPattern, drumSnarePattern, drumHatPattern, melodyNotes, and arpNotes MUST each have EXACTLY 16 integers.
        - Make melodyNotes form a singing, memorable heroic hook with natural rhythmic rests (-1) on weak beats.
        - Make durationSeconds between 32 and 44 so the 4-stem engine renders Intro, Verse, Pre-Drop Build, Chorus Drop, Bridge, Climax, and Outro.
        """.trimIndent()

      val jsonText = streamWithFallback(primaryComposerModel, fallbackComposerModel, systemPrompt)
      if (jsonText.isBlank()) throw IllegalStateException("Neural engine returned empty score.")
      val json = JSONObject(jsonText)

      val resolvedTitle =
        customTitle.trim().take(100).ifBlank {
          json.optString("title", "Iron Dawn Anthem").take(100)
        }
      val resolvedStyleTags =
        styleTags.trim().ifBlank { json.optString("styleTags", genre) }.take(200)
      val resolvedLyrics =
        if (!instrumentalOnly && customLyrics.isNotBlank()) {
          customLyrics.trim().take(1500)
        } else {
          json.optString("lyrics", "").take(1500)
        }

      val track =
        BattleTrack(
          userId = userId,
          authorName = authorName,
          title = resolvedTitle,
          subtitle = json.optString("subtitle", prompt.take(120)).take(160),
          warCryTagline = json.optString("warCryTagline", "Hold the line until dawn!").take(200),
          genre = genre,
          neuralAlgorithm = neuralAlgorithm,
          musicalKey = json.optString("musicalKey", "D Minor").take(30),
          bpm = json.optLong("bpm", targetBpm.toLong()).coerceIn(50L, 220L),
          durationSeconds = json.optLong("durationSeconds", 34L).coerceIn(24L, 48L),
          rootMidiNote = json.optLong("rootMidiNote", 38L).coerceIn(28L, 52L),
          brassIntensity = json.optDouble("brassIntensity", brassIntensity.toDouble()).coerceIn(0.0, 1.0),
          choirPadDepth = json.optDouble("choirPadDepth", choirDepth.toDouble()).coerceIn(0.0, 1.0),
          subBassWeight = json.optDouble("subBassWeight", subBassWeight.toDouble()).coerceIn(0.0, 1.0),
          distortionDrive = json.optDouble("distortionDrive", 0.32).coerceIn(0.0, 1.0),
          scaleIntervals = parseLongList(json.optJSONArray("scaleIntervals"), listOf(0L, 2L, 3L, 5L, 7L, 8L, 10L)),
          chordProgression = parseLongList(json.optJSONArray("chordProgression"), listOf(0L, 5L, 3L, 4L)),
          drumKickPattern = parsePattern16(json.optJSONArray("drumKickPattern"), defaultKick()),
          drumSnarePattern = parsePattern16(json.optJSONArray("drumSnarePattern"), defaultSnare()),
          drumHatPattern = parsePattern16(json.optJSONArray("drumHatPattern"), defaultHat()),
          melodyNotes = parsePattern16(json.optJSONArray("melodyNotes"), defaultMelody()),
          arpNotes = parsePattern16(json.optJSONArray("arpNotes"), defaultArp()),
          neuralSummary = json.optString("neuralSummary", "Composed using $neuralAlgorithm.").take(600),
          lyrics = resolvedLyrics,
          styleTags = resolvedStyleTags,
          instrumentalOnly = instrumentalOnly,
          coverArtKey =
            json.optString("coverArtKey", "obsidian").let {
              if (it in listOf("obsidian", "valkyrie", "forge")) it else "obsidian"
            },
          audioFormat = audioFormatLabel,
          visibility = visibility,
          exportStatus = "READY",
        )
      Result.success(track)
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Neural soundtrack composition timed out", e)
      Result.failure(IllegalStateException("Composition timed out. Please retry."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Neural soundtrack composition failed", e)
      Result.failure(e)
    }
  }

  suspend fun generateRecommendations(
    history: List<ListeningHistoryEntry>,
  ): Result<List<AiRecommendation>> {
    return try {
      val historySummary =
        if (history.isEmpty()) {
          "No listening history yet. Suggest 3 diverse epic battle soundtrack starters."
        } else {
          history.take(10).joinToString("\n") {
            "- ${it.trackTitle} (${it.genre}, ${it.bpm} BPM, Key: ${it.musicalKey}, Intensity: ${it.intensity})"
          }
        }

      val prompt =
        """
        You are the Redeemed Warrior Personalized Recommendation Engine.
        Analyze this warrior's recent soundtrack listening history:
        $historySummary
        
        Generate 3 personalized next battle song recommendations tailored to their tempo, harmonic keys, and genre affinity.
        """.trimIndent()

      val jsonText = streamWithFallback(primaryCuratorModel, fallbackCuratorModel, prompt)
      if (jsonText.isBlank()) throw IllegalStateException("Recommendation engine returned empty result.")
      val root = JSONObject(jsonText)
      val arr = root.optJSONArray("recommendations") ?: JSONArray()
      val recs =
        (0 until arr.length()).map { idx ->
          val item = arr.getJSONObject(idx)
          AiRecommendation(
            title = item.optString("title", "Valkyrie Vanguard"),
            subtitle = item.optString("subtitle", "Rising orchestral horns & heavy war percussion"),
            genre = item.optString("genre", "Orchestral War Drums"),
            neuralAlgorithm = item.optString("neuralAlgorithm", "Transformer-Harmony v4"),
            recommendedBpm = item.optInt("recommendedBpm", 136).coerceIn(70, 180),
            musicalKey = item.optString("musicalKey", "D Minor"),
            reason = item.optString("reason", "Aligned with your battle tempo profile."),
            promptSeed = item.optString("promptSeed", "Compose an armored charge at twilight"),
            intensity = item.optDouble("intensity", 0.85).coerceIn(0.2, 1.0),
          )
        }
      Result.success(recs)
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Recommendation generation timed out", e)
      Result.failure(IllegalStateException("Recommendations timed out. Please try again."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Recommendation generation failed", e)
      Result.failure(e)
    }
  }

  private fun parseLongList(array: JSONArray?, fallback: List<Long>): List<Long> {
    if (array == null || array.length() == 0) return fallback
    return (0 until array.length()).map { array.optLong(it, 0L) }
  }

  private fun parsePattern16(array: JSONArray?, fallback: List<Long>): List<Long> {
    if (array == null || array.length() == 0) return fallback
    val parsed = (0 until array.length()).map { array.optLong(it, 0L) }
    return BattleTrack.normalizePattern16(parsed)
  }

  private fun defaultKick() = listOf(100L, 0L, 45L, 0L, 95L, 0L, 50L, 0L, 100L, 0L, 45L, 0L, 95L, 65L, 80L, 0L)
  private fun defaultSnare() = listOf(0L, 0L, 0L, 0L, 100L, 0L, 0L, 35L, 0L, 0L, 0L, 0L, 100L, 0L, 60L, 75L)
  private fun defaultHat() = listOf(75L, 50L, 85L, 50L, 75L, 50L, 85L, 55L, 75L, 50L, 85L, 50L, 75L, 65L, 95L, 60L)
  private fun defaultMelody() = listOf(0L, -1L, 2L, 4L, 7L, -1L, 5L, 4L, 3L, -1L, 2L, 0L, 4L, 5L, 7L, -1L)
  private fun defaultArp() = listOf(0L, 2L, 4L, 7L, 0L, 2L, 4L, 7L, 5L, 7L, 9L, 12L, 4L, 6L, 7L, 11L)

  companion object {
    private const val TAG = "NeuralComposerService"
    private const val PRIMARY_MODEL = "gemini-4-hydrogen"
    private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L
    private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
    private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
    private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
      "unavailable",
      "overloaded",
      "high demand",
      "resource exhausted",
      "resource_exhausted",
      "quota",
      "rate limit",
      "too many requests",
      "deadline exceeded",
    )
  }
}
