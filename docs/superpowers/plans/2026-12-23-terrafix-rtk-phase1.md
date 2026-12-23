# TerraFix RTK Phase 1 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build the complete Phase 1 field-ready, license-free Android GNSS RTK survey application (**TerraFix RTK**, `id.terrafix.rtk`) supporting CHC/CHCNAV (i50+) and SOUTH receivers across NTRIP/CORS, Phone Wi-Fi Hotspot/WebUI, and Base/Rover UHF modes, culminating in an installable, verified `.apk`.

**Architecture:** Single-module Android Native Kotlin + Jetpack Compose project structured into six clean packages (`core.geodesy`, `core.cogo`, `core.gnss`, `core.io`, `data.local`, `ui`) wired by lightweight manual DI (`AppContainer`). Geodesy, COGO, NMEA/RTCM3 demuxing, driver codecs, voice debounce logic, and file I/O are pure JVM-testable Kotlin; Android runtime layers manage Room SQLite offline storage, DataStore preferences, `GnssForegroundService` (`BluetoothSpp`, `BleUart`, `TcpSocket`, `InternalGps`, `SimulatedRtk`), `VoicePromptEngine`, and Material 3 Compose screens.

**Tech Stack:** Kotlin `2.0.20`, AGP `8.7.0`, Gradle Wrapper `8.9`, KSP `2.0.20-1.0.25`, Jetpack Compose BOM `2024.09.03` (Material 3 `1.3.0`), `activity-compose 1.9.2`, Room `2.6.1`, DataStore Preferences `1.1.7`, Kotlinx Coroutines `1.9.0`, JUnit `4.13.2`, JDK 17, Android SDK `compileSdk = 35` / `targetSdk = 35` / `minSdk = 26`.

**Spec:** `docs/superpowers/specs/2026-12-23-terrafix-rtk-design.md`

## Global Constraints

