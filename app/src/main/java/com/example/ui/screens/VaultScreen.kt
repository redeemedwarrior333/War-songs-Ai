package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.PlaybackState
import com.example.audio.SocialPlatform
import com.example.model.BattleTrack
import com.example.model.ExportFormat
import com.example.ui.components.SocialShareRow
import com.example.ui.components.coverArtDrawableForKey
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.AzureRune
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.EmeraldShield
import com.example.ui.theme.ForgedSurface
import com.example.ui.theme.ForgedSurfaceElevated
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SubtleOutline
import com.example.viewmodel.UiState

private enum class VaultFilter(val label: String) {
  ALL("All Tracks"),
  MY_VAULT("My Vault"),
  PUBLIC_ARENA("Public Arena"),
  EXPORTED("Exported Masters"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VaultScreen(
  myTracksState: UiState<List<BattleTrack>>,
  allTracks: List<BattleTrack>,
  currentUserId: String,
  isOwner: Boolean,
  playbackState: PlaybackState,
  onPlayTrack: (BattleTrack) -> Unit,
  onSelectTrack: (BattleTrack) -> Unit,
  onRemixTrack: (BattleTrack) -> Unit,
  onSharePlatform: (BattleTrack, SocialPlatform) -> Unit,
  onExportWav: (BattleTrack, ExportFormat) -> Unit,
  onToggleVisibility: (BattleTrack) -> Unit,
  onDeleteTrack: (BattleTrack) -> Unit,
  onGoToForge: () -> Unit,
  contentPadding: PaddingValues,
) {
  var activeFilter by remember { mutableStateOf(VaultFilter.ALL) }

  val filteredTracks =
    remember(allTracks, activeFilter, currentUserId) {
      when (activeFilter) {
        VaultFilter.ALL -> allTracks
        VaultFilter.MY_VAULT -> allTracks.filter { it.userId == currentUserId }
        VaultFilter.PUBLIC_ARENA -> allTracks.filter { it.visibility == "PUBLIC" }
        VaultFilter.EXPORTED -> allTracks.filter { it.exportCount > 0L || it.exportStatus == "EXPORTED" }
      }
    }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding =
      PaddingValues(
        top = contentPadding.calculateTopPadding() + 12.dp,
        bottom = contentPadding.calculateBottomPadding() + 92.dp,
        start = 16.dp,
        end = 16.dp,
      ),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "CLOUD AUDIO VAULT",
          style = MaterialTheme.typography.displayMedium,
          color = BurnishedGold,
        )
        Text(
          text = "Studio tracks synced in cloud storage, remix-ready stems & 1-click social broadcast",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(VaultFilter.entries) { filter ->
          FilterChip(
            selected = activeFilter == filter,
            onClick = { activeFilter = filter },
            label = { Text(filter.label) },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = BurnishedGold.copy(alpha = 0.22f),
                selectedLabelColor = BurnishedGold,
              ),
          )
        }
      }
    }

    if (myTracksState is UiState.Loading && allTracks.isEmpty()) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
          horizontalArrangement = Arrangement.Center,
        ) {
          CircularProgressIndicator(color = BurnishedGold)
        }
      }
    } else if (myTracksState is UiState.Error && allTracks.isEmpty()) {
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = myTracksState.message,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(16.dp),
          )
        }
      }
    } else if (filteredTracks.isEmpty()) {
      item {
        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = ForgedSurface),
          modifier = Modifier.fillMaxWidth().border(1.dp, SubtleOutline, MaterialTheme.shapes.large),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.LibraryMusic,
              contentDescription = null,
              tint = BurnishedGold,
              modifier = Modifier.size(44.dp),
            )
            Text(
              text = "No Battle Tracks Yet",
              style = MaterialTheme.typography.titleLarge,
            )
            Text(
              text = "Compose your first neural soundtrack in the Forge to sync it to your Cloud Vault.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
              onClick = onGoToForge,
              colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianVoid),
              modifier = Modifier.height(48.dp).testTag("vault_go_forge_button"),
            ) {
              Text("Open Soundtrack Forge")
            }
          }
        }
      }
    } else {
      items(filteredTracks, key = { it.id }) { track ->
        val isActive = playbackState.activeTrackId == track.id
        val isPlaying = isActive && playbackState.isPlaying
        val canManage = track.userId == currentUserId || isOwner
        val durationLabel =
          if (isActive && playbackState.durationMs > 0L) {
            "${formatDurationMs(playbackState.positionMs)} / ${formatDurationMs(playbackState.durationMs)}"
          } else {
            formatDurationMs(track.durationSeconds * 1000L)
          }

        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = ForgedSurface),
          modifier =
            Modifier.fillMaxWidth()
              .border(
                1.dp,
                if (isPlaying) BurnishedGold else SubtleOutline,
                MaterialTheme.shapes.large,
              )
              .clickable { onSelectTrack(track) }
              .testTag("vault_track_card_${track.id}"),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Image(
                painter = painterResource(id = coverArtDrawableForKey(track.coverArtKey)),
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(68.dp).clip(RoundedCornerShape(14.dp)),
              )
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text = track.title,
                  style = MaterialTheme.typography.titleLarge,
                  color = BurnishedGold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${track.genre} • ${track.authorName}",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (track.styleTags.isNotBlank()) {
                  Text(
                    text = track.styleTags,
                    style = MaterialTheme.typography.labelMedium,
                    color = AzureRune,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Surface(
                    color = AzureRune.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp),
                  ) {
                    Text(
                      text = "${track.bpm} BPM • ${track.musicalKey} • $durationLabel",
                      style = MonoMetricStyle,
                      color = AzureRune,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                  }
                  Surface(
                    color = ForgedSurfaceElevated,
                    shape = RoundedCornerShape(6.dp),
                  ) {
                    Text(
                      text = if (track.instrumentalOnly) "INSTRUMENTAL" else "CHOIR VOCALS",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                  }
                  if (isPlaying) {
                    Surface(
                      color = BurnishedGold.copy(alpha = 0.20f),
                      shape = RoundedCornerShape(6.dp),
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                      ) {
                        Icon(
                          imageVector = Icons.Filled.GraphicEq,
                          contentDescription = null,
                          tint = BurnishedGold,
                          modifier = Modifier.size(12.dp),
                        )
                        Text(
                          text = playbackState.currentSection.ifBlank { "LIVE" }.uppercase(),
                          style = MaterialTheme.typography.labelSmall,
                          color = BurnishedGold,
                        )
                      }
                    }
                  } else {
                    Surface(
                      color = EmeraldShield.copy(alpha = 0.16f),
                      shape = RoundedCornerShape(6.dp),
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                      ) {
                        Icon(
                          imageVector = Icons.Filled.CloudDone,
                          contentDescription = null,
                          tint = EmeraldShield,
                          modifier = Modifier.size(12.dp),
                        )
                        Text(
                          text = track.audioFormat,
                          style = MaterialTheme.typography.labelSmall,
                          color = EmeraldShield,
                        )
                      }
                    }
                  }
                }
              }
              Surface(
                onClick = { onPlayTrack(track) },
                color = BurnishedGold,
                shape = CircleShape,
                modifier = Modifier.size(48.dp).testTag("vault_play_${track.id}"),
              ) {
                Icon(
                  imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                  contentDescription = if (isPlaying) "Pause" else "Play",
                  tint = ObsidianVoid,
                  modifier = Modifier.padding(12.dp),
                )
              }
            }

            // Metrics & Management + Remix row
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  text = "Plays ${track.playCount}  •  Shares ${track.shareCount}  •  Exports ${track.exportCount}",
                  style = MonoMetricStyle,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                  onClick = { onRemixTrack(track) },
                  border = BorderStroke(1.dp, BurnishedGold.copy(alpha = 0.55f)),
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                  modifier = Modifier.height(48.dp).testTag("vault_remix_${track.id}"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = BurnishedGold,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Remix in Forge", color = BurnishedGold)
                }
              }

              Row(verticalAlignment = Alignment.CenterVertically) {
                if (canManage) {
                  IconButton(
                    onClick = { onToggleVisibility(track) },
                    modifier = Modifier.size(48.dp),
                  ) {
                    Icon(
                      imageVector = if (track.visibility == "PUBLIC") Icons.Filled.Public else Icons.Filled.Lock,
                      contentDescription = "Toggle visibility",
                      tint = if (track.visibility == "PUBLIC") AzureRune else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                IconButton(
                  onClick = { onExportWav(track, ExportFormat.WAV_24_48) },
                  modifier = Modifier.size(48.dp).testTag("vault_export_${track.id}"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = "Export WAV",
                    tint = EmeraldShield,
                  )
                }
                if (canManage) {
                  IconButton(
                    onClick = { onDeleteTrack(track) },
                    modifier = Modifier.size(48.dp).testTag("vault_delete_${track.id}"),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.DeleteOutline,
                      contentDescription = "Delete track",
                      tint = EmberCrimson,
                    )
                  }
                }
              }
            }

            // One-click Social Sharing Bar
            Surface(
              color = ForgedSurfaceElevated,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = "One-Click Social Broadcast",
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SocialShareRow(
                  track = track,
                  onSharePlatform = { platform -> onSharePlatform(track, platform) },
                )
              }
            }
          }
        }
      }
    }
  }
}
