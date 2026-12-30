package com.example.data.repository

import android.util.Log
import com.example.data.model.SortOption
import com.example.data.model.Wallpaper
import com.example.data.model.WallpaperCategory
import com.example.data.model.WallifyCategories
import com.example.data.remote.NetworkClient
import com.example.data.remote.PicsumApi
import com.example.data.remote.PicsumPhoto
import com.example.data.remote.WallhavenApi
import com.example.data.remote.WallhavenItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.math.abs

data class WallpaperPageResult(
    val items: List<Wallpaper>,
    val currentPage: Int,
    val hasMore: Boolean,
    val usedFallback: Boolean = false,
)

class WallpaperRepository(
    private val wallhavenApi: WallhavenApi = NetworkClient.wallhavenApi,
    private val picsumApi: PicsumApi = NetworkClient.picsumApi,
) {
    val curatedOriginals: List<Wallpaper> = listOf(
        Wallpaper(
            id = "wallify_daily_alpine",
            title = "Twilight Alpine Mirror",
            category = "Nature",
            thumbnailUrl = "local://img_daily_hero",
            fullUrl = "local://img_daily_hero",
            resolution = "3840 × 2160 • 4K",
            width = 1600,
            height = 900,
            creator = "Sajeel Haider • Wallify",
            colors = listOf("#112142", "#4B5D8E", "#B6829A", "#0C1322"),
            viewsCount = 48210L,
            likesCount = 6390L,
            premium = false,
            amoled = false,
            localDrawableName = "img_daily_hero",
        ),
        Wallpaper(
            id = "wallify_amoled_eclipse",
            title = "Cyber Eclipse Ring",
            category = "AMOLED",
            thumbnailUrl = "local://img_amoled_banner",
            fullUrl = "local://img_amoled_banner",
            resolution = "3840 × 2160 • OLED",
            width = 1600,
            height = 900,
            creator = "Sajeel Haider • Wallify",
            colors = listOf("#000000", "#1E40AF", "#22D3EE", "#7C3AED"),
            viewsCount = 62940L,
            likesCount = 9180L,
            premium = true,
            amoled = true,
            localDrawableName = "img_amoled_banner",
        ),
        Wallpaper(
            id = "wallify_pro_prism",
            title = "Obsidian Smoked Blades",
            category = "Abstract",
            thumbnailUrl = "local://img_pro_banner",
            fullUrl = "local://img_pro_banner",
            resolution = "3840 × 2160 • 4K",
            width = 1600,
            height = 900,
            creator = "Sajeel Haider • Wallify",
            colors = listOf("#0B0B10", "#3B314A", "#C4A77D", "#1E1B24"),
            viewsCount = 39820L,
            likesCount = 5412L,
            premium = true,
            amoled = true,
            localDrawableName = "img_pro_banner",
        ),
        Wallpaper(
            id = "wallify_silk_void",
            title = "Luminous Silk Ribbon",
            category = "Abstract",
            thumbnailUrl = "local://img_auth_hero",
            fullUrl = "local://img_auth_hero",
            resolution = "2160 × 3840 • 4K",
            width = 1080,
            height = 1920,
            creator = "Sajeel Haider • Wallify",
            colors = listOf("#08090D", "#8B5CF6", "#22D3EE", "#1F2937"),
            viewsCount = 51400L,
            likesCount = 7205L,
            premium = false,
            amoled = true,
            localDrawableName = "img_auth_hero",
        ),
    )

    fun getDailyWallpaper(): Wallpaper {
        val dayOfYear = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        return curatedOriginals[dayOfYear % curatedOriginals.size]
    }

    suspend fun fetchWallpapers(
        category: WallpaperCategory = WallifyCategories.ALL,
        query: String = "",
        sort: SortOption = SortOption.TRENDING,
        amoledOnly: Boolean = false,
        page: Int = 1,
    ): Result<WallpaperPageResult> = withContext(Dispatchers.IO) {
        val trimmedQuery = query.trim()
        val effectiveQuery = when {
            trimmedQuery.isNotBlank() && amoledOnly -> "$trimmedQuery amoled black"
            trimmedQuery.isNotBlank() -> trimmedQuery
            amoledOnly -> "amoled dark black"
            category.id == WallifyCategories.ALL.id -> null
            else -> category.query
        }
        val effectiveColors = when {
            amoledOnly || category.isAmoled -> "000000"
            else -> category.colorFilter
        }
        val effectiveCategoryLabel = when {
            amoledOnly -> "AMOLED"
            category.id != WallifyCategories.ALL.id -> category.label
            trimmedQuery.isNotBlank() -> trimmedQuery.replaceFirstChar { it.uppercase() }.take(24)
            else -> "Featured"
        }

        try {
            val response = wallhavenApi.searchWallpapers(
                query = effectiveQuery,
                categories = if (trimmedQuery.isNotBlank()) "111" else category.wallhavenCategories,
                purity = "100",
                sorting = sort.apiSorting,
                order = sort.apiOrder,
                page = page,
                colors = effectiveColors,
            )
            val mapped = response.data.mapIndexed { idx, item ->
                item.toWallpaper(
                    categoryLabel = effectiveCategoryLabel,
                    forceAmoled = amoledOnly || category.isAmoled,
                    index = idx,
                )
            }
            val combined = if (page == 1 && trimmedQuery.isBlank() && !amoledOnly && category.id == WallifyCategories.ALL.id) {
                curatedOriginals.drop(1) + mapped
            } else if (page == 1 && (amoledOnly || category.isAmoled) && trimmedQuery.isBlank()) {
                curatedOriginals.filter { it.amoled } + mapped
            } else if (page == 1 && category.id == "abstract" && trimmedQuery.isBlank()) {
                curatedOriginals.filter { it.category == "Abstract" } + mapped
            } else if (page == 1 && category.id == "nature" && trimmedQuery.isBlank()) {
                curatedOriginals.filter { it.category == "Nature" } + mapped
            } else {
                mapped
            }
            val lastPage = response.meta?.lastPage ?: page
            Result.success(
                WallpaperPageResult(
                    items = combined.distinctBy { it.id },
                    currentPage = page,
                    hasMore = page < lastPage && mapped.isNotEmpty(),
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Wallhaven API failed, attempting Picsum fallback: ${e.message}")
            try {
                val photos = picsumApi.listPhotos(page = page, limit = 20)
                val mapped = photos.mapIndexed { idx, photo ->
                    photo.toWallpaper(
                        categoryLabel = effectiveCategoryLabel,
                        isAmoled = amoledOnly || category.isAmoled,
                        index = idx,
                    )
                }
                val combined = if (page == 1 && trimmedQuery.isBlank()) {
                    val matchingCurated = curatedOriginals.filter {
                        category.id == WallifyCategories.ALL.id ||
                            (amoledOnly && it.amoled) ||
                            it.category.equals(category.label, ignoreCase = true)
                    }
                    matchingCurated + mapped
                } else {
                    mapped
                }
                Result.success(
                    WallpaperPageResult(
                        items = combined.distinctBy { it.id },
                        currentPage = page,
                        hasMore = photos.isNotEmpty(),
                        usedFallback = true,
                    )
                )
            } catch (fallbackEx: CancellationException) {
                throw fallbackEx
            } catch (fallbackEx: Exception) {
                Log.e(TAG, "Both wallpaper APIs failed", fallbackEx)
                if (page == 1) {
                    Result.success(
                        WallpaperPageResult(
                            items = curatedOriginals,
                            currentPage = 1,
                            hasMore = false,
                            usedFallback = true,
                        )
                    )
                } else {
                    Result.failure(fallbackEx)
                }
            }
        }
    }

    suspend fun fetchRandomWallpaper(): Result<Wallpaper> = withContext(Dispatchers.IO) {
        try {
            val seed = System.currentTimeMillis().toString(36).takeLast(6)
            val response = wallhavenApi.searchWallpapers(
                categories = "111",
                purity = "100",
                sorting = "random",
                page = 1,
                seed = seed,
            )
            val pick = response.data.randomOrNull()
            if (pick != null) {
                return@withContext Result.success(
                    pick.toWallpaper(categoryLabel = "Random Pick", forceAmoled = false, index = 0)
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Random Wallhaven fetch failed: ${e.message}")
        }
        try {
            val randomPage = (1..15).random()
            val photos = picsumApi.listPhotos(page = randomPage, limit = 10)
            val pick = photos.randomOrNull()
            if (pick != null) {
                return@withContext Result.success(
                    pick.toWallpaper(categoryLabel = "Random Pick", isAmoled = false, index = 1)
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Fall through to curated pick
        }
        Result.success(curatedOriginals.random())
    }

    private fun WallhavenItem.toWallpaper(
        categoryLabel: String,
        forceAmoled: Boolean,
        index: Int,
    ): Wallpaper {
        val hash = abs(id.hashCode())
        val is4kOrLarger = dimensionX >= 3200 || dimensionY >= 2160
        val isPremium = (is4kOrLarger && hash % 3 == 0) || (hash % 5 == 0)
        val hasPureBlack = colors.any { it.equals("#000000", true) || it.startsWith("#0a", true) || it.startsWith("#00", true) }
        val isAmoled = forceAmoled || (hasPureBlack && categoryLabel.equals("AMOLED", ignoreCase = true))
        val cleanCategory = when {
            categoryLabel != "Featured" && categoryLabel != "Random Pick" -> categoryLabel
            category.equals("anime", ignoreCase = true) -> "Anime"
            hasPureBlack -> "AMOLED"
            else -> listOf("Nature", "Abstract", "Minimal", "Space", "Architecture", "Aesthetic")[hash % 6]
        }
        val titlePrefix = when (cleanCategory) {
            "Nature" -> listOf("Silent Peaks", "Misty Horizon", "Alpine Dusk", "Emerald Canopy", "Coastal Stillness")
            "Abstract" -> listOf("Prism Drift", "Velvet Flux", "Liquid Refraction", "Obsidian Wave", "Chroma Fold")
            "Minimal" -> listOf("Quiet Geometry", "Negative Space", "Monolith Study", "Soft Horizon", "Clean Plane")
            "AMOLED" -> listOf("Midnight Void", "Neon Eclipse", "Carbon Glow", "True Black Pulse", "Onyx Arc")
            "Space" -> listOf("Nebula Bloom", "Deep Orbit", "Cosmic Dust", "Lunar Silence", "Stellar Drift")
            "Cars" -> listOf("Night Apex", "Carbon GT", "Asphalt Pulse", "Velocity Noir", "Turbo Silhouette")
            "Anime" -> listOf("Skyline Reverie", "Sakura Twilight", "Cloud Harbor", "Lantern Dusk", "Starlight Alley")
            "Gaming" -> listOf("Neon District", "Cyber Outpost", "Synth Citadel", "Pixel Horizon", "Arcade Pulse")
            "Animals" -> listOf("Wild Gaze", "Northern Spirit", "Golden Coat", "Midnight Owl", "Silent Prowl")
            "Architecture" -> listOf("Brutalist Light", "Glass Atrium", "Concrete Rhythm", "Spiral Facade", "Steel Symmetry")
            "Aesthetic" -> listOf("Pastel Echo", "Vapor Glow", "Velvet Dusk", "Dreamwave", "Amber Haze")
            else -> listOf("Curated Edition", "Studio Series", "Gallery Frame", "Prime Horizon", "Aura Study")
        }
        val title = "${titlePrefix[(hash + index) % titlePrefix.size]} #${id.takeLast(3).uppercase()}"
        val creatorName = when {
            source.contains("unsplash", true) -> "Unsplash Artist"
            source.contains("artstation", true) -> "ArtStation Creator"
            source.contains("deviantart", true) -> "DeviantArt Artist"
            source.contains("pixiv", true) -> "Pixiv Illustrator"
            else -> "Wallhaven Community"
        }
        val formattedRes = buildString {
            append("$dimensionX × $dimensionY")
            if (dimensionX >= 3840 || dimensionY >= 3840) append(" • 4K")
            else if (dimensionX >= 2560 || dimensionY >= 2560) append(" • QHD")
        }
        return Wallpaper(
            id = "wh_$id",
            title = title,
            category = cleanCategory,
            thumbnailUrl = thumbs.large,
            fullUrl = path,
            resolution = formattedRes,
            width = dimensionX.coerceAtLeast(100),
            height = dimensionY.coerceAtLeast(100),
            creator = creatorName,
            colors = colors.take(5),
            viewsCount = views,
            likesCount = favorites,
            premium = isPremium,
            amoled = isAmoled,
            sourceUrl = shortUrl.ifBlank { url },
        )
    }

    private fun PicsumPhoto.toWallpaper(
        categoryLabel: String,
        isAmoled: Boolean,
        index: Int,
    ): Wallpaper {
        val hash = abs(id.hashCode())
        val isPremium = hash % 4 == 0
        val cleanCategory = if (categoryLabel == "Featured") {
            listOf("Nature", "Minimal", "Architecture", "Abstract")[hash % 4]
        } else {
            categoryLabel
        }
        val previewWidth = 720
        val previewHeight = ((height.toFloat() / width.coerceAtLeast(1)) * previewWidth).toInt().coerceIn(540, 1100)
        val thumb = "https://picsum.photos/id/$id/$previewWidth/$previewHeight"
        return Wallpaper(
            id = "ps_$id",
            title = "$cleanCategory Frame #${id.padStart(2, '0')}",
            category = cleanCategory,
            thumbnailUrl = thumb,
            fullUrl = downloadUrl.ifBlank { "https://picsum.photos/id/$id/1440/2560" },
            resolution = "$width × $height",
            width = width.coerceAtLeast(100),
            height = height.coerceAtLeast(100),
            creator = author.ifBlank { "Unsplash Creator" },
            colors = listOf("#1E293B", "#475569", "#8B5CF6", "#0F172A"),
            viewsCount = (1800L + (hash % 45000L)),
            likesCount = (240L + (hash % 6200L)),
            premium = isPremium,
            amoled = isAmoled,
            sourceUrl = url,
        )
    }

    private companion object {
        const val TAG = "WallpaperRepository"
    }
}