- App name: `TerraFix RTK`; Package ID: `id.terrafix.rtk`; Project root: `F:\BUILD APP\terrafix-rtk` (external drive F:, keeping Drive C clean; Gradle cache on `E:\dev\gradle-home`).
- Min SDK `26` (Android 8.0), Compile/Target SDK `35` (Android 15), JDK `17` (`C:\Program Files\Microsoft\jdk-17.0.21.103-hotspot`), Android SDK `C:\Users\wahyu\AppData\Local\Android\Sdk`.
- Zero license checks, zero login walls, zero Google Maps API keys, 100% offline-capable core survey/stakeout/COGO/UHF/I-O workflows.
- All geodesy and COGO math uses `Double` precision verified to `< 0.001 m` (`1 mm`) in JVM unit tests.
- Strict 6-step geodetic pipeline: (1) Antenna Reduction (skipped when `receiverReducedHeight == true`) → (2) Base/CORS ECEF Shift → (3) Optional 3/7-param Bursa-Wolf Helmert Datum → (4) Karney/Krüger Transverse Mercator (`UTM` / `Indonesia TM-3° DGN95` / Custom TM) → (5) Mutually exclusive Horizontal Calibration (`4-param Site Calibration` OR `Single Point Localization`) → (6) Vertical Adjustment (`EllipH - N_geoid + ΔH_local_cal`).
- Every measured GNSS point (`isMeasuredGnss == true`) stores immutable raw WGS84 `(rawLat, rawLon, rawEllipH)` + antenna/session metadata and dynamically recomputes `(north, east, elev)` on CRS/calibration/shift changes; keyed-in/design grid points (`isMeasuredGnss == false`) never mutate on recalibration.
- Default vertical-pole RTK Fixed mode (`receiverReducedHeight = false`, Fix-only gate ON by default); preloaded APC catalog for CHCNAV `i50/i73/i73+/i83/i89/i90/i93` and SOUTH `G1/G1 Plus/G3/G6/G7/Inno7/S82/S86`.
- Original **"Field Precision"** Material 3 visual identity: Primary Teal `#0F766E`, Slate Navy `#1E293B`, Amber `#D97706`, Emerald FIXED `#16A34A`, Float Amber `#F59E0B`, Single/Offline Crimson `#DC2626`, Daylight `#F8FAFC` + Dark + Outdoor High-Contrast modes; Bilingual **Bahasa Indonesia** (default) and **English**.
- Android 12–15 runtime permissions (`BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `POST_NOTIFICATIONS`, `CAMERA`) and `GnssForegroundService` (`foregroundServiceType="connectedDevice|location"`).

## Review Focus

1. **IMU Double-Height-Reduction Guard:** A measured point with `receiverReducedHeight = true` must NOT subtract `poleHeight + apcOffset` again, while `receiverReducedHeight = false` in Slant mode must compute `sqrt(slant^2 - radius^2) + apcOffset` (pinned in Task 2 `GeodesyEngineTest`).
2. **Fragmented Bluetooth Streams & Interleaved RTCM3/NMEA:** Socket chunks split mid-sentence, corrupted NMEA checksums, mixed talker IDs (`$GNGGA`/`$GPGGA`/`$BDGGA`), and interleaved binary RTCM3 `0xD3` frames must demultiplex cleanly without dropping frames or crashing (pinned in Task 5 `NmeaAndRtcmTest`).
3. **RTK Flicker Voice Debounce & Base ARP Jump Alert:** Rapid `FLOAT ↔ FIXED` oscillation within `2000 ms` must not spam TTS announcements, while an RTCM3 1005/1006 Base ID change or Base ARP move `> 0.05 m` must immediately raise a Base-change alert (pinned in Task 6 `VoiceAndBaseGuardTest`).
4. **Southern Hemisphere & Indonesian TM-3° Zone Boundaries:** Jakarta (`-6.2° S, 106.8° E`, TM-3° Zone `48.2` & UTM `48S`) and Equator-crossing UTM zones must round-trip `< 0.001 m` with exact false northings (`1,500,000 m` for TM-3°, `10,000,000 m` for UTM South) (pinned in Task 2 `GeodesyEngineTest`).
5. **Regional Semicolon/BOM CSV & Corrupt ZIP Restore Atomicity:** Semicolon-delimited Excel CSVs with UTF-8 BOM and blank lines must parse accurately, and restoring a corrupt/incomplete ZIP archive must abort without altering existing project data (pinned in Task 7 `IoAndBackupTest`).

---

## File Structure Overview

```text
terrafix-rtk/
├── build.gradle.kts, settings.gradle.kts, gradle.properties, gradlew.bat, gradle/wrapper/
└── app/
    ├── build.gradle.kts
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── res/ (ic_launcher vector, strings.xml, file_paths.xml)
        │   └── java/id/terrafix/rtk/
        │       ├── TerraFixApp.kt, AppContainer.kt, MainActivity.kt
        │       ├── core/geodesy/ (Ellipsoid, CoordinateSystem, TransverseMercator, DatumTransform, CalibrationSolver, GeoidGrid, GeodesyEngine)
        │       ├── core/cogo/    (AngleUtils, InverseCalculator, AreaCalculator, StakeoutGeometry)
        │       ├── core/gnss/    (GnssModels, StreamDemuxer, NmeaParser, Rtcm3Snooper, ReceiverDriver, SouthSicDriver, ChcNavDriver, NtripClient, VoiceEventFilter, VoicePromptEngine, BaseChangeMonitor, GnssTransport, Transports, MockLocationBridge, GnssForegroundService)
        │       ├── core/io/      (CsvCodec, DxfCodec, KmlGeoJsonCodec, BackupManager)
        │       ├── data/local/   (Entities, Daos, TerraFixDatabase, SeedData, SettingsRepository, ProjectRepository)
        │       └── ui/
        │           ├── theme/    (Color, Type, Theme, Strings)
        │           ├── shell/    (Navigation, MainShellScreen, LiveRtkBar, DrawerContent, SettingsScreens)
        │           ├── config/   (ConnectScreen, OneClickFixedScreen, GnssRoverScreen, GnssBaseScreen, GnssStaticScreen, InstrumentInfoScreen, DriversCatalogWebUiScreen, RawTerminalScreen, AdvancedConfigScreen)
        │           ├── project/  (ProjectsScreen, CoordinateSystemScreen, SinglePointLocScreen, PointsScreen, LinesArcsScreen, ImagesScreen, CodesLayersScreens, ImportExportScreens)
        │           └── survey/   (SurveyCanvas, MapSurveyScreen, PointSurveyScreen, AreaSurveyScreen, PointStakeoutScreen, LineArcStakeoutScreen, CalibrationShiftScreens, CoreToolsScreens)
        └── test/java/id/terrafix/rtk/
            ├── FoundationSmokeTest.kt
            ├── core/geodesy/GeodesyEngineTest.kt
            ├── core/cogo/CoreCogoTest.kt
            ├── data/local/ProjectRecomputeTest.kt
            ├── core/gnss/NmeaAndRtcmTest.kt, DriverAndNtripTest.kt, VoiceAndBaseGuardTest.kt
            └── core/io/IoAndBackupTest.kt
```

---

### Task 1: Project Scaffolding, Gradle Wrapper, Theme & Bilingual Foundation

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `local.properties`, `gradle/wrapper/gradle-wrapper.properties`, `gradle/wrapper/gradle-wrapper.jar`, `gradlew.bat`, `gradlew`
- Create: `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/xml/file_paths.xml`, `app/src/main/res/values/strings.xml`, `app/src/main/res/drawable/ic_launcher_foreground.xml`, `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`
- Create: `app/src/main/java/id/terrafix/rtk/ui/theme/Color.kt`, `Type.kt`, `Theme.kt`, `Strings.kt`
- Test: `app/src/test/java/id/terrafix/rtk/FoundationSmokeTest.kt`

**Interfaces:**
- Consumes: None (root module setup).
- Produces:
  - `enum class AppLanguage { ID, EN }`
  - `enum class ThemeStyle { MODERN_GRID, COMPACT_LIST, OUTDOOR_HIGH_CONTRAST }`
  - `enum class ThemeMode { SYSTEM, LIGHT, DARK }`
  - `object TerraFixColors` (constants: `PrimaryTeal = 0xFF0F766E`, `SlateNavy = 0xFF1E293B`, `AccentAmber = 0xFFD97706`, `FixGreen = 0xFF16A34A`, `FloatAmber = 0xFFF59E0B`, `SingleRed = 0xFFDC2626`, `SurfaceDaylight = 0xFFF8FAFC`)
  - `@Composable fun TerraFixTheme(themeMode: ThemeMode, highContrast: Boolean, content: @Composable () -> Unit)`
  - `object Strings { fun of(lang: AppLanguage): AppStrings }` where `AppStrings` holds all localized UI labels for all 4 tabs, top bar, drawer, and common buttons.

- [ ] **Step 1: Scaffold Gradle project, wrapper (`8.9`), `local.properties`, and `AndroidManifest.xml`**
  Configure root `build.gradle.kts` (`agp = 8.7.0`, `kotlin = 2.0.20`, `compose-plugin = 2.0.20`, `ksp = 2.0.20-1.0.25`), `app/build.gradle.kts` (`namespace = "id.terrafix.rtk"`, `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`, Compose BOM `2024.09.03`, `material-icons-extended`, `activity-compose:1.9.2`, Room `2.6.1` + KSP, DataStore `1.1.7`, Coroutines `1.9.0`, JUnit `4.13.2`), `local.properties` (`sdk.dir=C\:\\Users\\wahyu\\AppData\\Local\\Android\\Sdk`), and `AndroidManifest.xml` declaring BT Classic/BLE, Fine/Coarse Location, Internet/Wi-Fi state, Post Notifications, Camera, Foreground Service (`connectedDevice|location`), and FileProvider.
- [ ] **Step 2: Write the failing smoke test in `FoundationSmokeTest.kt`**

```kotlin
class FoundationSmokeTest {
    @Test fun defaultLanguageIsIndonesianAndSwitchesToEnglish() {
        assertEquals("Proyek", Strings.of(AppLanguage.ID).tabProject)
        assertEquals("Project", Strings.of(AppLanguage.EN).tabProject)
        assertEquals("Survei", Strings.of(AppLanguage.ID).tabSurvey)
        assertEquals("Konfigurasi", Strings.of(AppLanguage.ID).tabConfig)
        assertEquals("Alat Hitung", Strings.of(AppLanguage.ID).tabTools)
    }

    @Test fun brandPaletteMatchesFieldPrecisionSpec() {
        assertEquals(0xFF0F766EUL, TerraFixColors.PrimaryTeal.value shr 32)
        assertEquals(0xFF16A34AUL, TerraFixColors.FixGreen.value shr 32)
    }
}
```

- [ ] **Step 3: Run test to verify it fails**
  Run: `.\gradlew.bat testDebugUnitTest --tests id.terrafix.rtk.FoundationSmokeTest`
  Expected: FAIL with unresolved references (`Strings`, `TerraFixColors`).
- [ ] **Step 4: Implement `Color.kt`, `Type.kt`, `Theme.kt`, and `Strings.kt`**
  Implement exact `TerraFixColors`, Light/Dark/High-Contrast Material 3 color schemes, outdoor-readable typography scale, and full `AppStrings` dictionaries for `AppLanguage.ID` and `AppLanguage.EN`.
- [ ] **Step 5: Run test to verify it passes**
  Run: `.\gradlew.bat testDebugUnitTest --tests id.terrafix.rtk.FoundationSmokeTest`
  Expected: PASS (`2 tests passed`).
- [ ] **Step 6: Commit**
  Run: `git add . && git commit -m "chore: scaffold TerraFix RTK Android project, theme, and bilingual strings"`

---

### Task 2: Geodesy Core (`core.geodesy`) — Ellipsoids, Karney TM, UTM, Indonesia TM-3°, Helmert, Calibration, Shifts & Geoid

**Files:**
- Create: `app/src/main/java/id/terrafix/rtk/core/geodesy/Ellipsoid.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/geodesy/CoordinateSystem.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/geodesy/TransverseMercator.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/geodesy/DatumTransform.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/geodesy/CalibrationSolver.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/geodesy/GeoidGrid.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/geodesy/GeodesyEngine.kt`
- Test: `app/src/test/java/id/terrafix/rtk/core/geodesy/GeodesyEngineTest.kt`

**Interfaces:**
- Consumes: Pure Kotlin stdlib (`kotlin.math.*`).
- Produces:
  - `data class Ellipsoid(val name: String, val a: Double, val invF: Double)` with presets `WGS84`, `GRS80`, `BESSEL_1841`, `CLARKE_1866`
  - `data class GeodeticCoord(val latDeg: Double, val lonDeg: Double, val ellipHeight: Double)`
  - `data class EcefCoord(val x: Double, val y: Double, val z: Double)`
  - `data class GridCoord(val north: Double, val east: Double, val elev: Double)`
  - `enum class ProjectionType { UTM, TM3_INDONESIA, CUSTOM_TM, LOCAL_GRID }`
  - `data class HelmertParams(val dx: Double = 0.0, val dy: Double = 0.0, val dz: Double = 0.0, val rxArcSec: Double = 0.0, val ryArcSec: Double = 0.0, val rzArcSec: Double = 0.0, val scalePpm: Double = 0.0)`
  - `data class HorizontalCal(val originN: Double = 0.0, val originE: Double = 0.0, val shiftN: Double = 0.0, val shiftE: Double = 0.0, val rotationRad: Double = 0.0, val scale: Double = 1.0, val isSinglePoint: Boolean = false)`
  - `data class VerticalCal(val originN: Double = 0.0, val originE: Double = 0.0, val shiftH: Double = 0.0, val slopeN: Double = 0.0, val slopeE: Double = 0.0)`
  - `data class CoordinateSystemConfig(val id: String, val name: String, val ellipsoid: Ellipsoid, val projectionType: ProjectionType, val centralMeridianDeg: Double, val scaleFactor: Double, val falseEasting: Double, val falseNorthing: Double, val helmert: HelmertParams = HelmertParams(), val horizontalCal: HorizontalCal? = null, val verticalCal: VerticalCal? = null, val constantGeoidN: Double = 0.0, val geoidGridPath: String? = null)`
  - `object CrsPresets { fun utm(zone: Int, south: Boolean): CoordinateSystemConfig; fun tm3Indonesia(zoneCode: String): CoordinateSystemConfig; fun allIndonesianPresets(): List<CoordinateSystemConfig> }` (TM-3° covers `46.1`..`54.2`, `k0 = 0.9999`, `FE = 200000.0`, `FN = 1500000.0`, `CM = 94.5 + 3.0 * index`)
  - `enum class AntennaMeasureType { VERTICAL, SLANT }`
  - `data class AntennaReduction(val poleHeight: Double = 2.0, val measureType: AntennaMeasureType = AntennaMeasureType.VERTICAL, val apcOffset: Double = 0.0, val slantRadius: Double = 0.0, val receiverReducedHeight: Boolean = false)`
  - `data class CalibrationPair(val name: String, val rawWgs84: GeodeticCoord, val knownGrid: GridCoord, val useHorizontal: Boolean = true, val useVertical: Boolean = true)`
  - `data class CalibrationResult(val horizontalCal: HorizontalCal, val verticalCal: VerticalCal, val residuals: List<PointResidual>, val rmsH: Double, val rmsV: Double)`
  - `interface GeoidModel { fun undulation(latDeg: Double, lonDeg: Double): Double }` with `GtxGeoidGrid.parse(bytes: ByteArray)` and `EsriAsciiGeoidGrid.parse(text: String)`
  - `object GeodesyEngine`:
    - `fun wgs84ToGrid(raw: GeodeticCoord, crs: CoordinateSystemConfig, antenna: AntennaReduction = AntennaReduction(), baseOrCorsShiftEcef: EcefCoord = EcefCoord(0.0, 0.0, 0.0), geoid: GeoidModel? = null): GridCoord`
    - `fun gridToWgs84(grid: GridCoord, crs: CoordinateSystemConfig, geoid: GeoidModel? = null): GeodeticCoord`
    - `fun solveSinglePointLocalization(rawMeasured: GeodeticCoord, knownBm: GridCoord, crs: CoordinateSystemConfig, antenna: AntennaReduction = AntennaReduction(), geoid: GeoidModel? = null): Pair<HorizontalCal, VerticalCal>`
    - `fun solveSiteCalibration(pairs: List<CalibrationPair>, crs: CoordinateSystemConfig, geoid: GeoidModel? = null): CalibrationResult`

- [ ] **Step 1: Write failing tests in `GeodesyEngineTest.kt`**
  Cover:
  1. `jakartaTm3Zone48_2ForwardAndInverseRoundTripSubMillimeter`: Jakarta (`-6.200000`, `106.816667`, `50.0`) in `CrsPresets.tm3Indonesia("48.2")` (`CM = 106.5°`, `k0 = 0.9999`, `FE = 200000`, `FN = 1500000`) → `east ≈ 235048.x`, `north ≈ 814431.x`, round-trip `gridToWgs84` delta `< 1e-8 deg` (`< 1 mm`).
  2. `utmSouthernAndNorthernHemisphereFalseNorthings`: UTM `48S` Jakarta (`FN = 10_000_000`) and UTM `47N` Medan (`3.595196`, `98.672226`, `FN = 0`) round-trip `< 0.001 m` (Review Focus #4).
  3. `imuReceiverReducedHeightSkipsDoubleSubtractionAndSlantWorks`: With `poleHeight = 2.0`, `apcOffset = 0.085`, `receiverReducedHeight = true` leaves `elev == raw.ellipHeight`; with `receiverReducedHeight = false` Vertical subtracts `2.085`, Slant (`2.0`, `radius = 0.075`) subtracts `sqrt(2.0^2 - 0.075^2) + 0.085` (Review Focus #1).
  4. `helmert7ParamAndBaseEcefShiftAccuracy`: Non-zero 7-param Bursa-Wolf + ECEF Base Shift changes output accurately and round-trips.
  5. `siteCalibration4ParamAndInclinedPlaneZeroResidualsOnSyntheticData`: 4 control points rotated by `1.2°`, scaled `1.00015`, shifted `(+12.34, -8.76)`, tilted plane `Z` → solved `rmsH < 0.0005`, `rmsV < 0.0005`.
  6. `singlePointLocalizationReplacesHorizontalCalAndStacksOverGeoid`: Verify `HorizontalCal.isSinglePoint == true`, `elev == knownBm.elev` when combined with a non-zero `GeoidModel`.
  7. `gtxAndEsriAsciiGeoidBilinearInterpolation`: Synthetic 2×2 `.gtx` big-endian binary and 2×2 `.asc` text interpolate center undulation within `1e-6 m`.
- [ ] **Step 2: Run tests to verify they fail**
  Run: `.\gradlew.bat testDebugUnitTest --tests id.terrafix.rtk.core.geodesy.GeodesyEngineTest`
  Expected: FAIL (classes not implemented).
- [ ] **Step 3: Implement `Ellipsoid.kt`, `CoordinateSystem.kt`, `TransverseMercator.kt`, `DatumTransform.kt`, `CalibrationSolver.kt`, `GeoidGrid.kt`, `GeodesyEngine.kt`**
  Use 4th/6th-order Krüger/Karney series in `TransverseMercator` (exact `< 0.1 mm` across wide zones), closed-form 2D similarity least-squares + 3×3 normal equations plane fit in `CalibrationSolver`, and strict 6-step order in `GeodesyEngine`.
- [ ] **Step 4: Run tests to verify they pass**
  Run: `.\gradlew.bat testDebugUnitTest --tests id.terrafix.rtk.core.geodesy.GeodesyEngineTest`
  Expected: PASS (`7 tests passed`).
- [ ] **Step 5: Commit**
  Run: `git add app/src/main/java/id/terrafix/rtk/core/geodesy app/src/test/java/id/terrafix/rtk/core/geodesy && git commit -m "feat(geodesy): add Karney TM, UTM/TM-3 DGN95, Helmert, calibration, geoid, and IMU height guard"`

---

### Task 3: Phase 1 Core COGO & Stakeout Geometry (`core.cogo`)

**Files:**
- Create: `app/src/main/java/id/terrafix/rtk/core/cogo/AngleUtils.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/cogo/InverseCalculator.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/cogo/AreaCalculator.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/cogo/StakeoutGeometry.kt`
- Test: `app/src/test/java/id/terrafix/rtk/core/cogo/CoreCogoTest.kt`

**Interfaces:**
- Consumes: `GridCoord` from Task 2.
- Produces:
  - `data class DmsAngle(val degrees: Int, val minutes: Int, val seconds: Double, val negative: Boolean = false)`
  - `object AngleUtils`: `degToDms(deg: Double): DmsAngle`, `dmsToDeg(dms: DmsAngle): Double`, `degToRad(deg: Double): Double`, `radToDeg(rad: Double): Double`, `degToGon(deg: Double): Double`, `gonToDeg(gon: Double): Double`, `azimuthToQuadrantBearing(azDeg: Double): String`, `formatDms(deg: Double): String`, `normalizeAzimuth(deg: Double): Double`
  - `data class InverseResult(val azimuthDeg: Double, val horizontalDist: Double, val slopeDist: Double, val deltaN: Double, val deltaE: Double, val deltaZ: Double, val verticalAngleDeg: Double, val gradePercent: Double)`
  - `object InverseCalculator { fun compute(from: GridCoord, to: GridCoord): InverseResult }`
  - `data class AreaResult(val areaSqMeters: Double, val areaHectares: Double, val areaAres: Double, val perimeterMeters: Double, val centroid: GridCoord)`
  - `object AreaCalculator { fun computePolygon(vertices: List<GridCoord>): AreaResult }`
  - `data class PointStakeoutDelta(val deltaN: Double, val deltaE: Double, val cutFillZ: Double, val horizontalDist: Double, val azimuthToTargetDeg: Double, val forwardDist: Double, val rightDist: Double)`
  - `data class LineStakeoutDelta(val station: Double, val offsetRight: Double, val cutFillZ: Double, val footPoint: GridCoord, val isBeyondEnd: Boolean)`
  - `object StakeoutGeometry`:
    - `fun pointStakeout(current: GridCoord, target: GridCoord, headingDeg: Double? = null): PointStakeoutDelta`
    - `fun lineStakeout(current: GridCoord, start: GridCoord, end: GridCoord, startStation: Double = 0.0): LineStakeoutDelta`
    - `fun arcStakeout(current: GridCoord, start: GridCoord, mid: GridCoord, end: GridCoord, startStation: Double = 0.0): LineStakeoutDelta`

- [ ] **Step 1: Write failing tests in `CoreCogoTest.kt`**
  Test: DMS/Deg/Rad/Gon/Quadrant conversions (`135.5° → S 44°30'00.00" E`), Inverse on 3-4-5 triangle with ΔZ `+5.0` (`az = 36.869898°`, `hDist = 5.0`, `sDist = sqrt(50)`, `grade = 100%`), Area of 100m×50m rectangle (`5000 m²`, `0.5 Ha`, `50 Are`, `perimeter = 300 m`), Point Stakeout directional decomposition when facing East (`headingDeg = 90°`), and Line/Arc Stakeout station + signed Left/Right perpendicular offset (`< 0.001 m`).
- [ ] **Step 2: Run tests to verify they fail**
  Run: `.\gradlew.bat testDebugUnitTest --tests id.terrafix.rtk.core.cogo.CoreCogoTest`
  Expected: FAIL (classes missing).
- [ ] **Step 3: Implement `AngleUtils.kt`, `InverseCalculator.kt`, `AreaCalculator.kt`, `StakeoutGeometry.kt`**
  Use Shoelace formula for Area + centroid, vector projection for Line Stakeout, and 3-point circumcenter projection for Arc Stakeout.
- [ ] **Step 4: Run tests to verify they pass**
  Run: `.\gradlew.bat testDebugUnitTest --tests id.terrafix.rtk.core.cogo.CoreCogoTest`
  Expected: PASS.
- [ ] **Step 5: Commit**
  Run: `git add app/src/main/java/id/terrafix/rtk/core/cogo app/src/test/java/id/terrafix/rtk/core/cogo && git commit -m "feat(cogo): add angle, inverse, area, and point/line/arc stakeout geometry"`

---

### Task 4: Offline Room Database, Seed Catalogs, DataStore Settings & Dynamic Recompute Repository (`data.local`)

**Files:**
- Create: `app/src/main/java/id/terrafix/rtk/data/local/Entities.kt`
- Create: `app/src/main/java/id/terrafix/rtk/data/local/Daos.kt`
- Create: `app/src/main/java/id/terrafix/rtk/data/local/TerraFixDatabase.kt`
- Create: `app/src/main/java/id/terrafix/rtk/data/local/SeedData.kt`
- Create: `app/src/main/java/id/terrafix/rtk/data/local/SettingsRepository.kt`
- Create: `app/src/main/java/id/terrafix/rtk/data/local/ProjectRepository.kt`
- Test: `app/src/test/java/id/terrafix/rtk/data/local/ProjectRecomputeTest.kt`

**Interfaces:**
- Consumes: `CoordinateSystemConfig`, `GeodesyEngine`, `AntennaReduction`, `EcefCoord`, `HorizontalCal`, `VerticalCal` (Task 2); `AppLanguage`, `ThemeStyle`, `ThemeMode` (Task 1).
- Produces:
  - Entities: `ProjectEntity`, `SurveyPointEntity` (includes `isMeasuredGnss: Boolean`, `rawLat/rawLon/rawEllipH`, `north/east/elev`, `poleHeight`, `measureType`, `apcOffset`, `receiverReducedHeight`, `fixQuality`, `hrms`, `vrms`, `pdop`, `satCount`, `diffAge`, `baseSessionId`, `pointType` [`SURVEY`, `CONTROL`, `STAKE`, `INPUT`, `BASE`], `code`, `layerName`, `timestamp`), `LineArcEntity`, `FeatureCodeEntity`, `LayerEntity`, `PointImageEntity`, `TrackLogEntity`, `BaseSessionEntity`, `NtripProfileEntity`, `ReceiverProfileEntity`, `AntennaCatalogEntity`.
  - `object SeedData`:
    - `defaultFeatureCodes(): List<FeatureCodeEntity>` (Patok/BM, Batas Bidang, Jalan, Bangunan, Sungai, Tiang, Pohon, Saluran)
    - `defaultAntennaCatalog(): List<AntennaCatalogEntity>` (CHCNAV `i50`, `i73`, `i73+`, `i83`, `i89`, `i90`, `i93`; SOUTH `Galaxy G1`, `Galaxy G1 Plus`, `Galaxy G3`, `Galaxy G6`, `Galaxy G7`, `Inno7`, `S82/S86`; `Custom Manual`)
    - `defaultNtripProfiles(): List<NtripProfileEntity>` (`InaCORS BIG` template `nrtk.big.go.id:2001` + `Custom Caster`)
    - `defaultReceiverProfiles(): List<ReceiverProfileEntity>` (`Universal NMEA`, `SOUTH #SIC`, `CHCNAV i50+ (BT + WebUI 192.168.1.1)`, `Custom`)
  - `data class AppSettings(...)` & `class SettingsRepository(context: Context)` (Flow + suspend updaters for language, theme, units, coordOrder, fixOnly, maxHrms, maxVrms, maxPdop, autoPrefix, keepScreenOn, volumeKeyMeasure, voiceMode, voicePack, voiceDebounceMs, voiceEventsBitmask, warnBaseChanges, recordTrack, showFloatButton, operatorName, activeProjectId, customTileOrders, uploadPositionUrl, uploadPositionEnabled, mockLocationEnabled).
  - `class ProjectRepository(...)`:
    - `suspend fun createProject(name: String, operator: String, crs: CoordinateSystemConfig): Long`
    - `suspend fun recomputeMeasuredPoints(projectId: Long, newCrs: CoordinateSystemConfig, baseShifts: Map<String, EcefCoord>, corsShift: EcefCoord, geoid: GeoidModel? = null): List<SurveyPointEntity>`
    - Pure helper `fun recomputePointList(points: List<SurveyPointEntity>, crs: CoordinateSystemConfig, baseShifts: Map<String, EcefCoord>, corsShift: EcefCoord, geoid: GeoidModel? = null): List<SurveyPointEntity>`

- [ ] **Step 1: Write failing unit test in `ProjectRecomputeTest.kt`**
  Verify `recomputePointList` with 2 points (1 `isMeasuredGnss = true`, 1 `isMeasuredGnss = false` Control BM) when CRS shifts by `+10.0 m` North via Single Point Localization: measured point updates `north` by `+10.0 m` while preserving `rawLat/rawLon/rawEllipH` unchanged, and Control BM's `(north, east, elev)` remains bit-for-bit identical; also verify `SeedData.defaultAntennaCatalog()` contains CHCNAV `i50`..`i93` and SOUTH `Galaxy G1`..`Inno7`.
- [ ] **Step 2: Run test to verify it fails**
  Run: `.\gradlew.bat testDebugUnitTest --tests id.terrafix.rtk.data.local.ProjectRecomputeTest`
  Expected: FAIL.
- [ ] **Step 3: Implement `Entities.kt`, `Daos.kt`, `TerraFixDatabase.kt`, `SeedData.kt`, `SettingsRepository.kt`, `ProjectRepository.kt`**
  Store CRS/Calibration JSON cleanly with zero extra heavyweight JSON libraries (or Android `org.json.JSONObject`), seed initial presets on DB creation, and implement reactive `Flow` queries.
- [ ] **Step 4: Run test to verify it passes**
  Run: `.\gradlew.bat testDebugUnitTest --tests id.terrafix.rtk.data.local.ProjectRecomputeTest`
  Expected: PASS.
- [ ] **Step 5: Commit**
  Run: `git add app/src/main/java/id/terrafix/rtk/data app/src/test/java/id/terrafix/rtk/data && git commit -m "feat(data): add Room database, antenna/InaCORS seeds, DataStore settings, and dynamic point recomputation"`

---

### Task 5: Pure GNSS Protocols — Stream Demuxer, NMEA-0183 Parser, RTCM3 1005/1006 Snooper, SOUTH/CHCNAV Drivers & NTRIP Client/Relay (`core.gnss`)

**Files:**
- Create: `app/src/main/java/id/terrafix/rtk/core/gnss/GnssModels.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/gnss/StreamDemuxer.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/gnss/NmeaParser.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/gnss/Rtcm3Snooper.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/gnss/ReceiverDriver.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/gnss/SouthSicDriver.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/gnss/ChcNavDriver.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/gnss/NtripClient.kt`
- Test: `app/src/test/java/id/terrafix/rtk/core/gnss/NmeaAndRtcmTest.kt`
- Test: `app/src/test/java/id/terrafix/rtk/core/gnss/DriverAndNtripTest.kt`

**Interfaces:**
- Consumes: `EcefCoord`, `GeodeticCoord` (Task 2).
- Produces:
  - `enum class FixQuality { NONE, SINGLE, DGPS, FLOAT, FIXED }`
  - `data class SatelliteInfo(val prn: Int, val constellation: String, val elevationDeg: Int, val azimuthDeg: Int, val snrDb: Int, val usedInFix: Boolean)`
  - `data class BaseArpInfo(val stationId: Int, val ecef: EcefCoord, val antennaHeight: Double = 0.0)`
  - `data class GnssFixState(val connected: Boolean = false, val latDeg: Double = 0.0, val lonDeg: Double = 0.0, val ellipHeight: Double = 0.0, val geoidSep: Double = 0.0, val fixQuality: FixQuality = FixQuality.NONE, val satUsed: Int = 0, val satInView: Int = 0, val satellites: List<SatelliteInfo> = emptyList(), val hdop: Double = 99.9, val vdop: Double = 99.9, val pdop: Double = 99.9, val hrms: Double = 99.9, val vrms: Double = 99.9, val diffAgeSec: Double = -1.0, val baseStationId: String = "", val baseArp: BaseArpInfo? = null, val speedMps: Double = 0.0, val headingDeg: Double = 0.0, val utcTime: String = "", val receiverInfo: ReceiverDeviceInfo = ReceiverDeviceInfo())`
  - `class StreamDemuxer { fun feed(chunk: ByteArray): List<DemuxFrame> }` where `sealed interface DemuxFrame { data class AsciiLine(val text: String); data class RtcmFrame(val raw: ByteArray, val messageType: Int) }`
  - `class NmeaParser { fun parseLine(line: String, current: GnssFixState): GnssFixState; fun formatGga(latDeg: Double, lonDeg: Double, ellipH: Double, utcHhMmSs: String): String }`
  - `object Rtcm3Snooper { fun verifyCrc24Q(frame: ByteArray): Boolean; fun decodeBaseArp(frame: ByteArray): BaseArpInfo? }`
  - `interface ReceiverDriver`: `buildRoverNtripCommands(cfg: RoverConfig): List<String>`, `buildRoverUhfCommands(cfg: RoverConfig): List<String>`, `buildBaseUhfCommands(cfg: BaseConfig): List<String>`, `buildStaticStartCommands(cfg: StaticConfig): List<String>`, `buildStaticStopCommands(): List<String>`, `buildDeviceInfoCommands(): List<String>`, `buildWakeNmeaCommands(): List<String>`, `parseDeviceInfoLine(line: String, current: ReceiverDeviceInfo): ReceiverDeviceInfo`
  - `class SouthSicDriver : ReceiverDriver` (`#SIC,,SET,DEVICE.WORKMODE,ROVER/BASE`, `DEVICE.DATALINK`, `UHF.CUR_CHANNEL`, `UHF.PROTOCOL`, `UHF.POWER`, `BASE.START`, `RECORD.START/STOP`, `#SIC,,GET,DEVICE.INFO.*`)
  - `class ChcNavDriver(templates: Map<String, String>) : ReceiverDriver` (configurable command profiles + NMEA wake helper + default WebUI IP `192.168.1.1`)
  - `class NtripClient`: `parseSourceTable(raw: String): List<MountpointInfo>`, `buildClientRequest(host: String, mountpoint: String, user: String, pass: String, ntripV2: Boolean): String`, `buildBaseSourceRequest(mountpoint: String, password: String): String`, suspend streaming methods for Rover download & Base RTCM3 Source Relay.

- [ ] **Step 1: Write failing tests in `NmeaAndRtcmTest.kt` and `DriverAndNtripTest.kt`**
  Cover Review Focus #2:
  - Split `$GNGGA` + `$GPGST` + `$BDGSV` across 3 arbitrary byte chunks interleaved with a valid RTCM3 message 1005 binary frame (`0xD3` header + CRC24Q) → demuxer yields exact ASCII lines + decoded `BaseArpInfo(stationId, ecef)` within `0.001 m`.
  - Corrupted checksum `$GNGGA,...*00` is rejected without altering valid `GnssFixState`.
  - `$GNGGA` fix codes `1→SINGLE`, `2→DGPS`, `4→FIXED`, `5→FLOAT`; `$GPGST` populates `hrms = sqrt(latErr^2 + lonErr^2)` and `vrms = altErr`.
  - `SouthSicDriver` generates valid `#SIC,,SET,...` sequences for Rover UHF, Base Known-Point UHF, and Static Start/Stop, and parses `#SIC,,GET,DEVICE.INFO.SN,OK,SG123456` into `ReceiverDeviceInfo.serialNumber`.
  - `NtripClient.parseSourceTable` parses multi-line `STR;` InaCORS mountpoints (`VRS-RTCM32`, `NEAR-RTCM32`) and builds valid HTTP Basic Auth headers.
- [ ] **Step 2: Run tests to verify they fail**
  Run: `.\gradlew.bat testDebugUnitTest --tests "id.terrafix.rtk.core.gnss.*"`
  Expected: FAIL.
- [ ] **Step 3: Implement all Task 5 files**
  Include exact IEEE/RTCM3 CRC-24Q (`0x1864CFB` polynomial) and 38-bit signed ECEF decoding (`0.0001 m` resolution) for RTCM 1005/1006 in `Rtcm3Snooper.kt`.
- [ ] **Step 4: Run tests to verify they pass**
  Run: `.\gradlew.bat testDebugUnitTest --tests "id.terrafix.rtk.core.gnss.*"`
  Expected: PASS.
- [ ] **Step 5: Commit**
  Run: `git add app/src/main/java/id/terrafix/rtk/core/gnss app/src/test/java/id/terrafix/rtk/core/gnss && git commit -m "feat(gnss): add stream demuxer, NMEA-0183 parser, RTCM3 1005/1006 snooper, SOUTH/CHCNAV drivers, and NTRIP client"`

---

### Task 6: Voice Prompt Engine, Base-Change Monitor, Android Transports & GNSS Foreground Service (`core.gnss`)

**Files:**
- Create: `app/src/main/java/id/terrafix/rtk/core/gnss/VoiceEventFilter.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/gnss/VoicePromptEngine.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/gnss/BaseChangeMonitor.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/gnss/GnssTransport.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/gnss/Transports.kt` (`BluetoothSppTransport`, `BleUartTransport`, `TcpSocketTransport` + Hotspot peer discovery, `InternalGpsTransport`, `SimulatedRtkTransport`)
- Create: `app/src/main/java/id/terrafix/rtk/core/gnss/MockLocationBridge.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/gnss/GnssForegroundService.kt`
- Test: `app/src/test/java/id/terrafix/rtk/core/gnss/VoiceAndBaseGuardTest.kt`

**Interfaces:**
- Consumes: Task 5 `GnssFixState`, `FixQuality`, `BaseArpInfo`, `StreamDemuxer`, `NmeaParser`, `Rtcm3Snooper`, `ReceiverDriver`, `NtripClient`; Task 4 `AppSettings`, `TrackLogDao`.
- Produces:
  - `enum class VoiceMode { VOICE, BEEP, OFF }`
  - `enum class VoicePack { SURVEYOR_SHORT, INDONESIAN, ENGLISH }`
  - `enum class VoiceEvent { BT_SUCCESS, BT_DISCONNECTED, WIFI_CONNECTED, CORS_CONNECTED, CORS_LOST, FIX_NONE, FIX_SINGLE, FIX_DGPS, FIX_FLOAT, FIX_FIXED, BASE_STARTED, ROVER_READY, STATIC_STARTED, POINT_STORED, BASE_CHANGED, TOLERANCE_WARN, STAKEOUT_CLOSER, STAKEOUT_ON_TARGET }`
  - `class VoiceEventFilter(val debounceMs: Long = 2000L)`: `onFixTransition(newFix: FixQuality, nowMs: Long): VoiceEvent?`, `phraseFor(event: VoiceEvent, pack: VoicePack): String`
    - Exact `SURVEYOR_SHORT` phrases: `BT_SUCCESS → "BT Success"`, `FIX_SINGLE → "Single"`, `FIX_FLOAT → "Float"`, `FIX_FIXED → "Fix"`, `FIX_DGPS → "DGPS"`, `FIX_NONE → "No Signal"`, `CORS_CONNECTED → "CORS Connected"`, `POINT_STORED → "Point Stored"`, `BASE_CHANGED → "Warning, Base Changed"`.
  - `class VoicePromptEngine(context: Context)` (Android `TextToSpeech` + `ToneGenerator` sonar beeps, `announce(event)`, `playStakeoutProximity(distMeters)`, `testVoice(pack, mode)`).
  - `class BaseChangeMonitor(val thresholdMeters: Double = 0.05) { fun evaluate(arp: BaseArpInfo): BaseChangeAlert?; fun resetBaseline() }`
  - `class GnssForegroundService : Service` exposing `StateFlow<GnssFixState>`, `StateFlow<NtripStatus>`, `SharedFlow<TerminalEvent>`, `SharedFlow<BaseChangeAlert>`, and binder/companion control methods (`connect(...)`, `disconnect()`, `startNtrip(...)`, `stopNtrip()`, `sendCommands(...)`, `startOneClickFixed(...)`, `startBaseRelay(...)`).

- [ ] **Step 1: Write failing tests in `VoiceAndBaseGuardTest.kt`**
  Cover Review Focus #3:
  - `rapidFloatFixFlickerWithin2000msSuppressed`: Transitions `FLOAT` (t=0) → `FIXED` (t=500ms) → `FLOAT` (t=900ms) → `FIXED` (t=1500ms) → stable `FIXED` (t=3600ms) emits only initial state + single `FIX_FIXED` once stable beyond `2000 ms`.
  - `voicePacksMatchExpectedPhrases`: `SURVEYOR_SHORT` returns `"BT Success"`, `"Single"`, `"Float"`, `"Fix"`; `INDONESIAN` returns `"Bluetooth tersambung"`, `"Fix"`, `"Titik tersimpan"`; `ENGLISH` returns `"Bluetooth connected"`, `"RTK Fixed"`.
  - `baseChangeMonitorDetectsIdChangeAndArpShiftAbove5cm`: Same Base ID within `0.02 m` returns `null`; Base ARP shifted `0.12 m` or Base ID changed `10 → 11` returns `BaseChangeAlert` immediately.
- [ ] **Step 2: Run tests to verify they fail**
  Run: `.\gradlew.bat testDebugUnitTest --tests id.terrafix.rtk.core.gnss.VoiceAndBaseGuardTest`
  Expected: FAIL.
- [ ] **Step 3: Implement `VoiceEventFilter.kt`, `VoicePromptEngine.kt`, `BaseChangeMonitor.kt`, `GnssTransport.kt`, `Transports.kt`, `MockLocationBridge.kt`, `GnssForegroundService.kt`**
  Include realistic `SimulatedRtkTransport` emitting `$GNGGA`/`$GPGST`/`$GNGSA`/`$GNGSV` at 1 Hz around Jakarta (`-6.20, 106.82`) with interactive mode switch (`SINGLE`/`FLOAT`/`FIXED`) so the full app & voice engine can be tested even without physical hardware connected.
- [ ] **Step 4: Run tests to verify they pass**
  Run: `.\gradlew.bat testDebugUnitTest --tests id.terrafix.rtk.core.gnss.VoiceAndBaseGuardTest`
  Expected: PASS.
- [ ] **Step 5: Commit**
  Run: `git add app/src/main/java/id/terrafix/rtk/core/gnss app/src/test/java/id/terrafix/rtk/core/gnss && git commit -m "feat(gnss): add VoicePromptEngine, BaseChangeMonitor, BT/BLE/TCP/GPS/Sim transports, and GnssForegroundService"`

---

### Task 7: File Import/Export & Atomic ZIP Deployment Backup (`core.io`)

**Files:**
- Create: `app/src/main/java/id/terrafix/rtk/core/io/CsvCodec.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/io/DxfCodec.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/io/KmlGeoJsonCodec.kt`
- Create: `app/src/main/java/id/terrafix/rtk/core/io/BackupManager.kt`
- Test: `app/src/test/java/id/terrafix/rtk/core/io/IoAndBackupTest.kt`

**Interfaces:**
- Consumes: `SurveyPointEntity`, `LineArcEntity`, `FeatureCodeEntity`, `LayerEntity`, `ProjectEntity`, `NtripProfileEntity`, `ReceiverProfileEntity` (Task 4).
- Produces:
  - `data class CsvFormatConfig(val delimiter: Char = ',', val hasHeader: Boolean = true, val colName: Int = 0, val colNorth: Int = 1, val colEast: Int = 2, val colElev: Int = 3, val colCode: Int = 4)`
  - `object CsvCodec`: `importPoints(input: String, config: CsvFormatConfig): List<ImportedPoint>`, `exportPoints(points: List<SurveyPointEntity>, config: CsvFormatConfig): String`
  - `data class DxfDocument(val layers: List<String>, val points: List<DxfPoint>, val lines: List<DxfLine>, val polylines: List<DxfPolyline>, val arcs: List<DxfArc>, val circles: List<DxfCircle>, val texts: List<DxfText>)`
  - `object DxfCodec`: `parse(dxfText: String): DxfDocument`, `export(points: List<SurveyPointEntity>, lines: List<LineArcEntity>): String`
  - `object KmlGeoJsonCodec`: `exportKml(projectName: String, points: List<SurveyPointEntity>, lines: List<LineArcEntity>): String`, `parseKml(xml: String): List<ImportedWgsPoint>`, `exportGeoJson(points: List<SurveyPointEntity>, lines: List<LineArcEntity>): String`, `parseGeoJson(json: String): List<ImportedWgsPoint>`, `exportGpxTrack(points: List<TrackLogEntity>): String`
  - `data class DeploymentSnapshot(val schemaVersion: Int, val exportedAtIso: String, val projectsJson: String, val pointsJson: String, val linesJson: String, val codesJson: String, val ntripJson: String, val receiversJson: String, val settingsJson: String)`
  - `object BackupManager`: `writeZip(snapshot: DeploymentSnapshot, out: OutputStream)`, `readAndValidateZip(input: InputStream): Result<DeploymentSnapshot>` (validates `manifest.json` + checksums before caller touches Room DB).

- [ ] **Step 1: Write failing tests in `IoAndBackupTest.kt`**
  Cover Review Focus #5:
  - `csvHandlesBomSemicolonAndBlankLines`: UTF-8 BOM `\uFEFFName;North;East;Elev;Code\r\nBM01;9314200.123;700123.456;15.250;BM\r\n\r\n` parses `1` point accurately (`1e-6 m`).
  - `dxfRoundTripPreservesPointsPolylinesAndLayers`: Export 3 points + 1 polyline to ASCII DXF R12/R2000 → `DxfCodec.parse` recovers exact coordinates and layer names.
  - `kmlAndGeoJsonRoundTripWgs84`: Export & re-parse WGS84 points within `1e-7 deg`.
  - `backupZipRoundTripAndCorruptArchiveRejection`: Valid snapshot writes & reads back identically; truncated/missing-manifest ZIP returns `Result.failure` cleanly without throwing uncaught exceptions.
- [ ] **Step 2: Run tests to verify they fail**
  Run: `.\gradlew.bat testDebugUnitTest --tests id.terrafix.rtk.core.io.IoAndBackupTest`
  Expected: FAIL.
- [ ] **Step 3: Implement `CsvCodec.kt`, `DxfCodec.kt`, `KmlGeoJsonCodec.kt`, `BackupManager.kt`**
- [ ] **Step 4: Run tests to verify they pass**
  Run: `.\gradlew.bat testDebugUnitTest --tests id.terrafix.rtk.core.io.IoAndBackupTest`
  Expected: PASS.
- [ ] **Step 5: Commit**
  Run: `git add app/src/main/java/id/terrafix/rtk/core/io app/src/test/java/id/terrafix/rtk/core/io && git commit -m "feat(io): add CSV, DXF, KML/GeoJSON/GPX codecs and atomic ZIP backup manager"`

---

### Task 8: App Container, Main Shell, Top Live RTK Bar, 4-Tab Grid, Drawer & All Settings Screens (`ui.shell`)

**Files:**
- Create: `app/src/main/java/id/terrafix/rtk/TerraFixApp.kt`
- Create: `app/src/main/java/id/terrafix/rtk/AppContainer.kt`
- Create: `app/src/main/java/id/terrafix/rtk/MainActivity.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/shell/Navigation.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/shell/LiveRtkBar.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/shell/MainShellScreen.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/shell/DrawerContent.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/shell/SettingsScreens.kt`

**Interfaces:**
- Consumes: `TerraFixTheme`, `Strings` (Task 1); `TerraFixDatabase`, `SettingsRepository`, `ProjectRepository` (Task 4); `GnssForegroundService`, `VoicePromptEngine` (Task 6); `BackupManager` (Task 7).
- Produces:
  - `sealed interface Screen` covering every route across all 4 tabs (`Home(tab)`, all 9 Config screens, all Phase 1 Project/Survey/Tools screens, all Drawer screens, and `Phase2Preview(featureName)`).
  - `class AppContainer(application: Application)` holding singletons for DB, repositories, `VoicePromptEngine`, `GnssController`, and `onVolumeKeyMeasure: MutableSharedFlow<Unit>`.
  - `MainActivity` handling Android 12–15 runtime permission launcher, keep-screen-on flag, hardware volume-down quick-measure dispatch, and Compose `BackHandler` stack.
  - Complete Drawer & Settings UI: Operator Profile + Active Project switch, `SoftwareSettingsScreen`, `BackupRestoreScreen` (ZIP + SAF Share + Team Share JSON/QR), `InterfaceStyleScreen`, `AudioPromptScreen` (Voice/Beep/Off, 3 Voice Packs, per-event toggles, debounce slider, **Test Voice** button), `LocalizationPackagesScreen` (`.gtx`/`.asc` Geoid import + CRS/Calibration packs), `FieldGuideScreen`, `DiagnosticsLogScreen` (log export + opt-in Upload Position URL), Base-Change Warning toggle, Record Track toggle, and optional Draggable Quick-Access Float Button.

- [ ] **Step 1: Implement `TerraFixApp.kt`, `AppContainer.kt`, `Navigation.kt`, `LiveRtkBar.kt`**
  Top `LiveRtkBar` shows receiver status, Fix pill (`FIXED`/`FLOAT`/`SINGLE`/`OFFLINE`), `HRMS / VRMS`, `Sats`, Link/Age (`CORS`/`UHF`/`SIM`), and tapping navigates to `Screen.ConnectInstrument` (or `Screen.OneClickFixed`).
- [ ] **Step 2: Implement `MainShellScreen.kt`, `DrawerContent.kt`, `SettingsScreens.kt`, `MainActivity.kt`**
  Implement 4 bottom tabs (`Project`, `Survey`, `Config`, `Tools`) with customizable 3-column Material 3 Field Precision icon cards + `More (+)` tile customizer sheet, full 14-item slide-out drawer, and all Settings sub-screens wired live to `SettingsRepository` and `VoicePromptEngine`.
- [ ] **Step 3: Compile check**
  Run: `.\gradlew.bat compileDebugKotlin`
  Expected: BUILD SUCCESSFUL.
- [ ] **Step 4: Commit**
  Run: `git add app/src/main/java/id/terrafix/rtk && git commit -m "feat(ui-shell): add AppContainer, MainActivity, Live RTK bar, 4-tab shell, drawer, and settings screens"`

---

### Task 9: Complete `Config` Tab UI — All 9 Screens, CHCNAV/SOUTH WebUI Bridge & Raw Terminal (`ui.config`)

**Files:**
- Create: `app/src/main/java/id/terrafix/rtk/ui/config/ConnectInstrumentScreen.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/config/OneClickFixedScreen.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/config/GnssRoverScreen.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/config/GnssBaseScreen.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/config/GnssStaticScreen.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/config/InstrumentInfoScreen.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/config/DriversCatalogWebUiScreen.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/config/RawTerminalScreen.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/config/AdvancedConfigScreen.kt`
- Modify: `app/src/main/java/id/terrafix/rtk/ui/shell/MainShellScreen.kt` (wire all 9 Config routes)

**Interfaces:**
- Consumes: `AppContainer`, `GnssForegroundService`, `ReceiverDriver`, `NtripClient`, `AntennaCatalogEntity`, `NtripProfileEntity`, `ReceiverProfileEntity`.
- Produces: All 9 interactive Config Composable screens matching every tile in reference Screenshot 3.

- [ ] **Step 1: Implement `ConnectInstrumentScreen.kt` and `OneClickFixedScreen.kt`**
  Transport tabs (`Bluetooth SPP`, `BLE`, `Wi-Fi TCP / Hotspot`, `Internal GPS`, `RTK Simulator`), Bluetooth paired/discovery device picker, Hotspot subnet scan button, Brand Driver picker (`Universal`, `SOUTH #SIC`, `CHCNAV i50+`, `Custom`), and 1-tap `OneClickFixedScreen` showing animated step progress (`BT Connected → NMEA OK → CORS/UHF Active → RTK FIXED`).
- [ ] **Step 2: Implement `GnssRoverScreen.kt`, `GnssBaseScreen.kt`, and `GnssStaticScreen.kt`**
  - Rover: Datalink switcher (`Phone NTRIP/CORS` with Mountpoint Source Table fetcher & InaCORS presets | `Internal UHF Radio` [channel, freq 410–470 MHz, protocol TRIMTALK/SOUTH/SATEL/CSS/TRANSEOT, power] | `Hotspot / WebUI`), elevation mask, constellation toggles, Antenna Catalog picker (CHCNAV `i50`..`i93` + SOUTH `G1`..`Inno7`), Vertical/Slant input, and explicit **"Receiver already reduces pole height (IMU)"** toggle (default OFF).
  - Base: Known Point (from Point Library or manual) / Auto-Average startup, RTCM 3.2/3.0, Internal UHF Radio | Phone-Relay NTRIP Push | Receiver WebUI Bridge shortcut.
  - Static: Point name, antenna height, interval (`1s/5s/15s`), elevation mask, Start/Stop via `#SIC` driver or Receiver WebUI Bridge + local raw/NMEA capture toggle (clearly labeled non-RINEX).
- [ ] **Step 3: Implement `InstrumentInfoScreen.kt`, `DriversCatalogWebUiScreen.kt`, `RawTerminalScreen.kt`, `AdvancedConfigScreen.kt`**
  - `InstrumentInfoScreen`: Custom Compose Canvas **Skyplot** + color-coded **SNR Bar Chart** per constellation (GPS/GLO/BDS/GAL), RTCM age/bytes, Base ID/distance, battery/SN/FW.
  - `DriversCatalogWebUiScreen`: Editable Antenna Catalog, editable CHCNAV/SOUTH ASCII command templates, and embedded Android `WebView` **Receiver WebUI Bridge** with quick buttons for CHCNAV (`http://192.168.1.1`), SOUTH (`http://192.168.10.1`), and custom Hotspot IP.
  - `RawTerminalScreen`: Live RX/TX scrolling log (ASCII/Hex toggle), command input bar, quick NMEA wake buttons, export trace.
  - `AdvancedConfigScreen`: Mock Location bridge toggle, HRMS/VRMS/PDOP alert thresholds, BT keep-alive, receiver reset commands.
- [ ] **Step 4: Wire routes in `MainShellScreen.kt` and compile check**
  Run: `.\gradlew.bat compileDebugKotlin`
  Expected: BUILD SUCCESSFUL.
- [ ] **Step 5: Commit**
  Run: `git add app/src/main/java/id/terrafix/rtk/ui && git commit -m "feat(ui-config): add all 9 Config screens, Skyplot, Receiver WebUI Bridge, and Raw Terminal"`

---

### Task 10: Complete Phase 1 `Project` Tab UI (`ui.project`)

**Files:**
- Create: `app/src/main/java/id/terrafix/rtk/ui/project/ProjectsScreen.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/project/CoordinateSystemScreen.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/project/SinglePointLocScreen.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/project/PointsScreen.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/project/LinesArcsScreen.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/project/ImagesScreen.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/project/CodesLayersScreens.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/project/ImportExportScreens.kt`
- Modify: `app/src/main/java/id/terrafix/rtk/ui/shell/MainShellScreen.kt` (wire all Project routes)

**Interfaces:**
- Consumes: `ProjectRepository`, `CrsPresets`, `GeodesyEngine`, `CsvCodec`, `DxfCodec`, `KmlGeoJsonCodec`, `GnssForegroundService`.
- Produces: All Phase 1 Project screens + clean Phase 2 preview sheet for `Surfaces` & `Roads`.

- [ ] **Step 1: Implement `ProjectsScreen.kt`, `CoordinateSystemScreen.kt`, and `SinglePointLocScreen.kt`**
  - `CoordinateSystemScreen` includes 1-tap Indonesian **TM-3° DGN95** zone picker (`46.1`..`54.2`), **UTM** (`46N`..`54S`), Custom TM, 3/7-param Helmert editor, Geoid offset/file selector, and automatic live recomputation of measured points upon saving.
  - `SinglePointLocScreen` lets user pick/enter known BM + measure/pick current WGS84 point → previews `ΔN, ΔE, ΔH` → applies & dynamically recomputes project measured points.
- [ ] **Step 2: Implement `PointsScreen.kt`, `LinesArcsScreen.kt`, `ImagesScreen.kt`, `CodesLayersScreens.kt`**
  - `PointsScreen`: Search/filter by type (`SURVEY`/`CONTROL`/`STAKE`/`INPUT`/`BASE`) & code, detail dialog showing raw WGS84 + local `(N,E,Z)` + HRMS/VRMS/Fix/Antenna/Photo, add/edit/delete, and direct **"Stakeout Point"** button.
  - `LinesArcsScreen`: Define Polylines or 3-point Arcs from points or azimuth+distance, view total length, jump to Line/Arc Stakeout.
  - `ImagesScreen`: Capture photo via `ActivityResultContracts.TakePicture` (FileProvider) or pick gallery image, attach to point with optional coordinate watermark overlay.
  - `CodesLayersScreens`: CRUD for Indonesian cadastral/topo feature codes and map layers (visibility/color/lock/active).
- [ ] **Step 3: Implement `ImportExportScreens.kt` and wire all Project routes**
  Android Storage Access Framework (`OpenDocument` / `CreateDocument`) for CSV/TXT (with delimiter & column mapper preview), DXF, KML, and GeoJSON; show import count & export share intent.
- [ ] **Step 4: Compile check**
  Run: `.\gradlew.bat compileDebugKotlin`
  Expected: BUILD SUCCESSFUL.
- [ ] **Step 5: Commit**
  Run: `git add app/src/main/java/id/terrafix/rtk/ui && git commit -m "feat(ui-project): add Projects, Indonesian CRS, Single Point Localization, Points, Lines/Arcs, Images, Codes, Layers, and Import/Export"`

---

### Task 11: Complete Phase 1 `Survey` & `Tools` UI — Offline Map/Grid Canvas, Point/Area Survey, Point/Line Stakeout, Calibration/Shifts & Core COGO (`ui.survey`)

**Files:**
- Create: `app/src/main/java/id/terrafix/rtk/ui/survey/SurveyCanvas.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/survey/MapSurveyScreen.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/survey/PointSurveyScreen.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/survey/AreaSurveyScreen.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/survey/PointStakeoutScreen.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/survey/LineArcStakeoutScreen.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/survey/CalibrationShiftScreens.kt`
- Create: `app/src/main/java/id/terrafix/rtk/ui/survey/CoreToolsScreens.kt`
- Modify: `app/src/main/java/id/terrafix/rtk/ui/shell/MainShellScreen.kt` (wire all Survey & Tools routes)

**Interfaces:**
- Consumes: `GeodesyEngine`, `InverseCalculator`, `AreaCalculator`, `AngleUtils`, `StakeoutGeometry`, `ProjectRepository`, `GnssForegroundService`, `VoicePromptEngine`.
- Produces:
  - `@Composable fun SurveyCanvas(points: List<SurveyPointEntity>, lines: List<LineArcEntity>, dxfOverlay: DxfDocument?, liveGrid: GridCoord?, stakeTarget: GridCoord?, areaPolygon: List<GridCoord>, basemapMode: BasemapMode, mbtilesPath: String?, onPointTap: (SurveyPointEntity) -> Unit)` supporting smooth pinch-zoom/pan, metric coordinate grid, optional local MBTiles SQLite tile reader & cached XYZ basemap (zero Google Maps API key), DXF vector underlay, and live RTK crosshair.
  - All Phase 1 Survey & Core Tools screens + clean Phase 2 preview sheet for Phase 2 Survey/Tools tiles so every menu icon works cleanly.

- [ ] **Step 1: Implement `SurveyCanvas.kt` and `MapSurveyScreen.kt`**
  Include offline coordinate grid, north arrow, scale bar, center-on-rover button, zoom-to-extents button, layer/basemap switcher (`Offline Grid`, `MBTiles`, `OSM/Esri XYZ Cache`), floating antenna/code bar, linework toggle, and instant store button triggering `VoiceEvent.POINT_STORED`.
- [ ] **Step 2: Implement `PointSurveyScreen.kt` and `AreaSurveyScreen.kt`**
  - `PointSurveyScreen`: Large outdoor-readable N/E/Z display, Fixed-only + HRMS/VRMS/PDOP gate with clear warning override dialog, configurable epoch averaging (`1..30` epochs) with progress bar, auto-increment Point ID, antenna height quick-edit, code bar, and hardware volume-key capture listener.
  - `AreaSurveyScreen`: Walk/capture or pick vertices on `SurveyCanvas` with real-time Area (`m²` / `Ha`), Perimeter (`m`), and polygon closure save.
- [ ] **Step 3: Implement `PointStakeoutScreen.kt` and `LineArcStakeoutScreen.kt`**
  - `PointStakeoutScreen`: Split `SurveyCanvas` + high-contrast **Bullseye Compass Radar**, North/East & Forward/Back/Left/Right deltas, Cut/Fill ΔZ pill, live voice/sonar proximity feedback (`VoicePromptEngine.playStakeoutProximity`), auto-next point button, and Store As-Staked point.
  - `LineArcStakeoutScreen`: Select line/arc, real-time Station/Chainage, Left/Right perpendicular offset indicator, Cut/Fill ΔZ, and interval station stake generator.
- [ ] **Step 4: Implement `CalibrationShiftScreens.kt` and `CoreToolsScreens.kt`, wire routes**
  - `SiteCalibrationScreen` (add ≥3–4 WGS84↔BM pairs, live mm residual table, per-point H/V toggle, apply & recompute), `BaseShiftScreen`, `CorsShiftScreen`.
  - Phase 1 `Tools`: `InverseScreen`, `AreaToolScreen`, `TransformationScreen` (BLH ↔ UTM ↔ TM-3° DGN95 ↔ ECEF), `AngleConversionScreen` (DMS ↔ Deg ↔ Rad ↔ Gon ↔ Quadrant Bearing).
- [ ] **Step 5: Compile check**
  Run: `.\gradlew.bat compileDebugKotlin`
  Expected: BUILD SUCCESSFUL.
- [ ] **Step 6: Commit**
  Run: `git add app/src/main/java/id/terrafix/rtk/ui && git commit -m "feat(ui-survey-tools): add SurveyCanvas, Map/Point/Area Survey, Point/Line Stakeout, Calibration/Shifts, and Phase 1 COGO tools"`

---

### Task 12: Full Verification, JVM Test Suite & Installable Phase 1 Debug APK Build

**Files:**
- Modify: Any file if lint/test/build surfaces defects.
- Create: `TerraFix-RTK-Phase1-debug.apk` (copied from `app/build/outputs/apk/debug/app-debug.apk` at project root for easy transfer to Android phone/controller).

**Interfaces:**
- Consumes: All Tasks 1–11.
- Produces: Verified, installable `TerraFix-RTK-Phase1-debug.apk` with 100% passing unit tests.

- [ ] **Step 1: Run complete JVM unit test suite**
  Run: `.\gradlew.bat testDebugUnitTest`
  Expected: `BUILD SUCCESSFUL` with all test suites (`FoundationSmokeTest`, `GeodesyEngineTest`, `CoreCogoTest`, `ProjectRecomputeTest`, `NmeaAndRtcmTest`, `DriverAndNtripTest`, `VoiceAndBaseGuardTest`, `IoAndBackupTest`) passing (`0 failed`).
- [ ] **Step 2: Build the Phase 1 Android APK**
  Run: `.\gradlew.bat assembleDebug`
  Expected: `BUILD SUCCESSFUL` and `app/build/outputs/apk/debug/app-debug.apk` exists.
- [ ] **Step 3: Inspect APK manifest & copy deliverable APK**
  Run: `& "$env:ANDROID_HOME\build-tools\36.1.0\aapt2.exe" dump badging app\build\outputs\apk\debug\app-debug.apk | Select-String "package:|sdkVersion:|uses-permission:"` and copy `app/build/outputs/apk/debug/app-debug.apk` to `TerraFix-RTK-Phase1-debug.apk`.
  Expected: `package: name='id.terrafix.rtk'`, `minSdkVersion:'26'`, `targetSdkVersion:'35'`, all BT/Location/Notification/Camera/ForegroundService permissions present, APK copied cleanly.
- [ ] **Step 4: Final clean git status & commit**
  Ensure `.gitignore` excludes `build/`, `.gradle/`, `local.properties`, `*.apk`, and commit any final adjustments.

---

## Plan Self-Review Checklist (Completed)

1. **Spec Coverage:** Every Phase 1 requirement in `docs/superpowers/specs/2026-12-23-terrafix-rtk-design.md`—including all 4 tabs, 9 Config screens, Receiver WebUI Bridge, Raw Terminal, VoicePromptEngine (`BT Success`, `Single`, `Float`, `Fix`, 3 voice packs, debounce), Indonesian TM-3°/UTM geodesy, dynamic raw-WGS84 recomputation, IMU height safety guard, offline MBTiles/XYZ + Grid canvas, CSV/DXF/KML/GeoJSON I/O, atomic ZIP backup, and all 14 Drawer entries—maps directly to Tasks 1–12. Phase 2 features cleanly remain scoped for the Phase 2 plan with non-crashing roadmap preview cards.
2. **Step Scan:** Every task specifies exact files, exact Kotlin interfaces, exact spec constants, concrete test assertions, and exact Gradle verification commands.
3. **Type Consistency:** `GridCoord`, `GeodeticCoord`, `EcefCoord`, `CoordinateSystemConfig`, `AntennaReduction`, `SurveyPointEntity`, `GnssFixState`, `FixQuality`, `BaseArpInfo`, `VoiceEvent`, `VoicePack`, `DxfDocument`, and `AppSettings` match consistently across all `Consumes` and `Produces` blocks.
4. **Review Focus:** All 5 failure modes are explicitly pinned to unit tests in Tasks 2, 5, 6, and 7.
5. **Proportion:** Concise task plan focusing on interfaces, invariants, and verifiable assertions rather than full implementation transcripts.
