package com.miopet.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.miopet.app.ui.AppViewModel
import com.miopet.app.ui.MainApp
import com.miopet.app.ui.MioColors
import com.miopet.app.ui.MioTheme
import com.miopet.app.ui.screens.AuthScreen
import com.miopet.app.ui.screens.SetupScreen
import com.miopet.app.ui.screens.SplashScreen
import com.miopet.app.ui.screens.WelcomeOverlay
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        setContent {
            MioTheme {
                MioRoot()
            }
        }
    }
}

@Composable
private fun MioRoot(vm: AppViewModel = viewModel()) {
    val ctx = LocalContext.current
    val user by vm.user.collectAsState()
    var splashDone by rememberSaveable { mutableStateOf(false) }
    var wasLoggedOut by rememberSaveable { mutableStateOf(false) }
    var showWelcome by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    // permission for notifications (Android 13+)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    // one-off messages as snackbars
    LaunchedEffect(Unit) {
        vm.messages.collect { m ->
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(m)
        }
    }

    // the welcome animation is shown only when the user actually logs in (not when the app restarts already logged in)
    LaunchedEffect(user) {
        if (user == null) {
            wasLoggedOut = true
        } else {
            if (wasLoggedOut) {
                wasLoggedOut = false
                showWelcome = true
                delay(1900)
                showWelcome = false
            }
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        when {
            !vm.configured -> SetupScreen()
            !splashDone -> SplashScreen { splashDone = true }
            user == null -> Box(Modifier.fillMaxSize().imePadding()) { AuthScreen(vm) }
            else -> MainApp(vm)
        }
        AnimatedVisibility(visible = showWelcome && user != null, enter = fadeIn(), exit = fadeOut()) {
            WelcomeOverlay(vm.userName.collectAsState().value.ifBlank { "friend" })
        }
        SnackbarHost(
            snackbar,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 90.dp, start = 12.dp, end = 12.dp)
        ) { data -> Snackbar(data, containerColor = MioColors.Ink, contentColor = androidx.compose.ui.graphics.Color.White) }
    }
}
