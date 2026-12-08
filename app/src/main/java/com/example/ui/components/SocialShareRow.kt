package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.PlaybackState
import com.example.audio.SocialPlatform
import com.example.model.BattleTrack
import com.example.model.ExportFormat
import com.example.ui.theme.AzureRune
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.EmeraldShield
import com.example.ui.theme.ForgedSurface
import com.example.ui.theme.ForgedSurfaceElevated
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SpotifyGreen
import com.example.ui.theme.SubtleOutline
import com.example.ui.theme.YouTubeRed

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SocialShareRow(
  track: BattleTrack,
  onSharePlatform: (SocialPlatform) -> Unit,
  modifier: Modifier = Modifier,
) {
  FlowRow(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    PlatformShareChip(
      label = "YouTube",
      count = track.youtubeShares,
      accent = YouTubeRed,
      icon = Icons.Filled.SmartDisplay,
      testTag = "share_youtube_${track.id}",
      onClick = { onSharePlatform(SocialPlatform.YOUTUBE) },
    )
    PlatformShareChip(
      label = "Spotify",
      count = track.spotifyShares,
      accent = SpotifyGreen,
      icon = Icons.Filled.GraphicEq,
      testTag = "share_spotify_${track.id}",
      onClick = { onSharePlatform(SocialPlatform.SPOTIFY) },
    )
    PlatformShareChip(
      label = "Instagram",
      count = null,
      accent = Color(0xFFE1306C),
      icon = Icons.Filled.Public,
      testTag = "share_instagram_${track.id}",
      onClick = { onSharePlatform(SocialPlatform.INSTAGRAM) },
    )
    PlatformShareChip(
      label = "Share WAV",
      count = track.shareCount,
      accent = BurnishedGold,
      icon = Icons.Filled.Share,
      testTag = "share_general_${track.id}",
      onClick = { onSharePlatform(SocialPlatform.GENERAL) },
    )
  }
}

