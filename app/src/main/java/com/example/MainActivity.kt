package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.audio.BattleAudioEngine
import com.example.audio.SocialPlatform
import com.example.core.attemptAutoSignIn
import com.example.core.configureAppCheck
import com.example.core.signOut
import com.example.data.LyriaMusicService
import com.example.data.NeuralComposerService
import com.example.data.SunoMusicService
import com.example.data.WarriorRepository
import com.example.ui.components.NowPlayingBar
import com.example.ui.components.TrackDetailSheet
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ForgeScreen
import com.example.ui.screens.OwnerDashboardScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ForgedSurface
import com.example.ui.theme.IronSlate
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.RedeemedWarriorTheme
import com.example.viewmodel.UiState
import com.example.viewmodel.WarriorViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class WarriorTab(
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
) {
  FORGE("Forge", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_forge"),
  VAULT("Vault", Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic, "nav_vault"),
  ANALYTICS("Pulse", Icons.Filled.Analytics, Icons.Outlined.Analytics, "nav_analytics"),
  COMMAND("Command", Icons.Filled.AdminPanelSettings, Icons.Outlined.AdminPanelSettings, "nav_command"),
}

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
    configureAppCheck(this, intent)

    enableEdgeToEdge()
    setContent {
      RedeemedWarriorTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = ObsidianVoid) {
          AppNavigation()
        }
      }
    }
  }
}

@Composable
fun AppNavigation() {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val firebaseInitialized =
    remember(context) {
      try {
        FirebaseApp.getApps(context).isNotEmpty() || FirebaseApp.initializeApp(context) != null
      } catch (_: Exception) {
        false
      }
    }

  if (!firebaseInitialized) {
    AuthScreen(
      onAuthSuccess = {},
      initialErrorMessage =
        "Firebase configuration (app/google-services.json) is missing in this build. Add it to enable Google Sign-In, Cloud Vault, and AI composition.",
    )
    return
  }

  val credentialManager = remember(context) { CredentialManager.create(context) }

  var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

  LaunchedEffect(Unit) {
    if (Firebase.auth.currentUser == null) {
      attemptAutoSignIn(
        context = context,
        credentialManager = credentialManager,
        onAuthSuccess = { currentUser = Firebase.auth.currentUser },
        onUnauthenticated = { currentUser = Firebase.auth.currentUser },
        scope = scope,
      )
    }
  }

  DisposableEffect(Unit) {
    val listener = FirebaseAuth.AuthStateListener { auth -> currentUser = auth.currentUser }
    Firebase.auth.addAuthStateListener(listener)
    onDispose { Firebase.auth.removeAuthStateListener(listener) }
  }

  val user = currentUser
  if (user == null) {
    AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
  } else {
    val uid = user.uid
    key(uid) {
      val viewModel: WarriorViewModel =
        viewModel(
          key = uid,
          factory =
            viewModelFactory {
              initializer {
                val app =
                  checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                  }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                WarriorViewModel(
                  repository = WarriorRepository(db),
                  composerService = NeuralComposerService(),
                  lyriaService = LyriaMusicService(app),
                  sunoService = SunoMusicService(app),
                  audioEngine = BattleAudioEngine(),
                  currentUserId = uid,
                )
              }
            },
        )

      RedeemedWarriorStudioShell(
        viewModel = viewModel,
        onSignOut = {
          viewModel.stopAudio()
          signOut(credentialManager = credentialManager, scope = scope)
        },
      )
    }
  }
}

