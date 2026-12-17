package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.util.Log
import com.example.model.BattleTrack
import com.example.model.ExportFormat
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ArrangementSection(val label: String) {
  INTRO("INTRO"),
  VERSE("VERSE"),
  BUILD("PRE-DROP BUILD"),
  DROP("CHORUS DROP"),
  BRIDGE("BRIDGE"),
  OUTRO("OUTRO"),
}

enum class AudioStem(val label: String) {
  DRUMS("Drums"),
  BASS("Sub Bass"),
  CHOIR("Choir & Pad"),
  LEAD("Brass & Lead"),
}

data class StemMixState(
  val drums: Boolean = true,
  val bass: Boolean = true,
  val choir: Boolean = true,
  val lead: Boolean = true,
)

data class PlaybackState(
  val activeTrackId: String? = null,
  val activeTrackTitle: String = "",
  val isPlaying: Boolean = false,
  val progress: Float = 0f,
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
  val currentStep: Int = 0,
  val currentSection: String = ArrangementSection.INTRO.label,
  val spectrumBands: List<Float> = List(BAND_COUNT) { 0.14f },
  val waveformPeaks: List<Float> = List(WAVEFORM_COUNT) { 0.25f },
  val stemMix: StemMixState = StemMixState(),
  val errorMessage: String? = null,
) {
  companion object {
    const val BAND_COUNT = 24
    const val WAVEFORM_COUNT = 64
  }
}

private class RenderedStemPack(
  val trackId: String,
  val drums: ShortArray,
  val bass: ShortArray,
  val choir: ShortArray,
  val lead: ShortArray,
  val sections: List<ArrangementSection>,
  val waveformPeaks: List<Float>,
  val durationMs: Long,
) {
  val totalFrames: Int get() = drums.size / 2
}

class BattleAudioEngine {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private var playbackJob: Job? = null
  private var currentAudioTrack: AudioTrack? = null
  private var cachedPack: RenderedStemPack? = null
  private var neuralMediaPlayer: MediaPlayer? = null

  @Volatile private var neuralAudioFile: File? = null

  @Volatile private var pendingSeekFraction: Float? = null
  @Volatile private var activeStemMix: StemMixState = StemMixState()

  private val _playbackState = MutableStateFlow(PlaybackState())
  val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

  fun togglePlay(track: BattleTrack) {
    val current = _playbackState.value
    if (current.activeTrackId == track.id && current.isPlaying) {
      pausePlayback()
    } else {
      playTrack(track)
    }
  }

  fun toggleStem(stem: AudioStem) {
    val updated =
      when (stem) {
        AudioStem.DRUMS -> activeStemMix.copy(drums = !activeStemMix.drums)
        AudioStem.BASS -> activeStemMix.copy(bass = !activeStemMix.bass)
        AudioStem.CHOIR -> activeStemMix.copy(choir = !activeStemMix.choir)
        AudioStem.LEAD -> activeStemMix.copy(lead = !activeStemMix.lead)
      }
    activeStemMix = updated
    _playbackState.value = _playbackState.value.copy(stemMix = updated)
  }

  fun resetStems() {
    val reset = StemMixState()
    activeStemMix = reset
    _playbackState.value = _playbackState.value.copy(stemMix = reset)
  }

  fun seekTo(fraction: Float) {
    val clamped = fraction.coerceIn(0f, 0.99f)
    pendingSeekFraction = clamped
    val dur = _playbackState.value.durationMs
    if (dur > 0L) {
      _playbackState.value =
        _playbackState.value.copy(
          progress = clamped,
          positionMs = (clamped * dur).toLong(),
        )
    }
  }

