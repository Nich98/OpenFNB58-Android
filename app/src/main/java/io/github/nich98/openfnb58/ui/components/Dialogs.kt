package io.github.nich98.openfnb58.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.github.nich98.openfnb58.model.BleDeviceItem
import io.github.nich98.openfnb58.protocol.Fnb58Protocol
import java.util.Locale

@Composable
fun BleScanDialog(
    isScanning: Boolean,
    devices: List<BleDeviceItem>,
    onRescan: () -> Unit,
    onSelectDevice: (BleDeviceItem) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.92f),
        shape = RoundedCornerShape(28.dp),
        containerColor = colors.surfaceContainerHigh,
        icon = {
            if (isScanning) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 3.dp
                )
            } else {
                Icon(AppIcons.Bluetooth, contentDescription = null, tint = colors.primary)
            }
        },
        title = {
            Text(
                text = "Select BLE Device",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = when {
                        isScanning -> "Scanning for nearby FNB58 devices…"
                        devices.isNotEmpty() -> "Tap a device below to select its MAC address"
                        else -> "No FNB58 devices found. Ensure FNB58 Bluetooth is turned on."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(screenHeight * 0.56f)
                ) {
                    LazyColumn {
                        items(devices, key = { it.address }) { dev ->
                            val isFnb = dev.name.contains("FNB58", ignoreCase = true)
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = dev.name.ifBlank { "Unknown Device" },
                                        fontWeight = if (isFnb) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isFnb) colors.primary else colors.onSurface
                                    )
                                },
                                supportingContent = {
                                    Text(dev.address, color = colors.onSurfaceVariant)
                                },
                                trailingContent = dev.rssi?.let { rssi ->
                                    {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = colors.secondaryContainer
                                        ) {
                                            Text(
                                                text = "$rssi dBm",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = colors.surfaceContainerLow),
                                modifier = Modifier.clickable { onSelectDevice(dev) }
                            )
                            HorizontalDivider(
                                color = colors.outlineVariant.copy(alpha = 0.5f),
                                thickness = 0.5.dp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            FilledTonalButton(onClick = onRescan, enabled = !isScanning) {
                Text("Rescan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
fun TriggerDialog(
    onTrigger: (protoId: Int, voltageMv: Int) -> Unit,
    onRelease: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val protocols = remember { Fnb58Protocol.allProtocols() }
    var selectedProtoIdx by remember { mutableIntStateOf(0) }
    var selectedVoltMv by remember { mutableIntStateOf(5000) }
    var qc3SliderVolts by remember { mutableFloatStateOf(5.0f) }
    var qc3InputText by remember { mutableStateOf("5.0") }

    val activeProto = protocols[selectedProtoIdx]

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = colors.surfaceContainerHigh,
        icon = {
            Icon(AppIcons.Bolt, contentDescription = null, tint = colors.tertiary)
        },
        title = {
            Text(
                text = "Fast-Charge Trigger",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Protocol", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    protocols.forEachIndexed { idx, p ->
                        SegmentedButton(
                            selected = selectedProtoIdx == idx,
                            onClick = {
                                selectedProtoIdx = idx
                                selectedVoltMv = p.defaultVoltageMv
                                qc3SliderVolts = p.defaultVoltageMv / 1000f
                                qc3InputText = String.format(Locale.US, "%.1f", qc3SliderVolts)
                            },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = protocols.size
                            )
                        ) {
                            Text(p.name, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }

                Text("Target voltage", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                if (activeProto.id == 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = qc3InputText,
                                onValueChange = { raw ->
                                    qc3InputText = raw
                                    val parsed = raw.replace(',', '.').toFloatOrNull()
                                    if (parsed != null) {
                                        val clamped = parsed.coerceIn(3.0f, 20.0f)
                                        val snappedMv = ((clamped * 5f).roundToInt() * 200).coerceIn(3000, 20000)
                                        qc3SliderVolts = snappedMv / 1000f
                                        selectedVoltMv = snappedMv
                                    }
                                },
                                singleLine = true,
                                label = { Text("3.0 – 20.0 V") },
                                suffix = { Text("V") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.width(140.dp)
                            )
                            Text(
                                text = String.format(Locale.US, "%.2f V", selectedVoltMv / 1000.0),
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                color = colors.primary
                            )
                        }
                        Slider(
                            value = qc3SliderVolts,
                            onValueChange = { raw ->
                                val stepped = ((raw * 5f).roundToInt() / 5f).coerceIn(3.0f, 20.0f)
                                qc3SliderVolts = stepped
                                selectedVoltMv = (stepped * 1000f).roundToInt()
                                qc3InputText = String.format(Locale.US, "%.1f", stepped)
                            },
                            valueRange = 3.0f..20.0f,
                            steps = 84
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        activeProto.voltagesMv.forEach { mv ->
                            FilterChip(
                                selected = selectedVoltMv == mv,
                                onClick = { selectedVoltMv = mv },
                                label = {
                                    Text(
                                        text = "${mv / 1000}V",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            onTrigger(activeProto.id, selectedVoltMv)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Trigger")
                    }
                    FilledTonalButton(
                        onClick = {
                            onRelease()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Stop")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ExportFormatDialog(
    onExportCsv: () -> Unit,
    onExportExcel: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.92f),
        shape = RoundedCornerShape(28.dp),
        containerColor = colors.surfaceContainerHigh,
        title = {
            Text("Export Session", style = MaterialTheme.typography.headlineSmall)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Select a format to save recorded telemetry:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable {
                            onDismiss()
                            onExportCsv()
                        }
                ) {
                    ListItem(
                        leadingContent = {
                            Icon(AppIcons.Description, contentDescription = null, tint = colors.primary)
                        },
                        headlineContent = { Text("CSV (.csv)", fontWeight = FontWeight.SemiBold) },
                        supportingContent = { Text("Comma-separated raw samples") },
                        colors = ListItemDefaults.colors(containerColor = colors.surfaceContainerLow)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable {
                            onDismiss()
                            onExportExcel()
                        }
                ) {
                    ListItem(
                        leadingContent = {
                            Icon(AppIcons.TableChart, contentDescription = null, tint = colors.tertiary)
                        },
                        headlineContent = { Text("Excel (.xlsx)", fontWeight = FontWeight.SemiBold) },
                        supportingContent = { Text("Workbook with Data & Summary sheets") },
                        colors = ListItemDefaults.colors(containerColor = colors.surfaceContainerLow)
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
