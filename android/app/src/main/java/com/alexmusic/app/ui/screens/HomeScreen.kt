package com.alexmusic.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.alexmusic.app.domain.model.Track
import com.alexmusic.app.ui.components.TrackListItem
import com.alexmusic.app.ui.viewmodel.HomeViewModel
import com.alexmusic.app.ui.viewmodel.PlayerViewModel
import java.time.LocalTime

private val QUICK_PICKS = listOf(
    "Поп", "Рок", "Электроника", "Джаз", "Классика", "Хип-хоп", "Фолк", "Амбиент", "R&B", "Метал"
)

/**
 * Home screen: cached snapshot first, then collection carousels and per-platform
 * sections appear as soon as each source answers.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigateToSearch: (String?) -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    playerViewModel: PlayerViewModel,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playerState by playerViewModel.state.collectAsStateWithLifecycle()

    val collections = state.collections.filter { it.tracks.isNotEmpty() }
    val nothingYet = collections.isEmpty() && state.mixedTracks.isEmpty() &&
        state.recommended.isEmpty() && state.vkTracks.isEmpty() &&
        state.yandexTracks.isEmpty() && state.ytTracks.isEmpty() &&
        state.spotifyTracks.isEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        // ── Gradient greeting header ──
        item {
            val hour = LocalTime.now().hour
            val greeting = when {
                hour < 6 -> "Доброй ночи"
                hour < 12 -> "Доброе утро"
                hour < 18 -> "Добрый день"
                else -> "Добрый вечер"
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF1E1B4B).copy(alpha = 0.4f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp)
            ) {
                Text(
                    text = greeting,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Что послушаем сегодня?",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // ── Genre chips (tap → search pre-filled with genre) ──
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QUICK_PICKS.forEach { genre ->
                    Surface(
                        modifier = Modifier.clickable { onNavigateToSearch(genre) },
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = 2.dp
                    ) {
                        Text(
                            genre,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // ── Search shortcut ──
        item {
            Spacer(Modifier.height(12.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clickable(onClick = { onNavigateToSearch(null) }),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        "Поиск: трек, исполнитель, альбом",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // ── Collections (подборки) ──
        if (collections.isNotEmpty()) {
            item { PlatformSectionHeader("Подборки", Color(0xFF7C4DFF)) }
            item {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(collections, key = { "col_${it.title}" }) { collection ->
                        CollectionCard(collection) { track ->
                            onTrackClick(track, collection.tracks)
                        }
                    }
                }
            }
        }

        // ── Первый запуск без кэша ──
        if (nothingYet && state.isLoading) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Text(
                        "Собираем подборки…",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // ── Personal recommendations (liked artists) ──
        if (state.recommended.isNotEmpty()) {
            item { PlatformSectionHeader("Для вас", Color(0xFF7C4DFF)) }
            items(state.recommended, key = { "rec_${it.id}" }) { track ->
                TrackListItem(
                    track = track,
                    onPlay = { onTrackClick(track, state.recommended) },
                    isCurrent = playerState.currentTrack?.id == track.id,
                    isFavorite = track.id in playerState.favoriteIds,
                    onToggleFavorite = { playerViewModel.toggleFavorite(track) }
                )
            }
        }

        // ── Mixed trending (all sources combined) ──
        if (state.mixedTracks.isNotEmpty()) {
            item { PlatformSectionHeader("Сейчас популярно", Color(0xFFBB86FC)) }
            items(state.mixedTracks, key = { "mixed_${it.id}" }) { track ->
                TrackListItem(
                    track = track,
                    onPlay = { onTrackClick(track, state.mixedTracks) },
                    isCurrent = playerState.currentTrack?.id == track.id,
                    isFavorite = track.id in playerState.favoriteIds,
                    onToggleFavorite = { playerViewModel.toggleFavorite(track) }
                )
            }
        }

        // ── Для любимых исполнителей ──
        if (state.collections.isEmpty() && state.recommended.isEmpty() && state.mixedTracks.isEmpty() && !state.isLoading) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        state.error ?: "Пока нет музыки — попробуйте ещё раз",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { viewModel.loadHome() },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Повторить")
                    }
                }
            }
        }

        // ── VK Музыка ──
        if (state.vkTracks.isNotEmpty()) {
            item { PlatformSectionHeader("VK Музыка", Color(0xFF0077FF)) }
            items(state.vkTracks, key = { "vk_${it.id}" }) { track ->
                TrackListItem(
                    track = track,
                    onPlay = { onTrackClick(track, state.vkTracks) },
                    isCurrent = playerState.currentTrack?.id == track.id,
                    isFavorite = track.id in playerState.favoriteIds,
                    onToggleFavorite = { playerViewModel.toggleFavorite(track) }
                )
            }
        }

        // ── Яндекс Музыка ──
        if (state.yandexTracks.isNotEmpty()) {
            item { PlatformSectionHeader("Яндекс Музыка", Color(0xFFFFDB4D)) }
            items(state.yandexTracks, key = { "yandex_${it.id}" }) { track ->
                TrackListItem(
                    track = track,
                    onPlay = { onTrackClick(track, state.yandexTracks) },
                    isCurrent = playerState.currentTrack?.id == track.id,
                    isFavorite = track.id in playerState.favoriteIds,
                    onToggleFavorite = { playerViewModel.toggleFavorite(track) }
                )
            }
        }

        // ── YouTube Music ──
        if (state.ytTracks.isNotEmpty()) {
            item { PlatformSectionHeader("YouTube Music", Color(0xFFFF0000)) }
            items(state.ytTracks, key = { "yt_${it.id}" }) { track ->
                TrackListItem(
                    track = track,
                    onPlay = { onTrackClick(track, state.ytTracks) },
                    isCurrent = playerState.currentTrack?.id == track.id,
                    isFavorite = track.id in playerState.favoriteIds,
                    onToggleFavorite = { playerViewModel.toggleFavorite(track) }
                )
            }
        }

        // ── Spotify ──
        if (state.spotifyTracks.isNotEmpty()) {
            item { PlatformSectionHeader("Spotify", Color(0xFF1DB954)) }
            items(state.spotifyTracks, key = { "spotify_${it.id}" }) { track ->
                TrackListItem(
                    track = track,
                    onPlay = { onTrackClick(track, state.spotifyTracks) },
                    isCurrent = playerState.currentTrack?.id == track.id,
                    isFavorite = track.id in playerState.favoriteIds,
                    onToggleFavorite = { playerViewModel.toggleFavorite(track) }
                )
            }
        }
    }
}

@Composable
private fun CollectionCard(
    collection: HomeViewModel.HomeCollection,
    onPlay: (Track) -> Unit
) {
    val cover = collection.tracks.firstOrNull { it.coverUrl.isNotBlank() }?.coverUrl
    Column(
        modifier = Modifier
            .width(156.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable { collection.tracks.firstOrNull()?.let(onPlay) }
            .padding(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(collection.accent), Color(0xFF14121F))
                    )
                )
        ) {
            if (!cover.isNullOrBlank()) {
                AsyncImage(
                    model = cover,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    alpha = 0.85f
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            collection.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            "${collection.tracks.size} треков",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Section header with a colored accent dot and platform name.
 */
@Composable
private fun PlatformSectionHeader(title: String, accentColor: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(accentColor)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
