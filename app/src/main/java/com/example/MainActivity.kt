package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.LocalSoundFx
import com.example.audio.SoundFxManager
import com.example.auth.authStateFlow
import com.example.auth.onGoogleSignInClicked
import com.example.data.LocalArcadeStore
import com.example.ui.theme.RoyalArcadeTheme
import com.example.ui.theme.RoyalGold
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val localStore = LocalArcadeStore(applicationContext)
        val initialDarkTheme = localStore.settings.value.darkTheme
        applyArcadeEdgeToEdge(initialDarkTheme)
        setContent {
            val settings by localStore.settings.collectAsStateWithLifecycle()
            var appliedDarkTheme by remember { mutableStateOf(initialDarkTheme) }

            LaunchedEffect(settings.darkTheme) {
                if (settings.darkTheme != appliedDarkTheme) {
                    appliedDarkTheme = settings.darkTheme
                    applyArcadeEdgeToEdge(settings.darkTheme)
                }
            }

            RoyalArcadeTheme(darkTheme = settings.darkTheme) {
                val soundFx = remember { SoundFxManager() }
                CompositionLocalProvider(LocalSoundFx provides soundFx) {
                    RoyalArcadeRoot(localStore = localStore)
                }
            }
        }
    }

    private fun applyArcadeEdgeToEdge(darkTheme: Boolean) {
        enableEdgeToEdge(
            statusBarStyle = if (darkTheme) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT
                )
            },
            navigationBarStyle = if (darkTheme) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT
                )
            }
        )
    }
}

@Composable
private fun RoyalArcadeRoot(localStore: LocalArcadeStore) {
    val auth = Firebase.auth
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    // Instant offline play when unauthenticated; returning Google users keep online session unless they choose Go Offline
    var isOfflineSession by remember { mutableStateOf(false) }
    var authErrorBanner by remember { mutableStateOf<String?>(null) }

    val user = if (isOfflineSession) null else currentUser

    Box(modifier = Modifier.fillMaxSize()) {
        key(user?.uid ?: "offline") {
            ArcadeNavHost(
                localStore = localStore,
                currentUserId = user?.uid,
                initialDisplayName = user?.displayName ?: "Royal Player",
                onRequireOnlineAuth = {
                    if (currentUser != null) {
                        isOfflineSession = false
                        authErrorBanner = null
                    } else {
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = {
                                isOfflineSession = false
                                authErrorBanner = null
                            },
                            onAuthError = { msg ->
                                authErrorBanner = msg
                            },
                            scope = scope,
                            onAuthCancelled = {}
                        )
                    }
                },
                onSwitchToOffline = {
                    isOfflineSession = true
                }
            )
        }

        val err = authErrorBanner
        if (err != null) {
            Snackbar(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
                action = {
                    TextButton(onClick = { authErrorBanner = null }) {
                        Text("Dismiss", color = RoyalGold)
                    }
                }
            ) {
                Text(err)
            }
        }
    }
}
