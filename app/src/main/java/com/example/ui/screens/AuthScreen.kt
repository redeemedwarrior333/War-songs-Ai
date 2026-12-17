package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.PhoneIphone
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.core.FederatedAuthProvider
import com.example.core.GoogleSignInButton
import com.example.core.checkPendingFederatedSignIn
import com.example.core.onFederatedProviderClicked
import com.example.core.onGoogleAccountPickerClicked
import com.example.ui.theme.AuthCrimsonTint
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.DeckGradientTop
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.ForgedSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SubtleOutline

@Composable
fun AuthScreen(
  onAuthSuccess: () -> Unit,
  initialErrorMessage: String? = null,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  var errorMessage by remember(initialErrorMessage) { mutableStateOf(initialErrorMessage) }
  var activeAuthMethod by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(Unit) {
    checkPendingFederatedSignIn(
      context = context,
      onAuthSuccess = {
        errorMessage = null
        activeAuthMethod = null
        onAuthSuccess()
      },
      onAuthError = { msg ->
        activeAuthMethod = null
        errorMessage = msg
      },
      scope = scope,
    )
  }

  Scaffold(containerColor = ObsidianVoid) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors = listOf(DeckGradientTop, ObsidianVoid, AuthCrimsonTint),
            )
          )
          .padding(innerPadding),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .widthIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Box(
          modifier =
            Modifier.size(92.dp)
              .clip(CircleShape)
              .border(2.dp, BurnishedGold, CircleShape),
        ) {
          Image(
            painter = painterResource(id = R.drawable.ic_warrior_emblem),
            contentDescription = "Redeemed Warrior Emblem",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
          text = "REDEEMED WARRIOR",
          style = MaterialTheme.typography.displayMedium,
          color = BurnishedGold,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "Neural Battle Soundtrack Composer",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(22.dp))

        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = ForgedSurface),
          modifier = Modifier.fillMaxWidth().border(1.dp, SubtleOutline, MaterialTheme.shapes.large),
        ) {
          Column {
            Box(modifier = Modifier.fillMaxWidth().height(136.dp)) {
              Image(
                painter = painterResource(id = R.drawable.img_forge_banner),
                contentDescription = "Battle soundtrack studio banner",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
              )
              Box(
                modifier =
                  Modifier.fillMaxSize()
                    .background(
                      Brush.verticalGradient(
                        colors = listOf(Color.Transparent, ForgedSurface),
                      )
                    )
              )
            }
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
              FeatureBullet(
                icon = Icons.Filled.AutoAwesome,
                title = "Suno-Grade 4-Stem AI Forge",
                subtitle = "Compose songs, lyrics, and real-time 4-stem mixes with Gemini AI.",
              )
              FeatureBullet(
                icon = Icons.Filled.CloudQueue,
                title = "Cloud Vault & Master WAV Export",
                subtitle = "Sync lossless scores across devices and export 48kHz WAV masters.",
              )
              FeatureBullet(
                icon = Icons.Filled.Share,
                title = "One-Click YouTube & Spotify Share",
                subtitle = "Post rendered audio tracks directly with live engagement analytics.",
              )
              FeatureBullet(
                icon = Icons.Filled.GraphicEq,
                title = "Owner Governance • Always Free to Owner",
                subtitle = "Manage user subscription tiers, exports, and personalized AI picks.",
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(22.dp))

        GoogleSignInButton(
          enabled = activeAuthMethod == null || activeAuthMethod == "google",
          isBusy = activeAuthMethod == "google",
          onLoadingChanged = { loading ->
            activeAuthMethod = if (loading) "google" else null
          },
          onAuthSuccess = {
            errorMessage = null
            activeAuthMethod = null
            onAuthSuccess()
          },
          onAuthError = { msg ->
            activeAuthMethod = null
            errorMessage = msg
          },
        )

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
          onClick = {
            errorMessage = null
            activeAuthMethod = "google_picker"
            onGoogleAccountPickerClicked(
              context = context,
              credentialManager = credentialManager,
              onAuthSuccess = {
                activeAuthMethod = null
                onAuthSuccess()
              },
              onAuthError = { msg ->
                activeAuthMethod = null
                errorMessage = msg
              },
              scope = scope,
              onAuthCancelled = { activeAuthMethod = null },
            )
          },
          enabled = activeAuthMethod == null,
          border = BorderStroke(1.dp, SubtleOutline),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = ForgedSurface,
              contentColor = MaterialTheme.colorScheme.onSurface,
            ),
          shape = RoundedCornerShape(14.dp),
          modifier =
            Modifier.fillMaxWidth()
              .height(48.dp)
              .testTag("google_account_picker_button"),
        ) {
          if (activeAuthMethod == "google_picker") {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              color = BurnishedGold,
              strokeWidth = 2.dp,
            )
          } else {
            Icon(
              imageVector = Icons.Filled.ManageAccounts,
              contentDescription = null,
              tint = BurnishedGold,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(R.string.sign_in_google_choose),
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          HorizontalDivider(modifier = Modifier.weight(1f), color = SubtleOutline)
          Text(
            text = stringResource(R.string.sign_in_more_divider),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          HorizontalDivider(modifier = Modifier.weight(1f), color = SubtleOutline)
        }

        Spacer(modifier = Modifier.height(14.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            FederatedLoginButton(
              provider = FederatedAuthProvider.GITHUB,
              icon = Icons.Filled.Code,
              label = stringResource(R.string.sign_in_github),
              isLoading = activeAuthMethod == FederatedAuthProvider.GITHUB.providerId,
              enabled = activeAuthMethod == null,
              onClick = {
                errorMessage = null
                activeAuthMethod = FederatedAuthProvider.GITHUB.providerId
                onFederatedProviderClicked(
                  context = context,
                  provider = FederatedAuthProvider.GITHUB,
                  onAuthSuccess = {
                    activeAuthMethod = null
                    onAuthSuccess()
                  },
                  onAuthError = { msg ->
                    activeAuthMethod = null
                    errorMessage = msg
                  },
                  scope = scope,
                  onAuthCancelled = { activeAuthMethod = null },
                )
              },
              modifier = Modifier.weight(1f),
            )
            FederatedLoginButton(
              provider = FederatedAuthProvider.MICROSOFT,
              icon = Icons.Filled.GridView,
              label = stringResource(R.string.sign_in_microsoft),
              isLoading = activeAuthMethod == FederatedAuthProvider.MICROSOFT.providerId,
              enabled = activeAuthMethod == null,
              onClick = {
                errorMessage = null
                activeAuthMethod = FederatedAuthProvider.MICROSOFT.providerId
                onFederatedProviderClicked(
                  context = context,
                  provider = FederatedAuthProvider.MICROSOFT,
                  onAuthSuccess = {
                    activeAuthMethod = null
                    onAuthSuccess()
                  },
                  onAuthError = { msg ->
                    activeAuthMethod = null
                    errorMessage = msg
                  },
                  scope = scope,
                  onAuthCancelled = { activeAuthMethod = null },
                )
              },
              modifier = Modifier.weight(1f),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            FederatedLoginButton(
              provider = FederatedAuthProvider.APPLE,
              icon = Icons.Filled.PhoneIphone,
              label = stringResource(R.string.sign_in_apple),
              isLoading = activeAuthMethod == FederatedAuthProvider.APPLE.providerId,
              enabled = activeAuthMethod == null,
              onClick = {
                errorMessage = null
                activeAuthMethod = FederatedAuthProvider.APPLE.providerId
                onFederatedProviderClicked(
                  context = context,
                  provider = FederatedAuthProvider.APPLE,
                  onAuthSuccess = {
                    activeAuthMethod = null
                    onAuthSuccess()
                  },
                  onAuthError = { msg ->
                    activeAuthMethod = null
                    errorMessage = msg
                  },
                  scope = scope,
                  onAuthCancelled = { activeAuthMethod = null },
                )
              },
              modifier = Modifier.weight(1f),
            )
            FederatedLoginButton(
              provider = FederatedAuthProvider.X,
              icon = Icons.Filled.AlternateEmail,
              label = stringResource(R.string.sign_in_x),
              isLoading = activeAuthMethod == FederatedAuthProvider.X.providerId,
              enabled = activeAuthMethod == null,
              onClick = {
                errorMessage = null
                activeAuthMethod = FederatedAuthProvider.X.providerId
                onFederatedProviderClicked(
                  context = context,
                  provider = FederatedAuthProvider.X,
                  onAuthSuccess = {
                    activeAuthMethod = null
                    onAuthSuccess()
                  },
                  onAuthError = { msg ->
                    activeAuthMethod = null
                    errorMessage = msg
                  },
                  scope = scope,
                  onAuthCancelled = { activeAuthMethod = null },
                )
              },
              modifier = Modifier.weight(1f),
            )
          }
        }

        if (errorMessage != null) {
          Spacer(modifier = Modifier.height(14.dp))
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, EmberCrimson.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
          ) {
            Text(
              text = errorMessage.orEmpty(),
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.padding(14.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun FederatedLoginButton(
  provider: FederatedAuthProvider,
  icon: ImageVector,
  label: String,
  isLoading: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedButton(
    onClick = onClick,
    enabled = enabled && !isLoading,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, SubtleOutline),
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    colors =
      ButtonDefaults.outlinedButtonColors(
        containerColor = ForgedSurface,
        contentColor = MaterialTheme.colorScheme.onSurface,
      ),
    modifier = modifier.height(50.dp).testTag(provider.testTag),
  ) {
    if (isLoading) {
      CircularProgressIndicator(
        modifier = Modifier.size(18.dp),
        color = BurnishedGold,
        strokeWidth = 2.dp,
      )
    } else {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = BurnishedGold,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun FeatureBullet(icon: ImageVector, title: String, subtitle: String) {
  Row(
    verticalAlignment = Alignment.Top,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      modifier =
        Modifier.size(34.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(BurnishedGold.copy(alpha = 0.14f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = BurnishedGold,
        modifier = Modifier.size(18.dp),
      )
    }
    Column {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
