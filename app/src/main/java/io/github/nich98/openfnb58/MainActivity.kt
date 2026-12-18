package io.github.nich98.openfnb58

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import io.github.nich98.openfnb58.backend.Fnb58ViewModel
import io.github.nich98.openfnb58.model.TransportMode
import io.github.nich98.openfnb58.ui.MainScreen
import io.github.nich98.openfnb58.ui.theme.OpenFNB58Theme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: Fnb58ViewModel by viewModels()
    private var pendingBleAction: (() -> Unit)? = null

    private val blePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            pendingBleAction?.invoke()
        } else {
            viewModel.reportError("Bluetooth permission denied. Grant permission to use BLE.")
        }
        pendingBleAction = null
    }

    private val createCsvLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            val out = contentResolver.openOutputStream(uri)
            if (out != null) {
                viewModel.exportCsv(out, uri.lastPathSegment ?: "session.csv")
            } else {
                viewModel.reportError("Failed to open output file for CSV export.")
            }
        }
    }

    private val createXlsxLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri: Uri? ->
        if (uri != null) {
            val out = contentResolver.openOutputStream(uri)
            if (out != null) {
                viewModel.exportExcel(out, uri.lastPathSegment ?: "session.xlsx")
            } else {
                viewModel.reportError("Failed to open output file for Excel export.")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleUsbAttachIntent(intent)

        setContent {
            OpenFNB58Theme {
                val uiState by viewModel.uiState.collectAsState()

                MainScreen(
                    uiState = uiState,
                    recordsSliceProvider = viewModel::getVisibleSlice,
                    onStart = {
                        if (uiState.transportMode == TransportMode.BLE) {
                            withBlePermissions { viewModel.start() }
                        } else {
                            viewModel.start()
                        }
                    },
                    onStop = { viewModel.stop() },
                    onModeSelected = { viewModel.setTransportMode(it) },
                    onBleAddressChanged = { viewModel.setBleAddress(it) },
                    onRequestBleScan = {
                        withBlePermissions { viewModel.scanBleDevices() }
                    },
                    onWindowSecsChanged = { viewModel.setWindowSecs(it) },
                    onFollowModeChanged = { viewModel.setFollowMode(it) },
                    onViewChanged = { vl, ws -> viewModel.updateView(vl, ws) },
                    onResetEnergy = { viewModel.resetEnergy() },
                    onSendTrigger = { protoId, voltageMv ->
                        viewModel.sendTrigger(protoId, voltageMv)
                    },
                    onReleaseTrigger = { viewModel.releaseTrigger() },
                    onRangeSelected = { t0, t1 -> viewModel.measureRange(t0, t1) },
                    onClearMeasurement = { viewModel.clearMeasurement() },
                    onExportCsv = {
                        if (uiState.sampleCount == 0) {
                            viewModel.reportError("No data to export.")
                        } else {
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                            createCsvLauncher.launch("fnb58_$stamp.csv")
                        }
                    },
                    onExportExcel = {
                        if (uiState.sampleCount == 0) {
                            viewModel.reportError("No data to export.")
                        } else {
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                            createXlsxLauncher.launch("fnb58_$stamp.xlsx")
                        }
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleUsbAttachIntent(intent)
    }

    private fun handleUsbAttachIntent(intent: Intent?) {
        if (intent?.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) {
            viewModel.setTransportMode(TransportMode.USB)
        }
    }

    private fun withBlePermissions(action: () -> Unit) {
        val required = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        val missing = required.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            action()
        } else {
            pendingBleAction = action
            blePermissionLauncher.launch(missing.toTypedArray())
        }
    }
}
