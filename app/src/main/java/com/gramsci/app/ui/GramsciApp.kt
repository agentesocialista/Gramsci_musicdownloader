package com.gramsci.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.gramsci.app.data.LibraryRepository
import com.gramsci.app.data.Settings
import com.gramsci.app.data.SettingsStore
import com.gramsci.app.player.PlayerViewModel
import com.gramsci.app.update.UpdateInfo
import com.gramsci.app.update.UpdateManager

@Composable
fun GramsciApp(
    settings: Settings,
    settingsStore: SettingsStore,
    playerViewModel: PlayerViewModel,
) {
    val context = LocalContext.current
    val repository = remember { LibraryRepository(context) }
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()

    NavHost(
        navController = navController,
        startDestination = if (settings.onboardingDone) "main" else "onboarding",
    ) {
        composable(
            "onboarding",
            enterTransition = { screenEnter() },
            exitTransition = { screenExit() },
        ) {
            OnboardingScreen(
                settings = settings,
                settingsStore = settingsStore,
                onDone = {
                    scope.launch {
                        settingsStore.setOnboardingDone(true)
                        navController.navigate("main") {
                            popUpTo("onboarding") { inclusive = true }
                        }
                    }
                },
            )
        }
        composable(
            route = "main?tab={tab}",
            arguments = listOf(navArgument("tab") { type = NavType.IntType; defaultValue = 0 }),
            enterTransition = { screenEnter() },
            exitTransition = { screenExit() },
        ) { backStackEntry ->
            MainShell(
                settings = settings,
                settingsStore = settingsStore,
                repository = repository,
                playerViewModel = playerViewModel,
                initialTab = backStackEntry.arguments?.getInt("tab") ?: 0,
            )
        }
    }
}

@Composable
private fun MainShell(
    settings: Settings,
    settingsStore: SettingsStore,
    repository: LibraryRepository,
    playerViewModel: PlayerViewModel,
    initialTab: Int,
) {
    var selectedTab by remember { mutableIntStateOf(initialTab) }
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }

    LaunchedEffect(settings.autoUpdate) {
        if (settings.autoUpdate) {
            updateInfo = UpdateManager.check()
        }
    }

    androidx.compose.material3.Scaffold(
        modifier = Modifier.statusBarsPadding(),
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.MusicNote, contentDescription = null) },
                    label = { Text("Ascolto") },
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Download, contentDescription = null) },
                    label = { Text("Download") },
                )
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    val forward = targetState > initialState
                    screenEnter(forward) togetherWith screenExit(forward)
                },
                label = "schede",
            ) { tab ->
                when (tab) {
                    0 -> ListenScreen(repository, playerViewModel, settings, settingsStore)
                    1 -> DownloadScreen(repository, settings)
                }
            }
            Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                PlayerSheet(playerViewModel, repository, settings)
            }
        }
    }

    updateInfo?.let { info ->
        UpdateDialog(info = info, onDismiss = { updateInfo = null })
    }
}
