package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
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

data class PlaybackState(
  val activeTrackId: String? = null,
  val activeTrackTitle: String = "",
  val isPlaying: Boolean = false,
  val progress: Float = 0f,
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
  val currentStep: Int = 0,
  val currentSection: String = ArrangementSection.INTRO.label,
  val spectrumBands: List<Float> = List(BAND_COUNT) { 0.12f },
  val errorMessage: String? = null,
) {
  companion object {
    const val BAND_COUNT = 24
  }
}

class BattleAudioEngine {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private var playbackJob: Job? = null
  private var currentAudioTrack: AudioTrack? = null
  private var cachedTrackId: String? = null
  private var cachedStereoSamples: ShortArray = ShortArray(0)
  private var cachedSectionMap: List<ArrangementSection> = emptyList()
  private var cachedDurationMs: Long = 0L

  @Volatile private var pendingSeekFraction: Float? = null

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
    stopInternal()
    pendingSeekFraction = null
    val initialDurationMs = track.durationSeconds.coerceIn(12L, 60L) * 1000L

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
        spectrumBands = List(PlaybackState.BAND_COUNT) { 0.22f },
      )

    playbackJob =
      scope.launch {
        try {
          val (stereoSamples, sections) =
            if (cachedTrackId == track.id && cachedStereoSamples.isNotEmpty()) {
              cachedStereoSamples to cachedSectionMap
            } else {
              val rendered = synthesizeBattleStereoPcm(track, SAMPLE_RATE_STANDARD)
              cachedTrackId = track.id
              cachedStereoSamples = rendered.first
              cachedSectionMap = rendered.second
              cachedDurationMs = ((rendered.first.size / 2L) * 1000L) / SAMPLE_RATE_STANDARD
              rendered
            }

          val totalFrames = stereoSamples.size / 2
          val durationMs = ((totalFrames.toLong()) * 1000L) / SAMPLE_RATE_STANDARD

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
          var frameOffset = 0
          var smoothedBands = MutableList(PlaybackState.BAND_COUNT) { 0.14f }

          while (isActive && frameOffset < totalFrames) {
            pendingSeekFraction?.let { seekFrac ->
              pendingSeekFraction = null
              frameOffset = (seekFrac * totalFrames).toInt().coerceIn(0, max(0, totalFrames - 1))
              audioTrack.pause()
              audioTrack.flush()
              audioTrack.play()
            }

            val framesToWrite = min(chunkFrames, totalFrames - frameOffset)
            audioTrack.write(stereoSamples, frameOffset * 2, framesToWrite * 2)

            val progress = frameOffset.toFloat() / totalFrames.toFloat()
            val posMs = (progress * durationMs).toLong()
            val barIdx =
              if (sections.isNotEmpty()) {
                (progress * sections.size).toInt().coerceIn(0, sections.lastIndex)
              } else {
                0
              }
            val section = sections.getOrElse(barIdx) { ArrangementSection.DROP }
            val step = ((progress * sections.size * 16f).toInt()) % 16

            val rawBands = computeStereoVisualBands(stereoSamples, frameOffset * 2, framesToWrite * 2, step)
            for (b in smoothedBands.indices) {
              smoothedBands[b] = (smoothedBands[b] * 0.42f + rawBands[b] * 0.58f).coerceIn(0.12f, 1.0f)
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
              spectrumBands = List(PlaybackState.BAND_COUNT) { 0.12f },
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

  fun pausePlayback() {
    stopInternal()
    _playbackState.value =
      _playbackState.value.copy(
        isPlaying = false,
        spectrumBands = List(PlaybackState.BAND_COUNT) { 0.12f },
      )
  }

  fun stopPlayback() {
    stopInternal()
    _playbackState.value = PlaybackState()
  }

  private fun stopInternal() {
    playbackJob?.cancel()
    playbackJob = null
    releaseAudioTrack()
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
      val sampleRate =
        when (format) {
          ExportFormat.WAV_16_44 -> SAMPLE_RATE_STANDARD
          ExportFormat.WAV_24_48, ExportFormat.STEMS_PACK -> SAMPLE_RATE_MASTER
        }
      val (samples, _) = synthesizeBattleStereoPcm(track, sampleRate)
      val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
      val safeName =
        track.title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank {
          "battle_track"
        }
      val file = File(exportsDir, "${safeName}_${format.name.lowercase()}.wav")
      writeStereoWavFile(file, samples, sampleRate)
      val sizeKb = max(1L, file.length() / 1024L)
      file to sizeKb
    }

  suspend fun exportTrackWavBytes(track: BattleTrack, format: ExportFormat): ByteArray =
    withContext(Dispatchers.Default) {
      val sampleRate =
        if (format == ExportFormat.WAV_16_44) SAMPLE_RATE_STANDARD else SAMPLE_RATE_MASTER
      val (samples, _) = synthesizeBattleStereoPcm(track, sampleRate)
      buildStereoWavByteArray(samples, sampleRate)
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

    val verse1Bars = max(1, remaining / 3)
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

  private fun synthesizeBattleStereoPcm(
    track: BattleTrack,
    sampleRate: Int,
  ): Pair<ShortArray, List<ArrangementSection>> {
    val bpm = track.bpm.coerceIn(50L, 220L).toDouble()
    val secondsPerBeat = 60.0 / bpm
    val stepDurationSec = secondsPerBeat / 4.0 // 16th note
    val targetSeconds = track.durationSeconds.coerceIn(20L, 52L).toDouble()
    val rawBars = max(4, (targetSeconds / (stepDurationSec * 16.0)).toInt())
    val totalBars = rawBars.coerceIn(4, 24)
    val totalSteps = totalBars * 16
    val totalFrames = (totalSteps * stepDurationSec * sampleRate).toInt()

    val mixL = DoubleArray(totalFrames)
    val mixR = DoubleArray(totalFrames)
    val dryWetBusL = DoubleArray(totalFrames)
    val dryWetBusR = DoubleArray(totalFrames)
    val sidechainDuck = DoubleArray(totalFrames) { 1.0 }

    val sections = buildArrangementSections(totalBars)

    val scale = track.scaleIntervals.ifEmpty { listOf(0L, 2L, 3L, 5L, 7L, 8L, 10L) }
    val chords = track.chordProgression.ifEmpty { listOf(0L, 5L, 3L, 4L) }
    val kicks = BattleTrack.normalizePattern16(track.drumKickPattern)
    val snares = BattleTrack.normalizePattern16(track.drumSnarePattern)
    val hats = BattleTrack.normalizePattern16(track.drumHatPattern)
    val melody = BattleTrack.normalizePattern16(track.melodyNotes)
    val arp = BattleTrack.normalizePattern16(track.arpNotes)

    val rootMidi = track.rootMidiNote.coerceIn(28L, 56L).toInt()
    val brassAmt = track.brassIntensity.coerceIn(0.0, 1.0)
    val choirAmt = if (track.instrumentalOnly) 0.18 else track.choirPadDepth.coerceIn(0.0, 1.0)
    val bassAmt = track.subBassWeight.coerceIn(0.0, 1.0)
    val drive = 1.0 + track.distortionDrive.coerceIn(0.0, 1.0) * 1.15

    val genreLower = "${track.genre} ${track.styleTags}".lowercase()
    val isSynthStyle = "synth" in genreLower || "valkyrie" in genreLower || "cyber" in genreLower || "808" in genreLower
    val isMetalStyle = "metal" in genreLower || "rock" in genreLower || "guitar" in genreLower

    var noiseSeed = (track.title.hashCode().toLong() shl 16) xor 0x5DEECE66DL

    for (stepIdx in 0 until totalSteps) {
      val stepInBar = stepIdx % 16
      val barIdx = stepIdx / 16
      val section = sections.getOrElse(barIdx) { ArrangementSection.DROP }
      val chordDegree = chords[barIdx % chords.size].toInt()
      val startFrame = (stepIdx * stepDurationSec * sampleRate).toInt()

      val drumsEnabled = section == ArrangementSection.VERSE || section == ArrangementSection.DROP ||
        (section == ArrangementSection.BRIDGE && stepInBar == 0)
      val fullEnergy = section == ArrangementSection.DROP
      val isBuild = section == ArrangementSection.BUILD

      // Crash cymbal impact on Drop & Final Outro entry
      if (stepInBar == 0 && (section == ArrangementSection.DROP || section == ArrangementSection.OUTRO)) {
        val crashLen = min((1.6 * sampleRate).toInt(), totalFrames - startFrame)
        for (i in 0 until crashLen) {
          val t = i.toDouble() / sampleRate
          noiseSeed = noiseSeed * 6364136223846793005L + 1442695040888963407L
          val white = ((noiseSeed ushr 33).toInt() / 1073741824.0) - 1.0
          val shimmer = sin(2.0 * PI * 4200.0 * t) * 0.18 + sin(2.0 * PI * 6850.0 * t) * 0.14
          val env = exp(-t * 2.8) * 0.24
          val sample = (white * 0.72 + shimmer) * env
          mixL[startFrame + i] += sample * 0.85
          mixR[startFrame + i] += sample * 1.12
        }
      }

      // Rising noise + pitch riser in BUILD section
      if (isBuild && stepInBar == 0) {
        val buildFrames = min((stepDurationSec * 16.0 * sampleRate).toInt(), totalFrames - startFrame)
        var riserPhase = 0.0
        for (i in 0 until buildFrames) {
          val norm = i.toDouble() / buildFrames.coerceAtLeast(1)
          noiseSeed = noiseSeed * 6364136223846793005L + 1442695040888963407L
          val white = ((noiseSeed ushr 33).toInt() / 1073741824.0) - 1.0
          val freq = 180.0 * 2.0.pow(norm * 2.6)
          riserPhase += 2.0 * PI * freq / sampleRate
          val riserEnv = norm * norm * (if (norm > 0.94) 0.2 else 1.0)
          val s = (sin(riserPhase) * 0.22 + white * 0.26) * riserEnv
          mixL[startFrame + i] += s * (0.7 + 0.3 * sin(norm * 14.0))
          mixR[startFrame + i] += s * (0.7 - 0.3 * sin(norm * 14.0))
        }
      }

      // 1. Punchy Taiko / 808 Kick with Sidechain Pumping
      val kickVel =
        when {
          isBuild -> if (stepInBar < 12 && stepInBar % 2 == 0) (45 + stepInBar * 4) / 100.0 else 0.0
          drumsEnabled -> kicks[stepInBar].coerceIn(0L, 100L) / 100.0
          else -> 0.0
        }
      if (kickVel > 0.05) {
        val kickSec = if (isSynthStyle) 0.42 else 0.34
        val len = min((kickSec * sampleRate).toInt(), totalFrames - startFrame)
        var phase = 0.0
        for (i in 0 until len) {
          val t = i.toDouble() / sampleRate
          val startFreq = if (isSynthStyle) 135.0 else 112.0
          val tailFreq = if (isSynthStyle) 42.0 else 48.0
          val freq = tailFreq + startFreq * exp(-t * 32.0)
          phase += 2.0 * PI * freq / sampleRate
          val click = exp(-t * 140.0) * 0.35
          val body = sin(phase) * exp(-t * 7.2)
          val s = (body + click) * kickVel * (0.58 + 0.42 * bassAmt) * 0.78
          mixL[startFrame + i] += s
          mixR[startFrame + i] += s

          // Mark sidechain duck curve
          val scDepth = (0.36 * kickVel * (0.5 + 0.5 * bassAmt)) * exp(-t * 11.0)
          val duck = (1.0 - scDepth).coerceIn(0.55, 1.0)
          if (duck < sidechainDuck[startFrame + i]) {
            sidechainDuck[startFrame + i] = duck
          }
        }
      }

      // 2. Anvil Snare & Escalating Pre-Drop Snare Rolls
      val snareVel =
        when {
          isBuild -> (0.38 + (stepInBar / 16.0) * 0.62)
          drumsEnabled -> snares[stepInBar].coerceIn(0L, 100L) / 100.0
          else -> 0.0
        }
      if (snareVel > 0.05) {
        val hitOffsets = if (isBuild && stepInBar >= 12) listOf(0, (stepDurationSec * 0.5 * sampleRate).toInt()) else listOf(0)
        for (subOffset in hitOffsets) {
          val hitStart = startFrame + subOffset
          if (hitStart >= totalFrames) continue
          val len = min((0.23 * sampleRate).toInt(), totalFrames - hitStart)
          for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            noiseSeed = noiseSeed * 6364136223846793005L + 1442695040888963407L
            val white = ((noiseSeed ushr 33).toInt() / 1073741824.0) - 1.0
            val body = sin(2.0 * PI * 188.0 * t * (1.0 + 0.35 * exp(-t * 40.0))) * 0.52
            val ring = sin(2.0 * PI * 360.0 * t) * 0.20
            val env = exp(-t * 15.0) * snareVel
            val s = (white * 0.62 + body + ring) * env * 0.42
            mixL[hitStart + i] += s * 0.96
            mixR[hitStart + i] += s * 1.04
            dryWetBusL[hitStart + i] += s * 0.35
            dryWetBusR[hitStart + i] += s * 0.38
          }
        }
      }

      // 3. Crisp Stereo War Hi-Hats & Percussion Shimmer
      val hatVel =
        when {
          section == ArrangementSection.INTRO && stepInBar % 4 == 0 -> 0.35
          drumsEnabled -> hats[stepInBar].coerceIn(0L, 100L) / 100.0
          else -> 0.0
        }
      if (hatVel > 0.05) {
        val len = min((0.075 * sampleRate).toInt(), totalFrames - startFrame)
        val panR = if (stepInBar % 2 == 0) 1.15 else 0.72
        val panL = 2.0 - panR
        for (i in 0 until len) {
          val t = i.toDouble() / sampleRate
          noiseSeed = noiseSeed * 6364136223846793005L + 1442695040888963407L
          val white = ((noiseSeed ushr 33).toInt() / 1073741824.0) - 1.0
          val metallic = sin(2.0 * PI * 7200.0 * t) * 0.24
          val env = exp(-t * 52.0) * hatVel
          val s = (white * 0.68 + metallic) * env * 0.14
          mixL[startFrame + i] += s * panL
          mixR[startFrame + i] += s * panR
        }
      }

      // 4. Formant Vocal Choir + Stereo Supersaw Pad + Sidechained Sub-Bass
      if (stepInBar == 0 && section != ArrangementSection.BUILD) {
        val barLen = min((stepDurationSec * 16.0 * sampleRate).toInt(), totalFrames - startFrame)
        val rootNote = scaleDegreeToMidi(rootMidi, chordDegree, scale)
        val thirdNote = scaleDegreeToMidi(rootMidi, chordDegree + 2, scale)
        val fifthNote = scaleDegreeToMidi(rootMidi, chordDegree + 4, scale)
        val octaveNote = rootNote + 12

        val fRoot = midiToFreq(rootNote)
        val fThird = midiToFreq(thirdNote)
        val fFifth = midiToFreq(fifthNote)
        val fOct = midiToFreq(octaveNote)
        val fBass = midiToFreq(rootNote - 12)

        val padScale =
          when (section) {
            ArrangementSection.INTRO -> 0.75
            ArrangementSection.DROP -> 1.18
            ArrangementSection.BRIDGE -> 0.95
            ArrangementSection.OUTRO -> 0.85
            else -> 0.82
          }
        val useBass = section != ArrangementSection.INTRO

        for (i in 0 until barLen) {
          val frame = startFrame + i
          val t = i.toDouble() / sampleRate
          val normT = i.toDouble() / barLen.coerceAtLeast(1)
          val fadeOut =
            if (section == ArrangementSection.OUTRO) (1.0 - normT).pow(1.4)
            else min(1.0, (1.0 - normT) / 0.10 + 0.08)
          val padEnv = min(1.0, normT / 0.14) * fadeOut
          val duck = sidechainDuck[frame]

          // Vocal Formant "Ah / Oh" shimmer (adds 2nd & 3rd spectral peaks via detuned voices)
          val vowelSweep = sin(2.0 * PI * 0.25 * t)
          val choirL =
            (sin(2.0 * PI * fRoot * 0.997 * t) +
              0.72 * sin(2.0 * PI * fThird * 1.003 * t) +
              0.68 * sin(2.0 * PI * fFifth * t) +
              0.45 * sin(2.0 * PI * fOct * 0.996 * t) +
              0.18 * sin(2.0 * PI * fOct * (2.0 + 0.12 * vowelSweep) * t)) *
              0.20 * choirAmt * padEnv * padScale * duck

          val choirR =
            (sin(2.0 * PI * fRoot * 1.003 * t) +
              0.72 * sin(2.0 * PI * fThird * 0.997 * t) +
              0.68 * sin(2.0 * PI * fFifth * 1.002 * t) +
              0.45 * sin(2.0 * PI * fOct * 1.004 * t) +
              0.18 * sin(2.0 * PI * fOct * (2.0 - 0.12 * vowelSweep) * t)) *
              0.20 * choirAmt * padEnv * padScale * duck

          val subVal =
            if (useBass) {
              (sin(2.0 * PI * fBass * t) + 0.28 * sin(4.0 * PI * fBass * t)) *
                0.34 * bassAmt * padEnv * (if (fullEnergy) 1.15 else 0.9) * duck
            } else {
              0.0
            }

          mixL[frame] += choirL + subVal
          mixR[frame] += choirR + subVal
          dryWetBusL[frame] += choirL * 0.45
          dryWetBusR[frame] += choirR * 0.45
        }
      }

      // 5. Stereo Ping-Pong Ostinato Arp Strings / Analog Pluck
      val arpDeg = arp[stepInBar].toInt()
      if (arpDeg >= 0 && section != ArrangementSection.OUTRO) {
        val arpOctaveShift = if (fullEnergy && barIdx % 2 == 1) 24 else 12
        val arpMidi = scaleDegreeToMidi(rootMidi + arpOctaveShift, chordDegree + arpDeg, scale)
        val freq = midiToFreq(arpMidi)
        val len = min((stepDurationSec * 1.45 * sampleRate).toInt(), totalFrames - startFrame)
        val arpScale =
          when (section) {
            ArrangementSection.INTRO -> 0.45
            ArrangementSection.DROP -> 0.95
            ArrangementSection.BRIDGE -> 0.55
            else -> 0.72
          }
        val panPos = (stepInBar % 4) / 3.0 // sweeps L -> R cleanly
        val gainL = 1.15 - 0.55 * panPos
        val gainR = 0.60 + 0.55 * panPos

        for (i in 0 until len) {
          val t = i.toDouble() / sampleRate
          val env = min(1.0, t / 0.006) * exp(-t * 8.5)
          val pluck =
            (sin(2.0 * PI * freq * t) +
              0.52 * sin(4.0 * PI * freq * t) +
              0.28 * sin(6.0 * PI * freq * t) +
              0.12 * sin(8.0 * PI * freq * t)) * 0.19 * env * arpScale * (0.4 + 0.5 * brassAmt)
          mixL[startFrame + i] += pluck * gainL
          mixR[startFrame + i] += pluck * gainR
          dryWetBusL[startFrame + i] += pluck * gainR * 0.35
          dryWetBusR[startFrame + i] += pluck * gainL * 0.35
        }
      }

      // 6. Heroic Stereo Lead (Supersaw / French Horn / Distorted Guitar Riffs + Drop Harmony!)
      val melDeg = melody[stepInBar].toInt()
      if (melDeg >= 0 && section != ArrangementSection.INTRO && section != ArrangementSection.BUILD) {
        val melMidi = scaleDegreeToMidi(rootMidi + 24, chordDegree + melDeg, scale)
        val harmonyMidi = scaleDegreeToMidi(rootMidi + 24, chordDegree + melDeg + 2, scale) // 3rd above
        val freq = midiToFreq(melMidi)
        val harmFreq = midiToFreq(harmonyMidi)
        val sustainMul = if (section == ArrangementSection.OUTRO) 3.4 else 2.4
        val len = min((stepDurationSec * sustainMul * sampleRate).toInt(), totalFrames - startFrame)
        val leadGain =
          when (section) {
            ArrangementSection.DROP -> 1.15
            ArrangementSection.BRIDGE -> 0.85
            ArrangementSection.OUTRO -> 0.80
            else -> 0.78
          } * (0.35 + 0.65 * brassAmt)

        for (i in 0 until len) {
          val t = i.toDouble() / sampleRate
          val attack = min(1.0, t / 0.022)
          val release = exp(-max(0.0, t - stepDurationSec * 0.65) * (if (section == ArrangementSection.BRIDGE) 3.2 else 4.8))
          val vibrato = 1.0 + 0.0045 * sin(2.0 * PI * 5.6 * t)
          val fL = freq * vibrato * 0.9965
          val fR = freq * vibrato * 1.0035

          val rawL =
            (sin(2.0 * PI * fL * t) +
              0.64 * sin(4.0 * PI * fL * t) +
              0.42 * sin(6.0 * PI * fL * t) +
              0.24 * sin(8.0 * PI * fL * t))
          val rawR =
            (sin(2.0 * PI * fR * t) +
              0.64 * sin(4.0 * PI * fR * t) +
              0.42 * sin(6.0 * PI * fR * t) +
              0.24 * sin(8.0 * PI * fR * t))

          var voiceL = if (isMetalStyle) tanh(rawL * 1.45) else rawL
          var voiceR = if (isMetalStyle) tanh(rawR * 1.45) else rawR

          // In CHORUS DROP, add soaring 3rd harmony & octave shimmer
          if (fullEnergy) {
            val h = (sin(2.0 * PI * harmFreq * t) + 0.45 * sin(4.0 * PI * harmFreq * t)) * 0.34
            val oct = sin(4.0 * PI * freq * vibrato * t) * 0.22
            voiceL += h * 0.85 + oct
            voiceR += h * 1.15 + oct
          }

          val env = attack * release * leadGain * 0.24
          val sL = voiceL * env
          val sR = voiceR * env
          mixL[startFrame + i] += sL
          mixR[startFrame + i] += sR
          dryWetBusL[startFrame + i] += sL * 0.55
          dryWetBusR[startFrame + i] += sR * 0.55
        }
      }
    }

    // 7. Stereo Ping-Pong Dotted-8th Delay + Arena Hall Reverb Bus
    val delayTap1 = (stepDurationSec * 3.0 * sampleRate).toInt().coerceAtLeast(1) // dotted 8th
    val delayTap2 = (stepDurationSec * 6.0 * sampleRate).toInt().coerceAtLeast(1)
    val hallTap1 = (0.031 * sampleRate).toInt()
    val hallTap2 = (0.053 * sampleRate).toInt()
    val hallTap3 = (0.083 * sampleRate).toInt()

    for (i in 0 until totalFrames) {
      var wetL = 0.0
      var wetR = 0.0
      if (i >= delayTap1) {
        wetL += dryWetBusR[i - delayTap1] * 0.28
        wetR += dryWetBusL[i - delayTap1] * 0.25
      }
      if (i >= delayTap2) {
        wetL += dryWetBusL[i - delayTap2] * 0.14
        wetR += dryWetBusR[i - delayTap2] * 0.14
      }
      if (i >= hallTap1) {
        wetL += dryWetBusL[i - hallTap1] * 0.16
        wetR += dryWetBusR[i - hallTap1] * 0.15
      }
      if (i >= hallTap2) {
        wetL += dryWetBusR[i - hallTap2] * 0.12
        wetR += dryWetBusL[i - hallTap2] * 0.12
      }
      if (i >= hallTap3) {
        wetL += dryWetBusL[i - hallTap3] * 0.09
        wetR += dryWetBusR[i - hallTap3] * 0.09
      }
      mixL[i] += wetL
      mixR[i] += wetR
    }

    // 8. Smooth Outro Master Tail + Soft Mastering Limiter -> Interleaved Stereo ShortArray
    val fadeFrames = min((1.2 * sampleRate).toInt(), totalFrames / 8)
    var maxPeak = 0.001
    for (i in 0 until totalFrames) {
      val sL = tanh(mixL[i] * drive)
      val sR = tanh(mixR[i] * drive)
      mixL[i] = sL
      mixR[i] = sR
      val p = max(abs(sL), abs(sR))
      if (p > maxPeak) maxPeak = p
    }
    val normGain = (0.93 / maxPeak).coerceIn(0.6, 1.35)

    val output = ShortArray(totalFrames * 2)
    for (i in 0 until totalFrames) {
      val tailEnv =
        if (i > totalFrames - fadeFrames) {
          ((totalFrames - i).toDouble() / fadeFrames.coerceAtLeast(1)).coerceIn(0.0, 1.0)
        } else {
          1.0
        }
      val outL = (mixL[i] * normGain * tailEnv * 31000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
      val outR = (mixR[i] * normGain * tailEnv * 31000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
      output[i * 2] = outL
      output[i * 2 + 1] = outR
    }
    return output to sections
  }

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
      bands[b] = (peak * 1.18f + emphasis).coerceIn(0.12f, 1.0f)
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
    header.putInt(16) // PCM chunk size
    header.putShort(1) // PCM format
    header.putShort(2) // Stereo 2 channels
    header.putInt(sampleRate)
    header.putInt(sampleRate * 4) // Byte rate = sampleRate * channels * 2
    header.putShort(4) // Block align = channels * 2
    header.putShort(16) // Bits per sample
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
