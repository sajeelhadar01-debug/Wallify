package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.DownloadRecord
import com.example.data.model.FavoriteWallpaper
import com.example.data.model.SortOption
import com.example.data.model.ThemeMode
import com.example.data.model.TierFilter
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserTier
import com.example.data.model.Wallpaper
import com.example.data.model.WallpaperCategory
import com.example.data.model.WallifyCategories
import com.example.data.repository.ThemePreferencesRepository
import com.example.data.repository.UserDataRepository
import com.example.data.repository.WallpaperRepository
import com.example.util.WallpaperDeviceHelper
import com.example.util.WallpaperTarget
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FeedUiState(
    val items: List<Wallpaper> = emptyList(),
    val selectedCategory: WallpaperCategory = WallifyCategories.ALL,
    val selectedSort: SortOption = SortOption.TRENDING,
    val tierFilter: TierFilter = TierFilter.ALL,
    val amoledOnly: Boolean = false,
    val query: String = "",
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val currentPage: Int = 1,
    val hasMore: Boolean = true,
    val errorMessage: String? = null,
    val usedFallback: Boolean = false,
) {
    val visibleItems: List<Wallpaper>
        get() = when (tierFilter) {
            TierFilter.ALL -> items
            TierFilter.FREE -> items.filter { !it.premium }
            TierFilter.PRO -> items.filter { it.premium }
        }
}

sealed interface SnackbarMessage {
    data class Info(val text: String) : SnackbarMessage
    data class Error(val text: String) : SnackbarMessage
}

