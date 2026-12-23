package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.example.auth.AuthScreen
import com.example.auth.signOutUser
import com.example.core.configureAppCheck
import com.example.data.model.UiState
import com.example.data.repository.FolioRepository
import com.example.data.repository.MarketQuoteService
import com.example.data.repository.ReceiptOcrRepository
import com.example.ui.FolioAppShell
import com.example.ui.FolioViewModel
import com.example.ui.theme.FolioTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or ViewModel creation.
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            FolioRoot()
        }
    }
}

@Composable
private fun FolioRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        FolioTheme(darkTheme = true) {
            AuthScreen(
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            )
        }
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedFolioContent(
                uid = uid,
                displayName = user.displayName ?: user.email?.substringBefore("@") ?: "",
                photoUrl = user.photoUrl?.toString(),
            )
        }
    }
}

@Composable
private fun AuthenticatedFolioContent(
    uid: String,
    displayName: String,
    photoUrl: String?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: FolioViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                FolioViewModel(
                    repository = FolioRepository(db),
                    ocrRepository = ReceiptOcrRepository(),
                    quoteService = MarketQuoteService(),
                    currentUserId = uid,
                )
            }
        }
    )

    val prefsState by viewModel.preferencesState.collectAsStateWithLifecycle()
    val localDarkOverride by viewModel.localDarkOverride.collectAsStateWithLifecycle()
    val isDark = localDarkOverride ?: (prefsState as? UiState.Success)?.data?.darkTheme ?: true

    FolioTheme(darkTheme = isDark) {
        FolioAppShell(
            viewModel = viewModel,
            userId = uid,
            displayName = displayName,
            photoUrl = photoUrl,
            isDark = isDark,
            onSignOut = {
                signOutUser(
                    credentialManager = credentialManager,
                    scope = scope,
                )
            },
        )
    }
}
