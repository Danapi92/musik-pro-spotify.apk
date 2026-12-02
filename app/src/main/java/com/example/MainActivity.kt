package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.authStateFlow
import com.example.auth.signOutWithCleanup
import com.example.data.repository.UserProfileRepository
import com.example.player.MusicPlaybackService
import com.example.ui.MainMusicApp
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.MusicViewModel
import com.example.viewmodel.ProfileViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                AppContent()
            }
        }
    }
}

@Composable
private fun AppContent() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var skipAutoSignIn by remember { mutableStateOf(false) }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            skipAutoSignIn = skipAutoSignIn,
            onAuthSuccess = {
                skipAutoSignIn = false
            }
        )
    } else {
        key(user.uid) {
            val musicViewModel: MusicViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        MusicViewModel(app)
                    }
                }
            )
            val profileViewModel: ProfileViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        ProfileViewModel(UserProfileRepository(db), user.uid)
                    }
                }
            )

            LaunchedEffect(user.uid) {
                profileViewModel.syncGoogleProfile(user)
            }

            MainMusicApp(
                viewModel = musicViewModel,
                profileViewModel = profileViewModel,
                currentUser = user,
                onLogout = {
                    skipAutoSignIn = true
                    signOutWithCleanup(
                        credentialManager = credentialManager,
                        scope = scope,
                        beforeSignOut = {
                            musicViewModel.playerEngine.pause()
                            MusicPlaybackService.stopService(context)
                        }
                    )
                }
            )
        }
    }
}
