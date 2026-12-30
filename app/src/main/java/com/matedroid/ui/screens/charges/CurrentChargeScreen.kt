package com.matedroid.ui.screens.charges

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ElectricalServices
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.matedroid.R
import com.matedroid.data.api.models.ChargeDetail
import com.matedroid.data.api.models.ChargePoint
import androidx.compose.ui.platform.LocalContext
import com.matedroid.ui.components.ChargeTypeBadge
import com.matedroid.ui.components.ChartTooltip
import com.matedroid.ui.components.FullscreenDualAxisLineChart
import com.matedroid.ui.components.FullscreenLineChart
import com.matedroid.ui.components.MateDroidLoadingPlaceholder
import com.matedroid.ui.components.chartScrubber
import com.matedroid.util.formatDuration
import com.matedroid.util.formatTime
import com.matedroid.util.parseIsoDateTime
import kotlin.math.roundToInt
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import java.time.LocalDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrentChargeScreen(
    carId: Int,
    exteriorColor: String? = null,
    onNavigateBack: () -> Unit,
    viewModel: CurrentChargeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(carId) {
        viewModel.loadCurrentCharge(carId)
    }

    // Only poll while the screen is actually on screen: the ViewModel outlives ON_STOP, and the
    // monitor service already follows the charge for the notification while the phone is locked.
    LifecycleStartEffect(Unit) {
        viewModel.resumeRefresh()
        onStopOrDispose { viewModel.pauseRefresh() }
    }

    LaunchedEffect(uiState.error) {
        uiState.error?.let { error ->
            snackbarHostState.showSnackbar(error)
            viewModel.clearError()
        }
    }

    LaunchedEffect(uiState.isUnsupportedApi) {
        if (uiState.isUnsupportedApi) {
            onNavigateBack()
        }
    }

    LaunchedEffect(uiState.isNotCharging, uiState.isDcFinishedPluggedIn) {
        if (uiState.isNotCharging && !uiState.isDcFinishedPluggedIn) {
            onNavigateBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.current_charge_title))
                        if (uiState.chargeDetail != null && !uiState.isNotCharging && !uiState.isDcFinishedPluggedIn) {
                            Spacer(modifier = Modifier.width(8.dp))
                            LiveBadge()
                        }
                    }
                },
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
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        when {
            uiState.isLoading -> {
                MateDroidLoadingPlaceholder(modifier = Modifier.padding(padding))
            }
            uiState.isChargeStarting && uiState.chargeDetail == null -> {
                // Car is charging but TeslaMate hasn't published the charge yet —
                // the ViewModel is polling fast; tell the user instead of bouncing out.
                Box(modifier = Modifier.padding(padding)) {
                    MateDroidLoadingPlaceholder()
                    Text(
                        text = stringResource(R.string.current_charge_starting),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 32.dp, vertical = 96.dp)
                    )
                }
            }
            uiState.isUnsupportedApi -> {
                FallbackMessage(
                    message = stringResource(R.string.current_charge_unsupported),
                    modifier = Modifier.padding(padding)
                )
            }
            uiState.isNotCharging -> {
                FallbackMessage(
                    message = stringResource(R.string.current_charge_not_charging),
                    modifier = Modifier.padding(padding)
                )
            }
            uiState.isDcFinishedPluggedIn && uiState.chargeDetail == null -> {
                // DC charge finished but no charge data available — show warning only
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    DcUnplugWarningBanner(dcFinishedSince = uiState.dcFinishedSince)
                }
            }
            uiState.chargeDetail != null -> {
                CurrentChargeContent(
                    detail = uiState.chargeDetail!!,
                    isDcCharge = uiState.isDcCharge,
                    isDcFinishedPluggedIn = uiState.isDcFinishedPluggedIn,
                    dcFinishedSince = uiState.dcFinishedSince,
                    timeToFullCharge = uiState.timeToFullCharge,
                    chargeLimitSoc = uiState.chargeLimitSoc,
                    chronologicalPoints = uiState.chronologicalPoints,
                    modifier = Modifier.padding(padding)
                )
            }
        }
    }
}

@Composable
private fun LiveBadge() {
    val infiniteTransition = rememberInfiniteTransition(label = "livePulse")
    val badgeColor by infiniteTransition.animateColor(
        initialValue = Color(0xFFE53935),
        targetValue = Color(0xFFFF5252),
        animationSpec = infiniteRepeatable(
            animation = tween(1000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "liveBadgeColor"
    )

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(badgeColor)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(R.string.current_charge_live),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
    }
}

@Composable
private fun FallbackMessage(message: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(32.dp)
        )
    }
}

