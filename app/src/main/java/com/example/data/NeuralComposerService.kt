package com.example.data

import android.util.Log
import com.example.model.AiRecommendation
import com.example.model.BattleTrack
import com.example.model.ListeningHistoryEntry
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

class NeuralComposerService {

  private val compositionSchema =
    Schema.obj(
      properties =
        mapOf(
          "title" to Schema.string("Epic battle track title (2-5 words)"),
          "subtitle" to Schema.string("Short evocative subtitle (5-12 words)"),
          "warCryTagline" to Schema.string("Heroic warrior war-cry tagline"),
          "musicalKey" to Schema.string("Musical key and mode, e.g. D Minor or E Phrygian"),
          "bpm" to Schema.integer("Tempo in BPM between 70 and 180"),
          "durationSeconds" to Schema.integer("Duration in seconds between 20 and 36"),
          "rootMidiNote" to Schema.integer("Root MIDI note between 32 and 48"),
          "brassIntensity" to Schema.double("Brass prominence 0.0 to 1.0"),
          "choirPadDepth" to Schema.double("Choir depth 0.0 to 1.0"),
          "subBassWeight" to Schema.double("Sub-bass weight 0.0 to 1.0"),
          "distortionDrive" to Schema.double("Harmonic saturation 0.0 to 1.0"),
          "scaleIntervals" to
            Schema.array(
              items = Schema.integer("Semitone offset from root, 0..11"),
              description = "7-note scale intervals starting with 0",
            ),
          "chordProgression" to
            Schema.array(
              items = Schema.integer("Scale degree root index 0..6"),
              description = "4-bar chord progression as scale degrees",
            ),
          "drumKickPattern" to
            Schema.array(
              items = Schema.integer("Step velocity 0..100"),
              description = "Exactly 16 integers for taiko kick velocity per 16th-note step",
            ),
          "drumSnarePattern" to
            Schema.array(
              items = Schema.integer("Step velocity 0..100"),
              description = "Exactly 16 integers for anvil snare velocity per 16th-note step",
            ),
          "drumHatPattern" to
            Schema.array(
              items = Schema.integer("Step velocity 0..100"),
              description = "Exactly 16 integers for war shaker velocity per 16th-note step",
            ),
          "melodyNotes" to
            Schema.array(
              items = Schema.integer("Scale degree 0..14 or -1 for rest"),
              description = "Exactly 16 integers for heroic lead brass motif",
            ),
          "arpNotes" to
            Schema.array(
              items = Schema.integer("Scale degree 0..14 or -1 for rest"),
              description = "Exactly 16 integers for rhythmic ostinato string arpeggio",
            ),
          "neuralSummary" to
            Schema.string("Concise 2-sentence explanation of the neural harmonic/rhythmic voicing"),
          "coverArtKey" to
            Schema.enumeration(
              values = listOf("obsidian", "valkyrie", "forge"),
              description = "Best matching artwork theme",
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
                      "title" to Schema.string("Suggested battle track title"),
                      "subtitle" to Schema.string("Atmospheric description"),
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
                      "promptSeed" to Schema.string("Ready-to-compose prompt for the forge"),
                      "intensity" to Schema.double("Intensity 0.2 to 1.0"),
                    ),
                ),
              description = "Exactly 3 personalized battle soundtrack recommendations",
            ),
        ),
    )

  private val composerModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-3.8-flash",
      generationConfig =
        generationConfig {
          responseMimeType = "application/json"
          responseSchema = compositionSchema
        },
    )
  }

  private val curatorModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-3.8-flash",
      generationConfig =
        generationConfig {
          responseMimeType = "application/json"
          responseSchema = recommendationSchema
        },
    )
  }

  suspend fun composeBattleTrack(
    userId: String,
    authorName: String,
    prompt: String,
    genre: String,
    neuralAlgorithm: String,
    targetBpm: Int,
    brassIntensity: Float,
    choirDepth: Float,
    subBassWeight: Float,
    visibility: String,
    audioFormatLabel: String,
  ): Result<BattleTrack> {
    return try {
      val systemPrompt =
        """
        You are the Redeemed Warrior Neural Music Engine running the $neuralAlgorithm architecture.
        Compose an epic, musically coherent battle soundtrack score in structured JSON.
        User creative prompt: "$prompt"
        Target genre: $genre
        Target BPM: $targetBpm (stay within +/- 8 BPM)
        Requested Brass Intensity: $brassIntensity
        Requested Choir Depth: $choirDepth
        Requested Sub-Bass Weight: $subBassWeight
        Rules:
        - scaleIntervals must be a 7-note minor, harmonic minor, or Phrygian scale starting with 0.
        - chordProgression must be 4 integers between 0 and 6.
        - drumKickPattern, drumSnarePattern, drumHatPattern, melodyNotes, and arpNotes MUST each have EXACTLY 16 integers.
        - Make drumKickPattern punchy on cinematic war beats, drumSnarePattern accent heavy anvil hits, and melodyNotes form a memorable heroic motif with rests (-1).
        """.trimIndent()

      val response = withTimeout(60_000L) { composerModel.generateContent(systemPrompt) }
      val jsonText = response.text ?: throw IllegalStateException("Neural engine returned empty score.")
      val json = JSONObject(jsonText)

      val track =
        BattleTrack(
          userId = userId,
          authorName = authorName,
          title = json.optString("title", "Iron Dawn Anthem").take(100),
          subtitle = json.optString("subtitle", prompt.take(120)).take(160),
          warCryTagline = json.optString("warCryTagline", "Hold the line until dawn!").take(200),
          genre = genre,
          neuralAlgorithm = neuralAlgorithm,
          musicalKey = json.optString("musicalKey", "D Minor").take(30),
          bpm = json.optLong("bpm", targetBpm.toLong()).coerceIn(50L, 220L),
          durationSeconds = json.optLong("durationSeconds", 24L).coerceIn(16L, 36L),
          rootMidiNote = json.optLong("rootMidiNote", 38L).coerceIn(28L, 52L),
          brassIntensity = json.optDouble("brassIntensity", brassIntensity.toDouble()).coerceIn(0.0, 1.0),
          choirPadDepth = json.optDouble("choirPadDepth", choirDepth.toDouble()).coerceIn(0.0, 1.0),
          subBassWeight = json.optDouble("subBassWeight", subBassWeight.toDouble()).coerceIn(0.0, 1.0),
          distortionDrive = json.optDouble("distortionDrive", 0.35).coerceIn(0.0, 1.0),
          scaleIntervals = parseLongList(json.optJSONArray("scaleIntervals"), listOf(0L, 2L, 3L, 5L, 7L, 8L, 10L)),
          chordProgression = parseLongList(json.optJSONArray("chordProgression"), listOf(0L, 5L, 3L, 4L)),
          drumKickPattern = parsePattern16(json.optJSONArray("drumKickPattern"), defaultKick()),
          drumSnarePattern = parsePattern16(json.optJSONArray("drumSnarePattern"), defaultSnare()),
          drumHatPattern = parsePattern16(json.optJSONArray("drumHatPattern"), defaultHat()),
          melodyNotes = parsePattern16(json.optJSONArray("melodyNotes"), defaultMelody()),
          arpNotes = parsePattern16(json.optJSONArray("arpNotes"), defaultArp()),
          neuralSummary = json.optString("neuralSummary", "Composed using $neuralAlgorithm.").take(600),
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
      Result.failure(IllegalStateException("Composition timed out after 60 seconds. Please retry."))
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
        Analyze this warrior's recent battle soundtrack listening history:
        $historySummary
        
        Generate 3 personalized next battle composition recommendations tailored to their tempo, harmonic keys, and genre affinity.
        """.trimIndent()

      val response = withTimeout(45_000L) { curatorModel.generateContent(prompt) }
      val jsonText = response.text ?: throw IllegalStateException("Recommendation engine returned empty result.")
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
  }
}