@Composable
private fun PlatformShareChip(
  label: String,
  count: Long?,
  accent: Color,
  icon: ImageVector,
  testTag: String,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    color = accent.copy(alpha = 0.14f),
    shape = RoundedCornerShape(12.dp),
    modifier =
      Modifier.height(48.dp)
        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
        .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = "Post to $label",
        tint = accent,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = if (count != null && count > 0L) "$label ($count)" else label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TrackDetailSheet(
  track: BattleTrack,
  playbackState: PlaybackState,
  onDismiss: () -> Unit,
  onTogglePlay: () -> Unit,
  onSeekTo: (Float) -> Unit,
  onRemixTrack: (BattleTrack) -> Unit,
  onSharePlatform: (SocialPlatform) -> Unit,
  onSaveWav: (ExportFormat) -> Unit,
  onArchiveToVault: (ExportFormat) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var selectedFormat by remember(track.id) { mutableStateOf(ExportFormat.WAV_24_48) }
  val isThisTrackActive = playbackState.activeTrackId == track.id
  val isThisPlaying = isThisTrackActive && playbackState.isPlaying
  val progress = if (isThisTrackActive) playbackState.progress.coerceIn(0f, 1f) else 0f
  val totalDurMs = if (isThisTrackActive && playbackState.durationMs > 0L) playbackState.durationMs else track.durationSeconds * 1000L
  val posMs = if (isThisTrackActive) playbackState.positionMs else 0L

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = ForgedSurface,
    contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 32.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Suno-style Song Header + Cover Art
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Box(
          modifier =
            Modifier.size(84.dp)
              .clip(RoundedCornerShape(16.dp))
              .border(
                1.5.dp,
                if (isThisPlaying) BurnishedGold else SubtleOutline,
                RoundedCornerShape(16.dp),
              ),
        ) {
          Image(
            painter = painterResource(id = coverArtDrawableForKey(track.coverArtKey)),
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().height(84.dp),
          )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = track.title,
            style = MaterialTheme.typography.headlineMedium,
            color = BurnishedGold,
          )
          Text(
            text = track.subtitle.ifBlank { track.genre },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(color = AzureRune.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
              Text(
                text = if (isThisTrackActive) playbackState.currentSection else "${track.bpm} BPM • ${track.musicalKey}",
                style = MonoMetricStyle,
                color = AzureRune,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
              )
            }
            Surface(color = EmeraldShield.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
              Text(
                text = if (track.instrumentalOnly) "INSTRUMENTAL" else "CHOIR VOCALS",
                style = MonoMetricStyle,
                color = EmeraldShield,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
              )
            }
          }
        }
      }

      if (track.styleTags.isNotBlank()) {
        Text(
          text = track.styleTags,
          style = MaterialTheme.typography.labelMedium,
          color = BurnishedGold.copy(alpha = 0.85f),
        )
      }

      // Studio Player Deck: 24-bar Spectrum + Seek Slider + Transport
      Surface(
        color = ForgedSurfaceElevated,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, SubtleOutline),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .background(
                Brush.verticalGradient(
                  listOf(Color(0xFF211A30), ForgedSurfaceElevated),
                )
              )
              .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          SpectrumVisualizer(
            bands =
              if (isThisTrackActive) playbackState.spectrumBands
              else List(PlaybackState.BAND_COUNT) { 0.22f },
            isPlaying = isThisPlaying,
            modifier = Modifier.fillMaxWidth().height(56.dp),
          )

          Column {
            Slider(
              value = progress,
              onValueChange = { frac ->
                if (!isThisTrackActive) onTogglePlay()
                onSeekTo(frac)
              },
              colors =
                SliderDefaults.colors(
                  thumbColor = BurnishedGold,
                  activeTrackColor = BurnishedGold,
                  inactiveTrackColor = SubtleOutline,
                ),
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(text = formatDurationMs(posMs), style = MonoMetricStyle, color = BurnishedGold)
              Text(text = "${track.bpm} BPM • ${track.musicalKey}", style = MonoMetricStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
              Text(text = formatDurationMs(totalDurMs), style = MonoMetricStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = {
                if (!isThisTrackActive) onTogglePlay()
                val stepBack = (10_000f / totalDurMs.coerceAtLeast(1000L))
                onSeekTo((progress - stepBack).coerceIn(0f, 0.99f))
              },
              modifier = Modifier.size(48.dp),
            ) {
              Icon(Icons.Filled.Replay10, contentDescription = "Rewind 10s", tint = MaterialTheme.colorScheme.onSurface)
            }

            Surface(
              onClick = onTogglePlay,
              color = BurnishedGold,
              shape = CircleShape,
              modifier = Modifier.size(58.dp).testTag("detail_play_button"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = if (isThisPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                  contentDescription = if (isThisPlaying) "Pause" else "Play",
                  tint = ObsidianVoid,
                  modifier = Modifier.size(30.dp),
                )
              }
            }

            IconButton(
              onClick = {
                if (!isThisTrackActive) onTogglePlay()
                val stepFwd = (10_000f / totalDurMs.coerceAtLeast(1000L))
                onSeekTo((progress + stepFwd).coerceIn(0f, 0.98f))
              },
              modifier = Modifier.size(48.dp),
            ) {
              Icon(Icons.Filled.Forward10, contentDescription = "Forward 10s", tint = MaterialTheme.colorScheme.onSurface)
            }
          }

          OutlinedButton(
            onClick = { onRemixTrack(track) },
            border = BorderStroke(1.dp, AzureRune.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("detail_remix_button"),
          ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = AzureRune, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Remix / Reuse Prompt in Studio", color = AzureRune)
          }
        }
      }

      // Song Lyrics & Arrangement Structure
      val lyricsText = track.lyrics.ifBlank { track.warCryTagline }
      if (lyricsText.isNotBlank()) {
        Surface(
          color = ForgedSurfaceElevated,
          shape = RoundedCornerShape(16.dp),
          border = BorderStroke(1.dp, SubtleOutline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = if (track.instrumentalOnly) "Arrangement Cue Sheet" else "Song Lyrics & Structure",
              style = MaterialTheme.typography.titleMedium,
              color = BurnishedGold,
            )
            lyricsText.lines().forEach { line ->
              val trimmed = line.trim()
              val isSectionTag = trimmed.startsWith("[") && trimmed.endsWith("]")
              Text(
                text = trimmed,
                style = if (isSectionTag) MonoMetricStyle else MaterialTheme.typography.bodyLarge,
                fontWeight = if (isSectionTag) FontWeight.Bold else FontWeight.Normal,
                color = if (isSectionTag) AzureRune else MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }

      if (track.neuralSummary.isNotBlank()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = "Neural Production Notes",
            style = MaterialTheme.typography.titleMedium,
            color = BurnishedGold,
          )
          Text(
            text = track.neuralSummary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "One-Click Social Posting",
          style = MaterialTheme.typography.titleMedium,
        )
        SocialShareRow(track = track, onSharePlatform = onSharePlatform)
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Studio WAV Master Export",
          style = MaterialTheme.typography.titleMedium,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          ExportFormat.entries.forEach { fmt ->
            FilterChip(
              selected = selectedFormat == fmt,
              onClick = { selectedFormat = fmt },
              label = { Text(fmt.label) },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = BurnishedGold.copy(alpha = 0.2f),
                  selectedLabelColor = BurnishedGold,
                ),
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = { onSaveWav(selectedFormat) },
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldShield, contentColor = Color(0xFF061A11)),
            modifier = Modifier.weight(1f).height(48.dp).testTag("detail_export_wav_button"),
          ) {
            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Save WAV")
          }
          OutlinedButton(
            onClick = { onArchiveToVault(selectedFormat) },
            modifier = Modifier.weight(1f).height(48.dp).testTag("detail_queue_export_button"),
          ) {
            Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Log Master")
          }
        }
      }
    }
  }
}
