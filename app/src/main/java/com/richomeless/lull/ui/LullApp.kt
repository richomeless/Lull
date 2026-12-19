package com.richomeless.lull.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import com.richomeless.lull.R
import com.richomeless.lull.shizuku.ShizukuStatus

private sealed interface Screen {
    data object Home : Screen
    data object Settings : Screen
    data class Detail(val packageName: String) : Screen
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LullApp(viewModel: LullViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        state.message?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.consumeMessage()
        }
    }

    BackHandler(enabled = screen != Screen.Home) { screen = Screen.Home }

    val title = when (val current = screen) {
        Screen.Home -> stringResource(R.string.app_name)
        Screen.Settings -> stringResource(R.string.settings)
        is Screen.Detail -> state.apps.firstOrNull { it.packageName == current.packageName }?.label
            ?: stringResource(R.string.app_name)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    if (screen != Screen.Home) {
                        IconButton(onClick = { screen = Screen.Home }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.back),
                            )
                        }
                    }
                },
                actions = {
                    if (screen == Screen.Home && state.shizukuStatus == ShizukuStatus.READY) {
                        IconButton(onClick = { viewModel.loadApps() }) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.refresh),
                            )
                        }
                    }
                    if (screen != Screen.Settings) {
                        IconButton(onClick = { screen = Screen.Settings }) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = stringResource(R.string.settings),
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (val current = screen) {
                Screen.Home -> {
                    if (state.shizukuStatus == ShizukuStatus.READY) {
                        AppListScreen(
                            state = state,
                            viewModel = viewModel,
                            onAppClick = { screen = Screen.Detail(it.packageName) },
                        )
                    } else {
                        ShizukuStatusScreen(state = state, viewModel = viewModel)
                    }
                }
                Screen.Settings -> SettingsScreen(state = state, viewModel = viewModel)
                is Screen.Detail -> {
                    val app = state.apps.firstOrNull { it.packageName == current.packageName }
                    if (app != null) {
                        AppDetailScreen(app = app, state = state, viewModel = viewModel)
                    } else {
                        // App vanished (uninstalled / list reloaded): go home.
                        LaunchedEffect(Unit) { screen = Screen.Home }
                    }
                }
            }
        }
    }

    state.errorDetail?.let { detail ->
        AlertDialog(
            onDismissRequest = { viewModel.consumeError() },
            title = { Text(stringResource(R.string.error_title)) },
            text = { Text(stringResource(R.string.apply_failed, detail)) },
            confirmButton = {
                TextButton(onClick = { viewModel.consumeError() }) {
                    Text(stringResource(R.string.ok))
                }
            },
        )
    }
}
