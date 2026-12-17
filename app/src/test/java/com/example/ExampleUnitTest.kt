package com.example

import com.example.audio.AudioStem
import com.example.audio.BattleAudioEngine
import com.example.audio.PlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun battleAudioEngine_stemTogglesAndResetWork() {
    val engine = BattleAudioEngine()
    try {
      assertTrue(engine.playbackState.value.stemMix.drums)
      assertTrue(engine.playbackState.value.stemMix.bass)
      assertTrue(engine.playbackState.value.stemMix.choir)
      assertTrue(engine.playbackState.value.stemMix.lead)

      engine.toggleStem(AudioStem.DRUMS)
      assertFalse(engine.playbackState.value.stemMix.drums)
      assertTrue(engine.playbackState.value.stemMix.choir)

      engine.toggleStem(AudioStem.CHOIR)
      assertFalse(engine.playbackState.value.stemMix.choir)

      engine.resetStems()
      assertTrue(engine.playbackState.value.stemMix.drums)
      assertTrue(engine.playbackState.value.stemMix.choir)
    } finally {
      engine.release()
    }
  }

  @Test
  fun playbackState_hasSunoWaveformAndBandsDefaults() {
    val state = PlaybackState()
    assertEquals(PlaybackState.WAVEFORM_COUNT, state.waveformPeaks.size)
    assertEquals(PlaybackState.BAND_COUNT, state.spectrumBands.size)
  }
}
