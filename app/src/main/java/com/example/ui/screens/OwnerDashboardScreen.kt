package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.getDeviceAppCheckDebugSecret
import com.example.model.ExportJob
import com.example.model.ExportStatus
import com.example.model.OWNER_EMAIL
import com.example.model.SubscriptionTier
import com.example.model.UserProfile
import com.example.ui.theme.AzureRune
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.EmeraldShield
import com.example.ui.theme.ForgedSurface
import com.example.ui.theme.ForgedSurfaceElevated
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.SubtleOutline
import com.example.viewmodel.UiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwnerDashboardScreen(
  isOwner: Boolean,
  currentProfileState: UiState<UserProfile?>,
  allUsersState: UiState<List<UserProfile>>,
  exportJobsState: UiState<List<ExportJob>>,
  onUpdateUserTier: (UserProfile, SubscriptionTier, String) -> Unit,
  onUpdateExportStatus: (ExportJob, ExportStatus) -> Unit,
  onSignOut: () -> Unit,
  contentPadding: PaddingValues,
) {
  val context = LocalContext.current
  val context = LocalContext.current
  val currentProfile = (currentProfileState as? UiState.Success)?.data
  var debugTokenCopied by remember { mutableStateOf(false) }
  var debugTokenCopied by remember { mutableStateOf(false) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding =
      PaddingValues(
        top = contentPadding.calculateTopPadding() + 12.dp,
        bottom = contentPadding.calculateBottomPadding() + 92.dp,
        start = 16.dp,
        end = 16.dp,
      ),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    // Header + Sign Out
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = if (isOwner) "OWNER COMMAND" else "WARRIOR TIER",
            style = MaterialTheme.typography.displayMedium,
            color = BurnishedGold,
          )
          Text(
            text =
              if (isOwner) "Manage track exports & user subscription tiers"
              else "Your membership, audio quality & export quota",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        OutlinedButton(
          onClick = onSignOut,
          modifier = Modifier.height(48.dp).testTag("sign_out_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
            contentDescription = "Sign out",
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Sign out")
        }
      }
    }

    // Active Plan / Owner Always Free Shield Card
    item {
      val tier = if (isOwner) SubscriptionTier.OWNER_FREE else (currentProfile?.tierEnum() ?: SubscriptionTier.SQUIRE_FREE)
      val used = currentProfile?.exportsUsed ?: 0L
      val limit = if (isOwner) SubscriptionTier.OWNER_FREE.monthlyExportLimit else (currentProfile?.monthlyExportsLimit ?: 5L)

      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = ForgedSurface),
        modifier =
          Modifier.fillMaxWidth()
            .border(
              1.5.dp,
              if (isOwner) EmeraldShield else BurnishedGold,
              MaterialTheme.shapes.large,
            ),
      ) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = if (isOwner) Icons.Filled.AdminPanelSettings else Icons.Filled.WorkspacePremium,
              contentDescription = null,
              tint = if (isOwner) EmeraldShield else BurnishedGold,
              modifier = Modifier.size(28.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = if (isOwner) "OWNER ACCESS • ALWAYS FREE ($0.00)" else tier.label,
                style = MaterialTheme.typography.titleLarge,
                color = if (isOwner) EmeraldShield else BurnishedGold,
              )
              Text(
                text = currentProfile?.email?.ifBlank { OWNER_EMAIL } ?: "",
                style = MonoMetricStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Text(
            text = tier.perks,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          if (!isOwner) {
            val ratio = if (limit > 0L) (used.toFloat() / limit.toFloat()).coerceIn(0f, 1f) else 0f
            LinearProgressIndicator(
              progress = { ratio },
              color = BurnishedGold,
              trackColor = SubtleOutline,
              modifier = Modifier.fillMaxWidth().height(8.dp),
            )
            Text(
              text = "$used / $limit monthly WAV exports used • ${tier.audioQualityLabel}",
              style = MonoMetricStyle,
              color = AzureRune,
            )
          } else {
            Surface(
              color = EmeraldShield.copy(alpha = 0.14f),
              shape = RoundedCornerShape(10.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = EmeraldShield, modifier = Modifier.size(18.dp))
                Text(
                  text = "Owner Unlimited: $used exports completed • $0.00 forever free",
                  style = MonoMetricStyle,
                  color = EmeraldShield,
                )
              }
            }
          }
        }
      }
    }

    if (BuildConfig.DEBUG) {
      val debugSecret = getDeviceAppCheckDebugSecret(context)
      item {
        Surface(
          color = ForgedSurfaceElevated,
          shape = RoundedCornerShape(14.dp),
          modifier =
            Modifier.fillMaxWidth()
              .border(1.dp, AzureRune.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
              .testTag("owner_appcheck_debug_card"),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Filled.Shield, contentDescription = null, tint = AzureRune, modifier = Modifier.size(20.dp))
              Text(
                text = "Debug APK • App Check Device Token",
                style = MaterialTheme.typography.titleMedium,
                color = AzureRune,
              )
            }
            Text(
              text =
                "Physical-device debug APKs use an auto-generated debug secret. Register this token in Firebase Console -> App Check -> Apps -> Manage debug tokens to unlock cloud AI & DB on this phone.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (debugSecret != null) {
              Text(
                text = debugSecret,
                style = MonoMetricStyle,
                color = BurnishedGold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              OutlinedButton(
                onClick = {
                  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                  clipboard.setPrimaryClip(ClipData.newPlainText("App Check Debug Token", debugSecret))
                  debugTokenCopied = true
                },
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("owner_copy_debug_token_button"),
              ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (debugTokenCopied) "Copied Device Debug Token" else "Copy Device Debug Token")
              }
            }
          }
        }
      }
    }

    if (BuildConfig.DEBUG) {
      val debugSecret = getDeviceAppCheckDebugSecret(context)
      item {
        Surface(
          color = ForgedSurfaceElevated,
          shape = RoundedCornerShape(14.dp),
          modifier =
            Modifier.fillMaxWidth()
              .border(1.dp, AzureRune.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
              .testTag("owner_appcheck_debug_card"),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Filled.Shield, contentDescription = null, tint = AzureRune, modifier = Modifier.size(20.dp))
              Text(
                text = "Debug APK • App Check Device Token",
                style = MaterialTheme.typography.titleMedium,
                color = AzureRune,
              )
            }
            Text(
              text =
                "Physical-device debug APKs use an auto-generated debug secret. Register this token in Firebase Console -> App Check -> Apps -> Manage debug tokens to unlock cloud AI & DB on this phone.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (debugSecret != null) {
              Text(
                text = debugSecret,
                style = MonoMetricStyle,
                color = BurnishedGold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              OutlinedButton(
                onClick = {
                  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                  clipboard.setPrimaryClip(ClipData.newPlainText("App Check Debug Token", debugSecret))
                  debugTokenCopied = true
                },
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("owner_copy_debug_token_button"),
              ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (debugTokenCopied) "Copied Device Debug Token" else "Copy Device Debug Token")
              }
            }
          }
        }
      }
    }

    // Owner Only: User Subscription Tier Governance
    if (isOwner) {
      item {
        Text(
          text = "User Subscription Tiers",
          style = MaterialTheme.typography.titleLarge,
          color = BurnishedGold,
        )
      }

      when (allUsersState) {
        is UiState.Loading -> item { CircularProgressIndicator(color = BurnishedGold) }
        is UiState.Error ->
          item {
            Text(text = allUsersState.message, color = EmberCrimson, style = MaterialTheme.typography.bodyMedium)
          }
        is UiState.Success -> {
          val users = allUsersState.data
          if (users.isEmpty()) {
            item {
              Text(
                text = "No warrior accounts registered yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          } else {
            items(users, key = { it.userId }) { user ->
              val isAccountOwner = user.email.equals(OWNER_EMAIL, ignoreCase = true)
              Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = ForgedSurface),
                modifier =
                  Modifier.fillMaxWidth()
                    .border(1.dp, SubtleOutline, MaterialTheme.shapes.medium)
                    .testTag("owner_user_card_${user.userId}"),
              ) {
                Column(
                  modifier = Modifier.padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = user.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = user.email.ifBlank { user.userId },
                        style = MonoMetricStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    Surface(
                      color =
                        if (isAccountOwner) EmeraldShield.copy(alpha = 0.2f)
                        else BurnishedGold.copy(alpha = 0.16f),
                      shape = RoundedCornerShape(8.dp),
                    ) {
                      Text(
                        text =
                          if (isAccountOwner) "OWNER FREE"
                          else "${user.tierEnum().label} (${user.exportsUsed}/${user.monthlyExportsLimit})",
                        style = MonoMetricStyle,
                        color = if (isAccountOwner) EmeraldShield else BurnishedGold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                      )
                    }
                  }

                  if (!isAccountOwner) {
                    FlowRow(
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                      verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      listOf(
                        SubscriptionTier.SQUIRE_FREE,
                        SubscriptionTier.VANGUARD_PRO,
                        SubscriptionTier.WARLORD_STUDIO,
                      ).forEach { tierOption ->
                        FilterChip(
                          selected = user.subscriptionTier == tierOption.name,
                          onClick = { onUpdateUserTier(user, tierOption, user.subscriptionStatus) },
                          label = { Text(tierOption.label) },
                          colors =
                            FilterChipDefaults.filterChipColors(
                              selectedContainerColor = BurnishedGold.copy(alpha = 0.22f),
                              selectedLabelColor = BurnishedGold,
                            ),
                        )
                      }
                      FilterChip(
                        selected = user.subscriptionStatus == "ACTIVE",
                        onClick = {
                          val nextStatus = if (user.subscriptionStatus == "ACTIVE") "PAUSED" else "ACTIVE"
                          onUpdateUserTier(user, user.tierEnum(), nextStatus)
                        },
                        label = {
                          Text(if (user.subscriptionStatus == "ACTIVE") "Active" else "Paused")
                        },
                        colors =
                          FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldShield.copy(alpha = 0.2f),
                            selectedLabelColor = EmeraldShield,
                          ),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    } else {
      // Non-Owner Subscription Tiers Reference
      item {
        Text(
          text = "Available Membership Tiers",
          style = MaterialTheme.typography.titleLarge,
          color = BurnishedGold,
        )
      }
      items(
        listOf(
          SubscriptionTier.SQUIRE_FREE,
          SubscriptionTier.VANGUARD_PRO,
          SubscriptionTier.WARLORD_STUDIO,
        ),
        key = { it.name },
      ) { tier ->
        val isCurrent = currentProfile?.subscriptionTier == tier.name
        Surface(
          color = ForgedSurface,
          shape = MaterialTheme.shapes.medium,
          modifier =
            Modifier.fillMaxWidth()
              .border(
                1.dp,
                if (isCurrent) BurnishedGold else SubtleOutline,
                MaterialTheme.shapes.medium,
              ),
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(text = tier.label, style = MaterialTheme.typography.titleMedium, color = BurnishedGold)
              Text(text = tier.perks, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(text = tier.priceDisplay, style = MonoMetricStyle, color = EmeraldShield)
          }
        }
      }
    }

    // Track Export Queue (Owner manages all; User sees own exports)
    item {
      Text(
        text = if (isOwner) "Track Exports Queue & Cloud Archive" else "Your Track Exports",
        style = MaterialTheme.typography.titleLarge,
        color = AzureRune,
      )
    }

    when (exportJobsState) {
      is UiState.Loading -> item { CircularProgressIndicator(color = AzureRune) }
      is UiState.Error ->
        item {
          Text(text = exportJobsState.message, color = EmberCrimson, style = MaterialTheme.typography.bodyMedium)
        }
      is UiState.Success -> {
        val jobs = exportJobsState.data
        if (jobs.isEmpty()) {
          item {
            Card(
              colors = CardDefaults.cardColors(containerColor = ForgedSurface),
              modifier = Modifier.fillMaxWidth().border(1.dp, SubtleOutline, MaterialTheme.shapes.medium),
            ) {
              Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(Icons.Filled.CloudDone, contentDescription = null, tint = EmeraldShield)
                Text(
                  text = "No track exports logged yet. Export any WAV master from your Vault.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        } else {
          items(jobs, key = { it.id }) { job ->
            Surface(
              color = ForgedSurfaceElevated,
              shape = RoundedCornerShape(14.dp),
              modifier =
                Modifier.fillMaxWidth()
                  .border(1.dp, SubtleOutline, RoundedCornerShape(14.dp))
                  .testTag("export_job_card_${job.id}"),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = job.trackTitle,
                      style = MaterialTheme.typography.titleMedium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "${job.formatEnum().label} • ${job.fileSizeKb} KB • ${job.userEmail.ifBlank { "Warrior" }}",
                      style = MonoMetricStyle,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  Surface(
                    color =
                      if (job.ownerComplimentary) EmeraldShield.copy(alpha = 0.2f)
                      else AzureRune.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(8.dp),
                  ) {
                    Text(
                      text = if (job.ownerComplimentary) "FREE OWNER" else job.statusEnum().label,
                      style = MonoMetricStyle,
                      color = if (job.ownerComplimentary) EmeraldShield else AzureRune,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                  }
                }

                if (isOwner) {
                  FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportStatus.entries.forEach { statusOption ->
                      FilterChip(
                        selected = job.status == statusOption.name,
                        onClick = { onUpdateExportStatus(job, statusOption) },
                        label = { Text(statusOption.label) },
                        colors =
                          FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AzureRune.copy(alpha = 0.22f),
                            selectedLabelColor = AzureRune,
                          ),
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
