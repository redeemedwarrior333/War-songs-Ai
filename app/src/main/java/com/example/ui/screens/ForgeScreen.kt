package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.getDeviceAppCheckDebugSecret
import com.example.model.AiRecommendation
import com.example.model.BattleTrack
import com.example.model.ListeningHistoryEntry
import com.example.model.UserProfile
import com.example.ui.components.coverArtDrawableForKey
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

private val SURPRISE_PROMPTS =
  listOf(
    Triple(
      "Citadel Dawn",
      "Orchestral War Drums",
      "Armored paladins marching across burning obsidian cliffs at dawn with thunderous taiko drums, soaring French horns, and angelic choir vocals",
    ),
    Triple(
      "Cyber Valkyrie",
      "Cyber-Valkyrie Synth",
      "High-energy cyberpunk boss battle anthem with 808 sub drops, distorted synth arpeggios, shimmering vocal chops, and relentless snares",
    ),
    Triple(
      "Vanguard Glory",
      "Celestial Brass Choir",
      "Emotional cinematic victory theme rising from quiet acoustic strings into a cathedral choir and heroic brass crescendo",
    ),
    Triple(
      "Iron Phalanx",
      "Obsidian Metal Score",
      "Heavy dark metal hybrid score with double-kick drums, distorted riff guitars, brooding minor harmonies, and fierce war cries",
    ),
  )