@Composable
private fun CurrentChargeContent(
    detail: ChargeDetail,
    isDcCharge: Boolean,
    isDcFinishedPluggedIn: Boolean = false,
    dcFinishedSince: String? = null,
    timeToFullCharge: Double?,
    chargeLimitSoc: Int?,
    chronologicalPoints: List<ChargePoint>,
    modifier: Modifier = Modifier
) {
    val is24Hour = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    val scrollState = rememberScrollState()
    var sharedXFraction by remember { mutableStateOf<Float?>(null) }
    var unplugPreviewLevel by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.isScrollInProgress }
            .collect { isScrolling ->
                if (isScrolling) {
                    sharedXFraction = null
                    unplugPreviewLevel = null
                }
            }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .pointerInput(Unit) {
                detectTapGestures {
                    sharedXFraction = null
                    unplugPreviewLevel = null
                }
            }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        val accentColor = if (isDcCharge) Color(0xFFFF9800) else Color(0xFF4CAF50)

        // Header card
        CurrentChargeHeaderCard(
            detail = detail,
            isDcCharge = isDcCharge,
            accentColor = accentColor,
            timeToFullCharge = timeToFullCharge,
            chargeLimitSoc = chargeLimitSoc,
            chronologicalPoints = chronologicalPoints,
            unplugPreviewLevel = unplugPreviewLevel,
            onUnplugPreviewLevelChange = { unplugPreviewLevel = it }
        )

        // DC unplug warning banner
        if (isDcFinishedPluggedIn) {
            DcUnplugWarningBanner(dcFinishedSince = dcFinishedSince)
        }

        // Charts - always show cards, even with few data points.
        // Derivations are remembered so crosshair-drag recompositions don't recompute them.
        val timeLabels = remember(chronologicalPoints, is24Hour) {
            extractChronoTimeLabels(chronologicalPoints, is24Hour)
        }
        val powers = remember(chronologicalPoints) {
            chronologicalPoints.mapNotNull { it.chargerPower?.toFloat() }
        }
        val batteryLevels = remember(chronologicalPoints) {
            chronologicalPoints.mapNotNull { it.batteryLevel?.toFloat() }
        }
        val fractionToTimeLabel: (Float) -> String = { fraction ->
            val pts = chronologicalPoints
            val index = (fraction * pts.lastIndex).roundToInt().coerceIn(0, pts.lastIndex)
            pts[index].date?.let { dateStr ->
                parseIsoDateTime(dateStr)?.formatTime(java.util.Locale.getDefault(), is24Hour) ?: ""
            } ?: ""
        }

        // Power chart (always shown)
        val powerProfileTitle = stringResource(R.string.power_profile)
        LiveChartCard(
            title = powerProfileTitle,
            icon = Icons.Default.Bolt
        ) {
            if (powers.size >= 2) {
                val fixedMinMax = remember(powers) {
                    var yMin = kotlin.math.floor(powers.min())
                    var yMax = kotlin.math.ceil(powers.max())
                    if (yMin == yMax) {
                        yMin -= 1
                        yMax += 1
                    }
                    Pair(yMin, yMax)
                }
                FullscreenLineChart(
                    data = powers,
                    color = accentColor,
                    unit = "kW",
                    fixedMinMax = fixedMinMax,
                    timeLabels = timeLabels,
                    externalSelectedFraction = sharedXFraction,
                    onXSelected = { sharedXFraction = it },
                    fractionToTimeLabel = fractionToTimeLabel,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Voltage & Current combined chart (AC only)
        if (!isDcCharge) {
            val voltages = remember(chronologicalPoints) {
                chronologicalPoints.mapNotNull { it.chargerVoltage?.toFloat() }
            }
            val currents = remember(chronologicalPoints) {
                chronologicalPoints.mapNotNull { it.chargerCurrent?.toFloat() }
            }

            val vcTitle = stringResource(R.string.voltage_and_current_profile)
            LiveChartCard(
                title = vcTitle,
                icon = Icons.Default.ElectricalServices
            ) {
                if (voltages.size >= 2 && currents.size >= 2) {
                    FullscreenDualAxisLineChart(
                        dataLeft = voltages,
                        dataRight = currents,
                        colorLeft = Color(0xFFFFA726),
                        colorRight = Color(0xFF42A5F5),
                        unitLeft = "V",
                        unitRight = "A",
                        timeLabels = timeLabels,
                        externalSelectedFraction = sharedXFraction,
                        onXSelected = { sharedXFraction = it },
                        fractionToTimeLabel = fractionToTimeLabel,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Battery level chart
        val batteryLevelTitle = stringResource(R.string.battery_level)
        LiveChartCard(
            title = batteryLevelTitle,
            icon = Icons.Default.BatteryChargingFull
        ) {
            if (batteryLevels.size >= 2) {
                val fixedMinMax = remember(batteryLevels) {
                    var yMin = (kotlin.math.floor(batteryLevels.min() / 10.0) * 10).toFloat()
                    var yMax = (kotlin.math.ceil(batteryLevels.max() / 10.0) * 10).toFloat()
                    if (yMin == yMax) {
                        yMin -= 1
                        yMax += 1
                    }
                    Pair(yMin, yMax)
                }
                FullscreenLineChart(
                    data = batteryLevels,
                    color = MaterialTheme.colorScheme.primary,
                    unit = "%",
                    fixedMinMax = fixedMinMax,
                    timeLabels = timeLabels,
                    externalSelectedFraction = sharedXFraction,
                    onXSelected = { sharedXFraction = it },
                    fractionToTimeLabel = fractionToTimeLabel,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }


        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun CurrentChargeHeaderCard(
    detail: ChargeDetail,
    isDcCharge: Boolean,
    accentColor: Color,
    timeToFullCharge: Double?,
    chargeLimitSoc: Int?,
    chronologicalPoints: List<ChargePoint>,
    unplugPreviewLevel: Int?,
    onUnplugPreviewLevelChange: (Int) -> Unit
) {
    val is24Hour = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    val unknownLabel = stringResource(R.string.unknown)
    val estimatedEndLabel = stringResource(R.string.current_charge_estimated_end)
    val elapsedLabel = stringResource(R.string.current_charge_elapsed)

    // Get instant values from the latest data point
    val latestPoint = chronologicalPoints.lastOrNull()
    val instantPower = latestPoint?.chargerPower
    val instantVoltage = latestPoint?.chargerVoltage
    val instantCurrent = latestPoint?.chargerCurrent

    val startLevel = detail.startBatteryLevel ?: 0
    val currentLevel = detail.currentOrEndBatteryLevel ?: 0
    val targetLevel = chargeLimitSoc ?: 100

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 3-column SoC row: start → current → target
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Start
                Column(
                    horizontalAlignment = Alignment.Start,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "$startLevel%",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = stringResource(R.string.soc_start),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                }

                // Current (hero, with bolt icon)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(2f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                            tint = accentColor
                        )
                        Text(
                            text = "$currentLevel%",
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = accentColor
                        )
                    }
                    Text(
                        text = stringResource(R.string.soc_now),
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor
                    )
                }

                // Target
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "$targetLevel%",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = stringResource(R.string.soc_target),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                }
            }

            // SoC progress bar
            LiveSocProgressBar(
                currentLevel = currentLevel,
                startLevel = startLevel,
                targetLevel = targetLevel,
                accentColor = accentColor,
                timeToFullCharge = timeToFullCharge,
                previewLevel = unplugPreviewLevel,
                onPreviewLevelChange = onUnplugPreviewLevelChange,
                modifier = Modifier.fillMaxWidth()
            )

            // Elapsed time + Estimated end
            HorizontalDivider(
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                // Elapsed time
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = elapsedLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                        )
                        ElapsedTimeCounter(
                            startDate = detail.startDate,
                            unknownLabel = unknownLabel
                        )
                    }
                }

                // Estimated end time
                timeToFullCharge?.let { hours ->
                    if (hours > 0) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = estimatedEndLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                            )
                            Text(
                                text = formatEstimatedEnd(hours, LocalContext.current.resources, is24Hour),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            // Energy added + Instant power (compact row)
            HorizontalDivider(
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                // Instant power with AC/DC badge
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (instantPower != null) {
                                Text(
                                    text = "$instantPower kW",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            ChargeTypeBadge(isDc = isDcCharge)
                        }
                        Text(
                            text = stringResource(R.string.soc_instant_power),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                        )
                    }
                }

                // Energy added as "+NN% (MM,NN kWh)"
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.End) {
                        val socAdded = currentLevel - startLevel
                        val kwhAdded = detail.chargeEnergyAdded ?: 0.0
                        Text(
                            text = "+%d%% (%.2f kWh)".format(socAdded, kwhAdded),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = accentColor
                        )
                        Text(
                            text = stringResource(R.string.soc_energy_added),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                        )
                    }
                }
            }

            // Voltage & Current (AC only)
            if (!isDcCharge && instantVoltage != null && instantCurrent != null) {
                Text(
                    text = "$instantVoltage V \u00B7 $instantCurrent A",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/**
 * State-of-charge bar. While the charge has an estimated end, tapping it or sliding a finger
 * along it previews the level and the time the car would reach if it was unplugged there.
 */
@Composable
private fun LiveSocProgressBar(
    currentLevel: Int,
    startLevel: Int,
    targetLevel: Int,
    accentColor: Color,
    timeToFullCharge: Double?,
    previewLevel: Int?,
    onPreviewLevelChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val canPreview = timeToFullCharge != null && timeToFullCharge > 0 && targetLevel > currentLevel
    // The charge moves on while the preview is open, so the level is re-clamped on every refresh
    val shownLevel = previewLevel?.takeIf { canPreview }?.coerceIn(currentLevel, targetLevel)
    // Read through a state so that a refresh in the middle of a slide doesn't restart the gesture
    val selectAt by rememberUpdatedState { fraction: Float ->
        onPreviewLevelChange(barFractionToUnplugLevel(fraction, currentLevel, targetLevel))
    }
    var barWidth by remember { mutableIntStateOf(0) }

    val currentFraction = currentLevel / 100f
    val startFraction = startLevel / 100f
    val targetFraction = targetLevel / 100f
    val trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.1f)
    val startMarkerColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.4f)
    val previewMarkerColor = MaterialTheme.colorScheme.onPrimaryContainer

    // The scrubber sits outside the clip: Compose then widens the 10.dp bar to the minimum
    // touch target without taking any extra room in the card.
    Box(
        modifier = modifier
            .height(10.dp)
            .onSizeChanged { barWidth = it.width }
            .chartScrubber(
                canPreview,
                enabled = canPreview,
                onTap = { fraction, _ -> selectAt(fraction) },
                onScrub = { fraction, _ -> selectAt(fraction) }
            )
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(5.dp))
        ) {
            val width = size.width
            val height = size.height

            // Background track
            drawRect(color = trackColor, size = size)

            // Dimmed accent for target area (from current to target)
            if (targetFraction > currentFraction) {
                drawRect(
                    color = accentColor.copy(alpha = 0.3f),
                    topLeft = androidx.compose.ui.geometry.Offset(width * currentFraction, 0f),
                    size = androidx.compose.ui.geometry.Size(
                        width * (targetFraction - currentFraction), height
                    )
                )
            }

            // Solid accent for current charge level
            drawRect(
                color = accentColor,
                size = androidx.compose.ui.geometry.Size(width * currentFraction, height)
            )

            // Stretch that would be charged by the previewed unplug time
            if (shownLevel != null) {
                drawRect(
                    color = accentColor.copy(alpha = 0.5f),
                    topLeft = androidx.compose.ui.geometry.Offset(width * currentFraction, 0f),
                    size = androidx.compose.ui.geometry.Size(
                        width * (shownLevel / 100f - currentFraction), height
                    )
                )
            }

            // Start level marker (thin vertical line)
            if (startFraction > 0f) {
                val markerX = width * startFraction
                drawLine(
                    color = startMarkerColor,
                    start = androidx.compose.ui.geometry.Offset(markerX, 0f),
                    end = androidx.compose.ui.geometry.Offset(markerX, height),
                    strokeWidth = 2f
                )
            }

            // Preview marker, kept fully inside the bar at 100%
            if (shownLevel != null) {
                val markerWidth = 3.dp.toPx()
                drawRect(
                    color = previewMarkerColor,
                    topLeft = androidx.compose.ui.geometry.Offset(
                        (width * shownLevel / 100f - markerWidth / 2).coerceIn(0f, width - markerWidth), 0f
                    ),
                    size = androidx.compose.ui.geometry.Size(markerWidth, height)
                )
            }
        }

        if (shownLevel != null && timeToFullCharge != null) {
            UnplugPreviewTooltip(
                level = shownLevel,
                hoursUntilLevel = hoursUntilLevel(shownLevel, currentLevel, targetLevel, timeToFullCharge),
                anchorX = { barWidth * shownLevel / 100f },
                containerWidthPx = { barWidth.toFloat() }
            )
        }
    }
}

