package com.example.hrmonitor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hrmonitor.ui.AnimatedSplash
import com.example.hrmonitor.ui.auth.AuthScreen
import com.example.hrmonitor.ui.auth.AuthViewModel
import com.example.hrmonitor.ui.authViewModelFactory
import com.example.hrmonitor.ui.main.MainScaffold
import com.example.hrmonitor.ui.theme.HeartRateTheme

private enum class Screen { Splash, Auth, Dashboard }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        val container = (application as HeartRateApp).container

        setContent {
            HeartRateTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val authVm: AuthViewModel = viewModel(factory = authViewModelFactory(container))
                    val ui by authVm.ui.collectAsStateWithLifecycle()
                    var showSplash by rememberSaveable { mutableStateOf(true) }

                    val screen = when {
                        showSplash || ui.checkingSession -> Screen.Splash
                        ui.loggedIn -> Screen.Dashboard
                        else -> Screen.Auth
                    }

                    Crossfade(targetState = screen, animationSpec = tween(600), label = "screen") { s ->
                        when (s) {
                            Screen.Splash -> AnimatedSplash(onFinished = { showSplash = false })
                            Screen.Auth -> AuthScreen(
                                state = ui,
                                onLogin = authVm::login,
                                onRegister = authVm::register,
                                onDismissMessage = authVm::clearMessages
                            )
                            Screen.Dashboard -> MainScaffold(container, onSignedOut = authVm::onSignedOut)
                        }
                    }
                }
            }
        }
    }
}
