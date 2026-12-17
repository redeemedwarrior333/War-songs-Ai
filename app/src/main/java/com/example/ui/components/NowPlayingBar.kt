package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.PlaybackState
import com.example.model.BattleTrack
import com.example.ui.theme.AzureRune
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.ForgedSurfaceElevated
import com.example.ui.theme.IvoryText
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.RadiantAmber
import com.example.ui.theme.SubtleOutline
import com.example.ui.theme.UnplayedWaveformDark

fun coverArtDrawableForKey(key: String): Int =
  when (key) {
    "valkyrie" -> R.drawable.img_album_valkyrie
    "forge" -> R.drawable.img_forge_banner
    else -> R.drawable.img_album_obsidian
  }

fun formatDurationMs(ms: Long): String {
  val totalSec = (ms / 1000L).coerceAtLeast(0L)
  val mins = totalSec / 60L
  val secs = totalSec % 60L
  return "%d:%02d".format(mins, secs)
}

@Composable
fun SpectrumVisualizer(
  bands: List<Float>,
  isPlaying: Boolean,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    val barCount = bands.size.coerceAtLeast(1)
    val gap = 3.dp.toPx()
    val totalGap = gap * (barCount - 1)
    val barWidth = ((size.width - totalGap) / barCount).coerceAtLeast(2f)
    bands.forEachIndexed { idx, rawAmp ->
      val amp = if (isPlaying) rawAmp.coerceIn(0.14f, 1f) else 0.14f
      val barHeight = size.height * amp
      val x = idx * (barWidth + gap)
      val y = (size.height - barHeight) / 2f
      drawRoundRect(
        brush =
          Brush.verticalGradient(
            colors = listOf(RadiantAmber, BurnishedGold, EmberCrimson),
          ),
        topLeft = Offset(x, y),
        size = Size(barWidth, barHeight),
        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
      )
    }
  }
}

@Composable
fun WaveformScrubber(
  peaks: List<Float>,
  progress: Float,
  onSeek: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val clampedProgress = progress.coerceIn(0f, 1f)
  Canvas(
    modifier =
      modifier
        .pointerInput(Unit) {
          detectTapGestures { offset ->
            val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 0.99f)
            onSeek(frac)
          }
        }
        .pointerInput(Unit) {
          detectHorizontalDragGestures { change, _ ->
            change.consume()
            val frac = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 0.99f)
            onSeek(frac)
          }
        },
  ) {
    val bars = peaks.ifEmpty { List(48) { 0.3f } }
    val count = bars.size
    val gap = 2.5.dp.toPx()
    val totalGap = gap * (count - 1)
    val barWidth = ((size.width - totalGap) / count).coerceAtLeast(2f)
    val playheadX = size.width * clampedProgress

    bars.forEachIndexed { idx, amp ->
      val h = (size.height * amp.coerceIn(0.16f, 1.0f)).coerceAtLeast(4.dp.toPx())
      val x = idx * (barWidth + gap)
      val y = (size.height - h) / 2f
      val isPlayed = (idx.toFloat() / count.toFloat()) <= clampedProgress
      drawRoundRect(
        brush =
          if (isPlayed) {
            Brush.verticalGradient(listOf(RadiantAmber, BurnishedGold))
          } else {
            Brush.verticalGradient(listOf(SubtleOutline.copy(alpha = 0.85f), UnplayedWaveformDark))
          },
        topLeft = Offset(x, y),
        size = Size(barWidth, h),
        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
      )
    }

    // Glowing Suno-style playhead indicator line
    drawLine(
      color = IvoryText,
      start = Offset(playheadX, 0f),
      end = Offset(playheadX, size.height),
      strokeWidth = 2.dp.toPx(),
    )
  }
}

@Composable
fun NowPlayingBar(
  track: BattleTrack,
  playbackState: PlaybackState,
  onTogglePlay: () -> Unit,
  onOpenDetail: () -> Unit,
  onQuickShare: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val animatedProgress by
    animateFloatAsState(
      targetValue = playbackState.progress.coerceIn(0f, 1f),
      animationSpec = tween(durationMillis = 120),
      label = "playback_progress",
    )

  Surface(
    color = ForgedSurfaceElevated,
    shape = RoundedCornerShape(18.dp),
    tonalElevation = 8.dp,
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 6.dp)
        .border(
          1.dp,
          if (playbackState.isPlaying) BurnishedGold.copy(alpha = 0.72f) else SubtleOutline,
          RoundedCornerShape(18.dp),
        )
        .clickable { onOpenDetail() }
        .testTag("now_playing_bar"),
  ) {
    Column {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box {
          Image(
            painter = painterResource(id = coverArtDrawableForKey(track.coverArtKey)),
            contentDescription = "${track.title} artwork",
            contentScale = ContentScale.Crop,
            modifier =
              Modifier.size(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, BurnishedGold.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
          )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = track.title,
              style = MaterialTheme.typography.titleMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            Surface(
              color = AzureRune.copy(alpha = 0.18f),
              shape = RoundedCornerShape(6.dp),
            ) {
              Text(
                text = playbackState.currentSection,
                style = MaterialTheme.typography.labelSmall,
                color = AzureRune,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
              )
            }
          }
          Spacer(modifier = Modifier.height(3.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text =
                if (playbackState.durationMs > 0L) {
                  "${formatDurationMs(playbackState.positionMs)} / ${formatDurationMs(playbackState.durationMs)}"
                } else {
                  "${track.bpm} BPM • ${track.musicalKey}"
                },
              style = MonoMetricStyle,
              color = BurnishedGold,
              maxLines = 1,
            )
            SpectrumVisualizer(
              bands = playbackState.spectrumBands.take(12),
              isPlaying = playbackState.isPlaying,
              modifier = Modifier.width(68.dp).height(14.dp),
            )
          }
        }
        IconButton(
          onClick = onQuickShare,
          modifier = Modifier.size(48.dp).testTag("mini_player_share_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Share,
            contentDescription = "Share track",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(
          onClick = onTogglePlay,
          modifier =
            Modifier.size(48.dp)
              .clip(CircleShape)
              .background(BurnishedGold)
              .testTag("mini_player_play_button"),
        ) {
          Icon(
            imageVector = if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = if (playbackState.isPlaying) "Pause track" else "Play track",
            tint = ObsidianVoid,
          )
        }
      }
      LinearProgressIndicator(
        progress = { animatedProgress },
        color = BurnishedGold,
        trackColor = SubtleOutline,
        modifier = Modifier.fillMaxWidth().height(3.dp),
      )
    }
  }
}