  fun playTrack(track: BattleTrack) {
    neuralAudioFile?.let { file ->
      playNeuralAudio(track, file)
      return
    }
    stopInternal()
    pendingSeekFraction = null
    val initialDurationMs = track.durationSeconds.coerceIn(16L, 60L) * 1000L

    _playbackState.value =
      PlaybackState(
        activeTrackId = track.id,
        activeTrackTitle = track.title,
        isPlaying = true,
        progress = 0f,
        positionMs = 0L,
        durationMs = initialDurationMs,
        currentStep = 0,
        currentSection = ArrangementSection.INTRO.label,
        spectrumBands = List(PlaybackState.BAND_COUNT) { 0.20f },
        waveformPeaks =
          if (cachedPack?.trackId == track.id) cachedPack?.waveformPeaks ?: List(PlaybackState.WAVEFORM_COUNT) { 0.35f }
          else buildPreviewWaveform(track),
        stemMix = activeStemMix,
      )

    playbackJob =
      scope.launch {
        try {
          val pack =
            cachedPack?.takeIf { it.trackId == track.id }
              ?: synthesizeBattleStems(track, SAMPLE_RATE_STANDARD).also { cachedPack = it }

          val totalFrames = pack.totalFrames
          val durationMs = pack.durationMs

          _playbackState.value =
            _playbackState.value.copy(
              durationMs = durationMs,
              waveformPeaks = pack.waveformPeaks,
            )

          val minBuffer =
            AudioTrack.getMinBufferSize(
              SAMPLE_RATE_STANDARD,
              AudioFormat.CHANNEL_OUT_STEREO,
              AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(8192)

          val audioTrack =
            AudioTrack.Builder()
              .setAudioAttributes(
                AudioAttributes.Builder()
                  .setUsage(AudioAttributes.USAGE_MEDIA)
                  .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                  .build()
              )
              .setAudioFormat(
                AudioFormat.Builder()
                  .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                  .setSampleRate(SAMPLE_RATE_STANDARD)
                  .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                  .build()
              )
              .setBufferSizeInBytes(minBuffer * 2)
              .setTransferMode(AudioTrack.MODE_STREAM)
              .build()

          currentAudioTrack = audioTrack
          audioTrack.play()

          val chunkFrames = 1024
          val mixBuffer = ShortArray(chunkFrames * 2)
          var frameOffset = 0
          val smoothedBands = MutableList(PlaybackState.BAND_COUNT) { 0.14f }

          while (isActive && frameOffset < totalFrames) {
            pendingSeekFraction?.let { seekFrac ->
              pendingSeekFraction = null
              frameOffset = (seekFrac * totalFrames).toInt().coerceIn(0, max(0, totalFrames - 1))
              audioTrack.pause()
              audioTrack.flush()
              audioTrack.play()
            }

            val framesToWrite = min(chunkFrames, totalFrames - frameOffset)
            val stems = activeStemMix
            val sampleCount = framesToWrite * 2
            val baseIdx = frameOffset * 2

            for (s in 0 until sampleCount) {
              val idx = baseIdx + s
              var sum = 0
              if (stems.drums) sum += pack.drums[idx]
              if (stems.bass) sum += pack.bass[idx]
              if (stems.choir) sum += pack.choir[idx]
              if (stems.lead) sum += pack.lead[idx]
              // Smooth soft clipper if all stems hit peak simultaneously
              val clipped =
                if (abs(sum) > 30000) {
                  (tanh(sum / 32767.0) * 32000.0).toInt()
                } else {
                  sum
                }
              mixBuffer[s] = clipped.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }

            audioTrack.write(mixBuffer, 0, sampleCount)

            val progress = frameOffset.toFloat() / totalFrames.toFloat()
            val posMs = (progress * durationMs).toLong()
            val barIdx =
              if (pack.sections.isNotEmpty()) {
                (progress * pack.sections.size).toInt().coerceIn(0, pack.sections.lastIndex)
              } else {
                0
              }
            val section = pack.sections.getOrElse(barIdx) { ArrangementSection.DROP }
            val step = ((progress * pack.sections.size * 16f).toInt()) % 16

            val rawBands = computeStereoVisualBands(mixBuffer, 0, sampleCount, step)
            for (b in smoothedBands.indices) {
              smoothedBands[b] = (smoothedBands[b] * 0.40f + rawBands[b] * 0.60f).coerceIn(0.12f, 1.0f)
            }

            _playbackState.value =
              _playbackState.value.copy(
                isPlaying = true,
                progress = progress,
                positionMs = posMs,
                durationMs = durationMs,
                currentStep = step,
                currentSection = section.label,
                spectrumBands = smoothedBands.toList(),
                stemMix = stems,
              )
            frameOffset += framesToWrite
          }

          _playbackState.value =
            _playbackState.value.copy(
              isPlaying = false,
              progress = 0f,
              positionMs = 0L,
              durationMs = durationMs,
              currentStep = 0,
              currentSection = ArrangementSection.INTRO.label,
              spectrumBands = List(PlaybackState.BAND_COUNT) { 0.14f },
            )
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "AudioTrack playback failed", e)
          _playbackState.value =
            _playbackState.value.copy(
              isPlaying = false,
              errorMessage = e.localizedMessage ?: "Audio playback failed",
            )
        } finally {
          releaseAudioTrack()
        }
      }
  }

  /** Studio Vocal Engine: play Lyria-generated audio instead of the built-in synth. */
  fun configureNeuralAudio(file: File?) {
    neuralAudioFile = file?.takeIf { it.exists() }
  }

  private fun configuredNeuralAudioFor(track: BattleTrack): File? =
    neuralAudioFile?.takeIf { track.id.isNotBlank() && it.nameWithoutExtension.endsWith(track.id) }

  private fun playNeuralAudio(track: BattleTrack, file: File) {
    stopInternal()
    pendingSeekFraction = null
    _playbackState.value =
      PlaybackState(
        activeTrackId = track.id,
        activeTrackTitle = track.title,
        isPlaying = true,
        durationMs = track.durationSeconds.coerceIn(16L, 60L) * 1000L,
        waveformPeaks = buildPreviewWaveform(track),
        stemMix = activeStemMix,
      )

    playbackJob =
      scope.launch {
        try {
          val player =
            MediaPlayer().apply {
              setAudioAttributes(
                AudioAttributes.Builder()
                  .setUsage(AudioAttributes.USAGE_MEDIA)
                  .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                  .build()
              )
              setDataSource(file.absolutePath)
              prepare()
            }
          neuralMediaPlayer = player
          val durationMs = player.duration.toLong().coerceAtLeast(1000L)
          player.setOnCompletionListener {
            _playbackState.value =
              _playbackState.value.copy(isPlaying = false, progress = 1f, positionMs = durationMs)
          }
          player.start()
          _playbackState.value = _playbackState.value.copy(durationMs = durationMs)

          while (isActive) {
            pendingSeekFraction?.let { frac ->
              pendingSeekFraction = null
              player.seekTo(((frac * durationMs).toLong().coerceIn(0L, (durationMs - 1).coerceAtLeast(0L))).toInt())
            }
            val posMs = player.currentPosition.toLong()
            _playbackState.value =
              _playbackState.value.copy(
                isPlaying = player.isPlaying,
                positionMs = posMs,
                progress = (posMs.toFloat() / durationMs).coerceIn(0f, 1f),
              )
            if (!player.isPlaying && posMs >= durationMs - 250L) break
            delay(200)
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "Neural audio playback failed", e)
          _playbackState.value =
            _playbackState.value.copy(
              isPlaying = false,
              errorMessage = e.localizedMessage ?: "Studio audio playback failed",
            )
        } finally {
          releaseNeuralPlayer()
        }
      }
  }

  private fun releaseNeuralPlayer() {
    try {
      neuralMediaPlayer?.release()
    } catch (e: Exception) {
      Log.w(TAG, "Error releasing MediaPlayer: " + e.message)
    } finally {
      neuralMediaPlayer = null
    }
  }

  fun pausePlayback() {
    stopInternal()
    _playbackState.value =
      _playbackState.value.copy(
        isPlaying = false,
        spectrumBands = List(PlaybackState.BAND_COUNT) { 0.14f },
      )
  }

  fun stopPlayback() {
    stopInternal()
    _playbackState.value = PlaybackState(stemMix = activeStemMix)
  }

  private fun stopInternal() {
    playbackJob?.cancel()
    playbackJob = null
    releaseAudioTrack()
    releaseNeuralPlayer()
  }

