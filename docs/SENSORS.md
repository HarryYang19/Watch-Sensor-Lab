# Sensor coverage and interpretation

## Galaxy Watch5 Pro hardware baseline

Samsung's published Watch5 Pro specifications list the following sensor groups:

- Samsung BioActive: optical heart-rate, electrical heart-signal and bioelectrical-impedance hardware.
- Temperature sensor.
- Accelerometer, barometer, gyroscope, geomagnetic sensor and ambient-light sensor.
- GNSS is provided through the watch's GPS / GLONASS / BeiDou / Galileo positioning hardware.

The actual Android-visible inventory can vary with firmware, regional software and the active sensor HAL. The **Sensors** page therefore reads `SensorManager.getSensorList(TYPE_ALL)` at runtime rather than assuming every listed sensor is publicly exposed.

## Implemented pages

| Page | Source | Useful output |
|---|---|---|
| Home | Runtime sensor state | At-a-glance field, pressure, altitude, light, acceleration and GPS speed |
| Compass | Geomagnetic field + rotation vector / gravity | Tilt-compensated magnetic heading, vector axes, field magnitude and field-strength trend |
| Pressure | Barometer | Pressure waveform, pressure-derived altitude and short-term climb / descent rate |
| Motion | Accelerometer, linear acceleration, gravity, gyroscope, step counter / detector | Three-axis values, total g, linear acceleration, angular speed, step count and cadence |
| Light | Ambient-light sensor | Lux, lighting category and changing-light waveform |
| GPS | GNSS `LocationManager` provider | Speed, pace, bearing, coordinates, accuracy, altitude, trip distance and speed waveform |
| Thermal & body | Android public sensor where exposed; optional Samsung Health Sensor SDK | Contact / object temperature, watch ambient temperature, heart rate, IBI, short-window RMSSD, SpO₂, raw PPG / ECG and BIA body composition |
| Sensors | Android `SensorManager` + Samsung tracker capability query | Sensor name, vendor, type, range, resolution, power and supported SDK tracker types |

## Important interpretation notes

- **Temperature:** the Watch5 series temperature feature is not guaranteed to appear as Android `TYPE_AMBIENT_TEMPERATURE`. Samsung's Health Sensor SDK exposes `OBJECT_TEMPERATURE` (the contacted object / skin surface) and `AMBIENT_TEMPERATURE` (the air around the watch). The app supports continuous `SKIN_TEMPERATURE_CONTINUOUS` tracking for a skin-surface trend and one-shot `SKIN_TEMPERATURE_ON_DEMAND` measurement for an object touching the rear sensor. This is not a long-range infrared thermometer or core-body temperature. Watch5 requires watch software based on Android 13 / API 33 or later for skin-temperature tracking.
- **Samsung health access:** the official AAR is proprietary and is not included in this repository. Samsung supports the SDK on Watch4 series and later, but SDK measurement is restricted by partner package/signature policy; developer mode on the watch is for development / debugging only. See `docs/SAMSUNG_HEALTH_SENSOR_SDK.md`.
- **Heart-rate intervals:** the continuous heart-rate tracker can return IBI (inter-beat interval) values. The app plots accepted 300–2000 ms values and calculates a short-window RMSSD from the recent intervals. This is a derived exploratory figure, not a clinical HRV measurement or diagnosis.
- **PPG / ECG:** PPG Green is an optical ADC signal (continuous mode is documented at 25 Hz); ECG is a raw electrical signal sampled at 500 Hz. These traces are raw sensor outputs and are not interpreted for arrhythmia or other conditions. The public Health Sensor SDK tracker list does not expose a blood-pressure tracker; the app deliberately does not estimate blood pressure from PPG.
- **BIA:** Samsung's body-composition tracker can return percentage body fat, skeletal muscle mass, total body water and basal metabolic rate. It requires a height / weight / age / sex profile. These outputs are estimates for wellness use and should not be treated as clinical measurements.
- **Altitude:** barometric altitude is calculated from station pressure against a fixed 1013.25 hPa reference using a standard-atmosphere approximation. Weather / local pressure changes shift the absolute result. Treat the trend as more useful than the absolute estimate. GNSS altitude is displayed separately.
- **Speed:** there is no standalone wheel-speed sensor on the Watch5 Pro. Speed comes from GNSS `Location.speed` where present, or from consecutive valid GNSS fixes. It is not inferred from arm swings. Step cadence is a separate step-detector calculation.
- **Magnetic field:** the displayed total field is the Euclidean magnitude of X/Y/Z in microtesla. Nearby magnets, speakers, steel, charging accessories and electronic equipment can distort readings. The broad range message is a prompt to investigate, not a calibrated metal detector.
- **Graphs:** each chart plots real samples from the named data stream. A chart stays empty until the corresponding sensor produces readings; no synthetic demo samples are inserted.
- **Battery:** motion and environmental sensors are registered while the app is in the foreground. GPS trips pause when the app moves to the background; this first version does not keep a location foreground service running.

## Devices beyond Watch5 Pro

The inventory page exposes additional Android sensors when available on another Wear OS watch. Current pages can make use of optional ambient temperature, humidity, proximity, step and heart-rate sensor types if the watch exposes them. The Samsung SDK tracker list is also queried dynamically; newer models may report additional types such as EDA or MF-BIA. Those extra trackers are shown as supported capabilities when present, but their specialized measurement workflows are not implemented in this version. The app does not assume those newer trackers exist on Watch5 Pro.