/** Tooltip floating above the SoC bar with the level and time of the previewed unplug. */
@Composable
private fun UnplugPreviewTooltip(
    level: Int,
    hoursUntilLevel: Double,
    anchorX: () -> Float,
    containerWidthPx: () -> Float
) {
    val is24Hour = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    val textColor = MaterialTheme.colorScheme.inverseOnSurface

    ChartTooltip(
        anchorX = anchorX,
        containerWidthPx = containerWidthPx,
        // Takes no height and draws above the bar, where the finger doesn't cover it
        modifier = Modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(Constraints(maxWidth = constraints.maxWidth))
            layout(placeable.width, 0) { placeable.place(0, -placeable.height - 12.dp.roundToPx()) }
        }
    ) {
        Text(
            text = stringResource(R.string.current_charge_if_unplugged),
            style = MaterialTheme.typography.labelSmall,
            color = textColor.copy(alpha = 0.7f)
        )
        Text(
            text = "$level% \u00B7 " +
                formatEstimatedEnd(hoursUntilLevel, LocalContext.current.resources, is24Hour),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = textColor
        )
    }
}

@Composable
private fun ElapsedTimeCounter(
    startDate: String?,
    unknownLabel: String,
    textColor: Color? = null
) {
    val startEpochMs = remember(startDate) {
        if (startDate == null) return@remember null
        try {
            val odt = try {
                OffsetDateTime.parse(startDate)
            } catch (e: DateTimeParseException) {
                OffsetDateTime.parse(startDate.replace("Z", "+00:00"))
            }
            odt.toInstant().toEpochMilli()
        } catch (e: Exception) {
            null
        }
    }

    val elapsedMs = remember { mutableLongStateOf(0L) }

    LaunchedEffect(startEpochMs) {
        if (startEpochMs == null) return@LaunchedEffect
        while (true) {
            elapsedMs.longValue = System.currentTimeMillis() - startEpochMs
            delay(1000L)
        }
    }

    val displayText = if (startEpochMs == null) {
        unknownLabel
    } else {
        val totalSeconds = elapsedMs.longValue / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        if (hours > 0) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }

    Text(
        text = displayText,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = textColor ?: MaterialTheme.colorScheme.onPrimaryContainer
    )
}

