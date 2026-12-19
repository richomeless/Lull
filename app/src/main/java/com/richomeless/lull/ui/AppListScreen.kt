package com.richomeless.lull.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.richomeless.lull.R
import com.richomeless.lull.data.AppEntry
import com.richomeless.lull.data.BackgroundMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppListScreen(
    state: LullUiState,
    viewModel: LullViewModel,
    onAppClick: (AppEntry) -> Unit,
) {
    var bulkConfirm by remember { mutableStateOf<Boolean?>(null) } // true = restrict
    val bulkDoneMessage = stringResource(R.string.bulk_done)
    // Filter+sort once per state change, not on every recomposition/read.
    val visibleApps = remember(state.apps, state.searchQuery, state.showSystemApps, state.restrictedFirst) { state.visibleApps }
    val runRestrictedCount = remember(state.apps) { state.runRestrictedCount }
    val dataRestrictedCount = remember(state.apps) { state.dataRestrictedCount }
    val context = LocalContext.current

    // Warm the icon cache in the background so rows entering the viewport
    // during a scroll already have their icon and never wait on loading.
    LaunchedEffect(visibleApps) {
        withContext(Dispatchers.IO) {
            visibleApps.take(120).forEach { app ->
                AppIconCache.load(context.applicationContext, app.packageName)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Search + filters stay pinned (the abbreviated header);
        // the summary card and bulk actions scroll away with the list.
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = viewModel::setSearchQuery,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            placeholder = { Text(stringResource(R.string.search_hint)) },
            leadingIcon = {
                Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.search_hint))
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = state.showSystemApps,
                onClick = { viewModel.setShowSystemApps(!state.showSystemApps) },
                label = { Text(stringResource(R.string.show_system_apps)) },
            )
            FilterChip(
                selected = state.restrictedFirst,
                onClick = { viewModel.setRestrictedFirst(true) },
                label = { Text(stringResource(R.string.sort_restricted_first)) },
            )
            FilterChip(
                selected = !state.restrictedFirst,
                onClick = { viewModel.setRestrictedFirst(false) },
                label = { Text(stringResource(R.string.sort_alphabetical)) },
            )
        }

        state.bulkProgress?.let { (done, total) ->
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text(
                    text = stringResource(R.string.bulk_progress, done, total),
                    style = MaterialTheme.typography.bodyMedium,
                )
                LinearProgressIndicator(
                    progress = { if (total == 0) 0f else done.toFloat() / total },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                )
            }
        }

        when {
            state.isLoading && state.apps.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text(stringResource(R.string.loading_apps))
                    }
                }
            }
            visibleApps.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.no_apps_found))
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 16.dp, vertical = 8.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "header", contentType = "header") {
                        Column {
                    // Summary + search + filters stay pinned above the list.
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 0.dp),
                        shape = RoundedCornerShape(28.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                text = stringResource(R.string.tagline),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.stats_run_restricted, runRestrictedCount),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = stringResource(R.string.stats_data_restricted, dataRestrictedCount),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { bulkConfirm = true },
                            enabled = state.bulkProgress == null && visibleApps.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(50),
                        ) { Text(stringResource(R.string.bulk_restrict_all)) }
                        OutlinedButton(
                            onClick = { bulkConfirm = false },
                            enabled = state.bulkProgress == null && visibleApps.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(50),
                        ) { Text(stringResource(R.string.bulk_allow_all)) }
                    }
                        }
                    }
                    items(visibleApps, key = { it.packageName }, contentType = { "app" }) { app ->
                        // Stable lambdas so unchanged rows can skip recomposition.
                        val onClick = remember(app.packageName) { { onAppClick(app) } }
                        val onRunToggle = remember(app) { { enabled: Boolean -> viewModel.setRunInBackground(app, enabled) } }
                        val onDataToggle = remember(app) { { allowed: Boolean -> viewModel.setBackgroundDataAllowed(app, allowed) } }
                        AppRow(
                            app = app,
                            busy = app.packageName in state.busyPackages ||
                                state.bulkProgress != null,
                            onClick = onClick,
                            onRunToggle = onRunToggle,
                            onDataToggle = onDataToggle,
                        )
                    }
                }
            }
        }
    }

    bulkConfirm?.let { restrict ->
        AlertDialog(
            onDismissRequest = { bulkConfirm = null },
            title = {
                Text(stringResource(R.string.bulk_confirm_title, visibleApps.size))
            },
            text = {
                Text(
                    stringResource(
                        if (restrict) R.string.bulk_restrict_message
                        else R.string.bulk_allow_message
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    bulkConfirm = null
                    viewModel.bulkApply(restrict) { failures, firstError ->
                        viewModel.showMessage(
                            if (failures == 0) bulkDoneMessage
                            else context.getString(
                                R.string.bulk_failed, failures, firstError.orEmpty()
                            )
                        )
                    }
                }) { Text(stringResource(R.string.confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { bulkConfirm = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun AppRow(
    app: AppEntry,
    busy: Boolean,
    onClick: () -> Unit,
    onRunToggle: (Boolean) -> Unit,
    onDataToggle: (Boolean) -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app.packageName, app.label)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = app.packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = modeLabel(app),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (app.mode == BackgroundMode.REDUCED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    )
                }
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp))
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.run_in_background),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = app.mode != BackgroundMode.REDUCED,
                    onCheckedChange = onRunToggle,
                    enabled = !busy,
                )
                Spacer(Modifier.width(16.dp))
                Text(
                    text = stringResource(R.string.background_data),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = !app.dataRestricted,
                    onCheckedChange = onDataToggle,
                    enabled = !busy,
                )
            }
        }
    }
}

@Composable
fun modeLabel(app: AppEntry): String = when {
    app.mode == BackgroundMode.UNRESTRICTED && app.whitelistedBySystem ->
        stringResource(R.string.mode_whitelisted_by_system)
    app.mode == BackgroundMode.REDUCED -> stringResource(R.string.mode_reduced)
    app.mode == BackgroundMode.AUTO -> stringResource(R.string.mode_auto)
    else -> stringResource(R.string.mode_unrestricted)
}

/**
 * Process-wide icon cache. Loading an icon goes through PackageManager IPC
 * and rasterizes a drawable; doing that on the main thread for every row
 * entering the viewport is what made scrolling stutter. Icons now load on a
 * background dispatcher, are downscaled once, and are reused across rows.
 */
internal object AppIconCache {
    private val cache = LruCache<String, Bitmap>(256)

    fun get(packageName: String): Bitmap? = cache.get(packageName)

    fun load(context: android.content.Context, packageName: String): Bitmap? {
        cache.get(packageName)?.let { return it }
        val bitmap = runCatching {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            val px = 96
            if (drawable is BitmapDrawable && drawable.bitmap != null &&
                drawable.bitmap.width <= px && drawable.bitmap.height <= px
            ) {
                drawable.bitmap
            } else {
                val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                drawable.setBounds(0, 0, px, px)
                drawable.draw(canvas)
                bmp
            }
        }.getOrNull()
        if (bitmap != null) cache.put(packageName, bitmap)
        return bitmap
    }
}

@Composable
fun AppIcon(packageName: String, label: String, size: Int = 44) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(
        initialValue = AppIconCache.get(packageName),
        packageName,
    ) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                AppIconCache.load(context.applicationContext, packageName)
            }
        }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = label,
            modifier = Modifier.size(size.dp),
        )
    } else {
        Spacer(Modifier.size(size.dp))
    }
}
