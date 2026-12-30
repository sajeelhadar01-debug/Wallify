package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FavoriteWallpaper
import com.example.data.model.UiState
import com.example.data.model.Wallpaper
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ShimmerWallpaperPlaceholder
import com.example.ui.components.WallpaperCard

@Composable
fun FavoritesScreen(
    favoritesState: UiState<List<FavoriteWallpaper>>,
    onWallpaperClick: (Wallpaper) -> Unit,
    onRemoveFavorite: (FavoriteWallpaper) -> Unit,
    onExploreClick: () -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val columns = when {
            maxWidth >= 900.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
        }

        val count = (favoritesState as? UiState.Success)?.data?.size ?: 0

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "Favorites",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Saved persistently to your Wallify cloud",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = "$count saved",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            when (favoritesState) {
                is UiState.Loading -> {
                    items(4) {
                        ShimmerWallpaperPlaceholder(
                            modifier = Modifier.padding(
                                start = if (it % columns == 0) 16.dp else 0.dp,
                                end = if (it % columns == columns - 1) 16.dp else 0.dp,
                            )
                        )
                    }
                }

                is UiState.Error -> {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyStateView(
                            icon = Icons.Rounded.FavoriteBorder,
                            title = "Couldn't load favorites",
                            subtitle = favoritesState.message,
                        )
                    }
                }

                is UiState.Success -> {
                    val items = favoritesState.data
                    if (items.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            EmptyStateView(
                                icon = Icons.Rounded.FavoriteBorder,
                                title = stringResource(R.string.empty_favorites_title),
                                subtitle = stringResource(R.string.empty_favorites_subtitle),
                                actionLabel = "Explore Wallpapers",
                                onAction = onExploreClick,
                            )
                        }
                    } else {
                        items(items = items, key = { it.id.ifBlank { it.wallpaperId } }) { fav ->
                            val index = items.indexOf(fav)
                            val wallpaper = fav.toWallpaper()
                            WallpaperCard(
                                wallpaper = wallpaper,
                                isFavorite = true,
                                onClick = { onWallpaperClick(wallpaper) },
                                onToggleFavorite = { onRemoveFavorite(fav) },
                                modifier = Modifier.padding(
                                    start = if (index % columns == 0) 16.dp else 0.dp,
                                    end = if (index % columns == columns - 1) 16.dp else 0.dp,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}