  private fun releaseAudioTrack() {
    try {
      currentAudioTrack?.let { track ->
        if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
          track.pause()
          track.flush()
        }
        track.release()
      }
    } catch (e: Exception) {
      Log.w(TAG, "Error releasing AudioTrack: ${e.message}")
    } finally {
      currentAudioTrack = null
    }
  }

  fun release() {
    stopInternal()
    scope.cancel()
  }

  suspend fun exportTrackToWavFile(
    context: Context,
    track: BattleTrack,
    format: ExportFormat,
  ): Pair<File, Long> =
    withContext(Dispatchers.IO) {
      // Studio Vocal Engine: export the actual generated audio when available.
      configuredNeuralAudioFor(track)?.let { neural ->
        val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
        val copy = File(exportsDir, neural.name)
        neural.copyTo(copy, overwrite = true)
        val sizeKb = max(1L, copy.length() / 1024L)
        return@withContext copy to sizeKb
      }
      val sampleRate =
        when (format) {
          ExportFormat.WAV_16_44 -> SAMPLE_RATE_STANDARD
          ExportFormat.WAV_24_48, ExportFormat.STEMS_PACK -> SAMPLE_RATE_MASTER
        }
      val pack = synthesizeBattleStems(track, sampleRate)
      val mixed = mergeStemPack(pack, StemMixState())
      val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
      val safeName =
        track.title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank {
          "battle_track"
        }
      val file = File(exportsDir, "${safeName}_${format.name.lowercase()}.wav")
      writeStereoWavFile(file, mixed, sampleRate)
      val sizeKb = max(1L, file.length() / 1024L)
      file to sizeKb
    }

  suspend fun exportTrackWavBytes(track: BattleTrack, format: ExportFormat): ByteArray =
    withContext(Dispatchers.IO) {
      // Studio Vocal Engine: share the actual generated audio when available.
      configuredNeuralAudioFor(track)?.let { neural -> return@withContext neural.readBytes() }
      withContext(Dispatchers.Default) {
      val sampleRate =
        if (format == ExportFormat.WAV_16_44) SAMPLE_RATE_STANDARD else SAMPLE_RATE_MASTER
      val pack = synthesizeBattleStems(track, sampleRate)
      val mixed = mergeStemPack(pack, activeStemMix)
      buildStereoWavByteArray(mixed, sampleRate)
      }
    }

  private fun mergeStemPack(pack: RenderedStemPack, mix: StemMixState): ShortArray {
    val total = pack.drums.size
    val out = ShortArray(total)
    for (i in 0 until total) {
      var sum = 0
      if (mix.drums) sum += pack.drums[i]
      if (mix.bass) sum += pack.bass[i]
      if (mix.choir) sum += pack.choir[i]
      if (mix.lead) sum += pack.lead[i]
      out[i] =
        if (abs(sum) > 30000) {
          (tanh(sum / 32767.0) * 32000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        } else {
          sum.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }
    return out
  }

  private fun buildPreviewWaveform(track: BattleTrack): List<Float> {
    val kicks = BattleTrack.normalizePattern16(track.drumKickPattern)
    val mel = BattleTrack.normalizePattern16(track.melodyNotes)
    return List(PlaybackState.WAVEFORM_COUNT) { idx ->
      val frac = idx.toFloat() / PlaybackState.WAVEFORM_COUNT.toFloat()
      val sectionBoost =
        when {
          frac < 0.12f -> 0.45f
          frac < 0.35f -> 0.70f
          frac < 0.44f -> 0.58f + (frac - 0.35f) * 3.5f
          frac < 0.70f -> 0.94f
          frac < 0.80f -> 0.52f
          frac < 0.92f -> 0.98f
          else -> (1f - (frac - 0.92f) * 9f).coerceAtLeast(0.22f)
        }
      val k = kicks[idx % 16] / 100f
      val m = if (mel[idx % 16] >= 0L) 0.25f else 0.08f
      (sectionBoost * (0.55f + 0.30f * k + m)).coerceIn(0.18f, 1.0f)
    }
  }

  private fun buildArrangementSections(totalBars: Int): List<ArrangementSection> {
    if (totalBars <= 4) {
      return listOf(
        ArrangementSection.INTRO,
        ArrangementSection.VERSE,
        ArrangementSection.DROP,
        ArrangementSection.OUTRO,
      ).take(totalBars)
    }
    val sections = MutableList(totalBars) { ArrangementSection.DROP }
    val introBars = if (totalBars >= 10) 2 else 1
    val outroBars = if (totalBars >= 10) 2 else 1
    val remaining = totalBars - introBars - outroBars

    var cursor = 0
    repeat(introBars) { sections[cursor++] = ArrangementSection.INTRO }

    val verse1Bars = max(2, remaining / 3)
    val buildBars = 1
    val drop1Bars = max(2, remaining / 3)
    val bridgeBars = if (remaining - verse1Bars - buildBars - drop1Bars >= 3) 1 else 0
    val climaxBars = max(1, remaining - verse1Bars - buildBars - drop1Bars - bridgeBars)

    repeat(verse1Bars) { if (cursor < totalBars - outroBars) sections[cursor++] = ArrangementSection.VERSE }
    repeat(buildBars) { if (cursor < totalBars - outroBars) sections[cursor++] = ArrangementSection.BUILD }
    repeat(drop1Bars) { if (cursor < totalBars - outroBars) sections[cursor++] = ArrangementSection.DROP }
    repeat(bridgeBars) { if (cursor < totalBars - outroBars) sections[cursor++] = ArrangementSection.BRIDGE }
    repeat(climaxBars) { if (cursor < totalBars - outroBars) sections[cursor++] = ArrangementSection.DROP }

    while (cursor < totalBars) {
      sections[cursor++] = ArrangementSection.OUTRO
    }
    return sections
  }

  private fun synthesizeBattleStems(
    track: BattleTrack,
    sampleRate: Int,
  ): RenderedStemPack {
    val bpm = track.bpm.coerceIn(55L, 210L).toDouble()
    val secondsPerBeat = 60.0 / bpm
    val stepDurationSec = secondsPerBeat / 4.0 // 16th note
    val targetSeconds = track.durationSeconds.coerceIn(22L, 52L).toDouble()
    val rawBars = max(6, (targetSeconds / (stepDurationSec * 16.0)).toInt())
    val totalBars = rawBars.coerceIn(6, 24)
    val totalSteps = totalBars * 16
    val totalFrames = (totalSteps * stepDurationSec * sampleRate).toInt()

    val drumsL = DoubleArray(totalFrames)
    val drumsR = DoubleArray(totalFrames)
    val bassL = DoubleArray(totalFrames)
    val bassR = DoubleArray(totalFrames)
    val choirL = DoubleArray(totalFrames)
    val choirR = DoubleArray(totalFrames)
    val leadL = DoubleArray(totalFrames)
    val leadR = DoubleArray(totalFrames)
    val reverbSendL = DoubleArray(totalFrames)
    val reverbSendR = DoubleArray(totalFrames)
    val sidechainDuck = DoubleArray(totalFrames) { 1.0 }

    val sections = buildArrangementSections(totalBars)

    val scale = track.scaleIntervals.ifEmpty { listOf(0L, 2L, 3L, 5L, 7L, 8L, 10L) }
    val chords = track.chordProgression.ifEmpty { listOf(0L, 5L, 3L, 4L) }
    val kicks = BattleTrack.normalizePattern16(track.drumKickPattern)
    val snares = BattleTrack.normalizePattern16(track.drumSnarePattern)
    val hats = BattleTrack.normalizePattern16(track.drumHatPattern)
    val melody = BattleTrack.normalizePattern16(track.melodyNotes)
    val arp = BattleTrack.normalizePattern16(track.arpNotes)

    val rootMidi = track.rootMidiNote.coerceIn(28L, 54L).toInt()
    val brassAmt = track.brassIntensity.coerceIn(0.1, 1.0)
    val choirAmt = if (track.instrumentalOnly) 0.24 else track.choirPadDepth.coerceIn(0.15, 1.0)
    val bassAmt = track.subBassWeight.coerceIn(0.1, 1.0)
    val drive = 1.0 + track.distortionDrive.coerceIn(0.0, 1.0) * 1.25

    val styleLower = "${track.genre} ${track.styleTags}".lowercase()
    val isSynthStyle = "synth" in styleLower || "valkyrie" in styleLower || "cyber" in styleLower || "808" in styleLower
    val isMetalStyle = "metal" in styleLower || "rock" in styleLower || "guitar" in styleLower

    var noiseSeed = (track.title.hashCode().toLong() shl 16) xor 0x5DEECE66DL
    val climaxStartBar = (totalBars * 2) / 3

    for (stepIdx in 0 until totalSteps) {
      val stepInBar = stepIdx % 16
      val barIdx = stepIdx / 16
      val section = sections.getOrElse(barIdx) { ArrangementSection.DROP }
      val chordDegree = chords[barIdx % chords.size].toInt()
      val startFrame = (stepIdx * stepDurationSec * sampleRate).toInt()
      val isClimax = section == ArrangementSection.DROP && barIdx >= climaxStartBar
      val isSecondHalfBar = barIdx % 2 == 1

      val drumsEnabled =
        section == ArrangementSection.VERSE ||
          section == ArrangementSection.DROP ||
          (section == ArrangementSection.BRIDGE && stepInBar == 0)
      val fullEnergy = section == ArrangementSection.DROP
      val isBuild = section == ArrangementSection.BUILD

      // Crash cymbal + sub boom on major section drops
      if (stepInBar == 0 && (section == ArrangementSection.DROP || section == ArrangementSection.OUTRO)) {
        val crashLen = min((1.9 * sampleRate).toInt(), totalFrames - startFrame)
        for (i in 0 until crashLen) {
          val t = i.toDouble() / sampleRate
          noiseSeed = noiseSeed * 6364136223846793005L + 1442695040888963407L
          val white = ((noiseSeed ushr 33).toInt() / 1073741824.0) - 1.0
          val metalModes =
            sin(2.0 * PI * 3650.0 * t) * 0.16 +
              sin(2.0 * PI * 5420.0 * t) * 0.14 +
              sin(2.0 * PI * 7910.0 * t) * 0.10
          val env = exp(-t * 2.4) * 0.28
          val s = (white * 0.65 + metalModes) * env
          drumsL[startFrame + i] += s * 0.85
          drumsR[startFrame + i] += s * 1.15
          reverbSendL[startFrame + i] += s * 0.45
          reverbSendR[startFrame + i] += s * 0.45
        }
      }

      // Exponential tension riser & sub suckback in BUILD
      if (isBuild && stepInBar == 0) {
        val buildFrames = min((stepDurationSec * 16.0 * sampleRate).toInt(), totalFrames - startFrame)
        var riserPhase = 0.0
        for (i in 0 until buildFrames) {
          val norm = i.toDouble() / buildFrames.coerceAtLeast(1)
          noiseSeed = noiseSeed * 6364136223846793005L + 1442695040888963407L
          val white = ((noiseSeed ushr 33).toInt() / 1073741824.0) - 1.0
          val freq = 140.0 * 2.0.pow(norm * 3.1)
          riserPhase += 2.0 * PI * freq / sampleRate
          // Brief 1-32nd silence breath right before the drop impact!
          val breathGate = if (norm > 0.935) 0.06 else 1.0
          val riserEnv = (0.12 + 0.88 * norm * norm) * breathGate
          val sweep = (bandSaw(riserPhase, 5) * 0.18 + white * 0.28) * riserEnv
          val pan = sin(norm * 18.0) * 0.35
          leadL[startFrame + i] += sweep * (0.85 + pan)
          leadR[startFrame + i] += sweep * (0.85 - pan)
        }
      }

      // 1. Punchy Taiko / 808 Kick + Turnaround Fills
      val rawKick = kicks[stepInBar].coerceIn(0L, 100L) / 100.0
      val kickVel =
        when {
          isBuild -> if (stepInBar < 12 && stepInBar % 2 == 0) (0.48 + stepInBar * 0.04) else 0.0
          isMetalStyle && fullEnergy && stepInBar % 2 == 0 -> max(rawKick, 0.72) // double-kick drive
          drumsEnabled -> rawKick
          else -> 0.0
        }
      if (kickVel > 0.05) {
        val kickSec = if (isSynthStyle) 0.44 else 0.36
        val len = min((kickSec * sampleRate).toInt(), totalFrames - startFrame)
        var phase = 0.0
        for (i in 0 until len) {
          val t = i.toDouble() / sampleRate
          val startFreq = if (isSynthStyle) 142.0 else 118.0
          val tailFreq = if (isSynthStyle) 40.0 else 46.0
          val freq = tailFreq + startFreq * exp(-t * 34.0)
          phase += 2.0 * PI * freq / sampleRate
          val transient = exp(-t * 165.0) * 0.38
          val chest = sin(phase) * exp(-t * 6.8)
          val subHarm = sin(phase * 0.5) * exp(-t * 5.2) * 0.22
          val s = (chest + transient + subHarm) * kickVel * (0.58 + 0.42 * bassAmt) * 0.78
          drumsL[startFrame + i] += s
          drumsR[startFrame + i] += s

          val scDepth = (0.42 * kickVel * (0.45 + 0.55 * bassAmt)) * exp(-t * 10.5)
          val duck = (1.0 - scDepth).coerceIn(0.48, 1.0)
          if (duck < sidechainDuck[startFrame + i]) {
            sidechainDuck[startFrame + i] = duck
          }
        }
      }

      // 2. Anvil / Taiko Rim Snare + Pre-Drop Snare Rolls + Bar-4 Turnaround Toms
      val baseSnare = snares[stepInBar].coerceIn(0L, 100L) / 100.0
      val isTurnaround = (barIdx % 4 == 3) && section == ArrangementSection.VERSE && stepInBar >= 12
      val snareVel =
        when {
          isBuild -> 0.42 + (stepInBar / 16.0) * 0.58
          isTurnaround -> 0.65 + (stepInBar - 12) * 0.08
          drumsEnabled -> baseSnare
          else -> 0.0
        }
      if (snareVel > 0.05) {
        val subHits =
          if ((isBuild && stepInBar >= 11) || (isClimax && stepInBar == 15)) {
            listOf(0, (stepDurationSec * 0.5 * sampleRate).toInt())
          } else {
            listOf(0)
          }
        for (subOffset in subHits) {
          val hitStart = startFrame + subOffset
          if (hitStart >= totalFrames) continue
          val len = min((0.26 * sampleRate).toInt(), totalFrames - hitStart)
          for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            noiseSeed = noiseSeed * 6364136223846793005L + 1442695040888963407L
            val white = ((noiseSeed ushr 33).toInt() / 1073741824.0) - 1.0
            val crack = sin(2.0 * PI * 195.0 * t * (1.0 + 0.42 * exp(-t * 45.0))) * 0.55
            val wire = sin(2.0 * PI * 380.0 * t) * 0.18
            val env = exp(-t * 14.2) * snareVel
            val s = (white * 0.66 + crack + wire) * env * 0.42
            drumsL[hitStart + i] += s * 0.95
            drumsR[hitStart + i] += s * 1.05
            reverbSendL[hitStart + i] += s * 0.42
            reverbSendR[hitStart + i] += s * 0.45
          }
        }
      }

      // 3. Stereo War Hi-Hats & Shakers
      val hatVel =
        when {
          section == ArrangementSection.INTRO && stepInBar % 4 == 0 -> 0.34
          drumsEnabled -> hats[stepInBar].coerceIn(0L, 100L) / 100.0
          else -> 0.0
        }
      if (hatVel > 0.05) {
        val len = min((0.08 * sampleRate).toInt(), totalFrames - startFrame)
        val panR = if (stepInBar % 2 == 0) 1.18 else 0.70
        val panL = 2.0 - panR
        for (i in 0 until len) {
          val t = i.toDouble() / sampleRate
          noiseSeed = noiseSeed * 6364136223846793005L + 1442695040888963407L
          val white = ((noiseSeed ushr 33).toInt() / 1073741824.0) - 1.0
          val shimmer = sin(2.0 * PI * 7600.0 * t) * 0.22 + sin(2.0 * PI * 10200.0 * t) * 0.14
          val env = exp(-t * 50.0) * hatVel
          val s = (white * 0.68 + shimmer) * env * 0.14
          drumsL[startFrame + i] += s * panL
          drumsR[startFrame + i] += s * panR
        }
      }

      // 4. Harmonic Choir + Rich Polyphonic Chords + Sidechained Sub/808 Bass
      if (stepInBar == 0 && section != ArrangementSection.BUILD) {
        val barLen = min((stepDurationSec * 16.0 * sampleRate).toInt(), totalFrames - startFrame)
        val rootNote = scaleDegreeToMidi(rootMidi, chordDegree, scale)
        val thirdNote = scaleDegreeToMidi(rootMidi, chordDegree + 2, scale)
        val fifthNote = scaleDegreeToMidi(rootMidi, chordDegree + 4, scale)
        // Add emotional 9th extension in Bridge and Climax for lush Suno-like harmony
        val ninthNote = scaleDegreeToMidi(rootMidi + 12, chordDegree + 1, scale)
        val octaveNote = rootNote + 12

        val fRoot = midiToFreq(rootNote)
        val fThird = midiToFreq(thirdNote)
        val fFifth = midiToFreq(fifthNote)
        val fNinth = midiToFreq(ninthNote)
        val fOct = midiToFreq(octaveNote)
        val fBass = midiToFreq(rootNote - 12)

        val padScale =
          when (section) {
            ArrangementSection.INTRO -> 0.80
            ArrangementSection.DROP -> if (isClimax) 1.24 else 1.12
            ArrangementSection.BRIDGE -> 1.05
            ArrangementSection.OUTRO -> 0.86
            else -> 0.84
          }
        val useBass = section != ArrangementSection.INTRO && section != ArrangementSection.BRIDGE
        val chordBrightness =
          when (section) {
            ArrangementSection.INTRO -> 0.42
            ArrangementSection.BRIDGE -> 0.56
            ArrangementSection.DROP -> 1.0
            else -> 0.72
          }

        for (i in 0 until barLen) {
          val frame = startFrame + i
          val t = i.toDouble() / sampleRate
          val normT = i.toDouble() / barLen.coerceAtLeast(1)
          val fadeOut =
            if (section == ArrangementSection.OUTRO) (1.0 - normT).pow(1.45)
            else min(1.0, (1.0 - normT) / 0.09 + 0.08)
          val padEnv = min(1.0, normT / 0.14) * fadeOut
          val duck = sidechainDuck[frame]

          // Vowel formant Choir ("Ah" -> "Oh" gradual sweep) + 7-voice supersaw shimmer for Synth
          val formantLift = 0.5 + 0.5 * sin(2.0 * PI * 0.22 * t)
          val richHarm = 0.35 * chordBrightness
          val cL =
            (sin(2.0 * PI * fRoot * 0.996 * t) +
              richHarm * sin(4.0 * PI * fRoot * 0.996 * t) +
              0.76 * sin(2.0 * PI * fThird * 1.003 * t) +
              0.70 * sin(2.0 * PI * fFifth * t) +
              0.38 * sin(2.0 * PI * fNinth * 0.998 * t) +
              0.46 * sin(2.0 * PI * fOct * 0.995 * t) +
              (0.16 + 0.10 * formantLift) * sin(2.0 * PI * fOct * 2.0 * t)) *
              0.17 * choirAmt * padEnv * padScale * duck

          val cR =
            (sin(2.0 * PI * fRoot * 1.004 * t) +
              richHarm * sin(4.0 * PI * fRoot * 1.004 * t) +
              0.76 * sin(2.0 * PI * fThird * 0.997 * t) +
              0.70 * sin(2.0 * PI * fFifth * 1.002 * t) +
              0.38 * sin(2.0 * PI * fNinth * 1.002 * t) +
              0.46 * sin(2.0 * PI * fOct * 1.005 * t) +
              (0.16 + 0.10 * (1.0 - formantLift)) * sin(2.0 * PI * fOct * 2.0 * t)) *
              0.17 * choirAmt * padEnv * padScale * duck

          choirL[frame] += cL
          choirR[frame] += cR
          reverbSendL[frame] += cL * 0.48
          reverbSendR[frame] += cR * 0.48

          if (useBass) {
            val subCore = sin(2.0 * PI * fBass * t)
            val reeseHarm =
              (sin(4.0 * PI * fBass * 0.996 * t) + sin(4.0 * PI * fBass * 1.004 * t)) *
                (if (isSynthStyle || isMetalStyle) 0.34 else 0.20)
            val subVal =
              (subCore + reeseHarm) *
                0.34 * bassAmt * padEnv * (if (fullEnergy) 1.15 else 0.88) * duck
            bassL[frame] += subVal
            bassR[frame] += subVal
          }
        }
      }

      // 5. Stereo Ping-Pong Ostinato Arp (Spiccato Strings / FM Bell Pluck)
      val arpDeg = arp[stepInBar].toInt()
      if (arpDeg >= 0 && section != ArrangementSection.OUTRO) {
        val arpOctaveShift = if (fullEnergy && isSecondHalfBar) 24 else 12
        val arpMidi = scaleDegreeToMidi(rootMidi + arpOctaveShift, chordDegree + arpDeg, scale)
        val freq = midiToFreq(arpMidi)
        val len = min((stepDurationSec * 1.55 * sampleRate).toInt(), totalFrames - startFrame)
        val arpScale =
          when (section) {
            ArrangementSection.INTRO -> 0.55
            ArrangementSection.DROP -> if (isClimax) 1.05 else 0.92
            ArrangementSection.BRIDGE -> 0.72
            else -> 0.76
          }
        val panPos = (stepInBar % 4) / 3.0
        val gainL = 1.18 - 0.58 * panPos
        val gainR = 0.60 + 0.58 * panPos

        for (i in 0 until len) {
          val t = i.toDouble() / sampleRate
          val env = min(1.0, t / 0.005) * exp(-t * (if (section == ArrangementSection.BRIDGE) 5.8 else 8.2))
          val pluck =
            (sin(2.0 * PI * freq * t) +
              0.55 * sin(4.0 * PI * freq * t) +
              0.30 * sin(6.0 * PI * freq * t) +
              0.14 * sin(8.0 * PI * freq * t)) * 0.17 * env * arpScale * (0.4 + 0.5 * brassAmt)
          choirL[startFrame + i] += pluck * gainL
          choirR[startFrame + i] += pluck * gainR
          reverbSendL[startFrame + i] += pluck * gainR * 0.42
          reverbSendR[startFrame + i] += pluck * gainL * 0.42
        }
      }

      // 6. Heroic Stereo Lead with A/B Call-and-Response Phrasing & Climax Octave Lift
      val rawMelDeg = melody[stepInBar].toInt()
      if (rawMelDeg >= 0 && section != ArrangementSection.INTRO && section != ArrangementSection.BUILD) {
        // Call-and-response musical variation on alternate bars & climax!
        val phraseVariation =
          when {
            isClimax && stepInBar >= 8 -> rawMelDeg + 2
            isSecondHalfBar && stepInBar >= 12 -> 0 // cadence resolution back to tonic
            isSecondHalfBar && stepInBar % 4 == 2 -> rawMelDeg + 1
            else -> rawMelDeg
          }
        val octaveLift = if (isClimax && isSecondHalfBar) 36 else 24
        val melMidi = scaleDegreeToMidi(rootMidi + octaveLift, chordDegree + phraseVariation, scale)
        val harmonyMidi = scaleDegreeToMidi(rootMidi + octaveLift, chordDegree + phraseVariation + 2, scale)
        val freq = midiToFreq(melMidi)
        val harmFreq = midiToFreq(harmonyMidi)
        val sustainMul = if (section == ArrangementSection.OUTRO) 3.6 else 2.5
        val len = min((stepDurationSec * sustainMul * sampleRate).toInt(), totalFrames - startFrame)
        val leadGain =
          when (section) {
            ArrangementSection.DROP -> if (isClimax) 1.20 else 1.12
            ArrangementSection.BRIDGE -> 0.85
            ArrangementSection.OUTRO -> 0.78
            else -> 0.80
          } * (0.35 + 0.65 * brassAmt)

        for (i in 0 until len) {
          val t = i.toDouble() / sampleRate
          val attack = min(1.0, t / (if (isSynthStyle) 0.012 else 0.028))
          val release = exp(-max(0.0, t - stepDurationSec * 0.70) * (if (section == ArrangementSection.BRIDGE) 3.0 else 4.4))
          // Vibrato blooms slightly after initial note strike (just like a human hornist or vocalist!)
          val vibratoDepth = if (t > 0.09) 0.0052 else 0.0012
          val vibrato = 1.0 + vibratoDepth * sin(2.0 * PI * 5.6 * t)
          val fL = freq * vibrato * 0.996
          val fR = freq * vibrato * 1.004

          val rawL =
            (sin(2.0 * PI * fL * t) +
              0.68 * sin(4.0 * PI * fL * t) +
              0.44 * sin(6.0 * PI * fL * t) +
              0.26 * sin(8.0 * PI * fL * t) +
              0.12 * sin(10.0 * PI * fL * t))
          val rawR =
            (sin(2.0 * PI * fR * t) +
              0.68 * sin(4.0 * PI * fR * t) +
              0.44 * sin(6.0 * PI * fR * t) +
              0.26 * sin(8.0 * PI * fR * t) +
              0.12 * sin(10.0 * PI * fR * t))

          var voiceL = if (isMetalStyle) tanh(rawL * 1.65) else rawL
          var voiceR = if (isMetalStyle) tanh(rawR * 1.65) else rawR

          if (fullEnergy) {
            val thirdHarm = (sin(2.0 * PI * harmFreq * t) + 0.48 * sin(4.0 * PI * harmFreq * t)) * 0.34
            val octShimmer = sin(4.0 * PI * freq * vibrato * t) * 0.22
            voiceL += thirdHarm * 0.85 + octShimmer
            voiceR += thirdHarm * 1.15 + octShimmer
          }

          val env = attack * release * leadGain * 0.22
          val sL = voiceL * env
          val sR = voiceR * env
          leadL[startFrame + i] += sL
          leadR[startFrame + i] += sR
          reverbSendL[startFrame + i] += sL * 0.56
          reverbSendR[startFrame + i] += sR * 0.56
        }
      }
    }

    // 7. Dynamic State-Variable Low-Pass Sweep on Lead & Choir + Ping-Pong Delay + Arena Reverb
    var lpLeadL = 0.0
    var lpLeadR = 0.0
    var lpChoirL = 0.0
    var lpChoirR = 0.0

    val delayTap1 = (stepDurationSec * 3.0 * sampleRate).toInt().coerceAtLeast(1)
    val delayTap2 = (stepDurationSec * 6.0 * sampleRate).toInt().coerceAtLeast(1)
    val hallTap1 = (0.029 * sampleRate).toInt()
    val hallTap2 = (0.053 * sampleRate).toInt()
    val hallTap3 = (0.089 * sampleRate).toInt()
    val hallTap4 = (0.127 * sampleRate).toInt()

    val framesPerBar = max(1, totalFrames / totalBars)
    for (i in 0 until totalFrames) {
      val barIdx = (i / framesPerBar).coerceIn(0, sections.lastIndex)
      val section = sections[barIdx]
      val barFrac = (i % framesPerBar).toDouble() / framesPerBar.toDouble()
      val cutoffCoeff =
        when (section) {
          ArrangementSection.INTRO -> (0.18 + 0.35 * barFrac).coerceIn(0.15, 0.85)
          ArrangementSection.BUILD -> (0.14 + 0.78 * barFrac * barFrac).coerceIn(0.14, 0.94)
          ArrangementSection.BRIDGE -> 0.38
          ArrangementSection.OUTRO -> (0.72 - 0.50 * barFrac).coerceIn(0.16, 0.85)
          ArrangementSection.VERSE -> 0.76
          ArrangementSection.DROP -> 0.95
        }

      var wetL = 0.0
      var wetR = 0.0
      if (i >= delayTap1) {
        wetL += reverbSendR[i - delayTap1] * 0.28
        wetR += reverbSendL[i - delayTap1] * 0.26
      }
      if (i >= delayTap2) {
        wetL += reverbSendL[i - delayTap2] * 0.14
        wetR += reverbSendR[i - delayTap2] * 0.14
      }
      if (i >= hallTap1) {
        wetL += reverbSendL[i - hallTap1] * 0.16
        wetR += reverbSendR[i - hallTap1] * 0.16
      }
      if (i >= hallTap2) {
        wetL += reverbSendR[i - hallTap2] * 0.12
        wetR += reverbSendL[i - hallTap2] * 0.12
      }
      if (i >= hallTap3) {
        wetL += reverbSendL[i - hallTap3] * 0.09
        wetR += reverbSendR[i - hallTap3] * 0.09
      }
      if (i >= hallTap4) {
        wetL += reverbSendR[i - hallTap4] * 0.06
        wetR += reverbSendL[i - hallTap4] * 0.06
      }

      // Filter Choir & Lead smoothly for warmth and tension sweeps
      lpChoirL += cutoffCoeff * ((choirL[i] + wetL * 0.45) - lpChoirL)
      lpChoirR += cutoffCoeff * ((choirR[i] + wetR * 0.45) - lpChoirR)
      lpLeadL += min(0.98, cutoffCoeff + 0.12) * ((leadL[i] + wetL * 0.55) - lpLeadL)
      lpLeadR += min(0.98, cutoffCoeff + 0.12) * ((leadR[i] + wetR * 0.55) - lpLeadR)

      choirL[i] = lpChoirL
      choirR[i] = lpChoirR
      leadL[i] = lpLeadL
      leadR[i] = lpLeadR
    }

    // 8. Global Mastering Normalization + Fade Tail + 4 Stereo Stem ShortArrays + 64-Peak Waveform
    val fadeFrames = min((1.2 * sampleRate).toInt(), totalFrames / 8)
    var maxPeak = 0.001
    for (i in 0 until totalFrames) {
      val sL = tanh((drumsL[i] + bassL[i] + choirL[i] + leadL[i]) * drive)
      val sR = tanh((drumsR[i] + bassR[i] + choirR[i] + leadR[i]) * drive)
      val p = max(abs(sL), abs(sR))
      if (p > maxPeak) maxPeak = p
    }
    val normGain = (0.94 / maxPeak).coerceIn(0.62, 1.38)

    val outDrums = ShortArray(totalFrames * 2)
    val outBass = ShortArray(totalFrames * 2)
    val outChoir = ShortArray(totalFrames * 2)
    val outLead = ShortArray(totalFrames * 2)

    val peaks = MutableList(PlaybackState.WAVEFORM_COUNT) { 0.18f }
    val peakSlice = max(1, totalFrames / PlaybackState.WAVEFORM_COUNT)

    for (i in 0 until totalFrames) {
      val tailEnv =
        if (i > totalFrames - fadeFrames) {
          ((totalFrames - i).toDouble() / fadeFrames.coerceAtLeast(1)).coerceIn(0.0, 1.0)
        } else {
          1.0
        }
      val g = normGain * tailEnv * 28500.0

      val dL = toPcm16(drumsL[i] * g)
      val dR = toPcm16(drumsR[i] * g)
      val bL = toPcm16(bassL[i] * g)
      val bR = toPcm16(bassR[i] * g)
      val cL = toPcm16(choirL[i] * g)
      val cR = toPcm16(choirR[i] * g)
      val lL = toPcm16(leadL[i] * g)
      val lR = toPcm16(leadR[i] * g)

      val idx = i * 2
      outDrums[idx] = dL
      outDrums[idx + 1] = dR
      outBass[idx] = bL
      outBass[idx + 1] = bR
      outChoir[idx] = cL
      outChoir[idx + 1] = cR
      outLead[idx] = lL
      outLead[idx + 1] = lR

      val bucket = (i / peakSlice).coerceIn(0, PlaybackState.WAVEFORM_COUNT - 1)
      val amp = (abs(dL + bL + cL + lL).toFloat() / 32767f).coerceIn(0.16f, 1.0f)
      if (amp > peaks[bucket]) peaks[bucket] = amp
    }

    val durationMs = ((totalFrames.toLong()) * 1000L) / sampleRate
    return RenderedStemPack(
      trackId = track.id,
      drums = outDrums,
      bass = outBass,
      choir = outChoir,
      lead = outLead,
      sections = sections,
      waveformPeaks = peaks,
      durationMs = durationMs,
    )
  }

  private fun bandSaw(phase: Double, harmonics: Int): Double {
    var sum = 0.0
    for (h in 1..harmonics) {
      sum += sin(phase * h) / h
    }
    return sum * (2.0 / PI)
  }

  private fun toPcm16(v: Double): Short =
    v.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()

  private fun scaleDegreeToMidi(rootMidi: Int, degree: Int, scale: List<Long>): Int {
    val size = scale.size.coerceAtLeast(1)
    val octaveShift = Math.floorDiv(degree, size)
    val index = Math.floorMod(degree, size)
    return (rootMidi + octaveShift * 12 + scale[index].toInt()).coerceIn(24, 108)
  }

  private fun midiToFreq(midi: Int): Double = 440.0 * 2.0.pow((midi - 69) / 12.0)

  private fun computeStereoVisualBands(
    interleaved: ShortArray,
    offset: Int,
    count: Int,
    step: Int,
  ): List<Float> {
    val bands = MutableList(PlaybackState.BAND_COUNT) { 0.14f }
    val sliceSize = max(2, count / PlaybackState.BAND_COUNT)
    for (b in 0 until PlaybackState.BAND_COUNT) {
      var peak = 0f
      val start = offset + b * sliceSize
      val end = min(interleaved.size, start + sliceSize)
      for (i in start until end step 6) {
        val v = abs(interleaved[i].toFloat()) / 32767f
        if (v > peak) peak = v
      }
      val emphasis = if (b % 16 == step) 0.14f else 0f
      bands[b] = (peak * 1.18f + emphasis).coerceIn(0.14f, 1.0f)
    }
    return bands
  }

  private fun writeStereoWavFile(file: File, samples: ShortArray, sampleRate: Int) {
    FileOutputStream(file).use { out ->
      out.write(buildStereoWavByteArray(samples, sampleRate))
    }
  }

  private fun buildStereoWavByteArray(samples: ShortArray, sampleRate: Int): ByteArray {
    val dataSize = samples.size * 2
    val totalDataLen = 36 + dataSize
    val baos = ByteArrayOutputStream(44 + dataSize)
    val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
    header.put("RIFF".toByteArray(Charsets.US_ASCII))
    header.putInt(totalDataLen)
    header.put("WAVE".toByteArray(Charsets.US_ASCII))
    header.put("fmt ".toByteArray(Charsets.US_ASCII))
    header.putInt(16)
    header.putShort(1)
    header.putShort(2)
    header.putInt(sampleRate)
    header.putInt(sampleRate * 4)
    header.putShort(4)
    header.putShort(16)
    header.put("data".toByteArray(Charsets.US_ASCII))
    header.putInt(dataSize)
    baos.write(header.array())

    val pcmBuffer = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
    for (s in samples) {
      pcmBuffer.putShort(s)
    }
    baos.write(pcmBuffer.array())
    return baos.toByteArray()
  }

  companion object {
    private const val TAG = "BattleAudioEngine"
    const val SAMPLE_RATE_STANDARD = 44100
    const val SAMPLE_RATE_MASTER = 48000
  }
}
