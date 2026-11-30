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

data class PlaybackState(
  val activeTrackId: String? = null,
  val activeTrackTitle: String = "",
  val isPlaying: Boolean = false,
  val progress: Float = 0f,
  val currentStep: Int = 0,
  val spectrumBands: List<Float> = List(16) { 0.12f },
  val errorMessage: String? = null,
)

class BattleAudioEngine {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private var playbackJob: Job? = null
  private var currentAudioTrack: AudioTrack? = null
  private var cachedTrackId: String? = null
  private var cachedSamples: ShortArray = ShortArray(0)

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

  fun playTrack(track: BattleTrack) {
    stopInternal()
    _playbackState.value =
      PlaybackState(
        activeTrackId = track.id,
        activeTrackTitle = track.title,
        isPlaying = true,
        progress = 0f,
        currentStep = 0,
        spectrumBands = List(16) { 0.25f },
      )

    playbackJob =
      scope.launch {
        try {
          val pcmSamples =
            if (cachedTrackId == track.id && cachedSamples.isNotEmpty()) {
              cachedSamples
            } else {
              synthesizeBattlePcm(track, SAMPLE_RATE_STANDARD).also {
                cachedTrackId = track.id
                cachedSamples = it
              }
            }

          val minBuffer =
            AudioTrack.getMinBufferSize(
              SAMPLE_RATE_STANDARD,
              AudioFormat.CHANNEL_OUT_MONO,
              AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(4096)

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
                  .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                  .build()
              )
              .setBufferSizeInBytes(minBuffer * 2)
              .setTransferMode(AudioTrack.MODE_STREAM)
              .build()

          currentAudioTrack = audioTrack
          audioTrack.play()

          val chunkSize = 1024
          var offset = 0
          val total = pcmSamples.size
          val stepCount = 16

          while (isActive && offset < total) {
            val count = min(chunkSize, total - offset)
            audioTrack.write(pcmSamples, offset, count)

            val progress = offset.toFloat() / total.toFloat()
            val step = ((progress * 64f).toInt()) % stepCount
            val bands = computeVisualBands(pcmSamples, offset, count, step)

            _playbackState.value =
              _playbackState.value.copy(
                isPlaying = true,
                progress = progress,
                currentStep = step,
                spectrumBands = bands,
              )
            offset += count
          }

          _playbackState.value =
            _playbackState.value.copy(
              isPlaying = false,
              progress = 0f,
              currentStep = 0,
              spectrumBands = List(16) { 0.12f },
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
        spectrumBands = List(16) { 0.12f },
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
      val samples = synthesizeBattlePcm(track, sampleRate)
      val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
      val safeName =
        track.title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank {
          "battle_track"
        }
      val file = File(exportsDir, "${safeName}_${format.name.lowercase()}.wav")
      writeWavFile(file, samples, sampleRate)
      val sizeKb = max(1L, file.length() / 1024L)
      file to sizeKb
    }

  suspend fun exportTrackWavBytes(track: BattleTrack, format: ExportFormat): ByteArray =
    withContext(Dispatchers.Default) {
      val sampleRate =
        if (format == ExportFormat.WAV_16_44) SAMPLE_RATE_STANDARD else SAMPLE_RATE_MASTER
      val samples = synthesizeBattlePcm(track, sampleRate)
      buildWavByteArray(samples, sampleRate)
    }

  private fun synthesizeBattlePcm(track: BattleTrack, sampleRate: Int): ShortArray {
    val bpm = track.bpm.coerceIn(50L, 220L).toDouble()
    val secondsPerBeat = 60.0 / bpm
    val stepDurationSec = secondsPerBeat / 4.0 // 16th-note step
    val targetSeconds = track.durationSeconds.coerceIn(12L, 48L).toDouble()
    val totalSteps = max(32, (targetSeconds / stepDurationSec).toInt())
    val totalSamples = (totalSteps * stepDurationSec * sampleRate).toInt()
    val mix = DoubleArray(totalSamples)

    val scale = track.scaleIntervals.ifEmpty { listOf(0L, 2L, 3L, 5L, 7L, 8L, 10L) }
    val chords = track.chordProgression.ifEmpty { listOf(0L, 5L, 3L, 4L) }
    val kicks = BattleTrack.normalizePattern16(track.drumKickPattern)
    val snares = BattleTrack.normalizePattern16(track.drumSnarePattern)
    val hats = BattleTrack.normalizePattern16(track.drumHatPattern)
    val melody = BattleTrack.normalizePattern16(track.melodyNotes)
    val arp = BattleTrack.normalizePattern16(track.arpNotes)

    val rootMidi = track.rootMidiNote.coerceIn(24L, 60L).toInt()
    val brassAmt = track.brassIntensity.coerceIn(0.0, 1.0)
    val choirAmt = track.choirPadDepth.coerceIn(0.0, 1.0)
    val bassAmt = track.subBassWeight.coerceIn(0.0, 1.0)
    val drive = 1.0 + track.distortionDrive.coerceIn(0.0, 1.0) * 1.4

    var noiseSeed = 133742L

    for (stepIdx in 0 until totalSteps) {
      val stepInBar = stepIdx % 16
      val barIdx = (stepIdx / 16) % chords.size
      val chordDegree = chords[barIdx].toInt()
      val startSample = (stepIdx * stepDurationSec * sampleRate).toInt()

      // 1. War Taiko / Kick Drum
      val kickVel = kicks[stepInBar].coerceIn(0L, 100L) / 100.0
      if (kickVel > 0.05) {
        val len = min((0.36 * sampleRate).toInt(), totalSamples - startSample)
        var phase = 0.0
        for (i in 0 until len) {
          val t = i.toDouble() / sampleRate
          val freq = 40.0 + 95.0 * exp(-t * 28.0)
          phase += 2.0 * PI * freq / sampleRate
          val env = exp(-t * 8.5) * kickVel * (0.55 + 0.45 * bassAmt)
          mix[startSample + i] += sin(phase) * env * 0.72
        }
      }

      // 2. Battle Anvil / Snare
      val snareVel = snares[stepInBar].coerceIn(0L, 100L) / 100.0
      if (snareVel > 0.05) {
        val len = min((0.24 * sampleRate).toInt(), totalSamples - startSample)
        for (i in 0 until len) {
          val t = i.toDouble() / sampleRate
          noiseSeed = (noiseSeed * 6364136223846793005L + 1442695040888963407L)
          val white = ((noiseSeed ushr 33).toInt() / 1073741824.0) - 1.0
          val ring = sin(2.0 * PI * 195.0 * t) * 0.45 + sin(2.0 * PI * 340.0 * t) * 0.25
          val env = exp(-t * 16.0) * snareVel
          mix[startSample + i] += (white * 0.65 + ring * 0.55) * env * 0.45
        }
      }

      // 3. War Shaker / Hi-hat
      val hatVel = hats[stepInBar].coerceIn(0L, 100L) / 100.0
      if (hatVel > 0.05) {
        val len = min((0.08 * sampleRate).toInt(), totalSamples - startSample)
        for (i in 0 until len) {
          val t = i.toDouble() / sampleRate
          noiseSeed = (noiseSeed * 6364136223846793005L + 1442695040888963407L)
          val white = ((noiseSeed ushr 33).toInt() / 1073741824.0) - 1.0
          val metallic = sin(2.0 * PI * 6400.0 * t) * 0.3
          val env = exp(-t * 48.0) * hatVel
          mix[startSample + i] += (white * 0.7 + metallic) * env * 0.16
        }
      }

      // 4. Choir & Sub-Bass Pad at start of each bar
      if (stepInBar == 0) {
        val barLen = min((stepDurationSec * 16.0 * sampleRate).toInt(), totalSamples - startSample)
        val rootNote = scaleDegreeToMidi(rootMidi, chordDegree, scale)
        val fifthNote = scaleDegreeToMidi(rootMidi, chordDegree + 4, scale)
        val octaveNote = rootNote + 12
        val fRoot = midiToFreq(rootNote)
        val fFifth = midiToFreq(fifthNote)
        val fOctave = midiToFreq(octaveNote)
        val fBass = midiToFreq(rootNote - 12)

        for (i in 0 until barLen) {
          val t = i.toDouble() / sampleRate
          val normT = i.toDouble() / barLen
          val padEnv =
            min(1.0, normT / 0.18) * min(1.0, (1.0 - normT) / 0.15 + 0.05)
          val choirWave =
            (sin(2.0 * PI * fRoot * t) +
              0.7 * sin(2.0 * PI * fFifth * t) +
              0.55 * sin(2.0 * PI * fOctave * t) +
              0.25 * sin(2.0 * PI * fOctave * 1.004 * t)) * 0.24 * choirAmt * padEnv
          val subWave =
            (sin(2.0 * PI * fBass * t) + 0.3 * sin(4.0 * PI * fBass * t)) *
              0.32 * bassAmt * padEnv
          mix[startSample + i] += choirWave + subWave
        }
      }

      // 5. Ostinato Arp Strings
      val arpDeg = arp[stepInBar].toInt()
      if (arpDeg >= 0) {
        val arpMidi = scaleDegreeToMidi(rootMidi + 12, chordDegree + arpDeg, scale)
        val freq = midiToFreq(arpMidi)
        val len = min((stepDurationSec * 1.35 * sampleRate).toInt(), totalSamples - startSample)
        for (i in 0 until len) {
          val t = i.toDouble() / sampleRate
          val env = min(1.0, t / 0.008) * exp(-t * 9.0)
          val sawApprox =
            (sin(2.0 * PI * freq * t) +
              0.5 * sin(4.0 * PI * freq * t) +
              0.28 * sin(6.0 * PI * freq * t)) * 0.22
          mix[startSample + i] += sawApprox * env * (0.35 + 0.45 * brassAmt)
        }
      }

      // 6. Heroic Brass Lead Motif
      val melDeg = melody[stepInBar].toInt()
      if (melDeg >= 0) {
        val melMidi = scaleDegreeToMidi(rootMidi + 24, chordDegree + melDeg, scale)
        val freq = midiToFreq(melMidi)
        val len = min((stepDurationSec * 2.2 * sampleRate).toInt(), totalSamples - startSample)
        for (i in 0 until len) {
          val t = i.toDouble() / sampleRate
          val attack = min(1.0, t / 0.025)
          val release = exp(-max(0.0, t - stepDurationSec * 0.7) * 5.0)
          val vibrato = 1.0 + 0.004 * sin(2.0 * PI * 5.5 * t)
          val f = freq * vibrato
          val brass =
            (sin(2.0 * PI * f * t) +
              0.62 * sin(4.0 * PI * f * t) +
              0.40 * sin(6.0 * PI * f * t) +
              0.22 * sin(8.0 * PI * f * t)) * 0.26
          mix[startSample + i] += brass * attack * release * (0.3 + 0.7 * brassAmt)
        }
      }
    }

    val output = ShortArray(totalSamples)
    for (i in 0 until totalSamples) {
      val saturated = tanh(mix[i] * drive)
      output[i] = (saturated * 29000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
    return output
  }

  private fun scaleDegreeToMidi(rootMidi: Int, degree: Int, scale: List<Long>): Int {
    val size = scale.size.coerceAtLeast(1)
    val octaveShift = Math.floorDiv(degree, size)
    val index = Math.floorMod(degree, size)
    return (rootMidi + octaveShift * 12 + scale[index].toInt()).coerceIn(24, 108)
  }

  private fun midiToFreq(midi: Int): Double = 440.0 * 2.0.pow((midi - 69) / 12.0)

  private fun computeVisualBands(
    samples: ShortArray,
    offset: Int,
    count: Int,
    step: Int,
  ): List<Float> {
    val bands = MutableList(16) { 0.15f }
    val sliceSize = max(1, count / 16)
    for (b in 0 until 16) {
      var peak = 0f
      val start = offset + b * sliceSize
      val end = min(samples.size, start + sliceSize)
      for (i in start until end step 4) {
        val v = abs(samples[i].toFloat()) / 32767f
        if (v > peak) peak = v
      }
      val emphasis = if (b == step) 0.18f else 0f
      bands[b] = (peak * 1.15f + emphasis).coerceIn(0.12f, 1.0f)
    }
    return bands
  }

  private fun writeWavFile(file: File, samples: ShortArray, sampleRate: Int) {
    FileOutputStream(file).use { out ->
      out.write(buildWavByteArray(samples, sampleRate))
    }
  }

  private fun buildWavByteArray(samples: ShortArray, sampleRate: Int): ByteArray {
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
    header.putShort(1) // Mono channel
    header.putInt(sampleRate)
    header.putInt(sampleRate * 2)
    header.putShort(2) // Block align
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
