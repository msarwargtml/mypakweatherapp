# Pak Weather: native Android weather app for Pakistan (Swabi · Topi · Amazai focus)

Kotlin + Jetpack Compose, Room, Retrofit, WorkManager. Min Android 13 (API 33), target Android 15 (API 35); runs on Android 14/15/16.

## Honest build status

| Item | Status |
|---|---|
| Source project (Gradle, manifest, resources, 30 Kotlin files) | Complete |
| Weather logic (JSON parsing, rain analysis, alerts, moon, units, climate) | **Compiled with Kotlin 2.0.21 and run against Open-Meteo-shaped fixtures: 40/40 checks pass** (`verification/LogicTest.kt`) |
| Android layer (Compose UI, Room, WorkManager, widget, map) | Written but **not compiled**: the authoring sandbox had no Android SDK and blocked Google/Maven/Gradle hosts. Static checks passed (XML valid, R references, imports, manifest classes). A small compile fix may still be needed on first build |
| APK | **Not built here.** Build it with one of the options below (the CI workflow does it for you) |
| Live API calls, device install, Android 13–16 install test | **Not tested** (sandbox could not reach Open-Meteo or run an emulator) |

## Get the APK (pick one)

**A. GitHub Actions (no Android Studio needed)**
1. Create a private GitHub repo, upload this folder (or `git push`).
2. Open the *Actions* tab → *Build APK* → run. When green, download the `PakWeather-apk` artifact (contains `app-debug.apk` and `app-release.apk`; both are signed with the debug key and install directly).
3. Optional: add a repo secret `OWM_API_KEY` for the extra map layers.

**B. Android Studio (Ladybug or newer)**
Open this folder → let Gradle sync → *Build ▸ Build APK(s)*. APK: `app/build/outputs/apk/debug/app-debug.apk`.

**C. Command line** (JDK 17 + Android SDK with platform 35): `./gradlew :app:assembleDebug`

If the first build reports a compile error, paste it to me and I will fix it.

## Install on the phone
Copy the APK to the phone, open it, allow "Install unknown apps" for your file manager/browser when asked. Or: `adb install app-debug.apk`. Allow the notification permission on first start (Android 13+). Location permission is only requested if you tap *Use my location*.

## Optional map key
Radar and satellite (RainViewer) need no key. Clouds / temperature / wind / precipitation layers use OpenWeatherMap tiles: put `OWM_API_KEY=your_key` in `local.properties` (git-ignored; see `local.properties.example`) or the CI secret. The key is baked into BuildConfig at build time, never in source.

## Data sources and what they really provide
- **Open-Meteo** forecast (best-match blend, up to 16 days, hourly + daily), air quality (CAMS: US AQI, PM2.5, PM10, dust), geocoding, ERA5 archive (history and climate normals).
- **Rain uncertainty**: ECMWF IFS, NOAA GFS and DWD ICON are queried separately and their 24 h totals compared.
- **RainViewer**: radar and infrared satellite frames.
- **Not available, so not faked**: PMD warnings (no public API); thunderstorm *probability* (the app shows model thunder flags and CAPE instead); hail (only flagged inside model thunderstorm codes 96/99); river/flash-flood gauge warnings (rainfall-based risk only); minute-level rain onset (hourly resolution); a true monthly weather outlook (shown as climatology vs. the next 14 days); forecast issue time (API does not publish it; app shows fetch time and age).
- Moonrise, moonset and phase are **calculated on the device** (a few minutes' accuracy).
- Alerts (heat, cold, fog, dust, flood, western disturbance, etc.) are **derived from model data on the phone** and labelled as such. They are not official warnings.
- Swabi, Topi and Amazai are separate places with their own coordinates (Wikipedia/GeoNames village centres; Amazai is approximate). Forecast grids are several km wide, so places a few km apart (Topi/Amazai) can look nearly identical; elevation downscaling still differs per point.

## Notifications
WorkManager periodic job (default hourly, 30 min–6 h), network-required, no always-on service. Per-location bell toggle, rain-probability threshold, hot/cold limits, quiet hours (extreme alerts break through), time window, de-duplication so one alert is sent once. A failed manual refresh queues a one-off job that runs when the internet returns. Android may defer background work under battery saver/Doze.

## Offline
Every download is cached in Room (forecast, air quality, model rain, climate). Offline the app shows the last forecast with an OFFLINE/OUTDATED banner (outdated after 3 h). Map tiles and radar frames need internet.

## Layout
`app/src/main/java/com/gadoon/pakweather/` — `data/` (API, Room, settings, repository), `domain/` (parsing, analysis, moon, units), `work/` (WorkManager, notifications), `widget/`, `ui/` (5 screens + charts).
