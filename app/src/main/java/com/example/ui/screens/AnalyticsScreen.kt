package com.example.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AnalyticsEvent
import com.example.ui.theme.AzureRune
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.EmeraldShield
import com.example.ui.theme.ForgedSurface
import com.example.ui.theme.ForgedSurfaceElevated
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.SpotifyGreen
import com.example.ui.theme.SubtleOutline
import com.example.ui.theme.YouTubeRed
import com.example.viewmodel.AnalyticsSummary
import com.example.viewmodel.UiState

@Composable
fun AnalyticsScreen(
  summary: AnalyticsSummary,
  eventsState: UiState<List<AnalyticsEvent>>,
  contentPadding: PaddingValues,
) {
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
    item {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "AUDIENCE ENGAGEMENT PULSE",
          style = MaterialTheme.typography.displayMedium,
          color = BurnishedGold,
        )
        Text(
          text = "Real-time Firestore telemetry across plays, exports, YouTube & Spotify shares",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    // KPI 2x2 Grid
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          MetricTile(
            label = "Total Plays",
            value = summary.totalPlays.toString(),
            icon = Icons.Filled.PlayArrow,
            accent = BurnishedGold,
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            label = "Social Shares",
            value = summary.totalShares.toString(),
            icon = Icons.Filled.Share,
            accent = AzureRune,
            modifier = Modifier.weight(1f),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          MetricTile(
            label = "WAV Exports",
            value = summary.totalExports.toString(),
            icon = Icons.Filled.Download,
            accent = EmeraldShield,
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            label = "Engagement Rate",
            value = "${summary.engagementRatePercent}%",
            icon = Icons.Filled.TrendingUp,
            accent = EmberCrimson,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }

    // Platform Reach Ring + Breakdown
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
            text = "Platform Broadcast Reach",
            style = MaterialTheme.typography.titleLarge,
            color = BurnishedGold,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
          ) {
            PlatformShareDonut(
              youtube = summary.youtubeShares,
              spotify = summary.spotifyShares,
              other = summary.otherShares,
              modifier = Modifier.size(110.dp),
            )
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              LegendRow("YouTube", summary.youtubeShares, YouTubeRed)
              LegendRow("Spotify", summary.spotifyShares, SpotifyGreen)
              LegendRow("Instagram / Other", summary.otherShares, BurnishedGold)
            }
          }
        }
      }
    }

    // Top Performing Tracks Bar Chart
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
          Text(
            text = "Top Performing Battle Tracks",
            style = MaterialTheme.typography.titleLarge,
            color = AzureRune,
          )
          if (summary.topTracks.isEmpty()) {
            Text(
              text = "Play, export, or share tracks to visualize live track velocity.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            val maxEngagement =
              summary.topTracks
                .maxOf { (it.playCount + it.shareCount * 2L + it.exportCount).coerceAtLeast(1L) }
                .toFloat()

            Canvas(modifier = Modifier.fillMaxWidth().height(140.dp)) {
              val bars = summary.topTracks
              val gap = 14.dp.toPx()
              val barWidth =
                ((size.width - gap * (bars.size - 1)) / bars.size.coerceAtLeast(1)).coerceAtLeast(16f)
              bars.forEachIndexed { idx, track ->
                val score =
                  (track.playCount + track.shareCount * 2L + track.exportCount).toFloat()
                val ratio = (score / maxEngagement).coerceIn(0.08f, 1f)
                val barHeight = size.height * ratio
                val x = idx * (barWidth + gap)
                val y = size.height - barHeight
                drawRoundRect(
                  brush = Brush.verticalGradient(listOf(BurnishedGold, EmberCrimson)),
                  topLeft = Offset(x, y),
                  size = Size(barWidth, barHeight),
                  cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                )
              }
            }

            summary.topTracks.forEachIndexed { idx, track ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "${idx + 1}. ${track.title}",
                  style = MaterialTheme.typography.bodyMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                Text(
                  text = "${track.playCount} plays • ${track.shareCount} shares",
                  style = MonoMetricStyle,
                  color = BurnishedGold,
                )
              }
            }
          }
        }
      }
    }

    // Live Telemetry Stream
    item {
      Text(
        text = "Live Telemetry Stream",
        style = MaterialTheme.typography.titleLarge,
      )
    }

    when (eventsState) {
      is UiState.Loading -> {
        item { CircularProgressIndicator(color = BurnishedGold) }
      }
      is UiState.Error -> {
        item {
          Text(
            text = eventsState.message,
            color = EmberCrimson,
            style = MaterialTheme.typography.bodyMedium,
          )
        }
      }
      is UiState.Success -> {
        val recent = eventsState.data.take(15)
        if (recent.isEmpty()) {
          item {
            Card(
              colors = CardDefaults.cardColors(containerColor = ForgedSurface),
              modifier = Modifier.fillMaxWidth().border(1.dp, SubtleOutline, MaterialTheme.shapes.medium),
            ) {
              Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Icon(Icons.Filled.Analytics, contentDescription = null, tint = AzureRune)
                Text(
                  text = "No real-time engagement events logged yet.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        } else {
          items(recent, key = { it.id }) { event ->
            Surface(
              color = ForgedSurfaceElevated,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().border(1.dp, SubtleOutline, RoundedCornerShape(12.dp)),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = event.trackTitle,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "${event.genre} • ${event.platform}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Surface(
                  color = eventAccent(event.eventType).copy(alpha = 0.16f),
                  shape = RoundedCornerShape(8.dp),
                ) {
                  Text(
                    text = event.eventType.replace("_", " "),
                    style = MonoMetricStyle,
                    color = eventAccent(event.eventType),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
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

@Composable
private fun MetricTile(
  label: String,
  value: String,
  icon: ImageVector,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = ForgedSurface),
    modifier = modifier.border(1.dp, SubtleOutline, MaterialTheme.shapes.medium),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        Text(
          text = label,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Text(
        text = value,
        style = MaterialTheme.typography.displayMedium,
        color = accent,
      )
    }
  }
}

@Composable
private fun PlatformShareDonut(
  youtube: Long,
  spotify: Long,
  other: Long,
  modifier: Modifier = Modifier,
) {
  val total = (youtube + spotify + other).coerceAtLeast(1L).toFloat()
  Box(modifier = modifier, contentAlignment = Alignment.Center) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val stroke = Stroke(width = 16.dp.toPx(), cap = StrokeCap.Butt)
      if (youtube + spotify + other == 0L) {
        drawArc(
          color = SubtleOutline,
          startAngle = 0f,
          sweepAngle = 360f,
          useCenter = false,
          style = stroke,
        )
      } else {
        var start = -90f
        val slices = listOf(youtube to YouTubeRed, spotify to SpotifyGreen, other to BurnishedGold)
        slices.forEach { (count, color) ->
          if (count > 0L) {
            val sweep = (count.toFloat() / total) * 360f
            drawArc(
              color = color,
              startAngle = start,
              sweepAngle = sweep,
              useCenter = false,
              style = stroke,
            )
            start += sweep
          }
        }
      }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text = (youtube + spotify + other).toString(),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = "Shares",
        style = MonoMetricStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun LegendRow(label: String, count: Long, color: Color) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Surface(color = color, shape = RoundedCornerShape(4.dp), modifier = Modifier.size(12.dp)) {}
      Text(text = label, style = MaterialTheme.typography.bodyMedium)
    }
    Text(text = count.toString(), style = MonoMetricStyle, color = color)
  }
}

private fun eventAccent(type: String): Color =
  when (type) {
    "SHARE_YOUTUBE" -> YouTubeRed
    "SHARE_SPOTIFY" -> SpotifyGreen
    "EXPORT_WAV" -> EmeraldShield
    "AI_COMPOSE" -> BurnishedGold
    else -> AzureRune
  }
