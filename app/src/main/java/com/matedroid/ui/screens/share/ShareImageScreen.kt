package com.matedroid.ui.screens.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.matedroid.R
import com.matedroid.domain.UnitSystem
import com.matedroid.domain.share.ShareFormat
import com.matedroid.domain.share.ShareItem
import com.matedroid.ui.theme.CarColorPalette
import com.matedroid.ui.theme.CarColorPalettes

/** Previews the share image, lets the user pick its format and data, and hands it to Android. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareImageScreen(
    exteriorColor: String? = null,
    onNavigateBack: () -> Unit,
    viewModel: ShareImageViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = CarColorPalettes.forExteriorColor(exteriorColor, isSystemInDarkTheme())
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val failedMessage = stringResource(R.string.share_failed)

    LaunchedEffect(uiState.fileToShare) {
        uiState.fileToShare?.let { uri ->
            context.shareImage(uri)
            viewModel.onShareHandled()
        }
    }
    LaunchedEffect(uiState.shareFailed) {
        if (uiState.shareFailed) {
            snackbarHostState.showSnackbar(failedMessage)
            viewModel.onShareHandled()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.share_image_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        },
        bottomBar = {
            if (!uiState.isEmpty) {
                ShareButton(
                    enabled = uiState.canShare,
                    palette = palette,
                    onClick = viewModel::share
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        if (uiState.isEmpty) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.share_empty),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            ShareImageContent(
                state = uiState,
                palette = palette,
                onFormat = viewModel::setFormat,
                onToggle = viewModel::toggleItem,
                onHideEnds = viewModel::setHideRouteEnds,
                modifier = Modifier.padding(padding)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShareImageContent(
    state: ShareImageUiState,
    palette: CarColorPalette,
    onFormat: (ShareFormat) -> Unit,
    onToggle: (ShareItem) -> Unit,
    onHideEnds: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        // Outside the scrolling part: the effect of a switch has to be visible while flipping it.
        Preview(state, palette)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Notices(state, palette)

            SectionTitle(stringResource(R.string.share_format))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShareFormat.entries.forEach { format ->
                    OptionChip(
                        label = format.ratio,
                        selected = format == state.options.format,
                        palette = palette,
                        onClick = { onFormat(format) }
                    )
                }
            }

            val sections = remember(state.availableItems) {
                ShareItem.entries.filter { it in state.availableItems }.groupBy { it.sectionRes }
            }
            sections.forEach { (sectionRes, items) ->
                SectionTitle(stringResource(sectionRes ?: R.string.share_data))
                if (sectionRes == null && state.isFull) {
                    NoticeText(stringResource(R.string.share_full, ShareItem.MAX_FIGURES))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items.forEach { item ->
                        val isSelected = item in state.options.items
                        OptionChip(
                            label = if (item == ShareItem.COST_PER_100) {
                                stringResource(item.labelRes, if (UnitSystem.isImperial) "mi" else "km")
                            } else {
                                stringResource(item.labelRes)
                            },
                            selected = isSelected,
                            enabled = isSelected || !state.isFull || !item.isFigure || state.isHeadline(item),
                            palette = palette,
                            onClick = { onToggle(item) }
                        )
                    }
                }
            }

            if (state.hasMap) HideEndsRow(state.options.hideRouteEnds, palette, onHideEnds)
        }
    }
}

@Composable
private fun Preview(state: ShareImageUiState, palette: CarColorPalette) {
    val format = state.options.format
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .height(320.dp)
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        val bitmap = state.preview
        if (bitmap == null) {
            CircularProgressIndicator(color = palette.accent)
        } else {
            Image(
                bitmap = remember(bitmap) { bitmap.asImageBitmap() },
                contentDescription = stringResource(R.string.share_preview),
                modifier = Modifier
                    .aspectRatio(
                        ratio = bitmap.width / bitmap.height.toFloat(),
                        matchHeightConstraintsFirst = format != ShareFormat.LANDSCAPE
                    )
                    .clip(RoundedCornerShape(8.dp))
            )
        }
    }
}

@Composable
private fun Notices(state: ShareImageUiState, palette: CarColorPalette) {
    if (state.isLoadingRoutes && state.routeCount > 0) {
        Column(
            modifier = Modifier.padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            NoticeText(stringResource(R.string.share_loading_routes, state.routesLoaded, state.routeCount))
            LinearProgressIndicator(
                progress = { state.routesLoaded / state.routeCount.toFloat() },
                color = palette.accent,
                trackColor = palette.progressTrack,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
    if (state.failedRoutes > 0) {
        NoticeText(
            pluralStringResource(R.plurals.share_routes_failed, state.failedRoutes, state.failedRoutes),
            Modifier.padding(top = 12.dp)
        )
    }
    if (state.isCarMissing) {
        NoticeText(stringResource(R.string.share_car_missing), Modifier.padding(top = 12.dp))
    }
    if (state.isRouteHidden) {
        NoticeText(stringResource(R.string.share_route_hidden), Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun NoticeText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp)
    )
}

@Composable
private fun OptionChip(
    label: String,
    selected: Boolean,
    palette: CarColorPalette,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    FilterChip(
        enabled = enabled,
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            {
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(FilterChipDefaults.IconSize)
                )
            }
        } else {
            null
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = palette.surface,
            selectedLabelColor = palette.onSurface,
            selectedLeadingIconColor = palette.onSurface
        )
    )
}

@Composable
private fun HideEndsRow(
    checked: Boolean,
    palette: CarColorPalette,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.share_hide_ends),
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                text = stringResource(R.string.share_hide_ends_summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = palette.accent)
        )
    }
}

@Composable
private fun ShareButton(enabled: Boolean, palette: CarColorPalette, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = palette.accent,
            contentColor = if (palette.accent.luminance() > 0.5f) Color(0xFF1E2022) else Color.White
        ),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.share_button), modifier = Modifier.padding(start = 8.dp))
    }
}

private fun Context.shareImage(uri: Uri) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The clip is what lets the share sheet itself read the file to show a thumbnail.
    send.clipData = ClipData.newUri(contentResolver, null, uri)
    val chooser = Intent.createChooser(send, null)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { startActivity(chooser) }
}
