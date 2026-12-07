package com.liskovsoft.smartyoutubetv2.mobile.ui.feed

import com.liskovsoft.smartyoutubetv2.mobile.ui.favorites.FavoriteBadgeButton
import com.liskovsoft.smartyoutubetv2.mobile.ui.components.LimitFontScale
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video
import com.liskovsoft.smartyoutubetv2.mobile.R
import com.liskovsoft.smartyoutubetv2.mobile.ui.components.RemoteImage
import com.liskovsoft.smartyoutubetv2.mobile.ui.theme.YouTubeRed

/** Card click callbacks shared by all feeds. Long press and the ⋮ button open the same context menu. */
class VideoActions(
    val onClick: (Video) -> Unit,
    val onLongClick: (Video) -> Unit,
    val onScrollEnd: (Video) -> Unit,
)

private val ThumbShape = RoundedCornerShape(12.dp)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.videoClickable(video: Video, actions: VideoActions): Modifier {
    val haptics = LocalHapticFeedback.current
    return combinedClickable(
        onClick = { actions.onClick(video) },
        onLongClick = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            actions.onLongClick(video)
        },
    )
}

@Composable
fun VideoItem(video: Video, actions: VideoActions, modifier: Modifier = Modifier, compact: Boolean = false) {
    when {
        video.isChannel -> ChannelCard(video, actions, modifier)
        video.isShorts -> ShortsCard(video, actions, modifier)
        else -> VideoCard(video, actions, modifier, compact)
    }
}

@Composable
fun VideoCard(video: Video, actions: VideoActions, modifier: Modifier = Modifier, compact: Boolean = false) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .videoClickable(video, actions)
            .padding(bottom = 8.dp)
    ) {
        Thumbnail(video, Modifier.fillMaxWidth())
        Row(Modifier.padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(top = 2.dp)) {
                Text(
                    text = video.getTitle() ?: "",
                    style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = video.getSecondTitleFull()?.toString()?.takeIf { it.isNotBlank() }
                val author = video.getAuthor()?.trim()?.takeIf { it.isNotEmpty() }
                // The upstream subtitle often already contains the channel name together with views/date.
                // Show a separate channel line only when it is not already represented there.
                val showAuthor = author != null &&
                    (subtitle == null || !subtitle.contains(author, ignoreCase = true))
                if (showAuthor) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Icons.Outlined.PersonOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = author!!,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (subtitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // Explicit affordance for the context menu (long press is not discoverable on touch screens)
            IconButton(onClick = { actions.onLongClick(video) }) {
                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.mobile_more_options), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Thumbnail(video: Video, modifier: Modifier = Modifier) {
    Box(modifier.aspectRatio(16f / 9f).clip(ThumbShape)) {
        RemoteImage(video.getCardImageUrl(), Modifier.fillMaxSize())
        FavoriteBadgeButton(video, Modifier.align(Alignment.TopEnd))

        val badge = when {
            video.isLive -> "LIVE"
            else -> video.badge
        }
        if (!badge.isNullOrBlank()) {
            Row(
                Modifier
                    .align(if (video.isLive) Alignment.BottomEnd else Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (video.isLive) YouTubeRed else Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (video.hasPlaylist() && !video.hasVideo()) {
                    Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(2.dp))
                }
                LimitFontScale(1.1f) {
                    Text(badge, color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }

        // Standard video duration, separate from category badges and watch progress.
        val durationMs = video.getDurationMs()
        if (!video.isLive && durationMs > 0) {
            Text(
                text = formatVideoDuration(durationMs),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.82f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            )
        }

        if (video.percentWatched > 0) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.35f))) {
                Box(Modifier.fillMaxWidth((video.percentWatched / 100f).coerceIn(0f, 1f)).fillMaxSize().background(YouTubeRed))
            }
        }
    }
}

private fun formatVideoDuration(durationMs: Long): String {
    val totalSeconds = durationMs / 1_000
    val hours = totalSeconds / 3_600
    val minutes = (totalSeconds % 3_600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

@Composable
fun ShortsCard(video: Video, actions: VideoActions, modifier: Modifier = Modifier) {
    Box(
        modifier
            .aspectRatio(9f / 16f)
            .clip(ThumbShape)
            .videoClickable(video, actions)
    ) {
        RemoteImage(video.getCardImageUrl(), Modifier.fillMaxSize(), width = 360, height = 640)
        FavoriteBadgeButton(video, Modifier.align(Alignment.TopEnd))
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))))
                .padding(start = 9.dp, end = 9.dp, top = 30.dp, bottom = 10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    video.getTitle() ?: "",
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                val metadata = video.getSecondTitleFull()?.toString()?.takeIf { it.isNotBlank() }
                // getAuthor() may fall back to secondTitle; avoid rendering the same text twice.
                val author = video.getAuthor()?.takeIf {
                    it.isNotBlank() && !it.equals(metadata, ignoreCase = true)
                }
                if (author != null) {
                    Text(
                        text = author,
                        color = Color.White.copy(alpha = 0.9f),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (metadata != null) {
                    Text(
                        text = metadata,
                        color = Color.White.copy(alpha = 0.76f),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun ChannelCard(video: Video, actions: VideoActions, modifier: Modifier = Modifier, selected: Boolean = false) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .videoClickable(video, actions)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box {
            RemoteImage(
                video.getCardImageUrl(),
                Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .then(if (selected) Modifier.background(MaterialTheme.colorScheme.primary) else Modifier),
                width = 240, height = 240,
            )
            if (video.hasNewContent) {
                Box(Modifier.align(Alignment.TopEnd).size(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            }
        }
        Text(
            video.getTitle() ?: "",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis,
        )
        video.getSecondTitleFull()?.toString()?.takeIf { it.isNotBlank() }?.let { details ->
            Text(
                details,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
