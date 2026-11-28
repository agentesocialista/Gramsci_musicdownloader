package com.gramsci.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gramsci.app.data.Settings
import com.gramsci.app.data.SettingsStore
import com.gramsci.app.player.PlayerViewModel
import com.gramsci.app.theme.GramsciTheme
import com.gramsci.app.ui.GramsciApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settingsStore = SettingsStore(this)

        setContent {
            val settings by settingsStore.settings.collectAsState(initial = Settings())
            val darkTheme = when (settings.themeMode) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
            val playerViewModel: PlayerViewModel = viewModel()

            GramsciTheme(darkTheme = darkTheme, dynamicColor = settings.dynamicColor) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    GramsciApp(
                        settings = settings,
                        settingsStore = settingsStore,
                        playerViewModel = playerViewModel,
                    )
                }
            }
        }
    }
}
