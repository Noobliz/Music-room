package com.example.musicroom

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.lifecycleScope
import com.example.musicroom.core.ui.gradientBackground
import com.example.musicroom.core.permission.LocalNetworkPermissionGate
import com.example.musicroom.feature.auth.data.AuthDeepLink
import com.example.musicroom.feature.auth.data.AuthUser
import com.example.musicroom.feature.auth.data.GoogleCredentialProvider
import com.example.musicroom.feature.auth.data.GoogleCredentialResult
import com.example.musicroom.feature.auth.data.parseAuthDeepLink
import com.example.musicroom.feature.auth.ui.ConfirmEmailScreen
import com.example.musicroom.feature.auth.ui.ConfirmEmailViewModel
import com.example.musicroom.feature.auth.ui.ForgotPasswordScreen
import com.example.musicroom.feature.auth.ui.ForgotPasswordViewModel
import com.example.musicroom.feature.auth.ui.LinkedAccountsViewModel
import com.example.musicroom.feature.auth.ui.LoginScreen
import com.example.musicroom.feature.auth.ui.LoginViewModel
import com.example.musicroom.feature.auth.ui.ResetPasswordScreen
import com.example.musicroom.feature.auth.ui.ResetPasswordViewModel
import com.example.musicroom.feature.auth.ui.SignupScreen
import com.example.musicroom.feature.auth.ui.SignupViewModel
import com.example.musicroom.feature.auth.ui.VerifyEmailScreen
import com.example.musicroom.feature.auth.ui.VerifyEmailViewModel
import com.example.musicroom.ui.theme.MusicroomTheme
import kotlinx.coroutines.launch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import com.example.musicroom.core.logging.ActionLogger
import com.example.musicroom.core.logging.LocalActionType
import com.example.musicroom.core.navigation.AppNavHost
import com.example.musicroom.core.ui.Snowfall
import com.example.musicroom.feature.friends.ui.FriendsViewModel
import com.example.musicroom.core.player.AudioPlayer
import com.example.musicroom.core.player.PlayerBar
import com.example.musicroom.core.player.PlayerState
import com.example.musicroom.core.realtime.RealtimeClient
import com.example.musicroom.core.realtime.RealtimeEvent
import com.example.musicroom.feature.tracks.ui.SearchTracksViewModel
import com.example.musicroom.feature.friends.ui.UserProfileViewModel
import com.example.musicroom.feature.friends.ui.UserSearchViewModel
import com.example.musicroom.feature.profile.ui.EditProfileViewModel
import com.example.musicroom.feature.profile.ui.ProfileViewModel
import com.example.musicroom.feature.settings.ui.ServerAddressDialog
import com.example.musicroom.feature.settings.ui.ServerSettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val loginViewModel: LoginViewModel by viewModels { LoginViewModel.Factory }
    private val signupViewModel: SignupViewModel by viewModels { SignupViewModel.Factory }
    private val mainViewModel: MainViewModel by viewModels { MainViewModel.Factory }

    private val verifyEmailViewModel: VerifyEmailViewModel by viewModels { VerifyEmailViewModel.Factory }

    private val forgotPasswordViewModel: ForgotPasswordViewModel by viewModels { ForgotPasswordViewModel.Factory }

    private val confirmEmailViewModel: ConfirmEmailViewModel by viewModels { ConfirmEmailViewModel.Factory }

    private val resetPasswordViewModel: ResetPasswordViewModel by viewModels { ResetPasswordViewModel.Factory }

    private val linkedAccountsViewModel: LinkedAccountsViewModel by viewModels { LinkedAccountsViewModel.Factory }

    private val profileViewModel: ProfileViewModel by viewModels { ProfileViewModel.Factory }

    private val editProfileViewModel: EditProfileViewModel by viewModels { EditProfileViewModel.Factory }

    private val userSearchViewModel: UserSearchViewModel by viewModels { UserSearchViewModel.Factory }

    private val userProfileViewModel: UserProfileViewModel by viewModels { UserProfileViewModel.Factory }

    private val friendsViewModel: FriendsViewModel by viewModels { FriendsViewModel.Factory }

    private val searchTracksViewModel: SearchTracksViewModel by viewModels { SearchTracksViewModel.Factory }

    private val audioPlayer: AudioPlayer by lazy { (application as MusicRoomApp).audioPlayer }

    private val actionLogger: ActionLogger by lazy { (application as MusicRoomApp).actionLogger }

    private val realtimeClient: RealtimeClient by lazy { (application as MusicRoomApp).realtimeClient }

    private val serverSettingsViewModel: ServerSettingsViewModel by viewModels { ServerSettingsViewModel.Factory }
    private val googleCredentialProvider: GoogleCredentialProvider = GoogleCredentialProvider()

    private fun logPlayPause() {
        val playing: PlayerState.Playing = audioPlayer.state as? PlayerState.Playing ?: return
        val type = if (playing.isPlaying) LocalActionType.PAUSE else LocalActionType.RESUME
        actionLogger.playback(type, playing)
    }

    private fun onAvatarPicked(uri: Uri) {
        lifecycleScope.launch {
            val mimeType: String? = contentResolver.getType(uri)
            val bytes: ByteArray? = withContext(Dispatchers.IO) {
                contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }
            if (mimeType != null && bytes != null) {
                profileViewModel.uploadAvatar(bytes, mimeType)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        mainViewModel.onDeepLink(parseAuthDeepLink(intent.data))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            mainViewModel.onDeepLink(parseAuthDeepLink(intent.data))
        }

        enableEdgeToEdge()
        setContent {
            var showSignup: Boolean by rememberSaveable { mutableStateOf(false) }
            var showForgotPassword: Boolean by rememberSaveable { mutableStateOf(false) }
            var showServerDialog: Boolean by rememberSaveable { mutableStateOf(false) }

            val currentUser: AuthUser? by mainViewModel.currentUser.collectAsState()

            val pickAvatar = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickVisualMedia(),
            ) { uri: Uri? ->
                if (uri != null) {
                    onAvatarPicked(uri)
                }
            }
            MusicroomTheme {
                LocalNetworkPermissionGate {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .gradientBackground(),
                    ) {
                        Snowfall()
                        Scaffold(
                            modifier = Modifier
                                .fillMaxSize(),
                            containerColor = Color.Transparent,
                            contentWindowInsets = WindowInsets.safeDrawing,
                            bottomBar = {
                                if (currentUser != null) {
                                    PlayerBar(
                                        state = audioPlayer.state,
                                        onTogglePlayPause = {
                                            logPlayPause()
                                            audioPlayer.togglePlayPause()
                                        },
                                        onSeek = {
                                            actionLogger.playback(LocalActionType.SEEK, audioPlayer.state)
                                            audioPlayer.seekTo(it)
                                        },
                                        onRetry = { audioPlayer.retry() },
                                        onClose = {
                                            actionLogger.playback(LocalActionType.STOP, audioPlayer.state)
                                            audioPlayer.stop()
                                        },
                                    )
                                }
                            },
                        ) { innerPadding ->
                            val deepLink: AuthDeepLink? = mainViewModel.pendingDeepLink
                            val user: AuthUser? = currentUser
                            val email: String? =
                                signupViewModel.registeredEmail ?: loginViewModel.notVerifiedEmail
                            LaunchedEffect(user) {
                                // The back stack of the logged-in part is dropped with its branch;
                                // the ViewModels live with the Activity, so they are reset here.
                                if (user == null) {
                                    linkedAccountsViewModel.reset()
                                    profileViewModel.reset()
                                    editProfileViewModel.reset()
                                    userSearchViewModel.reset()
                                    userProfileViewModel.reset()
                                    friendsViewModel.reset()
                                    audioPlayer.stop()
                                    realtimeClient.reset()
                                }
                            }
                            if (deepLink is AuthDeepLink.VerifyEmail) {
                                LaunchedEffect(deepLink) {
                                    confirmEmailViewModel.verifyEmail(deepLink.tokenHash)
                                }
                                ConfirmEmailScreen(
                                    state = confirmEmailViewModel.state,
                                    onDoneClick = {
                                        signupViewModel.backToLogin()
                                        loginViewModel.backToLogin()
                                        mainViewModel.consumeDeepLink()
                                        showSignup = false
                                        verifyEmailViewModel.reset()
                                        confirmEmailViewModel.reset()
                                    },
                                    modifier = Modifier.padding(innerPadding),
                                )
                            } else if (deepLink is AuthDeepLink.ResetPassword) {
                                ResetPasswordScreen(
                                    password = resetPasswordViewModel.password,
                                    confirmPassword = resetPasswordViewModel.confirmPassword,
                                    state = resetPasswordViewModel.state,
                                    onPasswordChange = { p: String ->
                                        resetPasswordViewModel.onPasswordChange(
                                            p
                                        )
                                    },
                                    onConfirmPasswordChange = { p: String ->
                                        resetPasswordViewModel.onConfirmPasswordChange(
                                            p
                                        )
                                    },

                                    onSubmitClick = { resetPasswordViewModel.submit(deepLink.tokenHash) },
                                    onGoToLoginClick = {
                                        mainViewModel.consumeDeepLink()
                                        resetPasswordViewModel.reset()
                                        showSignup = false
                                        showForgotPassword = false
                                    },
                                    onRequestNewLinkClick = {
                                        mainViewModel.consumeDeepLink()
                                        resetPasswordViewModel.reset()
                                        showSignup = false
                                        showForgotPassword = true
                                    },
                                    modifier = Modifier.padding(innerPadding),
                                )
                            } else if (user != null) {
                                LaunchedEffect(user) {
                                    showSignup = false
                                }

                                AppNavHost(
                                    user = user,
                                    profileViewModel = profileViewModel,
                                    editProfileViewModel = editProfileViewModel,
                                    linkedAccountsViewModel = linkedAccountsViewModel,
                                    friendsViewModel = friendsViewModel,
                                    userSearchViewModel = userSearchViewModel,
                                    userProfileViewModel = userProfileViewModel,
                                    searchTracksViewModel = searchTracksViewModel,
                                    audioPlayer = audioPlayer,
                                    onScreenOpened = { actionLogger.openScreen(it) },
                                    onLogoutClick = { mainViewModel.logout() },
                                    onChangeAvatarClick = {
                                        pickAvatar.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onLinkGoogleClick = {
                                        lifecycleScope.launch {
                                            val res: GoogleCredentialResult =
                                                googleCredentialProvider.requestIdToken(this@MainActivity)
                                            linkedAccountsViewModel.linkGoogle(res)
                                        }
                                    },
                                    modifier = Modifier.padding(innerPadding),
                                )
                            } else if (email != null) {
                                VerifyEmailScreen(
                                    email = email,
                                    state = verifyEmailViewModel.state,
                                    onResendClick = { e: String ->
                                        verifyEmailViewModel.resendEmail(
                                            e
                                        )
                                    },
                                    onGoToLoginClick = {
                                        signupViewModel.backToLogin()
                                        loginViewModel.backToLogin()
                                        showSignup = false
                                        verifyEmailViewModel.reset()
                                    },
                                    modifier = Modifier.padding(innerPadding),
                                )

                            } else if (showSignup) {
                                SignupScreen(
                                    state = signupViewModel.state,
                                    onSignupClick = { e: String, p: String, u: String ->
                                        signupViewModel.signup(
                                            e,
                                            p,
                                            u
                                        )
                                    },
                                    onGoToLoginClick = { showSignup = false },
                                    onGoogleClick = {
                                        lifecycleScope.launch {
                                            val result: GoogleCredentialResult =
                                                googleCredentialProvider.requestIdToken(this@MainActivity)
                                            signupViewModel.signInWithGoogle(result)
                                        }
                                    },
                                    modifier = Modifier.padding(innerPadding),
                                )
                            } else if (showForgotPassword) {
                                ForgotPasswordScreen(
                                    email = forgotPasswordViewModel.email,
                                    state = forgotPasswordViewModel.state,
                                    onEmailChange = { e: String ->
                                        forgotPasswordViewModel.onEmailChange(
                                            e
                                        )
                                    },
                                    onSendClick = { forgotPasswordViewModel.sendResetEmail() },
                                    onGoToLoginClick = {
                                        showForgotPassword = false
                                        forgotPasswordViewModel.reset()
                                    },
                                    modifier = Modifier.padding(innerPadding)
                                )
                            } else {
                                LoginScreen(
                                    state = loginViewModel.state,
                                    onGoToForgotPasswordClick = { showForgotPassword = true },
                                    onLoginClick = { e: String, p: String ->
                                        loginViewModel.login(
                                            e,
                                            p
                                        )
                                    },
                                    onGoToSignupClick = { showSignup = true },
                                    onGoogleClick = {
                                        lifecycleScope.launch {
                                            val result: GoogleCredentialResult =
                                                googleCredentialProvider.requestIdToken(this@MainActivity)
                                            loginViewModel.signInWithGoogle(result)
                                        }
                                    },
                                    serverUrl = serverSettingsViewModel.currentUrl,
                                    onServerClick = { showServerDialog = true },
                                    modifier = Modifier.padding(innerPadding),
                                )
                                if (showServerDialog) {
                                    ServerAddressDialog(
                                        currentUrl = serverSettingsViewModel.currentUrl,
                                        isInvalid = serverSettingsViewModel.isInvalid,
                                        onSave = { input: String ->
                                            if (serverSettingsViewModel.save(input)) showServerDialog = false
                                        },
                                        onReset = {
                                            serverSettingsViewModel.reset()
                                            showServerDialog = false
                                        },
                                        onDismiss = {
                                            serverSettingsViewModel.clearError()
                                            showServerDialog = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


