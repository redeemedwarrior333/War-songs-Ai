package com.example.ui.components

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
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
  onSharePlatform: (SocialPlatform) -> Unit,
  onSaveWav: (ExportFormat) -> Unit,
  onArchiveToVault: (ExportFormat) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var selectedFormat by remember(track.id) { mutableStateOf(ExportFormat.WAV_24_48) }
  val isThisPlaying = playbackState.activeTrackId == track.id && playbackState.isPlaying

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
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Image(
          painter = painterResource(id = coverArtDrawableForKey(track.coverArtKey)),
          contentDescription = track.title,
          contentScale = ContentScale.Crop,
          modifier = Modifier.size(76.dp).clip(RoundedCornerShape(16.dp)),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = track.title,
            style = MaterialTheme.typography.headlineMedium,
            color = BurnishedGold,
          )
          Text(
            text = track.subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "${track.bpm} BPM • ${track.musicalKey} • ${track.neuralAlgorithm}",
            style = MonoMetricStyle,
            color = AzureRune,
          )
        }
      }

      if (track.warCryTagline.isNotBlank()) {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(ForgedSurfaceElevated)
              .padding(12.dp),
        ) {
          Text(
            text = "\"${track.warCryTagline}\"",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }

      SpectrumVisualizer(
        bands =
          if (playbackState.activeTrackId == track.id) playbackState.spectrumBands
          else List(16) { 0.22f },
        isPlaying = isThisPlaying,
        modifier = Modifier.fillMaxWidth().height(54.dp),
      )

      Button(
        onClick = onTogglePlay,
        colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold),
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("detail_play_button"),
      ) {
        Icon(
          imageVector = if (isThisPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
          contentDescription = null,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = if (isThisPlaying) "Pause Battle Soundtrack" else "Play Synthesized Audio",
          style = MaterialTheme.typography.titleMedium,
        )
      }

      if (track.neuralSummary.isNotBlank()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = "Neural Algorithm Breakdown",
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
          text = "High-Quality Audio Master Export",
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
