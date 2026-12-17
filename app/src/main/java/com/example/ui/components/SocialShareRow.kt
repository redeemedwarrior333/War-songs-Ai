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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.AddCircleOutline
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
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import com.example.audio.AudioStem
import com.example.audio.PlaybackState
import com.example.audio.SocialPlatform
import com.example.model.BattleTrack
import com.example.model.ExportFormat
import com.example.ui.theme.AzureRune
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.DeckGradientTop
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.EmeraldShield
import com.example.ui.theme.ForgedSurface
import com.example.ui.theme.ForgedSurfaceElevated
import com.example.ui.theme.InstagramRose
import com.example.ui.theme.IvoryText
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
      accent = InstagramRose,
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

private fun sectionMatchesLine(currentSection: String, line: String): Boolean {
  val normLine = line.trim().uppercase()
  if (!normLine.startsWith("[")) return false
  return when (currentSection.uppercase()) {
    "INTRO" -> "INTRO" in normLine
    "VERSE" -> "VERSE" in normLine
    "PRE-DROP BUILD" -> "PRE-CHORUS" in normLine || "BUILD" in normLine
    "CHORUS DROP" -> "CHORUS" in normLine || "DROP" in normLine
    "BRIDGE" -> "BRIDGE" in normLine
    "OUTRO" -> "OUTRO" in normLine
    else -> false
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
  onToggleStem: (AudioStem) -> Unit,
  onResetStems: () -> Unit,
  onRemixTrack: (BattleTrack) -> Unit,
  onExtendTrack: (BattleTrack) -> Unit,
  onSharePlatform: (SocialPlatform) -> Unit,
  onSaveWav: (ExportFormat) -> Unit,
  onArchiveToVault: (ExportFormat) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var selectedFormat by remember(track.id) { mutableStateOf(ExportFormat.WAV_24_48) }
  val isThisTrackActive = playbackState.activeTrackId == track.id
  val isThisPlaying = isThisTrackActive && playbackState.isPlaying
  val progress = if (isThisTrackActive) playbackState.progress.coerceIn(0f, 1f) else 0f
  val totalDurMs =
    if (isThisTrackActive && playbackState.durationMs > 0L) playbackState.durationMs
    else track.durationSeconds * 1000L
  val posMs = if (isThisTrackActive) playbackState.positionMs else 0L
  val activeStems = playbackState.stemMix
  val anyStemMuted =
    !activeStems.drums || !activeStems.bass || !activeStems.choir || !activeStems.lead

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
      // Suno-style Song Header + Glowing Artwork
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Box(
          modifier =
            Modifier.size(88.dp)
              .clip(RoundedCornerShape(18.dp))
              .border(
                2.dp,
                if (isThisPlaying) BurnishedGold else SubtleOutline,
                RoundedCornerShape(18.dp),
              ),
        ) {
          Image(
            painter = painterResource(id = coverArtDrawableForKey(track.coverArtKey)),
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().height(88.dp),
          )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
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
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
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
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          track.styleTags.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(6).forEach { tag ->
            Surface(
              color = BurnishedGold.copy(alpha = 0.12f),
              shape = RoundedCornerShape(8.dp),
              border = BorderStroke(1.dp, BurnishedGold.copy(alpha = 0.35f)),
            ) {
              Text(
                text = tag,
                style = MaterialTheme.typography.labelSmall,
                color = BurnishedGold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
          }
        }
      }

      // Suno Studio Player Deck: Interactive 64-Bar Waveform Scrubber + Live Spectrum + Transport
      Surface(
        color = ForgedSurfaceElevated,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, if (isThisPlaying) BurnishedGold.copy(alpha = 0.55f) else SubtleOutline),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .background(
                Brush.verticalGradient(
                  listOf(DeckGradientTop, ForgedSurfaceElevated),
                )
              )
              .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          // Real rendered PCM amplitude waveform — tap or drag anywhere to seek!
          WaveformScrubber(
            peaks = playbackState.waveformPeaks,
            progress = progress,
            onSeek = { frac ->
              if (!isThisTrackActive) onTogglePlay()
              onSeekTo(frac)
            },
            modifier = Modifier.fillMaxWidth().height(54.dp).testTag("detail_waveform_scrubber"),
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(text = formatDurationMs(posMs), style = MonoMetricStyle, color = BurnishedGold)
            Text(text = "${track.bpm} BPM • ${track.musicalKey}", style = MonoMetricStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text = formatDurationMs(totalDurMs), style = MonoMetricStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }

          SpectrumVisualizer(
            bands =
              if (isThisTrackActive) playbackState.spectrumBands
              else List(PlaybackState.BAND_COUNT) { 0.18f },
            isPlaying = isThisPlaying,
            modifier = Modifier.fillMaxWidth().height(34.dp),
          )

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
              modifier = Modifier.size(60.dp).testTag("detail_play_button"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = if (isThisPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                  contentDescription = if (isThisPlaying) "Pause" else "Play",
                  tint = ObsidianVoid,
                  modifier = Modifier.size(32.dp),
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

          // Live 4-Stem Interactive Mixer (Drums, Sub Bass, Choir, Brass & Lead)
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(Icons.Filled.Tune, contentDescription = null, tint = AzureRune, modifier = Modifier.size(16.dp))
                Text("Live 4-Stem Studio Mixer", style = MaterialTheme.typography.labelLarge, color = AzureRune)
              }
              if (anyStemMuted) {
                Surface(
                  onClick = onResetStems,
                  color = BurnishedGold.copy(alpha = 0.16f),
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("stem_reset_all"),
                ) {
                  Text(
                    text = "Unmute All",
                    style = MaterialTheme.typography.labelSmall,
                    color = BurnishedGold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  )
                }
              }
            }

            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              val stemStates = listOf(
                Triple(AudioStem.DRUMS, activeStems.drums, EmberCrimson),
                Triple(AudioStem.BASS, activeStems.bass, EmeraldShield),
                Triple(AudioStem.CHOIR, activeStems.choir, AzureRune),
                Triple(AudioStem.LEAD, activeStems.lead, BurnishedGold),
              )
              stemStates.forEach { (stem, enabled, accent) ->
                FilterChip(
                  selected = enabled,
                  onClick = { onToggleStem(stem) },
                  label = { Text(if (enabled) stem.label else "${stem.label} (Muted)") },
                  colors =
                    FilterChipDefaults.filterChipColors(
                      selectedContainerColor = accent.copy(alpha = 0.22f),
                      selectedLabelColor = accent,
                    ),
                  modifier = Modifier.testTag("stem_toggle_${stem.name.lowercase()}"),
                )
              }
            }
          }

          // Remix + Extend Pt. II Suno Studio Actions
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedButton(
              onClick = { onRemixTrack(track) },
              border = BorderStroke(1.dp, AzureRune.copy(alpha = 0.55f)),
              contentPadding = PaddingValues(horizontal = 12.dp),
              modifier = Modifier.weight(1f).height(48.dp).testTag("detail_remix_button"),
            ) {
              Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = AzureRune, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Remix", color = AzureRune)
            }
            OutlinedButton(
              onClick = { onExtendTrack(track) },
              border = BorderStroke(1.dp, BurnishedGold.copy(alpha = 0.65f)),
              contentPadding = PaddingValues(horizontal = 12.dp),
              modifier = Modifier.weight(1f).height(48.dp).testTag("detail_extend_button"),
            ) {
              Icon(Icons.Filled.AddCircleOutline, contentDescription = null, tint = BurnishedGold, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Extend Pt. II", color = BurnishedGold)
            }
          }
        }
      }

      // Live Section-Highlighted Lyrics & Arrangement Structure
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
              text = if (track.instrumentalOnly) "Arrangement Cue Sheet" else "Song Lyrics & Active Section",
              style = MaterialTheme.typography.titleMedium,
              color = BurnishedGold,
            )
            var activeBlockMatches = false
            lyricsText.lines().forEach { line ->
              val trimmed = line.trim()
              val isSectionTag = trimmed.startsWith("[") && trimmed.endsWith("]")
              if (isSectionTag) {
                activeBlockMatches = isThisPlaying && sectionMatchesLine(playbackState.currentSection, trimmed)
              }
              Text(
                text = if (isSectionTag && activeBlockMatches) "▶ $trimmed" else trimmed,
                style = if (isSectionTag) MonoMetricStyle else MaterialTheme.typography.bodyLarge,
                fontWeight = if (isSectionTag || activeBlockMatches) FontWeight.Bold else FontWeight.Normal,
                color =
                  when {
                    isSectionTag && activeBlockMatches -> BurnishedGold
                    isSectionTag -> AzureRune
                    activeBlockMatches -> IvoryText
                    else -> MaterialTheme.colorScheme.onSurface.copy(alpha = if (isThisPlaying) 0.72f else 1f)
                  },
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
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldShield, contentColor = MaterialTheme.colorScheme.onPrimary),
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
