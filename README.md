# Sensor Lab 1.2.2 · Galaxy Watch sensor toolkit

A standalone Kotlin + Jetpack Compose for Wear OS app for Galaxy Watch5 Pro and other Wear OS watches. It uses the Android sensors and location APIs actually exposed to third-party applications; unavailable hardware is reported instead of being simulated.

## Included tools

| Screen | Inputs | Practical readouts |
|---|---|---|
| **Compass** | Rotation vector, or accelerometer + magnetometer fallback | Heading, cardinal direction, pitch, roll, calibration accuracy |
| **Magnetic Field** | Magnetometer | Total field strength (µT), X/Y/Z traces, magnitude trace, magnetic-anomaly finder with haptic feedback |
| **Alti-Barometer** | Pressure sensor | Barometric altitude, relative altitude since opening, 30-minute pressure history, ten-minute pressure tendency, adjustable sea-level reference |
| **Temperature** | Android ambient temperature and off-body detection, when exposed | Celsius/Fahrenheit, wear-state indicator, temperature trace. Samsung skin/contact temperature is an optional Health Sensor SDK extension (see below). |
| **Motion Lab** | Accelerometer, gyroscope, gravity, step counter/detector | G-force, rolling peak, pitch/roll, rotation rate, shake and low-g event indicators, session steps and cadence |
| **Heart Rate** | Heart-rate sensor | BPM, rolling average, signal status and BPM trace (permission required) |
| **Light Meter** | Ambient light sensor | Lux, lighting-scene estimate, log-scale trace, approximate EV100 and shutter suggestions |
| **GPS Speed** | Platform GNSS / LocationManager | Speed, max/average speed, distance, pace, altitude, accuracy, satellites used/in view, speed trace and trip reset |
| **Sensor Inventory** | `SensorManager.getSensorList(TYPE_ALL)` | All sensor entries exposed to apps, vendor, type, ID, power, resolution, range and generic live values / waveform |

The inventory opens the exact selected sensor by Android sensor ID, including when the watch exposes multiple sensors of the same type. It is also the extension point for other watch models: their publicly exposed sensors appear automatically without requiring a dedicated screen.

## Changes in 1.2.2

- **Larger, clearer UI:** increased small text, section headings, tool labels and secondary readings; improved vertical spacing and made chart areas taller. The compass cardinal letters now scale in dp rather than raw pixels.
- **Smoother sensor pipeline:** raw callbacks run on one shared background `HandlerThread`. The app retains bounded histories and sends compact chart snapshots to Compose at no more than four updates per second by default. The 30-minute barometer buffer is also time-bounded, even if a device reports pressure less frequently than requested.
- **Better motion-event capture:** acceleration peak/minimum magnitudes are calculated from raw events between UI updates, so short shake / low-g events are less likely to be hidden by UI throttling. Step cadence accounts for multiple events in one update and decays when walking stops.
- **Lower avoidable work:** chart rendering uses bounded finite-valued samples; heart-rate rolling average is memoized against its sample window; no screen repeatedly polls `SensorManager` for a full sensor list.
- **Correct sensor selection:** the inventory now opens the selected sensor instance by its ID rather than always opening the default sensor of that type.
- **Foreground screen-on:** the watch is kept in the interactive display state while the app Activity is resumed. The view-level keep-screen-on flag is cleared when the app is paused; no permanent background wake lock is acquired. This increases battery use while the app is open.
- **Lifecycle-aware tracking:** sensor streams and GPS tracking stop on `ON_PAUSE` and restart on `ON_RESUME`, so a destination left on the navigation back stack does not keep polling hardware. GPS and GNSS callbacks run on a dedicated worker thread that is released when tracking pauses.

## Important hardware/API limitations

- **Samsung skin/contact temperature:** Galaxy Watch5 series and later support skin temperature through Samsung Health Sensor SDK (after the required Health Sensor Service / watch software update). This is separate from Android `SensorManager`; this source package does not bundle Samsung's licensed proprietary AAR, so that SDK-only channel is not active in this build. The SDK reports wrist skin temperature and temperature of an object contacted with the watch sensor, plus ambient temperature around the watch. This is not core body temperature and is not a non-contact remote thermometer. The standard `TYPE_AMBIENT_TEMPERATURE` channel remains available only on watches that expose it directly.
- **Metal finder:** the magnetometer detects changes in the local magnetic field. It cannot identify metal composition, and non-ferrous objects may not produce a detectable anomaly.
- **Barometric altitude:** altitude is calculated from pressure and a sea-level reference. Weather changes cause drift; calibrate against a known elevation or local pressure reference. The trend is recorded only while this screen is open.
- **GPS:** satellite speed and distance are most useful outdoors with a reasonably clear view of the sky. Location permission is requested on the GPS screen.
- **Heart rate:** Samsung or other manufacturers may restrict continuous optical readings. The app reports when a sensor registers but does not provide data rather than fabricating a value.
- **Sensor inventory:** Android only lists sensors made visible through `SensorManager`. Samsung Health Sensor SDK trackers (such as skin temperature, ECG, BIA, PPG and SpO2) are a separate API family and do not necessarily appear in this list.
- **Screen-on behavior:** the app prevents the normal display timeout while it is foregrounded. System power policy, manual power-button actions, thermal limits and manufacturer-specific display rules may still take precedence. Keeping a watch screen awake continuously consumes noticeably more battery.

## Optional Samsung Health Sensor SDK integration

Samsung publishes a separate `samsung-health-sensor-api.aar` for Galaxy Watch4 and later. It is proprietary and distributed under Samsung's SDK license, so it is intentionally not copied into this repository. To enable the Watch5 Pro skin/contact-temperature tracker (and other Samsung-only health tracker types), obtain the AAR from Samsung Developer after accepting its license, add it under `app/libs/`, then implement the SDK tracker against the official capability and permission APIs. The watch must have a compatible Health Sensor Service; Samsung's local developer mode is intended for testing only, while general distribution requires Samsung's partner approval. The normal source build and GitHub Actions workflow do not depend on this optional AAR.

Samsung documents Watch5-series skin-temperature support on updated Watch5 software (Android 13 / API 33 or later). Its on-demand tracker is limited to foreground use and no more than 30 seconds; Samsung also provides a continuous skin-temperature tracker. Do not label these measurements as core body temperature.

## Build with GitHub Actions

The repository includes `.github/workflows/build.yml`. Push to `main` / `master`, open a pull request, or run **Actions → Build SensorLab APKs → Run workflow**. The workflow uses JDK 17 and the checked-in Gradle wrapper to build debug and release APKs, then uploads both as the `SensorLab-1.2.2-APKs` workflow artifact.

The release build is currently signed with the Android debug signing key for convenient personal installation. Replace this with your own keystore before public distribution.

## Local build

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
./gradlew :app:lintDebug
```

APK output paths:

```text
app/build/outputs/apk/debug/app-debug.apk
app/build/outputs/apk/release/app-release.apk
```

## Permissions

| Permission | Used for |
|---|---|
| `BODY_SENSORS` | Heart-rate readings |
| `ACTIVITY_RECOGNITION` | Hardware step counter / detector |
| `ACCESS_FINE_LOCATION` | GPS speed, distance and GNSS status |
| `VIBRATE` | Magnetic anomaly alert |

Sensor traces and location statistics are processed locally. The app has no network permission and does not upload sensor or location data.
