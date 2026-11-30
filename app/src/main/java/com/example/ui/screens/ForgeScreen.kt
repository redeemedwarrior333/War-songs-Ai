package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AssistChip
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AiRecommendation
import com.example.model.BattleTrack
import com.example.model.ListeningHistoryEntry
import com.example.model.UserProfile
import com.example.ui.theme.AzureRune
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.EmeraldShield
import com.example.ui.theme.ForgedSurface
import com.example.ui.theme.ForgedSurfaceElevated
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SubtleOutline
import com.example.viewmodel.ComposeUiState
import com.example.viewmodel.ForgeFormState
import com.example.viewmodel.RecommendationUiState

private val BATTLE_ARCHETYPES =
  listOf(
    "Citadel Siege" to "Thundering war taiko drums and heroic brass fanfare storming an obsidian fortress",
    "Redemption Dawn" to "Rising celestial choir and triumphant golden horns after the final stand",
    "Iron Phalanx" to "Relentless rhythmic anvil percussion and driving low strings for an armored march",
    "Cyber Valkyrie" to "Hybrid neural synth bassline colliding with orchestral brass and rapid war percussion",
  )

private val BATTLE_GENRES =
  listOf(
    "Orchestral War Drums",
    "Celestial Brass Choir",
    "Cyber-Valkyrie Synth",
    "Obsidian Metal Score",
  )