class WallifyViewModel(
    private val userId: String,
    private val userDataRepository: UserDataRepository,
    private val wallpaperRepository: WallpaperRepository,
    private val themePreferences: ThemePreferencesRepository,
) : ViewModel() {

    val dailyWallpaper: Wallpaper = wallpaperRepository.getDailyWallpaper()

    val profileState: StateFlow<UiState<UserProfile?>> =
        userDataRepository.observeUserProfile(userId)
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w(TAG, "Profile observe failed", root)
                emit(UiState.Error(root.message ?: "Unable to load profile"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading,
            )

    val favoritesState: StateFlow<UiState<List<FavoriteWallpaper>>> =
        userDataRepository.observeFavorites(userId)
            .map<List<FavoriteWallpaper>, UiState<List<FavoriteWallpaper>>> { UiState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w(TAG, "Favorites observe failed", root)
                emit(UiState.Error(root.message ?: "Unable to load favorites"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading,
            )

    val favoriteIds: StateFlow<Set<String>> = favoritesState
        .map { state ->
            when (state) {
                is UiState.Success -> state.data.map { it.wallpaperId }.toSet()
                else -> emptySet()
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptySet(),
        )

    val downloadsState: StateFlow<UiState<List<DownloadRecord>>> =
        userDataRepository.observeDownloads(userId)
            .map<List<DownloadRecord>, UiState<List<DownloadRecord>>> { UiState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w(TAG, "Downloads observe failed", root)
                emit(UiState.Error(root.message ?: "Unable to load download history"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading,
            )

    val currentTier: StateFlow<UserTier> = profileState
        .map { state ->
            when (state) {
                is UiState.Success -> state.data?.tierEnum ?: UserTier.FREE
                else -> UserTier.FREE
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UserTier.FREE,
        )

    private val _homeFeed = MutableStateFlow(FeedUiState(isLoading = true))
    val homeFeed: StateFlow<FeedUiState> = _homeFeed.asStateFlow()

    private val _searchFeed = MutableStateFlow(FeedUiState(isLoading = true))
    val searchFeed: StateFlow<FeedUiState> = _searchFeed.asStateFlow()

    private val _selectedWallpaper = MutableStateFlow<Wallpaper?>(null)
    val selectedWallpaper: StateFlow<Wallpaper?> = _selectedWallpaper.asStateFlow()

    private val _proSheetWallpaper = MutableStateFlow<Wallpaper?>(null)
    val proSheetWallpaper: StateFlow<Wallpaper?> = _proSheetWallpaper.asStateFlow()

    private val _showProSheet = MutableStateFlow(false)
    val showProSheet: StateFlow<Boolean> = _showProSheet.asStateFlow()

    private val _isDownloading = MutableStateFlow(false)
    val isDownloading: StateFlow<Boolean> = _isDownloading.asStateFlow()

    private val _isApplying = MutableStateFlow(false)
    val isApplying: StateFlow<Boolean> = _isApplying.asStateFlow()

    private val _isRandomLoading = MutableStateFlow(false)
    val isRandomLoading: StateFlow<Boolean> = _isRandomLoading.asStateFlow()

    private val _events = MutableSharedFlow<SnackbarMessage>(extraBufferCapacity = 8)
    val events: SharedFlow<SnackbarMessage> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            val user = Firebase.auth.currentUser
            if (user != null && user.uid == userId) {
                userDataRepository.ensureUserProfile(user, ThemeMode.DARK)
            }
        }
        loadHomeFeed(reset = true)
        loadSearchFeed(reset = true)
    }

    fun selectWallpaper(wallpaper: Wallpaper?) {
        _selectedWallpaper.value = wallpaper
    }

    fun openProUpgradeSheet(forWallpaper: Wallpaper? = null) {
        _proSheetWallpaper.value = forWallpaper
        _showProSheet.value = true
    }

    fun dismissProUpgradeSheet() {
        _showProSheet.value = false
        _proSheetWallpaper.value = null
    }

    fun selectHomeCategory(category: WallpaperCategory) {
        if (_homeFeed.value.selectedCategory.id == category.id && _homeFeed.value.items.isNotEmpty()) return
        _homeFeed.update { it.copy(selectedCategory = category, amoledOnly = category.isAmoled) }
        loadHomeFeed(reset = true)
    }

    fun selectHomeSort(sort: SortOption) {
        if (_homeFeed.value.selectedSort == sort && _homeFeed.value.items.isNotEmpty()) return
        _homeFeed.update { it.copy(selectedSort = sort) }
        loadHomeFeed(reset = true)
    }

    fun loadHomeFeed(reset: Boolean) {
        val current = _homeFeed.value
        if (!reset && (current.isLoading || current.isLoadingMore || !current.hasMore)) return
        val nextPage = if (reset) 1 else current.currentPage + 1

        _homeFeed.update {
            it.copy(
                isLoading = reset,
                isLoadingMore = !reset,
                errorMessage = if (reset) null else it.errorMessage,
            )
        }

        viewModelScope.launch {
            val result = wallpaperRepository.fetchWallpapers(
                category = current.selectedCategory,
                sort = current.selectedSort,
                amoledOnly = current.selectedCategory.isAmoled,
                page = nextPage,
            )
            result.onSuccess { pageResult ->
                _homeFeed.update { state ->
                    val merged = if (reset) pageResult.items else (state.items + pageResult.items).distinctBy { it.id }
                    state.copy(
                        items = merged,
                        currentPage = pageResult.currentPage,
                        hasMore = pageResult.hasMore,
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = null,
                        usedFallback = pageResult.usedFallback,
                    )
                }
            }.onFailure { error ->
                _homeFeed.update { state ->
                    state.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = error.message ?: "Unable to fetch wallpapers",
                    )
                }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchFeed.update { it.copy(query = query) }
    }

    fun submitSearch() {
        loadSearchFeed(reset = true)
    }

    fun selectSearchCategory(category: WallpaperCategory) {
        _searchFeed.update {
            it.copy(
                selectedCategory = category,
                amoledOnly = category.isAmoled || it.amoledOnly,
                query = "",
            )
        }
        loadSearchFeed(reset = true)
    }

    fun selectSearchSort(sort: SortOption) {
        _searchFeed.update { it.copy(selectedSort = sort) }
        loadSearchFeed(reset = true)
    }

    fun selectSearchTierFilter(filter: TierFilter) {
        _searchFeed.update { it.copy(tierFilter = filter) }
    }

    fun toggleSearchAmoledOnly() {
        _searchFeed.update { it.copy(amoledOnly = !it.amoledOnly) }
        loadSearchFeed(reset = true)
    }

    fun loadSearchFeed(reset: Boolean) {
        val current = _searchFeed.value
        if (!reset && (current.isLoading || current.isLoadingMore || !current.hasMore)) return
        val nextPage = if (reset) 1 else current.currentPage + 1

        _searchFeed.update {
            it.copy(
                isLoading = reset,
                isLoadingMore = !reset,
                errorMessage = if (reset) null else it.errorMessage,
            )
        }

        viewModelScope.launch {
            val result = wallpaperRepository.fetchWallpapers(
                category = current.selectedCategory,
                query = current.query,
                sort = current.selectedSort,
                amoledOnly = current.amoledOnly,
                page = nextPage,
            )
            result.onSuccess { pageResult ->
                _searchFeed.update { state ->
                    val merged = if (reset) pageResult.items else (state.items + pageResult.items).distinctBy { it.id }
                    state.copy(
                        items = merged,
                        currentPage = pageResult.currentPage,
                        hasMore = pageResult.hasMore,
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = null,
                        usedFallback = pageResult.usedFallback,
                    )
                }
            }.onFailure { error ->
                _searchFeed.update { state ->
                    state.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = error.message ?: "Search failed. Please retry.",
                    )
                }
            }
        }
    }

    fun openRandomWallpaper() {
        if (_isRandomLoading.value) return
        _isRandomLoading.value = true
        viewModelScope.launch {
            wallpaperRepository.fetchRandomWallpaper()
                .onSuccess { pick ->
                    _selectedWallpaper.value = pick
                }
                .onFailure {
                    _events.tryEmit(SnackbarMessage.Error("Could not pick a random wallpaper right now."))
                }
            _isRandomLoading.value = false
        }
    }

    fun toggleFavorite(wallpaper: Wallpaper) {
        val currentlyFav = favoriteIds.value.contains(wallpaper.id)
        viewModelScope.launch {
            userDataRepository.toggleFavorite(userId, wallpaper, currentlyFav)
                .onSuccess { nowFav ->
                    val msg = if (nowFav) "Added to Favorites" else "Removed from Favorites"
                    _events.tryEmit(SnackbarMessage.Info(msg))
                }
                .onFailure {
                    _events.tryEmit(SnackbarMessage.Error("Could not update favorites."))
                }
        }
    }

    fun removeFavorite(favorite: FavoriteWallpaper) {
        viewModelScope.launch {
            userDataRepository.removeFavorite(userId, favorite.id.ifBlank { favorite.wallpaperId })
                .onSuccess { _events.tryEmit(SnackbarMessage.Info("Removed from Favorites")) }
                .onFailure { _events.tryEmit(SnackbarMessage.Error("Could not remove favorite.")) }
        }
    }

    fun removeDownloadRecord(record: DownloadRecord) {
        viewModelScope.launch {
            userDataRepository.removeDownloadRecord(userId, record.id)
                .onFailure { _events.tryEmit(SnackbarMessage.Error("Could not remove history item.")) }
        }
    }

    fun setMembershipTier(tier: UserTier) {
        viewModelScope.launch {
            userDataRepository.updateTier(userId, tier)
                .onSuccess {
                    dismissProUpgradeSheet()
                    val msg = if (tier == UserTier.PRO) {
                        "Wallify Pro unlocked! Enjoy all 4K & AMOLED drops."
                    } else {
                        "Switched back to Free plan."
                    }
                    _events.tryEmit(SnackbarMessage.Info(msg))
                }
                .onFailure {
                    _events.tryEmit(SnackbarMessage.Error("Could not update plan right now."))
                }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            themePreferences.setThemeMode(mode)
            userDataRepository.updateThemeMode(userId, mode)
        }
    }

    fun downloadWallpaper(context: Context, wallpaper: Wallpaper) {
        if (wallpaper.premium && currentTier.value != UserTier.PRO) {
            openProUpgradeSheet(wallpaper)
            return
        }
        if (_isDownloading.value) return
        _isDownloading.value = true
        viewModelScope.launch {
            WallpaperDeviceHelper.saveToGallery(context.applicationContext, wallpaper)
                .onSuccess { message ->
                    userDataRepository.recordDownload(userId, wallpaper)
                    _events.tryEmit(SnackbarMessage.Info(message))
                }
                .onFailure { error ->
                    _events.tryEmit(SnackbarMessage.Error(error.message ?: "Download failed"))
                }
            _isDownloading.value = false
        }
    }

    fun applyWallpaper(context: Context, wallpaper: Wallpaper, target: WallpaperTarget) {
        if (wallpaper.premium && currentTier.value != UserTier.PRO) {
            openProUpgradeSheet(wallpaper)
            return
        }
        if (_isApplying.value) return
        _isApplying.value = true
        viewModelScope.launch {
            WallpaperDeviceHelper.applyWallpaper(context.applicationContext, wallpaper, target)
                .onSuccess { message ->
                    userDataRepository.recordDownload(userId, wallpaper)
                    _events.tryEmit(SnackbarMessage.Info(message))
                }
                .onFailure { error ->
                    _events.tryEmit(SnackbarMessage.Error(error.message ?: "Could not apply wallpaper"))
                }
            _isApplying.value = false
        }
    }

    private companion object {
        const val TAG = "WallifyVM"
    }
}