@Composable
private fun RedeemedWarriorStudioShell(
  viewModel: WarriorViewModel,
  onSignOut: () -> Unit,
) {
  val context = LocalContext.current
  var activeTab by rememberSaveable { mutableStateOf(WarriorTab.FORGE) }
  val snackbarHostState = remember { SnackbarHostState() }

  val forgeForm by viewModel.forgeForm.collectAsStateWithLifecycle()
  val composeState by viewModel.composeState.collectAsStateWithLifecycle()
  val lyricsGenLoading by viewModel.lyricsGenLoading.collectAsStateWithLifecycle()
  val recommendationState by viewModel.recommendationState.collectAsStateWithLifecycle()
  val userProfileState by viewModel.userProfileState.collectAsStateWithLifecycle()
  val myTracksState by viewModel.myTracksState.collectAsStateWithLifecycle()
  val allTracks by viewModel.allTracksMerged.collectAsStateWithLifecycle()
  val recommendedTracks by viewModel.recommendedVaultTracks.collectAsStateWithLifecycle()
  val listeningHistoryState by viewModel.listeningHistoryState.collectAsStateWithLifecycle()
  val exportJobsState by viewModel.exportJobsState.collectAsStateWithLifecycle()
  val analyticsEventsState by viewModel.analyticsEventsState.collectAsStateWithLifecycle()
  val allUsersState by viewModel.allUsersState.collectAsStateWithLifecycle()
  val analyticsSummary by viewModel.analyticsSummary.collectAsStateWithLifecycle()
  val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
  val selectedTrack by viewModel.selectedTrack.collectAsStateWithLifecycle()
  val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
  val pendingSaveTrack by viewModel.pendingSaveTrack.collectAsStateWithLifecycle()

  val createWavLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("audio/wav"),
    ) { uri ->
      val pending = pendingSaveTrack
      if (uri != null && pending != null) {
        viewModel.exportWavToUri(context, uri, pending.first, pending.second)
      } else {
        viewModel.clearPendingWavSave()
      }
    }

  LaunchedEffect(pendingSaveTrack) {
    pendingSaveTrack?.let { (track, format) ->
      val safeName =
        track.title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank {
          "battle_track"
        }
      createWavLauncher.launch("${safeName}_${format.name.lowercase()}.wav")
    }
  }

  LaunchedEffect(statusBanner) {
    statusBanner?.let { msg ->
      snackbarHostState.showSnackbar(msg)
      viewModel.dismissBanner()
    }
  }

  // Handle system back cleanly when on secondary tabs or inspecting a track
  BackHandler(enabled = selectedTrack != null || activeTab != WarriorTab.FORGE) {
    if (selectedTrack != null) {
      viewModel.selectTrack(null)
    } else if (activeTab != WarriorTab.FORGE) {
      activeTab = WarriorTab.FORGE
    }
  }

  val activeTrack =
    remember(playbackState.activeTrackId, allTracks) {
      allTracks.firstOrNull { it.id == playbackState.activeTrackId }
    }
  val userProfile = (userProfileState as? UiState.Success)?.data
  val listeningHistory = (listeningHistoryState as? UiState.Success)?.data.orEmpty()

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavigationRail = maxWidth >= 600.dp

    Scaffold(
      containerColor = ObsidianVoid,
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      bottomBar = {
        if (!useNavigationRail) {
          Column(modifier = Modifier.fillMaxWidth()) {
            AnimatedVisibility(visible = activeTrack != null) {
              activeTrack?.let { track ->
                NowPlayingBar(
                  track = track,
                  playbackState = playbackState,
                  onTogglePlay = { viewModel.playOrToggleTrack(track) },
                  onOpenDetail = { viewModel.selectTrack(track) },
                  onQuickShare = {
                    viewModel.shareToSocialPlatform(context, track, SocialPlatform.GENERAL)
                  },
                )
              }
            }
            NavigationBar(containerColor = IronSlate) {
              WarriorTab.entries.forEach { tab ->
                val selected = activeTab == tab
                NavigationBarItem(
                  selected = selected,
                  onClick = { activeTab = tab },
                  icon = {
                    Icon(
                      imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                      contentDescription = tab.label,
                    )
                  },
                  label = { Text(tab.label) },
                  colors =
                    NavigationBarItemDefaults.colors(
                      selectedIconColor = ObsidianVoid,
                      selectedTextColor = BurnishedGold,
                      indicatorColor = BurnishedGold,
                      unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                      unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                  modifier = Modifier.testTag(tab.testTag),
                )
              }
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize()) {
        if (useNavigationRail) {
          NavigationRail(
            containerColor = IronSlate,
            modifier = Modifier.fillMaxHeight(),
          ) {
            WarriorTab.entries.forEach { tab ->
              val selected = activeTab == tab
              NavigationRailItem(
                selected = selected,
                onClick = { activeTab = tab },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.label,
                  )
                },
                label = { Text(tab.label) },
                modifier = Modifier.testTag(tab.testTag),
              )
            }
          }
        }

        Box(
          modifier = Modifier.weight(1f).fillMaxHeight(),
          contentAlignment = Alignment.TopCenter,
        ) {
          Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxSize()) {
            val contentPadding =
              PaddingValues(
                top = innerPadding.calculateTopPadding(),
                bottom = innerPadding.calculateBottomPadding(),
              )

            when (activeTab) {
              WarriorTab.FORGE ->
                ForgeScreen(
                  form = forgeForm,
                  composeState = composeState,
                  lyricsGenLoading = lyricsGenLoading,
                  recommendationState = recommendationState,
                  recommendedTracks = recommendedTracks,
                  listeningHistory = listeningHistory,
                  userProfile = userProfile,
                  isOwner = viewModel.isOwner,
                  onUpdateForm = viewModel::updateForgeForm,
                  onGenerateLyrics = viewModel::generateLyricsForForge,
                  onComposeClick = viewModel::composeBattleSoundtrack,
                  onRefreshRecommendations = viewModel::refreshAiRecommendations,
                  onLoadRecommendation = viewModel::loadRecommendationIntoForge,
                  onPlayTrack = viewModel::playOrToggleTrack,
                  onSelectTrack = viewModel::selectTrack,
                  contentPadding = contentPadding,
                )
              WarriorTab.VAULT ->
                VaultScreen(
                  myTracksState = myTracksState,
                  allTracks = allTracks,
                  currentUserId = viewModel.currentUserId,
                  isOwner = viewModel.isOwner,
                  playbackState = playbackState,
                  onPlayTrack = viewModel::playOrToggleTrack,
                  onSelectTrack = viewModel::selectTrack,
                  onRemixTrack = { track ->
                    viewModel.remixTrackInForge(track)
                    activeTab = WarriorTab.FORGE
                  },
                  onExtendTrack = { track ->
                    viewModel.extendTrackInForge(track)
                    activeTab = WarriorTab.FORGE
                  },
                  onSharePlatform = { track, platform ->
                    viewModel.shareToSocialPlatform(context, track, platform)
                  },
                  onExportWav = viewModel::requestWavSave,
                  onToggleVisibility = viewModel::toggleVisibility,
                  onDeleteTrack = viewModel::deleteTrack,
                  onGoToForge = { activeTab = WarriorTab.FORGE },
                  contentPadding = contentPadding,
                )
              WarriorTab.ANALYTICS ->
                AnalyticsScreen(
                  summary = analyticsSummary,
                  eventsState = analyticsEventsState,
                  contentPadding = contentPadding,
                )
              WarriorTab.COMMAND ->
                OwnerDashboardScreen(
                  isOwner = viewModel.isOwner,
                  currentProfileState = userProfileState,
                  allUsersState = allUsersState,
                  exportJobsState = exportJobsState,
                  onUpdateUserTier = viewModel::ownerUpdateUserTier,
                  onUpdateExportStatus = viewModel::ownerUpdateExportStatus,
                  onSignOut = onSignOut,
                  contentPadding = contentPadding,
                )
            }

            if (useNavigationRail && activeTrack != null) {
              NowPlayingBar(
                track = activeTrack,
                playbackState = playbackState,
                onTogglePlay = { viewModel.playOrToggleTrack(activeTrack) },
                onOpenDetail = { viewModel.selectTrack(activeTrack) },
                onQuickShare = {
                  viewModel.shareToSocialPlatform(context, activeTrack, SocialPlatform.GENERAL)
                },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
              )
            }
          }
        }
      }
    }
  }

  selectedTrack?.let { track ->
    TrackDetailSheet(
      track = track,
      playbackState = playbackState,
      onDismiss = { viewModel.selectTrack(null) },
      onTogglePlay = { viewModel.playOrToggleTrack(track) },
      onSeekTo = viewModel::seekPlayback,
      onToggleStem = viewModel::toggleAudioStem,
      onResetStems = viewModel::resetAudioStems,
      onRemixTrack = { t ->
        viewModel.remixTrackInForge(t)
        activeTab = WarriorTab.FORGE
      },
      onExtendTrack = { t ->
        viewModel.extendTrackInForge(t)
        activeTab = WarriorTab.FORGE
      },
      onSharePlatform = { platform ->
        viewModel.shareToSocialPlatform(context, track, platform)
      },
      onSaveWav = { format -> viewModel.requestWavSave(track, format) },
      onArchiveToVault = { format -> viewModel.queueCloudExport(context, track, format) },
    )
  }
}
