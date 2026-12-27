package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.UserPreferences
import com.example.ui.ByrReaderApp
import com.example.ui.navigation.ByrDeepLink
import com.example.ui.navigation.parseByrDeepLink
import com.example.ui.theme.ByrReaderTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val pendingDeepLink = MutableStateFlow<ByrDeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleDeepLinkIntent(intent)

        val container = (application as ByrReaderApplication).container

        setContent {
            val prefs by container.preferencesRepository.preferencesFlow
                .collectAsStateWithLifecycle(initialValue = UserPreferences())
            val deepLink by pendingDeepLink.collectAsStateWithLifecycle()

            ByrReaderTheme(
                themeMode = prefs.themeMode,
                dynamicColor = prefs.dynamicColor,
                amoledDark = prefs.amoledDark,
                fontScale = prefs.fontScale
            ) {
                ByrReaderApp(
                    container = container,
                    pendingDeepLink = deepLink,
                    onDeepLinkConsumed = { pendingDeepLink.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val parsed = parseByrDeepLink(intent.dataString) ?: return
        pendingDeepLink.value = parsed
    }
}