@Composable
private fun DcUnplugWarningBanner(dcFinishedSince: String?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = com.matedroid.ui.theme.StatusWarning
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = Color.White
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.dc_unplug_warning_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = stringResource(R.string.dc_unplug_warning_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.9f)
                )
            }
            if (dcFinishedSince != null) {
                Spacer(modifier = Modifier.width(8.dp))
                ElapsedTimeCounter(
                    startDate = dcFinishedSince,
                    unknownLabel = "",
                    textColor = Color.White
                )
            }
        }
    }
}

@Composable
private fun LiveChartCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            content()
        }
    }
}

private fun extractChronoTimeLabels(chargePoints: List<ChargePoint>, is24Hour: Boolean? = null): List<String> {
    if (chargePoints.isEmpty()) return listOf("", "", "", "", "")

    val times = chargePoints.mapNotNull { point ->
        point.date?.let { parseIsoDateTime(it) }
    }

    if (times.isEmpty()) return listOf("", "", "", "", "")

    val indices = listOf(0, times.size / 4, times.size / 2, times.size * 3 / 4, times.size - 1)
    val locale = java.util.Locale.getDefault()
    return indices.map { idx ->
        times.getOrNull(idx.coerceIn(0, times.size - 1))?.formatTime(locale, is24Hour) ?: ""
    }
}

private fun formatEstimatedEnd(
    hoursRemaining: Double,
    resources: android.content.res.Resources,
    is24Hour: Boolean? = null
): String {
    val totalMinutes = (hoursRemaining * 60).roundToInt()
    val now = java.time.LocalDateTime.now()
    val endTime = now.plusMinutes(totalMinutes.toLong())
    val durationStr = formatDuration(resources, totalMinutes)
    return "${endTime.formatTime(java.util.Locale.getDefault(), is24Hour)} ($durationStr)"
}
