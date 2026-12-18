package io.github.nich98.openfnb58.ui

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nich98.openfnb58.backend.Fnb58UiState
import io.github.nich98.openfnb58.model.DataRecord
import io.github.nich98.openfnb58.model.RangeStats
import io.github.nich98.openfnb58.model.TransportMode
import io.github.nich98.openfnb58.ui.components.AppIcons
import io.github.nich98.openfnb58.ui.components.BleScanDialog
import io.github.nich98.openfnb58.ui.components.ChartInteractionMode
import io.github.nich98.openfnb58.ui.components.ChartSeriesSpec
import io.github.nich98.openfnb58.ui.components.ExportFormatDialog
import io.github.nich98.openfnb58.ui.components.LiveChart
import io.github.nich98.openfnb58.ui.components.TriggerDialog
import io.github.nich98.openfnb58.ui.theme.LocalTelemetryColors
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MainScreen(
    uiState: Fnb58UiState,
    recordsSliceProvider: (Double, Double) -> List<DataRecord>,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onModeSelected: (TransportMode) -> Unit,
    onBleAddressChanged: (String) -> Unit,
    onRequestBleScan: () -> Unit,
    onWindowSecsChanged: (Double) -> Unit,
    onFollowModeChanged: (Boolean) -> Unit,
    onViewChanged: (Double, Double) -> Unit,
    onResetEnergy: () -> Unit,
    onSendTrigger: (Int, Int) -> Unit,
    onReleaseTrigger: () -> Unit,
    onRangeSelected: (Double, Double) -> Unit,
    onClearMeasurement: () -> Unit,
    onExportCsv: () -> Unit,
    onExportExcel: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val telemetry = LocalTelemetryColors.current
    val view = LocalView.current

    DisposableEffect(view, uiState.running) {
        val prev = view.keepScreenOn
        view.keepScreenOn = uiState.running
        onDispose {
            view.keepScreenOn = prev
        }
    }

    var showBleDialog by rememberSaveable { mutableStateOf(false) }
    var showBleConfig by rememberSaveable { mutableStateOf(false) }
    var showTriggerDialog by rememberSaveable { mutableStateOf(false) }
    var showExportDialog by rememberSaveable { mutableStateOf(false) }
    var windowMenuExpanded by remember { mutableStateOf(false) }
    var interactionMode by rememberSaveable { mutableStateOf(ChartInteractionMode.MEASURE) }
    var hiddenSeriesList by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val hiddenSeries = remember(hiddenSeriesList) { hiddenSeriesList.toSet() }
    val toggleSeries: (String) -> Unit = { name ->
        hiddenSeriesList = if (name in hiddenSeriesList) {
            hiddenSeriesList - name
        } else {
            hiddenSeriesList + name
        }
    }

    val records = remember(uiState.recordsVersion, uiState.viewLeft, uiState.windowSecs) {
        recordsSliceProvider(uiState.viewLeft, uiState.viewLeft + uiState.windowSecs)
    }

    val windowOptions = listOf(1, 2, 5, 10, 30, 60, 120, 300, 600)

    val voltSeries = remember(telemetry) {
        listOf(
            ChartSeriesSpec("VBUS", telemetry.vbus, isRightAxis = false) { it.vbus },
            ChartSeriesSpec("D+", telemetry.dp, isRightAxis = false) { it.dp },
            ChartSeriesSpec("D−", telemetry.dn, isRightAxis = false) { it.dn },
            ChartSeriesSpec("IBUS", telemetry.ibus, isRightAxis = true) { it.ibus }
        )
    }

    val powerSeries = remember(telemetry) {
        listOf(
            ChartSeriesSpec("Power", telemetry.power, isRightAxis = false, fillArea = true) { it.power }
        )
    }

    val btnContainer by animateColorAsState(
        targetValue = if (uiState.running) colors.errorContainer else colors.primaryContainer,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "portBtnContainer"
    )
    val btnContent by animateColorAsState(
        targetValue = if (uiState.running) colors.onErrorContainer else colors.onPrimaryContainer,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "portBtnContent"
    )

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    if (isLandscape) {
        LandscapeMainLayout(
            uiState = uiState,
            records = records,
            voltSeries = voltSeries,
            powerSeries = powerSeries,
            hiddenSeries = hiddenSeries,
            onToggleSeries = toggleSeries,
            showBleConfig = showBleConfig,
            interactionMode = interactionMode,
            windowOptions = windowOptions,
            onToggleStartStop = {
                if (uiState.running) {
                    onStop()
                } else {
                    showBleConfig = false
                    onStart()
                }
            },
            onModeSelected = { mode ->
                onModeSelected(mode)
                showBleConfig = (mode == TransportMode.BLE)
            },
            onBleAddressChanged = onBleAddressChanged,
            onOpenBleScan = {
                onRequestBleScan()
                showBleDialog = true
            },
            onWindowSecsChanged = onWindowSecsChanged,
            onFollowModeChanged = onFollowModeChanged,
            onInteractionModeChanged = { interactionMode = it },
            onViewChanged = onViewChanged,
            onResetEnergy = onResetEnergy,
            onOpenTrigger = { showTriggerDialog = true },
            onOpenExport = { showExportDialog = true },
            onRangeSelected = onRangeSelected,
            onClearMeasurement = onClearMeasurement
        )
    } else {
        Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background,
                    titleContentColor = colors.onBackground
                ),
                title = {
                    Column {
                        Text(
                            text = "OpenFNB58",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = uiState.durationText,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = colors.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onResetEnergy) {
                        Icon(AppIcons.Flag, contentDescription = "Mark Energy")
                    }
                    IconButton(
                        onClick = { showTriggerDialog = true },
                        enabled = uiState.running
                    ) {
                        Icon(
                            AppIcons.Bolt,
                            contentDescription = "Fast-Charge Trigger",
                            tint = if (uiState.running) telemetry.power else colors.onSurfaceVariant.copy(alpha = 0.38f)
                        )
                    }
                    FilledTonalIconButton(
                        onClick = { showExportDialog = true },
                        enabled = uiState.sampleCount > 0
                    ) {
                        Icon(AppIcons.Download, contentDescription = "Export")
                    }
                    // Window selector moved to top bar right of Export
                    Box {
                        TextButton(
                            onClick = { windowMenuExpanded = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                AppIcons.Schedule,
                                contentDescription = "Time window",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = formatMenuWindow(uiState.windowSecs),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                            )
                        }
                        DropdownMenu(
                            expanded = windowMenuExpanded,
                            onDismissRequest = { windowMenuExpanded = false }
                        ) {
                            windowOptions.forEach { sec ->
                                DropdownMenuItem(
                                    text = { Text("$sec s") },
                                    onClick = {
                                        onWindowSecsChanged(sec.toDouble())
                                        windowMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Optional status/error banner (only when non-empty, e.g. connecting or error)
            AnimatedVisibility(visible = uiState.isError || uiState.statusMessage.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (uiState.isError) colors.errorContainer else colors.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (uiState.isError) "⚠ ${uiState.statusMessage}" else uiState.statusMessage,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (uiState.isError) colors.onErrorContainer else colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // ── Transport & Chart Controls ──────────────────────────────────
            TransportAndChartControls(
                uiState = uiState,
                showBleConfig = showBleConfig,
                interactionMode = interactionMode,
                onModeSelected = { mode ->
                    onModeSelected(mode)
                    showBleConfig = (mode == TransportMode.BLE)
                },
                onBleAddressChanged = onBleAddressChanged,
                onOpenBleScan = {
                    onRequestBleScan()
                    showBleDialog = true
                },
                onFollowModeChanged = onFollowModeChanged,
                onInteractionModeChanged = { interactionMode = it }
            )

            // ── Bento Live Telemetry Cards ──────────────────────────────────
            TelemetryBentoGrid(uiState = uiState)

            // ── Charts & Bottom Controls ────────────────────────────────────
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                LiveChart(
                    title = "Voltage / Current",
                    leftUnit = "V",
                    rightUnit = "A",
                    records = records,
                    recordsVersion = uiState.recordsVersion,
                    seriesList = voltSeries,
                    viewLeft = uiState.viewLeft,
                    windowSecs = uiState.windowSecs,
                    selectionStart = uiState.selectionStart,
                    selectionEnd = uiState.selectionEnd,
                    interactionMode = interactionMode,
                    onRangeSelected = onRangeSelected,
                    onClearSelection = onClearMeasurement,
                    onViewChanged = onViewChanged,
                    hiddenSeries = hiddenSeries,
                    onToggleSeries = toggleSeries,
                    modifier = Modifier
                        .weight(0.54f)
                        .fillMaxWidth()
                )

                LiveChart(
                    title = "Power",
                    leftUnit = "W",
                    rightUnit = null,
                    records = records,
                    recordsVersion = uiState.recordsVersion,
                    seriesList = powerSeries,
                    viewLeft = uiState.viewLeft,
                    windowSecs = uiState.windowSecs,
                    selectionStart = uiState.selectionStart,
                    selectionEnd = uiState.selectionEnd,
                    interactionMode = interactionMode,
                    onRangeSelected = onRangeSelected,
                    onClearSelection = onClearMeasurement,
                    onViewChanged = onViewChanged,
                    hiddenSeries = hiddenSeries,
                    onToggleSeries = toggleSeries,
                    modifier = Modifier
                        .weight(0.46f)
                        .fillMaxWidth()
                )
            }

            // ── Bottom Area: Range Measurement (wrapping around Start/Stop) + Start/Stop ──
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = uiState.rangeStats != null,
                    enter = expandVertically(spring(dampingRatio = Spring.DampingRatioLowBouncy)),
                    exit = shrinkVertically(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                ) {
                    uiState.rangeStats?.let { stats ->
                        MeasurementStatsCard(
                            stats = stats,
                            onClear = onClearMeasurement,
                            endReservePadding = 112.dp
                        )
                    }
                }

                Button(
                    onClick = {
                        if (uiState.running) {
                            onStop()
                        } else {
                            showBleConfig = false
                            onStart()
                        }
                    },
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = btnContainer,
                        contentColor = btnContent
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            top = if (uiState.rangeStats != null) 2.dp else 0.dp,
                            end = if (uiState.rangeStats != null) 8.dp else 0.dp,
                            bottom = if (uiState.rangeStats != null) 8.dp else 0.dp
                        )
                ) {
                    Icon(
                        imageVector = if (uiState.running) AppIcons.Stop else AppIcons.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (uiState.running) "Stop" else "Start",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            } // end charts + bottom controls
        }
    }
    } // end else (portrait)

    if (showBleDialog) {
        BleScanDialog(
            isScanning = uiState.isScanningBle,
            devices = uiState.bleDevices,
            onRescan = onRequestBleScan,
            onSelectDevice = { dev ->
                onBleAddressChanged(dev.address)
                showBleDialog = false
                showBleConfig = false
            },
            onDismiss = { showBleDialog = false }
        )
    }

    if (showTriggerDialog) {
        TriggerDialog(
            onTrigger = onSendTrigger,
            onRelease = onReleaseTrigger,
            onDismiss = { showTriggerDialog = false }
        )
    }

    if (showExportDialog) {
        ExportFormatDialog(
            onExportCsv = onExportCsv,
            onExportExcel = onExportExcel,
            onDismiss = { showExportDialog = false }
        )
    }
}

@Composable
private fun TransportAndChartControls(
    uiState: Fnb58UiState,
    showBleConfig: Boolean,
    interactionMode: ChartInteractionMode,
    onModeSelected: (TransportMode) -> Unit,
    onBleAddressChanged: (String) -> Unit,
    onOpenBleScan: () -> Unit,
    onFollowModeChanged: (Boolean) -> Unit,
    onInteractionModeChanged: (ChartInteractionMode) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Transport Mode Segmented Control
            SingleChoiceSegmentedButtonRow {
                TransportMode.entries.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = uiState.transportMode == mode,
                        onClick = { if (!uiState.running) onModeSelected(mode) },
                        enabled = !uiState.running,
                        shape = SegmentedButtonDefaults.itemShape(
                            index = idx,
                            count = TransportMode.entries.size
                        ),
                        icon = {
                            Icon(
                                imageVector = if (mode == TransportMode.USB) AppIcons.Usb else AppIcons.Bluetooth,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    ) {
                        Text(mode.name, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            // Chart Gesture Mode Segmented Control
            SingleChoiceSegmentedButtonRow {
                val modes = listOf(ChartInteractionMode.MEASURE, ChartInteractionMode.PAN_ZOOM)
                modes.forEachIndexed { idx, m ->
                    SegmentedButton(
                        selected = interactionMode == m,
                        onClick = { onInteractionModeChanged(m) },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size),
                        icon = {
                            Icon(
                                imageVector = if (m == ChartInteractionMode.MEASURE) AppIcons.Straighten else AppIcons.PanTool,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    ) {
                        Text(
                            text = if (m == ChartInteractionMode.MEASURE) "Measure" else "Pan",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            // Follow Toggle
            FilterChip(
                selected = uiState.followMode,
                onClick = { onFollowModeChanged(!uiState.followMode) },
                label = { Text("Follow") }
            )
        }

        // BLE MAC & Scan row — only shown when BLE mode is clicked/re-opened, hidden after selection
        AnimatedVisibility(
            visible = uiState.transportMode == TransportMode.BLE && showBleConfig && !uiState.running,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = uiState.bleAddress,
                    onValueChange = onBleAddressChanged,
                    enabled = !uiState.running,
                    placeholder = { Text("XX:XX:XX:XX:XX:XX") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = onOpenBleScan,
                    enabled = !uiState.running,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Icon(
                        AppIcons.BluetoothSearching,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Scan")
                }
            }
        }
    }
}

@Composable
private fun TelemetryBentoGrid(uiState: Fnb58UiState) {
    val colors = MaterialTheme.colorScheme
    val telemetry = LocalTelemetryColors.current

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Primary metrics: VBUS, IBUS, Power
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PrimaryMetricCard(
                label = "VBUS",
                value = String.format(Locale.US, "%.3f", uiState.liveVbus),
                unit = "V",
                accent = telemetry.vbus,
                modifier = Modifier.weight(1f)
            )
            PrimaryMetricCard(
                label = "IBUS",
                value = String.format(Locale.US, "%.4f", uiState.liveIbus),
                unit = "A",
                accent = telemetry.ibus,
                modifier = Modifier.weight(1f)
            )
            PrimaryMetricCard(
                label = "POWER",
                value = String.format(Locale.US, "%.3f", uiState.livePower),
                unit = "W",
                accent = telemetry.power,
                modifier = Modifier.weight(1f)
            )
        }

        // Secondary pills: D+, D-, Temp, Energy, Duration
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SecondaryPill(
                label = "D+",
                value = if (uiState.liveDp.isFinite()) String.format(Locale.US, "%.3f V", uiState.liveDp) else "—",
                color = telemetry.dp
            )
            SecondaryPill(
                label = "D−",
                value = if (uiState.liveDn.isFinite()) String.format(Locale.US, "%.3f V", uiState.liveDn) else "—",
                color = telemetry.dn
            )
            SecondaryPill(
                label = "Temp",
                value = if (uiState.liveTemp.isFinite()) String.format(Locale.US, "%.1f °C", uiState.liveTemp) else "—",
                color = telemetry.temp
            )
            SecondaryPill(
                label = "Energy",
                value = String.format(Locale.US, "%.4f Wh", uiState.energyWh),
                color = colors.primary
            )
        }
    }
}

@Composable
private fun PrimaryMetricCard(
    label: String,
    value: String,
    unit: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainer,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(accent, CircleShape)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFeatureSettings = "tnum",
                        fontSize = 20.sp
                    ),
                    color = accent,
                    maxLines = 1
                )
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun SecondaryPill(
    label: String,
    value: String,
    color: Color
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = colors.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = color
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MeasurementStatsCard(
    stats: RangeStats,
    onClear: () -> Unit,
    endReservePadding: androidx.compose.ui.unit.Dp = 0.dp
) {
    val colors = MaterialTheme.colorScheme
    val telemetry = LocalTelemetryColors.current

    val energyStr = when {
        stats.energyWh < 0.001 -> String.format(Locale.US, "%.1f μWh", stats.energyWh * 1e6)
        stats.energyWh < 1.0 -> String.format(
            Locale.US,
            "%.3f mWh · %.2f mAh",
            stats.energyMWh,
            stats.energyMAh
        )
        else -> String.format(
            Locale.US,
            "%.4f Wh · %.2f mAh",
            stats.energyWh,
            stats.energyMAh
        )
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerHigh,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Range Measurement",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.primary
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "%.1fs → %.1fs (Δt = %.2fs · %d samples)",
                            stats.tStart,
                            stats.tEnd,
                            stats.duration,
                            stats.sampleCount
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                }
                TextButton(onClick = onClear) {
                    Icon(
                        AppIcons.Close,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Clear")
                }
            }

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = endReservePadding),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatChip("Energy", energyStr, telemetry.power)
                StatChip("Mean / Peak V", String.format(Locale.US, "%.3f / %.3f V", stats.meanVbus, stats.peakVbus), telemetry.vbus)
                StatChip("Mean / Peak I", String.format(Locale.US, "%.4f / %.4f A", stats.meanIbus, stats.peakIbus), telemetry.ibus)
                StatChip("Mean / Peak P", String.format(Locale.US, "%.2f / %.2f W", stats.meanPower, stats.peakPower), telemetry.power)
                if (stats.minTemp != null && stats.maxTemp != null) {
                    StatChip("Temp", String.format(Locale.US, "%.1f–%.1f °C", stats.minTemp, stats.maxTemp), telemetry.temp)
                }
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

internal fun formatMenuWindow(realWindowSecs: Double): String {
    val rounded = kotlin.math.round(realWindowSecs)
    return if (realWindowSecs >= 1.0 && kotlin.math.abs(realWindowSecs - rounded) < 0.05) {
        "${rounded.toInt()}s"
    } else {
        String.format(Locale.US, "%.1fs", realWindowSecs)
    }
}

@Composable
private fun LandscapeMainLayout(
    uiState: Fnb58UiState,
    records: List<DataRecord>,
    voltSeries: List<ChartSeriesSpec>,
    powerSeries: List<ChartSeriesSpec>,
    hiddenSeries: Set<String>,
    onToggleSeries: (String) -> Unit,
    showBleConfig: Boolean,
    interactionMode: ChartInteractionMode,
    windowOptions: List<Int>,
    onToggleStartStop: () -> Unit,
    onModeSelected: (TransportMode) -> Unit,
    onBleAddressChanged: (String) -> Unit,
    onOpenBleScan: () -> Unit,
    onWindowSecsChanged: (Double) -> Unit,
    onFollowModeChanged: (Boolean) -> Unit,
    onInteractionModeChanged: (ChartInteractionMode) -> Unit,
    onViewChanged: (Double, Double) -> Unit,
    onResetEnergy: () -> Unit,
    onOpenTrigger: () -> Unit,
    onOpenExport: () -> Unit,
    onRangeSelected: (Double, Double) -> Unit,
    onClearMeasurement: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val telemetry = LocalTelemetryColors.current
    var windowMenuExpanded by remember { mutableStateOf(false) }

    val btnContainer by animateColorAsState(
        targetValue = if (uiState.running) colors.errorContainer else colors.primaryContainer,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "landBtnContainer"
    )
    val btnContent by animateColorAsState(
        targetValue = if (uiState.running) colors.onErrorContainer else colors.onPrimaryContainer,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "landBtnContent"
    )

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .systemBarsPadding()
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // ── Left Vertical Control Rail ─────────────────────────────────────
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.surfaceContainerLow,
            tonalElevation = 1.dp,
            modifier = Modifier
                .width(152.dp)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Title & Time
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "OpenFNB58",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = uiState.durationText,
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = colors.onSurfaceVariant
                        )
                    }

                    // BLE / USB Segmented Control
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                    ) {
                        TransportMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = uiState.transportMode == mode,
                                onClick = { if (!uiState.running) onModeSelected(mode) },
                                enabled = !uiState.running,
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = TransportMode.entries.size
                                ),
                                icon = {}
                            ) {
                                Text(
                                    text = mode.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    // Measure / Pan Segmented Control
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                    ) {
                        val modes = listOf(ChartInteractionMode.MEASURE, ChartInteractionMode.PAN_ZOOM)
                        modes.forEachIndexed { idx, m ->
                            SegmentedButton(
                                selected = interactionMode == m,
                                onClick = { onInteractionModeChanged(m) },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size),
                                icon = {}
                            ) {
                                Text(
                                    text = if (m == ChartInteractionMode.MEASURE) "Meas" else "Pan",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    // Follow + Time Window row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = uiState.followMode,
                            onClick = { onFollowModeChanged(!uiState.followMode) },
                            label = {
                                Text(
                                    text = "Follow",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                        )
                        Box {
                            TextButton(
                                onClick = { windowMenuExpanded = true },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text(
                                    text = "${formatMenuWindow(uiState.windowSecs)} ▾",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            DropdownMenu(
                                expanded = windowMenuExpanded,
                                onDismissRequest = { windowMenuExpanded = false }
                            ) {
                                windowOptions.forEach { sec ->
                                    DropdownMenuItem(
                                        text = { Text("$sec s") },
                                        onClick = {
                                            onWindowSecsChanged(sec.toDouble())
                                            windowMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Action buttons: Mark, Trigger, Export
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = onResetEnergy,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                AppIcons.Flag,
                                contentDescription = "Mark Energy",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onOpenTrigger,
                            enabled = uiState.running,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                AppIcons.Bolt,
                                contentDescription = "Trigger",
                                tint = if (uiState.running) telemetry.power else colors.onSurfaceVariant.copy(alpha = 0.38f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        FilledTonalIconButton(
                            onClick = onOpenExport,
                            enabled = uiState.sampleCount > 0,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                AppIcons.Download,
                                contentDescription = "Export",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Bottom of rail: error/status (only if non-empty) + Start/Stop button
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (uiState.isError || uiState.statusMessage.isNotBlank()) {
                        Text(
                            text = if (uiState.isError) "⚠ ${uiState.statusMessage}" else uiState.statusMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (uiState.isError) colors.error else colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = onToggleStartStop,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = btnContainer,
                            contentColor = btnContent
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = if (uiState.running) AppIcons.Stop else AppIcons.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (uiState.running) "Stop" else "Start",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // ── Right Content Area: Telemetry + Side-by-Side Charts ────────────
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Optional BLE MAC config row
            AnimatedVisibility(
                visible = uiState.transportMode == TransportMode.BLE && showBleConfig && !uiState.running,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = uiState.bleAddress,
                        onValueChange = onBleAddressChanged,
                        enabled = !uiState.running,
                        placeholder = { Text("XX:XX:XX:XX:XX:XX") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = onOpenBleScan,
                        enabled = !uiState.running,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(
                            AppIcons.BluetoothSearching,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Scan")
                    }
                }
            }

            // Compact Horizontal Telemetry Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SecondaryPill("VBUS", String.format(Locale.US, "%.3f V", uiState.liveVbus), telemetry.vbus)
                SecondaryPill("IBUS", String.format(Locale.US, "%.4f A", uiState.liveIbus), telemetry.ibus)
                SecondaryPill("Power", String.format(Locale.US, "%.3f W", uiState.livePower), telemetry.power)
                SecondaryPill(
                    "D+",
                    if (uiState.liveDp.isFinite()) String.format(Locale.US, "%.3f V", uiState.liveDp) else "—",
                    telemetry.dp
                )
                SecondaryPill(
                    "D−",
                    if (uiState.liveDn.isFinite()) String.format(Locale.US, "%.3f V", uiState.liveDn) else "—",
                    telemetry.dn
                )
                SecondaryPill(
                    "Temp",
                    if (uiState.liveTemp.isFinite()) String.format(Locale.US, "%.1f °C", uiState.liveTemp) else "—",
                    telemetry.temp
                )
                SecondaryPill("Energy", String.format(Locale.US, "%.4f Wh", uiState.energyWh), colors.primary)
            }

            // Side-by-Side Charts
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiveChart(
                    title = "Voltage / Current",
                    leftUnit = "V",
                    rightUnit = "A",
                    records = records,
                    recordsVersion = uiState.recordsVersion,
                    seriesList = voltSeries,
                    viewLeft = uiState.viewLeft,
                    windowSecs = uiState.windowSecs,
                    selectionStart = uiState.selectionStart,
                    selectionEnd = uiState.selectionEnd,
                    interactionMode = interactionMode,
                    onRangeSelected = onRangeSelected,
                    onClearSelection = onClearMeasurement,
                    onViewChanged = onViewChanged,
                    hiddenSeries = hiddenSeries,
                    onToggleSeries = onToggleSeries,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )

                LiveChart(
                    title = "Power",
                    leftUnit = "W",
                    rightUnit = null,
                    records = records,
                    recordsVersion = uiState.recordsVersion,
                    seriesList = powerSeries,
                    viewLeft = uiState.viewLeft,
                    windowSecs = uiState.windowSecs,
                    selectionStart = uiState.selectionStart,
                    selectionEnd = uiState.selectionEnd,
                    interactionMode = interactionMode,
                    onRangeSelected = onRangeSelected,
                    onClearSelection = onClearMeasurement,
                    onViewChanged = onViewChanged,
                    hiddenSeries = hiddenSeries,
                    onToggleSeries = onToggleSeries,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }

            AnimatedVisibility(
                visible = uiState.rangeStats != null,
                enter = expandVertically(spring(dampingRatio = Spring.DampingRatioLowBouncy)),
                exit = shrinkVertically()
            ) {
                uiState.rangeStats?.let { stats ->
                    MeasurementStatsCard(
                        stats = stats,
                        onClear = onClearMeasurement
                    )
                }
            }
        }
    }
}
