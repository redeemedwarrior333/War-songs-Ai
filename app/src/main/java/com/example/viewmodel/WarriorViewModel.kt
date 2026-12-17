package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioStem
import com.example.audio.BattleAudioEngine
import com.example.audio.PlaybackState
import com.example.audio.SocialPlatform
import com.example.audio.SocialShareHelper
import com.example.data.LyriaMusicService
import com.example.data.NeuralComposerService
import com.example.data.SunoMusicService
import com.example.data.WarriorRepository
import com.example.model.AiRecommendation
import com.example.model.AnalyticsEvent
import com.example.model.BattleTrack
import com.example.model.ExportFormat
import com.example.model.ExportJob
import com.example.model.ExportStatus
import com.example.model.ListeningHistoryEntry
import com.example.model.OWNER_EMAIL
import com.example.model.SubscriptionTier
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}

sealed interface ComposeUiState {
  data object Idle : ComposeUiState
  data class Composing(val stageMessage: String = "Generating lyrics & harmony...") : ComposeUiState
  data class Success(val track: BattleTrack) : ComposeUiState
  data class Error(val message: String) : ComposeUiState
}

sealed interface RecommendationUiState {
  data object Idle : RecommendationUiState
  data object Loading : RecommendationUiState
  data class Success(val items: List<AiRecommendation>) : RecommendationUiState
  data class Error(val message: String) : RecommendationUiState
}

data class AnalyticsSummary(
  val totalTracks: Int = 0,
  val totalPlays: Long = 0L,
  val totalShares: Long = 0L,
  val totalExports: Long = 0L,
  val youtubeShares: Long = 0L,
  val spotifyShares: Long = 0L,
  val otherShares: Long = 0L,
  val engagementRatePercent: Int = 0,
  val topTracks: List<BattleTrack> = emptyList(),
  val genreCounts: Map<String, Int> = emptyMap(),
)

data class ForgeFormState(
  val isCustomMode: Boolean = false,
  val prompt: String = "Armored paladins marching across burning obsidian cliffs at dawn",
  val customTitle: String = "",
  val customLyrics: String = "",
  val styleTags: String = "orchestral war drums, heroic brass, angelic choir, dark cinematic",
  val instrumentalOnly: Boolean = false,
  val useStudioEngine: Boolean = true,
  val genre: String = "Orchestral War Drums",
  val neuralAlgorithm: String = "Transformer-Harmony v4",
  val targetBpm: Int = 138,
  val brassIntensity: Float = 0.85f,
  val choirDepth: Float = 0.72f,
  val subBassWeight: Float = 0.88f,
  val isPublicVisibility: Boolean = true,
  val extendSourceTitle: String = "",
)

