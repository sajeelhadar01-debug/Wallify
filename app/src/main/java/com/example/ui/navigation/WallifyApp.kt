package com.example.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.example.R
import com.example.data.model.ThemeMode
import com.example.data.model.UiState
import com.example.data.model.UserTier
import com.example.data.repository.ThemePreferencesRepository
import com.example.data.repository.UserDataRepository
import com.example.data.repository.WallpaperRepository
import com.example.ui.auth.signOutUser
import com.example.ui.components.ProUpgradeSheet
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.WallpaperDetailsScreen
import com.example.ui.viewmodel.SnackbarMessage
import com.example.ui.viewmodel.WallifyViewModel
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore

private enum class WallifyTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME("home", "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    SEARCH("search", "Search", Icons.Rounded.Search, Icons.Outlined.Search),
    FAVORITES("favorites", "Favorites", Icons.Rounded.Favorite, Icons.Outlined.FavoriteBorder),
    PROFILE("profile", "Profile", Icons.Rounded.Person, Icons.Outlined.Person),
}

@Composable
fun WallifyApp(
    currentUser: FirebaseUser,
    localThemeMode: ThemeMode,
    themePreferences: ThemePreferencesRepository,
    onSignedOut: () -> Unit,
) {
    val uid = currentUser.uid
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: WallifyViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                WallifyViewModel(
                    userId = uid,
                    userDataRepository = UserDataRepository(db),
                    wallpaperRepository = WallpaperRepository(),
                    themePreferences = themePreferences,
                )
            }
        }
    )

    val homeFeed by viewModel.homeFeed.collectAsStateWithLifecycle()
    val searchFeed by viewModel.searchFeed.collectAsStateWithLifecycle()
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val favoritesState by viewModel.favoritesState.collectAsStateWithLifecycle()
    val downloadsState by viewModel.downloadsState.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val userTier by viewModel.currentTier.collectAsStateWithLifecycle()
    val selectedWallpaper by viewModel.selectedWallpaper.collectAsStateWithLifecycle()
    val showProSheet by viewModel.showProSheet.collectAsStateWithLifecycle()
    val proSheetWallpaper by viewModel.proSheetWallpaper.collectAsStateWithLifecycle()
    val isDownloading by viewModel.isDownloading.collectAsStateWithLifecycle()
    val isApplying by viewModel.isApplying.collectAsStateWithLifecycle()
    val isRandomLoading by viewModel.isRandomLoading.collectAsStateWithLifecycle()

    // Sync remote theme preference down to local DataStore if user switched devices
    val profileThemeMode = (profileState as? UiState.Success)?.data?.themeModeEnum
    LaunchedEffect(profileThemeMode) {
        if (profileThemeMode != null && profileThemeMode != localThemeMode) {
            themePreferences.setThemeMode(profileThemeMode)
        }
    }

    var activeTab by rememberSaveable { mutableStateOf(WallifyTab.HOME) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            val msg = when (event) {
                is SnackbarMessage.Info -> event.text
                is SnackbarMessage.Error -> event.text
            }
            snackbarHostState.showSnackbar(msg)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = if (useRail) WindowInsets.safeDrawing else WindowInsets.statusBars,
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 4.dp,
                        ) {
                            WallifyTab.entries.forEach { tab ->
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
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    ),
                                    modifier = Modifier.testTag("nav_tab_${tab.route}"),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight(),
                        ) {
                            Spacer(modifier = Modifier.weight(1f))
                            WallifyTab.entries.forEach { tab ->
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
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    ),
                                    modifier = Modifier.testTag("rail_tab_${tab.route}"),
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .let {
                                if (!useRail) it.windowInsetsPadding(WindowInsets(0.dp))
                                else it
                            },
                    ) {
                        when (activeTab) {
                            WallifyTab.HOME -> HomeScreen(
                                dailyWallpaper = viewModel.dailyWallpaper,
                                feedState = homeFeed,
                                favoriteIds = favoriteIds,
                                userTier = userTier,
                                isRandomLoading = isRandomLoading,
                                onWallpaperClick = viewModel::selectWallpaper,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onSelectCategory = viewModel::selectHomeCategory,
                                onSelectSort = viewModel::selectHomeSort,
                                onOpenSearch = { activeTab = WallifyTab.SEARCH },
                                onRandomClick = viewModel::openRandomWallpaper,
                                onTierBadgeClick = { viewModel.openProUpgradeSheet(null) },
                                onLoadMore = { viewModel.loadHomeFeed(reset = false) },
                                onRetry = { viewModel.loadHomeFeed(reset = true) },
                            )

                            WallifyTab.SEARCH -> SearchScreen(
                                feedState = searchFeed,
                                favoriteIds = favoriteIds,
                                isRandomLoading = isRandomLoading,
                                onQueryChange = viewModel::updateSearchQuery,
                                onSubmitSearch = viewModel::submitSearch,
                                onSelectCategory = viewModel::selectSearchCategory,
                                onSelectSort = viewModel::selectSearchSort,
                                onSelectTierFilter = viewModel::selectSearchTierFilter,
                                onToggleAmoledOnly = viewModel::toggleSearchAmoledOnly,
                                onRandomClick = viewModel::openRandomWallpaper,
                                onWallpaperClick = viewModel::selectWallpaper,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onLoadMore = { viewModel.loadSearchFeed(reset = false) },
                            )

                            WallifyTab.FAVORITES -> FavoritesScreen(
                                favoritesState = favoritesState,
                                onWallpaperClick = viewModel::selectWallpaper,
                                onRemoveFavorite = viewModel::removeFavorite,
                                onExploreClick = { activeTab = WallifyTab.HOME },
                            )

                            WallifyTab.PROFILE -> ProfileScreen(
                                firebaseUser = currentUser,
                                profileState = profileState,
                                favoritesCount = favoriteIds.size,
                                downloadsState = downloadsState,
                                currentThemeMode = localThemeMode,
                                onSelectTheme = viewModel::setThemeMode,
                                onManageTierClick = { viewModel.openProUpgradeSheet(null) },
                                onOpenFavorites = { activeTab = WallifyTab.FAVORITES },
                                onOpenWallpaper = viewModel::selectWallpaper,
                                onDeleteDownloadRecord = viewModel::removeDownloadRecord,
                                onSignOut = {
                                    signOutUser(
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onSignOutComplete = onSignedOut,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }

        // Full-screen Wallpaper Details overlay
        AnimatedVisibility(
            visible = selectedWallpaper != null,
            enter = fadeIn() + scaleIn(initialScale = 0.96f),
            exit = fadeOut() + scaleOut(targetScale = 0.96f),
        ) {
            selectedWallpaper?.let { wp ->
                WallpaperDetailsScreen(
                    wallpaper = wp,
                    isFavorite = favoriteIds.contains(wp.id),
                    userTier = userTier,
                    isDownloading = isDownloading,
                    isApplying = isApplying,
                    onBack = { viewModel.selectWallpaper(null) },
                    onToggleFavorite = { viewModel.toggleFavorite(wp) },
                    onDownload = { viewModel.downloadWallpaper(context, wp) },
                    onApply = { target -> viewModel.applyWallpaper(context, wp, target) },
                )
            }
        }

        // Pro Membership Upgrade / Plan Switcher Sheet
        if (showProSheet) {
            ProUpgradeSheet(
                currentTier = userTier,
                targetWallpaper = proSheetWallpaper,
                onActivatePro = { viewModel.setMembershipTier(UserTier.PRO) },
                onSwitchToFree = { viewModel.setMembershipTier(UserTier.FREE) },
                onDismiss = viewModel::dismissProUpgradeSheet,
            )
        }
    }
}
