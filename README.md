# AquaVolt Monitor (Android)

Android Studio starter project for the AquaVolt desalination monitor. It includes:
- BLE scan/connect for an ESP32 named `AquaVolt-ESP32`.
- Notification parsing from a JSON characteristic.
- Demo mode with clearly labelled simulated readings.
- Dashboard for battery, solar voltage, input/output TDS, reduction and power.

## BLE protocol expected from ESP32

Service UUID: `a0a00001-1234-5678-1234-56789abcdef0`
Characteristic UUID: `a0a00002-1234-5678-1234-56789abcdef0`
Device name: `AquaVolt-ESP32`

Send JSON notifications such as:
```json
{"battery_percent":82,"solar_voltage":4.9,"tds_in":1800,"tds_out":720,"tds_reduction":60.0,"power_mw":920}
```

The app's BLE UUIDs are custom UUIDs for this project. The ESP32 firmware must use exactly the same values and send the JSON keys shown above. Demo readings are fictional and must not be presented as experimental results.

## Build APK

1. Open this folder in Android Studio (Giraffe or newer).
2. Let Gradle sync and install the Android SDK Platform 35 if prompted.
3. Connect an Android phone/tablet and choose **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
4. Android Studio will show the generated APK location, usually `app/build/outputs/apk/debug/app-debug.apk`.

This source project has not been compiled or device-tested in this environment. It is a starter implementation, not a verified APK.

## Safety / scientific notes
- Demo values are simulated.
- TDS readings from the real sensors require calibration and temperature compensation.
- A lower TDS value does not prove drinking-water safety.
- Keep the electrodialysis power circuit electrically separate from ESP32 and phone electronics.
