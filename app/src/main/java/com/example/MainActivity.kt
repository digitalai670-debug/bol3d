package com.example

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.BolRepository
import com.example.model.RoomMode
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.call.CallScreen
import com.example.ui.lobby.LobbyScreen
import com.example.ui.theme.Bol3DTheme
import com.example.viewmodel.BolViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    private var deepLinkRoomCode by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent BEFORE Compose UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        deepLinkRoomCode = extractRoomCodeFromIntent(intent)

        setContent {
            Bol3DTheme {
                BolAppContent(initialRoomCode = deepLinkRoomCode)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractRoomCodeFromIntent(intent)?.let { code ->
            deepLinkRoomCode = code
        }
    }

    private fun extractRoomCodeFromIntent(intent: Intent?): String? {
        val data = intent?.data ?: return null
        if (data.scheme == "bol3d" && data.host == "room") {
            val code = data.lastPathSegment?.trim()?.uppercase()
            if (code != null && code.matches(Regex("^[A-Z0-9]{6}$"))) {
                return code
            }
        }
        return null
    }
}

@Composable
private fun BolAppContent(initialRoomCode: String?) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var authNotice by remember { mutableStateOf<String?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                currentUser = Firebase.auth.currentUser
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = {
                authNotice = null
                currentUser = Firebase.auth.currentUser
            },
            initialMessage = authNotice,
        )
    } else {
        val uid = user.uid
        key(uid) {
            BolAuthenticatedShell(
                currentUserId = uid,
                initialDisplayName = user.displayName ?: "",
                initialEmail = user.email ?: "",
                initialRoomCode = initialRoomCode,
                onRequireAuth = { msg ->
                    if (currentUser != null) {
                        authNotice = msg
                        Firebase.auth.signOut()
                        currentUser = null
                    }
                },
            )
        }
    }
}

@Composable
private fun BolAuthenticatedShell(
    currentUserId: String,
    initialDisplayName: String,
    initialEmail: String,
    initialRoomCode: String?,
    onRequireAuth: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: BolViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                BolViewModel(
                    app = app,
                    repository = BolRepository(db),
                    currentUserId = currentUserId,
                    initialDisplayName = initialDisplayName,
                    initialEmail = initialEmail,
                    onRequireAuth = onRequireAuth,
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val visemeState by viewModel.visemeState.collectAsStateWithLifecycle()
    val micTelemetry by viewModel.micTelemetry.collectAsStateWithLifecycle()

    LaunchedEffect(initialRoomCode) {
        if (!initialRoomCode.isNullOrBlank()) {
            viewModel.updatePendingJoinCode(initialRoomCode)
        }
    }

    LaunchedEffect(uiState.errorMessage, uiState.infoMessage) {
        val msg = uiState.errorMessage ?: uiState.infoMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding(),
            )
        },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
    ) { _ ->
        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
            if (uiState.activeRoom == null) {
                LobbyScreen(
                    uiState = uiState,
                    onNameChange = viewModel::updateDisplayName,
                    onSpokenLangSelected = viewModel::selectSpokenLang,
                    onTargetLangSelected = viewModel::selectTargetLang,
                    onSwapLanguages = viewModel::swapLanguages,
                    onAvatarSelected = viewModel::selectAvatar,
                    onStartSoloTest = { viewModel.startRoom(RoomMode.SOLO_TEST) },
                    onCreateLiveRoom = { viewModel.startRoom(RoomMode.LIVE_ROOM) },
                    onJoinCodeChange = viewModel::updatePendingJoinCode,
                    onJoinRoom = viewModel::joinRoomByCode,
                    onSignOut = {
                        viewModel.leaveOrEndCall()
                        signOutUser(context = context, scope = scope)
                    },
                )
            } else {
                CallScreen(
                    uiState = uiState,
                    visemeState = visemeState,
                    micTelemetry = micTelemetry,
                    onToggleMicCapture = viewModel::startOrStopVoiceCapture,
                    onToggleMute = viewModel::toggleMute,
                    onToggleCaptions = viewModel::toggleCaptions,
                    onSwitchAvatar = viewModel::selectAvatar,
                    onSelectSpokenLang = viewModel::selectSpokenLang,
                    onSelectTargetLang = viewModel::selectTargetLang,
                    onSendTypedPhrase = viewModel::translateTypedPhrase,
                    onReplayUtterance = viewModel::replayUtterance,
                    onEndCall = viewModel::leaveOrEndCall,
                )
            }
        }
    }
}
