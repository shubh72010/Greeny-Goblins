package moe.rukamori.archivetune.ui.tv.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import moe.rukamori.archivetune.ui.screens.navigationBuilder
import moe.rukamori.archivetune.ui.tv.theme.TvDimensions

/**
 * TV Settings shell hosting JusPlayer Android's full Settings graph (`SettingsScreen` and all
 * `settings/...` destinations) against the shared Hilt ViewModels, Room database, and DataStore.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TvSettingsScreen(
    latestVersionName: () -> String,
    disableAnimations: Boolean,
    onClearUpdateBadge: () -> Unit,
    onExitToTopBar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settingsNavController = rememberNavController()
    val backStackEntry by settingsNavController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val canGoBack = currentRoute != null && currentRoute != "settings"
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    BackHandler(enabled = canGoBack) {
        if (!settingsNavController.navigateUp()) {
            onExitToTopBar()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(
                PaddingValues(
                    top = TvDimensions.ContentTop,
                    bottom = 24.dp,
                    start = TvDimensions.SafeMarginHorizontal,
                    end = TvDimensions.SafeMarginHorizontal,
                ),
            ),
        contentAlignment = Alignment.TopCenter,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 880.dp)
                .fillMaxSize(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 2.dp,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Spacer(Modifier.height(4.dp))
                NavHost(
                    navController = settingsNavController,
                    startDestination = "settings",
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    navigationBuilder(
                        navController = settingsNavController,
                        scrollBehavior = scrollBehavior,
                        latestVersionName = latestVersionName,
                        disableAnimations = disableAnimations,
                        onClearUpdateBadge = onClearUpdateBadge,
                    )
                }
            }
        }
    }
}