private val QUICK_STYLE_TAGS =
  listOf(
    "epic orchestral",
    "taiko war drums",
    "angelic choir",
    "heroic brass",
    "808 sub drop",
    "synthwave arps",
    "heavy metal riffs",
    "staccato strings",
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

private val LYRIC_SECTION_TAGS = listOf("[Intro]", "[Verse 1]", "[Chorus]", "[Bridge]", "[Drop]")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ForgeScreen(
  form: ForgeFormState,
  composeState: ComposeUiState,
  lyricsGenLoading: Boolean,
  recommendationState: RecommendationUiState,
  recommendedTracks: List<BattleTrack>,
  listeningHistory: List<ListeningHistoryEntry>,
  userProfile: UserProfile?,
  isOwner: Boolean,
  onUpdateForm: ((ForgeFormState) -> ForgeFormState) -> Unit,
  onGenerateLyrics: () -> Unit,
  onComposeClick: () -> Unit,
  onRefreshRecommendations: () -> Unit,
  onLoadRecommendation: (AiRecommendation) -> Unit,
  onPlayTrack: (BattleTrack) -> Unit,
  onSelectTrack: (BattleTrack) -> Unit,
  contentPadding: PaddingValues,
) {
  val context = LocalContext.current
  var surpriseIndex by remember { mutableIntStateOf(0) }
  var showMixControls by remember { mutableStateOf(false) }
  var tokenCopied by remember { mutableStateOf(false) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding =
      PaddingValues(
        top = contentPadding.calculateTopPadding() + 8.dp,
        bottom = contentPadding.calculateBottomPadding() + 92.dp,
        start = 16.dp,
        end = 16.dp,
      ),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // 1. Compact Studio Header + Simple/Custom Toggle
    item {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "WARRIOR STUDIO",
              style = MaterialTheme.typography.displayMedium,
              color = BurnishedGold,
            )
            Text(
              text = "Suno v4.5 Engine • 4-Stem Stereo Mastering",
              style = MonoMetricStyle,
              color = AzureRune,
            )
          }
          Surface(
            color = if (isOwner) EmeraldShield.copy(alpha = 0.2f) else BurnishedGold.copy(alpha = 0.18f),
            shape = RoundedCornerShape(10.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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
                text = if (isOwner) "OWNER FREE" else userProfile?.tierEnum()?.label ?: "Squire",
                style = MonoMetricStyle,
                color = if (isOwner) EmeraldShield else BurnishedGold,
              )
            }
          }
        }

        // Suno-style Simple / Custom Mode Toggle
        Surface(
          color = ForgedSurface,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, SubtleOutline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(modifier = Modifier.padding(4.dp)) {
            ModeTabButton(
              label = "Simple Mode",
              selected = !form.isCustomMode,
              onClick = { onUpdateForm { it.copy(isCustomMode = false) } },
              modifier = Modifier.weight(1f).testTag("forge_mode_simple"),
            )
            ModeTabButton(
              label = "Custom Lyrics & Style",
              selected = form.isCustomMode,
              onClick = { onUpdateForm { it.copy(isCustomMode = true) } },
              modifier = Modifier.weight(1f).testTag("forge_mode_custom"),
            )
          }
        }

        // Quick Mood / Vibe Strip (1-tap inspiration like Suno's front-page pills)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(SURPRISE_PROMPTS) { (presetTitle, presetGenre, presetPrompt) ->
            val active = form.prompt == presetPrompt
            FilterChip(
              selected = active,
              onClick = {
                onUpdateForm {
                  it.copy(
                    prompt = presetPrompt,
                    genre = presetGenre,
                    customTitle = if (it.isCustomMode) presetTitle else it.customTitle,
                    styleTags = "${presetGenre.lowercase()}, soaring choir, stereo drop",
                  )
                }
              },
              label = { Text(presetTitle) },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = AzureRune.copy(alpha = 0.22f),
                  selectedLabelColor = AzureRune,
                ),
            )
          }
        }

        AnimatedVisibility(visible = form.extendSourceTitle.isNotBlank()) {
          Surface(
            color = BurnishedGold.copy(alpha = 0.14f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, BurnishedGold.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Extending: ${form.extendSourceTitle} (Part II Climax)",
                style = MaterialTheme.typography.labelLarge,
                color = BurnishedGold,
                modifier = Modifier.weight(1f),
              )
              AssistChip(
                onClick = { onUpdateForm { it.copy(extendSourceTitle = "") } },
                label = { Text("Clear") },
              )
            }
          }
        }
      }
    }

  // 2. Main Suno-style Create Card
  item {
    Card(
      shape = MaterialTheme.shapes.large,
      colors = CardDefaults.cardColors(containerColor = ForgedSurface),
      modifier = Modifier.fillMaxWidth().border(1.dp, SubtleOutline, MaterialTheme.shapes.large),
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (form.isCustomMode) "Scene & Atmosphere Prompt" else "Song Description",
            style = MaterialTheme.typography.titleMedium,
            color = BurnishedGold,
          )
            AssistChip(
              onClick = {
                surpriseIndex = (surpriseIndex + 1) % SURPRISE_PROMPTS.size
                val (title, genre, promptSeed) = SURPRISE_PROMPTS[surpriseIndex]
                onUpdateForm {
                  it.copy(
                    prompt = promptSeed,
                    genre = genre,
                    customTitle = if (it.isCustomMode) title else it.customTitle,
                    styleTags = "${genre.lowercase()}, epic choir, cinematic drop",
                  )
                }
              },
              label = { Text("Surprise Me") },
              leadingIcon = {
                Icon(Icons.Filled.Bolt, contentDescription = null, tint = BurnishedGold, modifier = Modifier.size(16.dp))
              },
              modifier = Modifier.testTag("forge_surprise_button"),
            )
          }

          OutlinedTextField(
            value = form.prompt,
            onValueChange = { text -> onUpdateForm { it.copy(prompt = text) } },
            placeholder = { Text("e.g. A soaring Viking choir over heavy taiko drums and cyber synths...") },
            minLines = 3,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth().testTag("forge_prompt_input"),
          )

          // Custom Mode: Lyrics + AI Lyric Writer + Title
          AnimatedVisibility(visible = form.isCustomMode) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
              OutlinedTextField(
                value = form.customTitle,
                onValueChange = { t -> onUpdateForm { it.copy(customTitle = t) } },
                label = { Text("Song Title (optional — AI names if blank)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("forge_title_input"),
              )

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "Lyrics & Sections",
                  style = MaterialTheme.typography.titleMedium,
                  color = AzureRune,
                )
                OutlinedButton(
                  onClick = onGenerateLyrics,
                  enabled = !lyricsGenLoading,
                  border = BorderStroke(1.dp, AzureRune.copy(alpha = 0.55f)),
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                  modifier = Modifier.height(40.dp).testTag("forge_write_lyrics_button"),
                ) {
                  if (lyricsGenLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = AzureRune, strokeWidth = 2.dp)
                  } else {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = AzureRune, modifier = Modifier.size(16.dp))
                  }
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("AI Write Lyrics", color = AzureRune, style = MaterialTheme.typography.labelLarge)
                }
              }

              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(LYRIC_SECTION_TAGS) { tag ->
                  AssistChip(
                    onClick = {
                      onUpdateForm {
                        val prefix = if (it.customLyrics.isBlank() || it.customLyrics.endsWith("\n")) "" else "\n"
                        it.copy(customLyrics = "${it.customLyrics}$prefix$tag\n")
                      }
                    },
                    label = { Text(tag, style = MonoMetricStyle) },
                  )
                }
              }

              OutlinedTextField(
                value = form.customLyrics,
                onValueChange = { text -> onUpdateForm { it.copy(customLyrics = text) } },
                placeholder = { Text("[Verse 1]\nSteel rings beneath the amber sky...\n[Chorus]\nRise, warrior, hold the dawn!") },
                minLines = 4,
                maxLines = 7,
                modifier = Modifier.fillMaxWidth().testTag("forge_lyrics_input"),
              )
            }
          }

          // Quick Style Vibe Chips
          Text(
            text = "Style of Music",
            style = MaterialTheme.typography.titleMedium,
          )
          if (form.isCustomMode) {
            OutlinedTextField(
              value = form.styleTags,
              onValueChange = { s -> onUpdateForm { it.copy(styleTags = s) } },
              label = { Text("Style tags (genre, vocal vibe, instrumentation)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("forge_style_input"),
            )
          }

          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(QUICK_STYLE_TAGS) { tag ->
              val active = form.styleTags.contains(tag, ignoreCase = true)
              FilterChip(
                selected = active,
                onClick = {
                  onUpdateForm {
                    val tags =
                      it.styleTags
                        .split(",")
                        .map { s -> s.trim() }
                        .filter { s -> s.isNotEmpty() }
                        .toMutableList()
                    if (tags.any { t -> t.equals(tag, ignoreCase = true) }) {
                      tags.removeAll { t -> t.equals(tag, ignoreCase = true) }
                    } else {
                      tags.add(tag)
                    }
                    it.copy(styleTags = tags.joinToString(", "))
                  }
                },
                label = { Text(if (active) tag else "+ $tag") },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = BurnishedGold.copy(alpha = 0.22f),
                    selectedLabelColor = BurnishedGold,
                  ),
              )
            }
          }

          // Genre & Instrumental Switch
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            BATTLE_GENRES.forEach { genre ->
              FilterChip(
                selected = form.genre == genre,
                onClick = { onUpdateForm { it.copy(genre = genre) } },
                label = { Text(genre) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = AzureRune.copy(alpha = 0.2f),
                    selectedLabelColor = AzureRune,
                  ),
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(text = "Instrumental Only", style = MaterialTheme.typography.titleMedium)
              Text(
                text = if (form.instrumentalOnly) "Pure instrumental mix (no vocal choir formants)" else "Includes formant vocal choir & anthem lyrics",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = form.instrumentalOnly,
              onCheckedChange = { inst -> onUpdateForm { it.copy(instrumentalOnly = inst) } },
              modifier = Modifier.testTag("forge_instrumental_switch"),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(text = "Studio Vocal Engine", style = MaterialTheme.typography.titleMedium)
              Text(
                text = if (form.useStudioEngine) "Suno-caliber AI vocals & instruments (Lyria 3)" else "Built-in synth engine (free)",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = form.useStudioEngine,
              onCheckedChange = { on -> onUpdateForm { it.copy(useStudioEngine = on) } },
              modifier = Modifier.testTag("forge_studio_engine_switch"),
            )
          }

          // Collapsible Mastering & Neural Mix Console (keeps Forge compact & clean!)
          Surface(
            onClick = { showMixControls = !showMixControls },
            color = ForgedSurfaceElevated,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, SubtleOutline),
            modifier = Modifier.fillMaxWidth().testTag("forge_mix_toggle"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Tune, contentDescription = null, tint = BurnishedGold, modifier = Modifier.size(18.dp))
                Column {
                  Text("Mastering & Neural Engine", style = MaterialTheme.typography.labelLarge)
                  Text(
                    "${form.targetBpm} BPM • ${form.neuralAlgorithm} • ${if (form.isPublicVisibility) "Public" else "Private"}",
                    style = MonoMetricStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              Icon(
                imageVector = if (showMixControls) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = "Toggle mastering sliders",
                tint = BurnishedGold,
              )
            }
          }

          AnimatedVisibility(visible = showMixControls) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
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
              SliderRow(
                label = "Battle Tempo",
                valueText = "${form.targetBpm} BPM",
                value = form.targetBpm.toFloat(),
                valueRange = 80f..175f,
                accent = BurnishedGold,
                onValueChange = { v -> onUpdateForm { it.copy(targetBpm = v.toInt()) } },
              )
              SliderRow(
                label = "War Brass / Lead",
                valueText = "${(form.brassIntensity * 100).toInt()}%",
                value = form.brassIntensity,
                valueRange = 0.1f..1.0f,
                accent = EmberCrimson,
                onValueChange = { v -> onUpdateForm { it.copy(brassIntensity = v) } },
              )
              SliderRow(
                label = "Choir Formant Depth",
                valueText = "${(form.choirDepth * 100).toInt()}%",
                value = form.choirDepth,
                valueRange = 0.1f..1.0f,
                accent = AzureRune,
                onValueChange = { v -> onUpdateForm { it.copy(choirDepth = v) } },
              )
              SliderRow(
                label = "Taiko Sub-Bass",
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
                Text("Publish to Arena Showcase", style = MaterialTheme.typography.titleMedium)
                Switch(
                  checked = form.isPublicVisibility,
                  onCheckedChange = { pub -> onUpdateForm { it.copy(isPublicVisibility = pub) } },
                  modifier = Modifier.testTag("forge_visibility_switch"),
                )
              }
            }
          }

          val composingState = composeState as? ComposeUiState.Composing
          val isComposing = composingState != null
          Button(
            onClick = {
              tokenCopied = false
              onComposeClick()
            },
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
              Text(
                text = composingState?.stageMessage ?: "Composing 4-Stem Master...",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            } else {
              Icon(Icons.Filled.AutoAwesome, contentDescription = null)
              Spacer(modifier = Modifier.width(10.dp))
              Text(
                text = if (form.extendSourceTitle.isNotBlank()) "Generate Extended Part II" else "Create Battle Track",
                style = MaterialTheme.typography.titleMedium,
              )
            }
          }

          // App Check & Error Diagnostic Surface
          AnimatedVisibility(visible = composeState is ComposeUiState.Error) {
            val errMsg = (composeState as? ComposeUiState.Error)?.message.orEmpty()
            val isAppCheckErr = errMsg.contains("App Check", ignoreCase = true) || errMsg.contains("403")
            val debugSecret = remember(errMsg) { if (isAppCheckErr) getDeviceAppCheckDebugSecret(context) else null }

            Card(
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
              border = BorderStroke(1.dp, EmberCrimson.copy(alpha = 0.5f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                  text = errMsg,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                if (isAppCheckErr && !debugSecret.isNullOrBlank()) {
                  Text(
                    text = "Debug APK Device Token (add to Firebase Console → App Check → Apps → Manage debug tokens):",
                    style = MaterialTheme.typography.labelSmall,
                    color = BurnishedGold,
                  )
                  Surface(color = ObsidianVoid.copy(alpha = 0.7f), shape = RoundedCornerShape(8.dp)) {
                    Text(
                      text = debugSecret,
                      style = MonoMetricStyle,
                      color = EmeraldShield,
                      modifier = Modifier.fillMaxWidth().padding(8.dp),
                    )
                  }
                  OutlinedButton(
                    onClick = {
                      val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                      cm.setPrimaryClip(ClipData.newPlainText("AppCheckDebugToken", debugSecret))
                      tokenCopied = true
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                  ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (tokenCopied) "Copied Debug Token!" else "Copy Device Debug Token")
                  }
                  OutlinedButton(
                    onClick = {
                      val url = "https://console.firebase.google.com/project/gen-lang-client-0101236706/appcheck/apps"
                      runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                      }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                  ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Firebase App Check Console")
                  }
                }
              }
            }
          }

          // Instant Generated Track Result Card
          AnimatedVisibility(visible = composeState is ComposeUiState.Success) {
            val track = (composeState as? ComposeUiState.Success)?.track
            if (track != null) {
              Surface(
                onClick = { onSelectTrack(track) },
                color = ForgedSurfaceElevated,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, EmeraldShield.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth().testTag("forge_recent_track_card"),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Image(
                    painter = painterResource(id = coverArtDrawableForKey(track.coverArtKey)),
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.titleMedium, color = BurnishedGold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                      "${track.durationSeconds}s • ${track.bpm} BPM • Tap for Lyrics & Export",
                      style = MonoMetricStyle,
                      color = EmeraldShield,
                      maxLines = 1,
                    )
                  }
                  IconButton(onClick = { onPlayTrack(track) }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Play", tint = BurnishedGold)
                  }
                }
              }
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
                  if (listeningHistory.isEmpty()) "Tap Refresh for AI starter song concepts"
                  else "Calibrated from ${listeningHistory.size} recent plays",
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
                Icon(Icons.Filled.GraphicEq, contentDescription = null)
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
                Text("Analyzing your listening profile...", style = MaterialTheme.typography.bodyMedium)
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
                        text = "Tap to load into Studio →",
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
private fun ModeTabButton(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    color = if (selected) BurnishedGold else Color.Transparent,
    shape = RoundedCornerShape(10.dp),
    modifier = modifier.height(42.dp),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) ObsidianVoid else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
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
