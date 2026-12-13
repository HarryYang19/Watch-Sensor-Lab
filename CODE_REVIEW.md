# Build and code-review notes

## Included checks

- Parsed `AndroidManifest.xml` as XML.
- Parsed `.github/workflows/build-apk.yml` as YAML.
- Compiled `SensorMath.kt` with Kotlin/JVM and executed a small assertion runner.
- Compiled both optional Samsung reflection bridges (BioActive and the continuous / one-shot temperature bridge) against minimal Android `Context` / `Handler` stubs to catch Kotlin syntax and type errors in those bridge files.
- Compiled `SensorSnapshot.kt` together with `SensorMath.kt`; ran 12 standalone math assertions covering pressure altitude, vector magnitude, GPS conversion, pace edge cases, cardinal direction and RMSSD. Checked Kotlin source files for balanced delimiters and reviewed callbacks, lifecycle cleanup, runtime sensor discovery and on-demand tracker timeouts.
- Unit tests are included under `app/src/test`; GitHub Actions runs `testDebugUnitTest`, `lintDebug`, and `assembleDebug` on push / pull request / manual dispatch.

## Local validation boundary

This container does not contain the Android SDK (`android.jar`) or a Gradle installation, and it cannot download Android build dependencies. Consequently, a full Android Gradle build, Android Lint, Compose compiler run, and APK installation test were **not** run locally. The workflow is configured to perform these checks in GitHub Actions; download the `WatchSensorLab-debug` artifact after a successful run.

## Runtime items requiring a real watch

- Sensor availability, rates, compass orientation, GPS acquisition and step-counter behaviour need validation on the physical watch. The app enumerates actual `SensorManager` entries and does not synthesize missing sensor data.
- Samsung Health Sensor SDK needs the official AAR, Health Sensor Service, watch-side developer mode for development, and permitted package/signature access. The AAR is intentionally not distributed in this source archive. Public SDK availability does not bypass Samsung's partner policy.
- The UI is Wear-oriented and One UI Watch-inspired, but this is a first-source delivery rather than a claim of Samsung certification or verified rendering on every watch face size.
