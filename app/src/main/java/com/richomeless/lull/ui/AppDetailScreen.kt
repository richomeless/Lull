package com.richomeless.lull.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.richomeless.lull.R
import com.richomeless.lull.data.AppEntry
import com.richomeless.lull.data.BackgroundMode

@Composable
fun AppDetailScreen(app: AppEntry, state: LullUiState, viewModel: LullViewModel) {
    val busy = app.packageName in state.busyPackages || state.bulkProgress != null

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
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(app.packageName, app.label, size = 56)
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(app.label, style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = stringResource(
                                if (app.isSystem) R.string.system_app else R.string.user_app
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (busy) CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.height(16.dp))
                InfoRow(stringResource(R.string.package_label), app.packageName)
                InfoRow(stringResource(R.string.uid_label), app.uid.toString())
                if (app.whitelistedBySystem && app.mode == BackgroundMode.UNRESTRICTED) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.mode_whitelisted_by_system),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (app.sharedUid) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.shared_uid_warning),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (app.dataSaverExempt) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.data_saver_exempt),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ),
        ) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Text(
                    text = stringResource(R.string.background_mode),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
                ModeOption(
                    title = stringResource(R.string.mode_reduced),
                    description = stringResource(R.string.mode_reduced_desc),
                    selected = app.mode == BackgroundMode.REDUCED,
                    enabled = !busy,
                    onSelect = { viewModel.setMode(app, BackgroundMode.REDUCED) },
                )
                ModeOption(
                    title = stringResource(R.string.mode_auto),
                    description = stringResource(R.string.mode_auto_desc),
                    selected = app.mode == BackgroundMode.AUTO,
                    enabled = !busy,
                    onSelect = { viewModel.setMode(app, BackgroundMode.AUTO) },
                )
                ModeOption(
                    title = stringResource(R.string.mode_unrestricted),
                    description = stringResource(R.string.mode_unrestricted_desc),
                    selected = app.mode == BackgroundMode.UNRESTRICTED,
                    enabled = !busy,
                    onSelect = { viewModel.setMode(app, BackgroundMode.UNRESTRICTED) },
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.background_data),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = !app.dataRestricted,
                        onCheckedChange = { viewModel.setBackgroundDataAllowed(app, it) },
                        enabled = !busy,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.metered_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp),
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ModeOption(
    title: String,
    description: String,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton) {
                onSelect()
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RadioButton(selected = selected, onClick = onSelect, enabled = enabled)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