private val NEURAL_ALGORITHMS =
  listOf(
    "Transformer-Harmony v4",
    "Diffusion-Percussion Net",
    "LSTM-Brass Counterpoint",
  )

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ForgeScreen(
  form: ForgeFormState,
  composeState: ComposeUiState,
  recommendationState: RecommendationUiState,
  recommendedTracks: List<BattleTrack>,
  listeningHistory: List<ListeningHistoryEntry>,
  userProfile: UserProfile?,
  isOwner: Boolean,
  onUpdateForm: ((ForgeFormState) -> ForgeFormState) -> Unit,
  onComposeClick: () -> Unit,
  onRefreshRecommendations: () -> Unit,
  onLoadRecommendation: (AiRecommendation) -> Unit,
  onPlayTrack: (BattleTrack) -> Unit,
  contentPadding: PaddingValues,
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding =
      PaddingValues(
        top = contentPadding.calculateTopPadding() + 8.dp,
        bottom = contentPadding.calculateBottomPadding() + 92.dp,
        start = 16.dp,
        end = 16.dp,
      ),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    // 1. Hero Studio Banner
    item {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(176.dp)
            .clip(MaterialTheme.shapes.large)
            .border(1.dp, SubtleOutline, MaterialTheme.shapes.large),
      ) {
        Image(
          painter = painterResource(id = R.drawable.img_forge_banner),
          contentDescription = "Neural Battle Forge Studio",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(
                Brush.verticalGradient(
                  colors = listOf(ObsidianVoid.copy(alpha = 0.25f), ObsidianVoid.copy(alpha = 0.92f)),
                )
              )
        )
        Column(
          modifier = Modifier.align(Alignment.BottomStart).padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Surface(
              color = if (isOwner) EmeraldShield.copy(alpha = 0.22f) else BurnishedGold.copy(alpha = 0.22f),
              shape = RoundedCornerShape(8.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Shield,
                  contentDescription = null,
                  tint = if (isOwner) EmeraldShield else BurnishedGold,
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text =
                    if (isOwner) "OWNER • ALWAYS FREE"
                    else userProfile?.tierEnum()?.label ?: "Squire Free",
                  style = MonoMetricStyle,
                  color = if (isOwner) EmeraldShield else BurnishedGold,
                )
              }
            }
          }
          Text(
            text = "WARRIOR SOUNDTRACK FORGE",
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "Compose epic neural battle scores & synthesize lossless WAV audio",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // 2. Battle Prompt & Archetypes Card
    item {
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = ForgedSurface),
        modifier = Modifier.fillMaxWidth().border(1.dp, SubtleOutline, MaterialTheme.shapes.large),
      ) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Text(
            text = "Battle Scene Prompt",
            style = MaterialTheme.typography.titleLarge,
            color = BurnishedGold,
          )

          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(BATTLE_ARCHETYPES) { (label, seed) ->
              AssistChip(
                onClick = { onUpdateForm { it.copy(prompt = seed) } },
                label = { Text(label) },
                leadingIcon = {
                  Icon(
                    imageVector = Icons.Filled.Bolt,
                    contentDescription = null,
                    tint = BurnishedGold,
                    modifier = Modifier.size(16.dp),
                  )
                },
              )
            }
          }

          OutlinedTextField(
            value = form.prompt,
            onValueChange = { text -> onUpdateForm { it.copy(prompt = text) } },
            label = { Text("Describe the battle atmosphere, instruments, and climax") },
            minLines = 3,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth().testTag("forge_prompt_input"),
          )

          Text(
            text = "Neural Network Algorithm",
            style = MaterialTheme.typography.titleMedium,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            NEURAL_ALGORITHMS.forEach { algo ->
              FilterChip(
                selected = form.neuralAlgorithm == algo,
                onClick = { onUpdateForm { it.copy(neuralAlgorithm = algo) } },
                label = { Text(algo) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = AzureRune.copy(alpha = 0.2f),
                    selectedLabelColor = AzureRune,
                  ),
              )
            }
          }

          Text(
            text = "Soundtrack Genre",
            style = MaterialTheme.typography.titleMedium,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            BATTLE_GENRES.forEach { genre ->
              FilterChip(
                selected = form.genre == genre,
                onClick = { onUpdateForm { it.copy(genre = genre) } },
                label = { Text(genre) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = BurnishedGold.copy(alpha = 0.22f),
                    selectedLabelColor = BurnishedGold,
                  ),
              )
            }
          }

          // Tempo & Neural Layer Mix Sliders
          SliderRow(
            label = "Battle Tempo",
            valueText = "${form.targetBpm} BPM",
            value = form.targetBpm.toFloat(),
            valueRange = 80f..175f,
            accent = BurnishedGold,
            onValueChange = { v -> onUpdateForm { it.copy(targetBpm = v.toInt()) } },
          )
          SliderRow(
            label = "War Brass Intensity",
            valueText = "${(form.brassIntensity * 100).toInt()}%",
            value = form.brassIntensity,
            valueRange = 0.1f..1.0f,
            accent = EmberCrimson,
            onValueChange = { v -> onUpdateForm { it.copy(brassIntensity = v) } },
          )
          SliderRow(
            label = "Celestial Choir Depth",
            valueText = "${(form.choirDepth * 100).toInt()}%",
            value = form.choirDepth,
            valueRange = 0.1f..1.0f,
            accent = AzureRune,
            onValueChange = { v -> onUpdateForm { it.copy(choirDepth = v) } },
          )
          SliderRow(
            label = "Taiko Sub-Bass Weight",
            valueText = "${(form.subBassWeight * 100).toInt()}%",
            value = form.subBassWeight,
            valueRange = 0.1f..1.0f,
            accent = EmeraldShield,
            onValueChange = { v -> onUpdateForm { it.copy(subBassWeight = v) } },
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Publish to Arena Showcase",
                style = MaterialTheme.typography.titleMedium,
              )
              Text(
                text =
                  if (form.isPublicVisibility) "Visible in public discovery & analytics"
                  else "Private to your Cloud Vault",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = form.isPublicVisibility,
              onCheckedChange = { pub -> onUpdateForm { it.copy(isPublicVisibility = pub) } },
              modifier = Modifier.testTag("forge_visibility_switch"),
            )
          }

          val isComposing = composeState is ComposeUiState.Composing
          Button(
            onClick = onComposeClick,
            enabled = !isComposing,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = BurnishedGold,
                contentColor = ObsidianVoid,
              ),
            modifier = Modifier.fillMaxWidth().height(54.dp).testTag("forge_compose_button"),
          ) {
            if (isComposing) {
              CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = ObsidianVoid,
                strokeWidth = 2.dp,
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text("Synthesizing Neural Score...", style = MaterialTheme.typography.titleMedium)
            } else {
              Icon(Icons.Filled.AutoAwesome, contentDescription = null)
              Spacer(modifier = Modifier.width(10.dp))
              Text("Forge Battle Track", style = MaterialTheme.typography.titleMedium)
            }
          }

          AnimatedVisibility(visible = composeState is ComposeUiState.Error) {
            val errMsg = (composeState as? ComposeUiState.Error)?.message.orEmpty()
            Card(
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = errMsg,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(12.dp),
              )
            }
          }
        }
      }
    }

    // 3. Personalized Recommendation Engine Section
    item {
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = ForgedSurface),
        modifier = Modifier.fillMaxWidth().border(1.dp, SubtleOutline, MaterialTheme.shapes.large),
      ) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Neural Curator • For You",
                style = MaterialTheme.typography.titleLarge,
                color = AzureRune,
              )
              Text(
                text =
                  if (listeningHistory.isEmpty()) "Listening history empty — tap Refresh for AI starter concepts"
                  else "Calibrated from ${listeningHistory.size} recent battle plays",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            IconButton(
              onClick = onRefreshRecommendations,
              modifier = Modifier.size(48.dp).testTag("refresh_recommendations_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = "Refresh AI Recommendations",
                tint = BurnishedGold,
              )
            }
          }

          when (recommendationState) {
            is RecommendationUiState.Idle -> {
              Button(
                onClick = onRefreshRecommendations,
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = AzureRune.copy(alpha = 0.2f),
                    contentColor = AzureRune,
                  ),
                modifier = Modifier.fillMaxWidth().height(48.dp),
              ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Generate Personalized AI Picks")
              }
            }
            is RecommendationUiState.Loading -> {
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), color = AzureRune)
                Spacer(modifier = Modifier.width(10.dp))
                Text("Analyzing your battle listening profile...", style = MaterialTheme.typography.bodyMedium)
              }
            }
            is RecommendationUiState.Error -> {
              Text(
                text = recommendationState.message,
                color = EmberCrimson,
                style = MaterialTheme.typography.bodyMedium,
              )
            }
            is RecommendationUiState.Success -> {
              Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                recommendationState.items.forEach { rec ->
                  Surface(
                    color = ForgedSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    modifier =
                      Modifier.fillMaxWidth()
                        .border(1.dp, SubtleOutline, RoundedCornerShape(14.dp))
                        .clickable { onLoadRecommendation(rec) },
                  ) {
                    Column(
                      modifier = Modifier.padding(14.dp),
                      verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Text(
                          text = rec.title,
                          style = MaterialTheme.typography.titleMedium,
                          color = BurnishedGold,
                          modifier = Modifier.weight(1f),
                        )
                        Text(
                          text = "${rec.recommendedBpm} BPM • ${rec.musicalKey}",
                          style = MonoMetricStyle,
                          color = AzureRune,
                        )
                      }
                      Text(
                        text = rec.reason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                      Text(
                        text = "Tap to load into Forge →",
                        style = MaterialTheme.typography.labelLarge,
                        color = EmeraldShield,
                      )
                    }
                  }
                }
              }
            }
          }

          if (recommendedTracks.isNotEmpty()) {
            Text(
              text = "Matched From Cloud Vault",
              style = MaterialTheme.typography.titleMedium,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              items(recommendedTracks, key = { it.id }) { track ->
                Surface(
                  onClick = { onPlayTrack(track) },
                  color = ForgedSurfaceElevated,
                  shape = RoundedCornerShape(14.dp),
                  modifier =
                    Modifier.width(210.dp)
                      .border(1.dp, SubtleOutline, RoundedCornerShape(14.dp)),
                ) {
                  Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Box(
                      modifier =
                        Modifier.size(38.dp)
                          .clip(RoundedCornerShape(10.dp))
                          .background(BurnishedGold.copy(alpha = 0.2f)),
                      contentAlignment = Alignment.Center,
                    ) {
                      Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Play ${track.title}",
                        tint = BurnishedGold,
                      )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = "${track.bpm} BPM • ${track.genre}",
                        style = MonoMetricStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SliderRow(
  label: String,
  valueText: String,
  value: Float,
  valueRange: ClosedFloatingPointRange<Float>,
  accent: Color,
  onValueChange: (Float) -> Unit,
) {
  Column {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(text = label, style = MaterialTheme.typography.bodyMedium)
      Text(text = valueText, style = MonoMetricStyle, color = accent)
    }
    Slider(
      value = value,
      onValueChange = onValueChange,
      valueRange = valueRange,
      colors =
        SliderDefaults.colors(
          thumbColor = accent,
          activeTrackColor = accent,
          inactiveTrackColor = SubtleOutline,
        ),
    )
  }
}
