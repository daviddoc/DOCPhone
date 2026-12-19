package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.prefs.ThemeMode
import com.example.ui.InkPhoneApp
import com.example.ui.PhoneViewModel

class MainActivity : ComponentActivity() {

    private val phoneViewModel: PhoneViewModel by viewModels()
    private var incomingDialNumber by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        incomingDialNumber = extractDialNumber(intent)

        setContent {
            val state by phoneViewModel.uiState.collectAsStateWithLifecycle()
            val darkTheme = when (state.preferences.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
                onDispose {}
            }

            InkPhoneApp(
                viewModel = phoneViewModel,
                initialDialNumber = incomingDialNumber
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDialNumber(intent)?.let { number ->
            incomingDialNumber = number
            phoneViewModel.setDialerInput(number)
        }
    }

    override fun onResume() {
        super.onResume()
        phoneViewModel.refreshAll()
    }

    private fun extractDialNumber(intent: Intent?): String? {
        if (intent == null) return null
        val data = intent.data ?: return null
        return if (data.scheme == "tel") data.schemeSpecificPart?.trim()?.takeIf { it.isNotBlank() } else null
    }
}
