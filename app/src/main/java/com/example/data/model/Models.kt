package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ThemeMode(val label: String, val subtitle: String) {
    DARK("Obsidian", "Signature dark"),
    AMOLED("AMOLED", "True #000 black"),
    LIGHT("Daylight", "Clean studio light");

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: DARK
    }
}

enum class UserTier(val label: String) {
    FREE("FREE"),
    PRO("PRO");

    companion object {
        fun fromRaw(raw: String?): UserTier =
            entries.firstOrNull { it.name == raw } ?: FREE
    }
}

enum class SortOption(val label: String, val apiSorting: String, val apiOrder: String) {
    TRENDING("Trending", "toplist", "desc"),
    POPULAR("Popular", "favorites", "desc"),
    LATEST("Latest", "date_added", "desc"),
}

enum class TierFilter(val label: String) {
    ALL("All"),
    FREE("Free"),
    PRO("Pro"),
}

data class WallpaperCategory(
    val id: String,
    val label: String,
    val query: String,
    val wallhavenCategories: String = "111",
    val colorFilter: String? = null,
    val isAmoled: Boolean = false,
)

object WallifyCategories {
    val ALL = WallpaperCategory(
        id = "all",
        label = "All",
        query = "4k wallpaper",
        wallhavenCategories = "111",
    )

    val items: List<WallpaperCategory> = listOf(
        ALL,
        WallpaperCategory("nature", "Nature", "nature landscape mountain", "100"),
        WallpaperCategory("abstract", "Abstract", "abstract 3d render", "100"),
        WallpaperCategory("minimal", "Minimal", "minimalist simple", "100"),
        WallpaperCategory("amoled", "AMOLED", "amoled black dark", "100", colorFilter = "000000", isAmoled = true),
        WallpaperCategory("space", "Space", "space galaxy nebula", "100"),
        WallpaperCategory("architecture", "Architecture", "architecture modern building", "100"),
        WallpaperCategory("animals", "Animals", "wildlife animal", "100"),
        WallpaperCategory("aesthetic", "Aesthetic", "aesthetic neon vaporwave", "100"),
        WallpaperCategory("cars", "Cars", "supercar sports car", "100"),
        WallpaperCategory("anime", "Anime", "anime scenery art", "010"),
        WallpaperCategory("gaming", "Gaming", "cyberpunk gaming art", "110"),
    )

    fun findByLabel(label: String): WallpaperCategory =
        items.firstOrNull { it.label.equals(label, ignoreCase = true) || it.id.equals(label, ignoreCase = true) } ?: ALL
}

data class Wallpaper(
    val id: String,
    val title: String,
    val category: String,
    val thumbnailUrl: String,
    val fullUrl: String,
    val resolution: String,
    val width: Int = 1080,
    val height: Int = 1920,
    val creator: String,
    val colors: List<String> = emptyList(),
    val viewsCount: Long = 0L,
    val likesCount: Long = 0L,
    val premium: Boolean = false,
    val amoled: Boolean = false,
    val sourceUrl: String = "",
    val localDrawableName: String? = null,
) {
    val isLocalAsset: Boolean get() = localDrawableName != null
    val aspectRatio: Float
        get() = if (height > 0) (width.toFloat() / height.toFloat()).coerceIn(0.62f, 1.35f) else 0.72f
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Wallify Explorer",
    val email: String = "",
    val photoUrl: String? = null,
    val tier: String = UserTier.FREE.name,
    val themeMode: String = ThemeMode.DARK.name,
    val dailyDownloadsCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val tierEnum: UserTier get() = UserTier.fromRaw(tier)
    val themeModeEnum: ThemeMode get() = ThemeMode.fromRaw(themeMode)
}

@Keep
@IgnoreExtraProperties
data class FavoriteWallpaper(
    @DocumentId val id: String = "",
    val userId: String = "",
    val wallpaperId: String = "",
    val title: String = "",
    val category: String = "",
    val thumbnailUrl: String = "",
    val fullUrl: String = "",
    val resolution: String = "",
    val creator: String = "",
    val premium: Boolean = false,
    val amoled: Boolean = false,
    val viewsCount: Long = 0L,
    val likesCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    fun toWallpaper(): Wallpaper = Wallpaper(
        id = wallpaperId,
        title = title,
        category = category,
        thumbnailUrl = thumbnailUrl,
        fullUrl = fullUrl,
        resolution = resolution,
        creator = creator,
        viewsCount = viewsCount,
        likesCount = likesCount,
        premium = premium,
        amoled = amoled,
        localDrawableName = fullUrl.removePrefix("local://").takeIf { fullUrl.startsWith("local://") },
    )
}

@Keep
@IgnoreExtraProperties
data class DownloadRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val wallpaperId: String = "",
    val title: String = "",
    val category: String = "",
    val thumbnailUrl: String = "",
    val fullUrl: String = "",
    val resolution: String = "",
    val creator: String = "",
    val premium: Boolean = false,
    val amoled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    fun toWallpaper(): Wallpaper = Wallpaper(
        id = wallpaperId,
        title = title,
        category = category,
        thumbnailUrl = thumbnailUrl,
        fullUrl = fullUrl,
        resolution = resolution,
        creator = creator,
        premium = premium,
        amoled = amoled,
        localDrawableName = fullUrl.removePrefix("local://").takeIf { fullUrl.startsWith("local://") },
    )
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
