package com.richomeless.lull.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.richomeless.lull.BuildConfig
import com.richomeless.lull.R
import com.richomeless.lull.shizuku.ShizukuManager
import com.richomeless.lull.shizuku.ShizukuStatus

@Composable
fun ShizukuStatusScreen(state: LullUiState, viewModel: LullViewModel) {
    val context = LocalContext.current
    val openFailed = stringResource(R.string.shizuku_open_failed)
    val permissionDenied = stringResource(R.string.permission_denied)

    val (titleRes, bodyRes) = when (state.shizukuStatus) {
        ShizukuStatus.NOT_INSTALLED ->
            R.string.status_not_installed_title to R.string.status_not_installed_body
        ShizukuStatus.NOT_RUNNING ->
            R.string.status_not_running_title to R.string.status_not_running_body
        ShizukuStatus.NO_PERMISSION ->
            R.string.status_no_permission_title to R.string.status_no_permission_body
        ShizukuStatus.READY ->
            R.string.status_ready to R.string.tagline
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = stringResource(R.string.shizuku_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(bodyRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(20.dp))
                if (state.shizukuStatus == ShizukuStatus.NO_PERMISSION) {
                    Button(
                        onClick = {
                            viewModel.requestPermission {
                                viewModel.showMessage(permissionDenied)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(50),
                    ) { Text(stringResource(R.string.request_permission)) }
                    Spacer(Modifier.height(8.dp))
                }
                if (state.shizukuStatus != ShizukuStatus.NOT_INSTALLED) {
                    OutlinedButton(
                        onClick = {
                            val intent = context.packageManager
                                .getLaunchIntentForPackage(ShizukuManager.SHIZUKU_PACKAGE)
                            if (intent != null) {
                                runCatching { context.startActivity(intent) }
                                    .onFailure { viewModel.showMessage(openFailed) }
                            } else {
                                viewModel.showMessage(openFailed)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(50),
                    ) { Text(stringResource(R.string.open_shizuku)) }
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedButton(
                    onClick = { viewModel.refreshStatus() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(50),
                ) { Text(stringResource(R.string.retry)) }
            }
        }
    }
}

@Composable
fun SettingsScreen(state: LullUiState, viewModel: LullViewModel) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.show_system_apps),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = stringResource(R.string.settings_show_system_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.padding(horizontal = 6.dp))
                Switch(
                    checked = state.showSystemApps,
                    onCheckedChange = viewModel::setShowSystemApps,
                )
            }
        }

        SettingsCard {
            Text(
                text = stringResource(R.string.about),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.about_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.version_label, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SettingsCard {
            Text(
                text = stringResource(R.string.inspiration),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.inspiration_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = {
                runCatching {
                    context.startActivity(
                        Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://github.com/adil192/no_more_background")
                        )
                    )
                }
            }) {
                Text("github.com/adil192/no_more_background")
            }
        }

        SettingsCard {
            Text(
                text = stringResource(R.string.license),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.license_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
    ) {
        Column(modifier = Modifier.padding(20.dp)) { content() }
    }
}
