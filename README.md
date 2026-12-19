# OpenFNB58 Android

Android application for the **FNIRSI FNB58** USB power meter / charger tester.

Built with **Kotlin** and **Jetpack Compose** with live dual-axis charts, toggleable series, range measurement, fast-charge triggers, and streaming CSV/Excel export over **Bluetooth LE** or **USB OTG HID**.

**Note:** This project includes modifications and improvements developed with the assistance of Gemini.

---

## Screenshots

<table>
  <tr>
    <th align="center" width="33%">Dark theme — Live monitoring</th>
    <th align="center" width="33%">Range measurement &amp; stats</th>
    <th align="center" width="33%">Light theme — Material 3 Expressive</th>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/01_live_dark.png" width="240" alt="Dark theme live monitoring" /></td>
    <td align="center"><img src="docs/screenshots/02_measurement_dark.png" width="240" alt="Range measurement" /></td>
    <td align="center"><img src="docs/screenshots/03_live_light.png" width="240" alt="Light theme live monitoring" /></td>
  </tr>
  <tr>
    <td align="center">Live VBUS, IBUS, Power, D+/D− and Temperature monitoring</td>
    <td align="center">Drag to select a time range for energy (mWh/mAh), mean/peak V/I/P and temperature</td>
    <td align="center">Adaptive Light &amp; Dark themes with Material You Dynamic Color</td>
  </tr>
</table>

---

## Features

- **Live scrolling charts** — Voltage/Current (dual axis) + Power (area fill) with identical plot width across both charts, compact symmetric side margins, and edge-aligned X-axis labels
- **Automatic BT reconnection** while preserving the active session
- **Toggleable chart series** — tap any legend pill (`VBUS`, `D+`, `D−`, `IBUS`, `Power`) to hide/show its curve and rescale axes dynamically
- **Fast-charge trigger** — ⚡ Trigger dialog supports **QC 2.0** (`5V/9V/12V/20V`), **QC 3.0** (`3.0V–20.0V` slider + direct input snapped to 200 mV steps), **FCP** (`5V/9V/12V`), and **AFC** (`5V/9V/12V`)
- **USB OTG HID transport** — full 4-sample packet decoding (100 Hz) with `CRC-8` validation, serialized OUT writes, and OTG attach filter
- **Range measurement** — drag on any chart to select a time window; shows energy (μWh/mWh/Wh), exact charge (`mAh` via trapezoidal current integration), mean & peak V/I/P, and min/max temperature
- **Energy marker** — reset the on-screen Wh accumulator mid-session while keeping full cumulative energy and charge in exports
- **Zoom & pan** — pinch to zoom in/out, pan mode to scroll horizontally across both charts; min-max bucket downsampling and binary-search slicing keep long sessions responsive
- **Streaming export** — CSV (`.csv`) and Excel (`.xlsx`) with `Data` & `Summary` sheets including `Total Charge (mAh)`, mean/peak V/I/P, and min/max temperature

---

## Hardware

| Property | Value |
|----------|-------|
| Device | FNIRSI FNB58 |
| USB VID:PID | `2E3C:5558` |
| USB interface | HID (interface #3) via Android USB Host |
| BLE services | `ffe0` (notify), `ffe5` (write) |
| BLE notify char | `ffe4` (in service `ffe0`) |
| BLE write char | `ffe9` (in service `ffe5`) |

---

## Requirements

- Android 6.0+ (`minSdk 23`, `targetSdk 36`, `compileSdk 37`)
- JDK 17+ and Android SDK (to build from source)
- Bluetooth LE permissions (granted at runtime) or USB OTG cable for wired mode

---

## Building from Source

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build minified release APK (~1.2 MB)
./gradlew assembleRelease
```

## Usage

**BLE mode (default):** tap **BLE** to scan and pick your FNB58 (only FNB58 devices are listed; the MAC address is remembered automatically for future launches), then tap **Start**. If the FNB58 briefly disconnects (for example, while swapping a connected USB device), the app automatically reconnects and continues the current session until you tap **Stop**.  
**USB OTG mode:** switch to **USB**, connect the FNB58 via an OTG adapter, grant USB permission when prompted, and tap **Start**.

### Legend Filtering
Tap any pill in a chart's legend (`VBUS`, `D+`, `D−`, `IBUS`, `Power`) to hide or show that curve. Axes automatically rescale to the remaining visible series — useful for hiding a 20 V `VBUS` trace to inspect `D+`/`D−` signals clearly.

### Measurement
Select **Measure** and drag on any chart to select a time range.  
A stats card slides up at the bottom showing energy, charge (`mAh`), mean/peak voltage, current, power, and temperature.  
Double-tap the chart or press **Clear** to dismiss.

---

## Project Structure

```
OpenFNB58-Android/
├── LICENSE
├── README.md
├── keystore.properties.example
├── build.gradle.kts
├── settings.gradle.kts
└── app/
    ├── build.gradle.kts
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── java/io/github/nich98/openfnb58/
        │   │   ├── MainActivity.kt               Activity, permissions & SAF export
        │   │   ├── backend/Fnb58ViewModel.kt     State, energy/charge integration & binary-search stats
        │   │   ├── export/SessionExporter.kt     Streaming CSV & OOXML .xlsx writer
        │   │   ├── model/DataRecord.kt           Sample, stats & transport models
        │   │   ├── protocol/Fnb58Protocol.kt     USB/BLE decoders, CRC-8 & trigger builders
        │   │   ├── transport/
        │   │   │   ├── BaseTransport.kt          Transport interface & timestamped events
        │   │   │   ├── BleTransport.kt           BLE GATT worker, auto-reconnect & FNB58 scanner
        │   │   │   └── UsbTransport.kt           USB Host HID worker (100 Hz, 4 samples/packet)
        │   │   └── ui/
        │   │       ├── MainScreen.kt             Portrait & landscape Material 3 UI
        │   │       ├── components/
        │   │       │   ├── AppIcons.kt           Lightweight vector icon set
        │   │       │   ├── Dialogs.kt            BLE scan, trigger & export dialogs
        │   │       │   └── LiveChart.kt          Canvas dual-axis chart with downsampling & toggleable legend
        │   │       └── theme/Theme.kt            Material 3 Expressive & Dynamic Color
        │   └── res/                              Adaptive icon, USB filter & strings
        └── test/java/io/github/nich98/openfnb58/
            └── Fnb58ProtocolTest.kt              Unit tests
```

---

## Acknowledgements

- Original desktop application and protocol work by **Libor Tomsik, OK1CHP** ([yeckel/OpenFNB58](https://github.com/yeckel/OpenFNB58)).
- Protocol reverse-engineered with help from [baryluk/fnirsi-usb-power-data-logger](https://github.com/baryluk/fnirsi-usb-power-data-logger) and [Boondock-Echo/Article-Files](https://github.com/Boondock-Echo/Article-Files/tree/main/FNIRSI-FNB58).

## License

[GNU General Public License v3.0](LICENSE) — see `LICENSE` for full terms.

- Original OpenFNB58: Copyright © 2024–2026 Libor Tomsik, OK1CHP
- Android port of OpenFNB58: Copyright © 2026 Nich98