class WarriorViewModel(
  private val repository: WarriorRepository,
  private val composerService: NeuralComposerService,
  private val lyriaService: LyriaMusicService,
  private val sunoService: SunoMusicService,
  private val audioEngine: BattleAudioEngine,
  val currentUserId: String,
) : ViewModel() {

  val isOwner: Boolean =
    Firebase.auth.currentUser?.let { user ->
      user.isEmailVerified && user.email?.equals(OWNER_EMAIL, ignoreCase = true) == true
    } ?: false

  val playbackState: StateFlow<PlaybackState> = audioEngine.playbackState

  private val _forgeForm = MutableStateFlow(ForgeFormState())
  val forgeForm: StateFlow<ForgeFormState> = _forgeForm.asStateFlow()

  private val _composeState = MutableStateFlow<ComposeUiState>(ComposeUiState.Idle)
  val composeState: StateFlow<ComposeUiState> = _composeState.asStateFlow()

  private val _lyricsGenLoading = MutableStateFlow(false)
  val lyricsGenLoading: StateFlow<Boolean> = _lyricsGenLoading.asStateFlow()

  private val _recommendationState =
    MutableStateFlow<RecommendationUiState>(RecommendationUiState.Idle)
  val recommendationState: StateFlow<RecommendationUiState> = _recommendationState.asStateFlow()

  private val _statusBanner = MutableStateFlow<String?>(null)
  val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

  private val _selectedTrack = MutableStateFlow<BattleTrack?>(null)
  val selectedTrack: StateFlow<BattleTrack?> = _selectedTrack.asStateFlow()

  private val _pendingSaveTrack = MutableStateFlow<Pair<BattleTrack, ExportFormat>?>(null)
  val pendingSaveTrack: StateFlow<Pair<BattleTrack, ExportFormat>?> = _pendingSaveTrack.asStateFlow()

  val userProfileState: StateFlow<UiState<UserProfile?>> =
    repository
      .observeUserProfile(currentUserId)
      .toUiState("Failed to load warrior profile")

  val myTracksState: StateFlow<UiState<List<BattleTrack>>> =
    repository
      .observeMyTracks(currentUserId)
      .toUiState("Failed to load your Cloud Vault")

  val arenaTracksState: StateFlow<UiState<List<BattleTrack>>> =
    (if (isOwner) repository.observeAllTracksAsOwner(currentUserId)
    else repository.observePublicTracks(currentUserId))
      .toUiState("Failed to load battle catalog")

  val allTracksMerged: StateFlow<List<BattleTrack>> =
    combine(myTracksState, arenaTracksState) { mine, arena ->
      val myList = (mine as? UiState.Success)?.data.orEmpty()
      val arenaList = (arena as? UiState.Success)?.data.orEmpty()
      (myList + arenaList).distinctBy { it.id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

  val listeningHistoryState: StateFlow<UiState<List<ListeningHistoryEntry>>> =
    repository
      .observeListeningHistory(currentUserId)
      .toUiState("Failed to load listening history")

  val exportJobsState: StateFlow<UiState<List<ExportJob>>> =
    repository
      .observeExportJobs(currentUserId, isOwner)
      .toUiState("Failed to load export queue")

  val analyticsEventsState: StateFlow<UiState<List<AnalyticsEvent>>> =
    repository
      .observeAnalyticsEvents(currentUserId, isOwner)
      .toUiState("Failed to load engagement analytics")

  val allUsersState: StateFlow<UiState<List<UserProfile>>> =
    if (isOwner) {
      repository.observeAllUsersAsOwner(currentUserId).toUiState("Failed to load user tiers")
    } else {
      MutableStateFlow<UiState<List<UserProfile>>>(UiState.Success(emptyList())).asStateFlow()
    }

  val recommendedVaultTracks: StateFlow<List<BattleTrack>> =
    combine(allTracksMerged, listeningHistoryState) { tracks, historyUi ->
      val history = (historyUi as? UiState.Success)?.data.orEmpty()
      if (tracks.isEmpty() || history.isEmpty()) {
        tracks.sortedByDescending { it.playCount + it.shareCount }.take(4)
      } else {
        val topGenre =
          history.groupingBy { it.genre }.eachCount().maxByOrNull { it.value }?.key ?: ""
        val avgBpm = history.map { it.bpm }.average().toLong()
        val avgIntensity = history.map { it.intensity }.average()
        tracks
          .sortedByDescending { track ->
            var score = 0.0
            if (track.genre.equals(topGenre, ignoreCase = true)) score += 45.0
            val bpmDiff = abs(track.bpm - avgBpm).toDouble()
            score += (40.0 - bpmDiff).coerceAtLeast(0.0)
            val trackIntensity = (track.brassIntensity + track.subBassWeight) / 2.0
            score += (20.0 - abs(trackIntensity - avgIntensity) * 30.0).coerceAtLeast(0.0)
            score += (track.playCount * 0.5).coerceAtMost(15.0)
            score
          }
          .take(4)
      }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

  val analyticsSummary: StateFlow<AnalyticsSummary> =
    combine(allTracksMerged, analyticsEventsState) { tracks, _ ->
      val plays = tracks.sumOf { it.playCount }
      val shares = tracks.sumOf { it.shareCount }
      val exports = tracks.sumOf { it.exportCount }
      val yt = tracks.sumOf { it.youtubeShares }
      val sp = tracks.sumOf { it.spotifyShares }
      val other = (shares - yt - sp).coerceAtLeast(0L)
      val engRate =
        if (plays > 0L) (((shares + exports) * 100L) / plays).toInt().coerceIn(0, 100) else 0
      val top = tracks.sortedByDescending { it.playCount + it.shareCount * 2L }.take(5)
      val genres = tracks.groupingBy { it.genre }.eachCount()
      AnalyticsSummary(
        totalTracks = tracks.size,
        totalPlays = plays,
        totalShares = shares,
        totalExports = exports,
        youtubeShares = yt,
        spotifyShares = sp,
        otherShares = other,
        engagementRatePercent = engRate,
        topTracks = top,
        genreCounts = genres,
      )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AnalyticsSummary())

  init {
    viewModelScope.launch {
      Firebase.auth.currentUser?.let { user ->
        val res = repository.ensureUserProfile(user)
        if (res.isFailure) {
          _statusBanner.value =
            res.exceptionOrNull()?.localizedMessage ?: "Failed to sync warrior profile."
        }
      }
    }
  }

  fun updateForgeForm(transform: (ForgeFormState) -> ForgeFormState) {
    _forgeForm.value = transform(_forgeForm.value)
  }

  fun loadRecommendationIntoForge(rec: AiRecommendation) {
    _forgeForm.value =
      _forgeForm.value.copy(
        prompt = "${rec.title}: ${rec.promptSeed}",
        genre = rec.genre,
        styleTags = "${rec.genre.lowercase()}, ${rec.musicalKey.lowercase()}, ${rec.recommendedBpm} bpm",
        neuralAlgorithm = rec.neuralAlgorithm,
        targetBpm = rec.recommendedBpm,
        brassIntensity = rec.intensity.toFloat().coerceIn(0.2f, 1.0f),
      )
    _statusBanner.value = "Loaded \"${rec.title}\" into Forge."
  }

  fun remixTrackInForge(track: BattleTrack) {
    _forgeForm.value =
      _forgeForm.value.copy(
        isCustomMode = true,
        prompt = track.subtitle.ifBlank { track.warCryTagline.ifBlank { track.title } },
        customTitle = "${track.title} (Remix)",
        customLyrics = track.lyrics,
        styleTags = track.styleTags.ifBlank { track.genre.lowercase() },
        instrumentalOnly = track.instrumentalOnly,
        genre = track.genre,
        neuralAlgorithm = track.neuralAlgorithm,
        targetBpm = track.bpm.toInt().coerceIn(80, 175),
        brassIntensity = track.brassIntensity.toFloat().coerceIn(0.1f, 1.0f),
        choirDepth = track.choirPadDepth.toFloat().coerceIn(0.1f, 1.0f),
        subBassWeight = track.subBassWeight.toFloat().coerceIn(0.1f, 1.0f),
        isPublicVisibility = track.visibility == "PUBLIC",
        extendSourceTitle = "",
      )
    _composeState.value = ComposeUiState.Idle
    _selectedTrack.value = null
    _statusBanner.value = "Loaded \"${track.title}\" into Custom Remix Studio."
  }

  fun extendTrackInForge(track: BattleTrack) {
    val lastVerse =
      track.lyrics.lines().takeLast(6).joinToString("\n").trim()
    val seedLyrics =
      buildString {
        if (lastVerse.isNotBlank()) {
          append("[Previous Outro]\n")
          append(lastVerse)
          append("\n\n")
        }
        append("[Bridge - Escalation]\n\n[Drop - Final Climax]\n")
      }
    _forgeForm.value =
      _forgeForm.value.copy(
        isCustomMode = true,
        prompt = "Part II climax continuation of ${track.title}: ${track.subtitle}",
        customTitle = "${track.title} (Pt. II)",
        customLyrics = seedLyrics.take(1400),
        styleTags = track.styleTags.ifBlank { "${track.genre.lowercase()}, final climax, key lift" },
        instrumentalOnly = track.instrumentalOnly,
        genre = track.genre,
        neuralAlgorithm = track.neuralAlgorithm,
        targetBpm = track.bpm.toInt().coerceIn(80, 175),
        brassIntensity = (track.brassIntensity.toFloat() + 0.08f).coerceIn(0.1f, 1.0f),
        choirDepth = (track.choirPadDepth.toFloat() + 0.1f).coerceIn(0.1f, 1.0f),
        subBassWeight = track.subBassWeight.toFloat().coerceIn(0.1f, 1.0f),
        isPublicVisibility = track.visibility == "PUBLIC",
        extendSourceTitle = track.title,
      )
    _composeState.value = ComposeUiState.Idle
    _selectedTrack.value = null
    _statusBanner.value = "Extending \"${track.title}\" into Part II..."
  }

  fun generateLyricsForForge() {
    val form = _forgeForm.value
    val seed = form.prompt.trim().ifBlank { form.customTitle.trim() }.ifBlank { "Redeemed warrior rising in golden armor" }
    if (_lyricsGenLoading.value) return

    viewModelScope.launch {
      _lyricsGenLoading.value = true
      val res = composerService.generateSongLyrics(
        prompt = seed,
        genre = form.genre,
        styleTags = form.styleTags,
      )
      _lyricsGenLoading.value = false
      res.fold(
        onSuccess = { generatedLyrics ->
          _forgeForm.value =
            _forgeForm.value.copy(
              isCustomMode = true,
              instrumentalOnly = false,
              customLyrics = generatedLyrics,
            )
          _statusBanner.value = "AI crafted structured lyrics for your track!"
        },
        onFailure = { err ->
          _composeState.value =
            ComposeUiState.Error(err.localizedMessage ?: "Failed to generate AI lyrics.")
        },
      )
    }
  }

  fun composeBattleSoundtrack() {
    val form = _forgeForm.value
    if (form.prompt.isBlank() && (!form.isCustomMode || form.customLyrics.isBlank())) {
      _composeState.value = ComposeUiState.Error("Describe your song prompt or add lyrics first.")
      return
    }
    val effectivePrompt =
      form.prompt.trim().ifBlank { "Compose a song around these lyrics and mood" }
    val profile = (userProfileState.value as? UiState.Success)?.data
    val authorName =
      profile?.displayName
        ?: Firebase.auth.currentUser?.displayName
        ?: "Redeemed Warrior"
    val audioFormatLabel = profile?.tierEnum()?.audioQualityLabel ?: "WAV 44.1kHz 16-bit"

    viewModelScope.launch {
      _composeState.value = ComposeUiState.Composing("1/3 • Streaming Gemini 4 lyrics & neural score...")
      val composedResult =
        composerService.composeBattleTrack(
          userId = currentUserId,
          authorName = authorName,
          prompt = effectivePrompt,
          customTitle = if (form.isCustomMode) form.customTitle else "",
          customLyrics = if (form.isCustomMode) form.customLyrics else "",
          styleTags = form.styleTags,
          instrumentalOnly = form.instrumentalOnly,
          genre = form.genre,
          neuralAlgorithm = form.neuralAlgorithm,
          targetBpm = form.targetBpm,
          brassIntensity = form.brassIntensity,
          choirDepth = form.choirDepth,
          subBassWeight = form.subBassWeight,
          visibility = if (form.isPublicVisibility) "PUBLIC" else "PRIVATE",
          audioFormatLabel = audioFormatLabel,
          extendSourceTitle = form.extendSourceTitle,
        )

      composedResult.fold(
        onSuccess = { generated ->
          _composeState.value = ComposeUiState.Composing("2/3 • Syncing 4-stem score to Cloud Vault...")
          val saveResult = repository.saveComposedTrack(generated)
          saveResult.fold(
            onSuccess = { savedTrack ->
              _forgeForm.value = _forgeForm.value.copy(extendSourceTitle = "")
              var studioFile: File? = null
              var studioEngineName = ""
              if (form.useStudioEngine) {
                _composeState.value =
                  ComposeUiState.Composing("3/3 • Studio Vocal Engine: Suno vocals & mastering...")
                if (sunoService.isSunoAvailable) {
                  sunoService
                    .generateStudioAudio(savedTrack)
                    .onSuccess { result ->
                      studioFile = result.audioFile
                      studioEngineName = "Suno V6"
                    }
                    .onFailure { err ->
                      Log.w(TAG, "Suno engine unavailable, trying Lyria: " + err.message)
                    }
                }
                if (studioFile == null && lyriaService.isStudioEngineAvailable) {
                  lyriaService
                    .generateStudioAudio(savedTrack, fullSong = true)
                    .onSuccess { result ->
                      studioFile = result.audioFile
                      studioEngineName = "Lyria 3"
                    }
                    .onFailure { err ->
                      Log.w(TAG, "Lyria engine unavailable, using built-in synth: " + err.message)
                    }
                }
              }
              audioEngine.configureNeuralAudio(studioFile)
              _composeState.value = ComposeUiState.Success(savedTrack)
              _statusBanner.value =
                if (studioFile != null) {
                  "\"${savedTrack.title}\" forged with real studio vocals (${studioEngineName})!"
                } else {
                  "\"${savedTrack.title}\" forged & ready in stereo!"
                }
              audioEngine.resetStems()
              playOrToggleTrack(savedTrack)
            },
            onFailure = { err ->
              _composeState.value =
                ComposeUiState.Error(err.localizedMessage ?: "Failed to save track to Cloud Vault.")
            },
          )
        },
        onFailure = { err ->
          _composeState.value =
            ComposeUiState.Error(err.localizedMessage ?: "Neural composition failed.")
        },
      )
    }
  }

  fun resetComposeState() {
    _composeState.value = ComposeUiState.Idle
  }

  fun refreshAiRecommendations() {
    val history = (listeningHistoryState.value as? UiState.Success)?.data.orEmpty()
    viewModelScope.launch {
      _recommendationState.value = RecommendationUiState.Loading
      val result = composerService.generateRecommendations(history)
      result.fold(
        onSuccess = { items ->
          _recommendationState.value = RecommendationUiState.Success(items)
        },
        onFailure = { err ->
          _recommendationState.value =
            RecommendationUiState.Error(err.localizedMessage ?: "Failed to curate recommendations.")
        },
      )
    }
  }

  private fun cachedStudioAudio(trackId: String): File? =
    sunoService.cachedAudioFor(trackId) ?: lyriaService.cachedAudioFor(trackId)

  fun playOrToggleTrack(track: BattleTrack) {
    audioEngine.configureNeuralAudio(cachedStudioAudio(track.id))
    val wasPlayingThis =
      playbackState.value.activeTrackId == track.id && playbackState.value.isPlaying
    audioEngine.togglePlay(track)
    if (!wasPlayingThis) {
      viewModelScope.launch { repository.recordTrackPlay(track) }
    }
  }

  fun seekPlayback(fraction: Float) {
    audioEngine.seekTo(fraction)
  }

  fun toggleAudioStem(stem: AudioStem) {
    audioEngine.toggleStem(stem)
  }

  fun resetAudioStems() {
    audioEngine.resetStems()
  }

  fun stopAudio() {
    audioEngine.stopPlayback()
  }

  fun selectTrack(track: BattleTrack?) {
    _selectedTrack.value = track
  }

  fun shareToSocialPlatform(context: Context, track: BattleTrack, platform: SocialPlatform) {
    viewModelScope.launch {
      audioEngine.configureNeuralAudio(cachedStudioAudio(track.id))
      _statusBanner.value = "Rendering master audio for ${platform.label}..."
      val shareResult = SocialShareHelper.shareTrackToPlatform(context, audioEngine, track, platform)
      shareResult.fold(
        onSuccess = {
          repository.recordSocialShare(track, platform)
          _statusBanner.value = "Opened ${platform.label} share for \"${track.title}\""
        },
        onFailure = { err ->
          _statusBanner.value = err.localizedMessage ?: "Failed to share to ${platform.label}"
        },
      )
    }
  }

  fun requestWavSave(track: BattleTrack, format: ExportFormat) {
    _pendingSaveTrack.value = track to format
  }

  fun clearPendingWavSave() {
    _pendingSaveTrack.value = null
  }

  fun exportWavToUri(context: Context, uri: Uri, track: BattleTrack, format: ExportFormat) {
    val profile = (userProfileState.value as? UiState.Success)?.data
    viewModelScope.launch {
      try {
        audioEngine.configureNeuralAudio(cachedStudioAudio(track.id))
        _statusBanner.value = "Mastering ${format.label}..."
        val bytes = audioEngine.exportTrackWavBytes(track, format)
        withContext(Dispatchers.IO) {
          context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(bytes)
            out.flush()
          } ?: error("Unable to open destination file.")
        }
        val sizeKb = (bytes.size / 1024L).coerceAtLeast(1L)
        val jobResult = repository.createExportJob(track, format, sizeKb, profile)
        jobResult.fold(
          onSuccess = {
            _statusBanner.value =
              "Exported \"${track.title}\" (${sizeKb} KB ${format.label}) & synced job."
          },
          onFailure = { err ->
            _statusBanner.value = err.localizedMessage ?: "WAV saved, quota sync warning."
          },
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _statusBanner.value = e.localizedMessage ?: "Failed to export WAV file."
      } finally {
        _pendingSaveTrack.value = null
      }
    }
  }

  fun queueCloudExport(context: Context, track: BattleTrack, format: ExportFormat) {
    val profile = (userProfileState.value as? UiState.Success)?.data
    viewModelScope.launch {
      try {
        audioEngine.configureNeuralAudio(cachedStudioAudio(track.id))
        val (_, sizeKb) = audioEngine.exportTrackToWavFile(context, track, format)
        val res = repository.createExportJob(track, format, sizeKb, profile)
        res.fold(
          onSuccess = {
            _statusBanner.value = "Mastered ${format.label} (${sizeKb} KB) & logged export."
          },
          onFailure = { err ->
            _statusBanner.value = err.localizedMessage ?: "Export failed."
          },
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _statusBanner.value = e.localizedMessage ?: "Export failed."
      }
    }
  }

  fun toggleVisibility(track: BattleTrack) {
    viewModelScope.launch {
      repository.toggleTrackVisibility(track).onFailure {
        _statusBanner.value = it.localizedMessage ?: "Failed to update track visibility"
      }
    }
  }

  fun deleteTrack(track: BattleTrack) {
    viewModelScope.launch {
      if (playbackState.value.activeTrackId == track.id) {
        audioEngine.stopPlayback()
      }
      repository.deleteTrack(track.id)
        .onSuccess {
          if (_selectedTrack.value?.id == track.id) _selectedTrack.value = null
          _statusBanner.value = "Removed \"${track.title}\" from Cloud Vault."
        }
        .onFailure {
          _statusBanner.value = it.localizedMessage ?: "Failed to delete track."
        }
    }
  }

  fun ownerUpdateExportStatus(job: ExportJob, status: ExportStatus) {
    if (!isOwner) return
    viewModelScope.launch {
      repository.updateExportJobStatus(job.id, status)
        .onSuccess { _statusBanner.value = "Export \"${job.trackTitle}\" -> ${status.label}" }
        .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to update export status." }
    }
  }

  fun ownerUpdateUserTier(user: UserProfile, tier: SubscriptionTier, status: String = "ACTIVE") {
    if (!isOwner) return
    viewModelScope.launch {
      repository.updateUserSubscriptionTier(user.userId, tier, status)
        .onSuccess {
          _statusBanner.value = "Updated ${user.displayName} to ${tier.label} ($status)"
        }
        .onFailure {
          _statusBanner.value = it.localizedMessage ?: "Failed to update user tier."
        }
    }
  }

  fun dismissBanner() {
    _statusBanner.value = null
  }

  private fun <T> Flow<T>.toUiState(fallbackMessage: String): StateFlow<UiState<T>> =
    this.map<T, UiState<T>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, fallbackMessage, rootError)
        emit(UiState.Error(rootError.localizedMessage ?: fallbackMessage))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UiState.Loading,
      )

  override fun onCleared() {
    super.onCleared()
    audioEngine.release()
  }

  companion object {
    private const val TAG = "WarriorVM"
    private const val STOP_TIMEOUT_MS = 5000L
  }
}
