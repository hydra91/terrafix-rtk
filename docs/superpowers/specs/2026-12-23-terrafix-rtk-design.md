# Design Document: TerraFix RTK — Standalone License-Free Android GNSS RTK Survey App

**Date:** 2026-12-23
**Status:** Ready for User Approval (Builder-Checked & Updated)
**Working App Name *(Our Call — editable anytime)*:** **TerraFix RTK**
**Target Package ID *(Our Call)*:** `id.terrafix.rtk`
**Target Platform:** Android Native (Kotlin + Jetpack Compose, Min SDK 26 / Android 8.0, Target SDK 35 / Android 15)
**Project Location (Once Approved):** `C:\Users\wahyu\.gemini\antigravity\scratch\terrafix-rtk`

---

## 1. Intent & The Why

Field survey teams operating mixed **SOUTH** and **CHC / CHCNAV (i50 and above)** GNSS RTK receivers currently rely on vendor controller apps (LandStar 8, SurvX). Those apps require costly per-device or floating licenses, forcing surveyors to compete for licenses across phones/controllers.

We are building a **standalone, license-free Android GNSS RTK survey app**—completely separate from the user's existing *Geotaggingku* app—that:
1. Covers the full 4-tab surveying workflow (**Project, Survey, Config, Tools**) and side-drawer settings shown in the 5 reference screenshots so field surveyors feel immediately at home.
2. Features an **original visual identity and clean modern UX** (distinct from LandStar 8).
3. Installs freely on unlimited Android phones/controllers with **zero login walls, zero license keys, and offline-first operation**.
4. Supports all field connectivity modes used by the team:
   - **Rover via NTRIP / CORS** (phone internet → RTCM3 via Bluetooth/TCP to receiver)
   - **Base + Rover via Internal UHF Radio** (critical when CORS is down or working in blank-spot areas without cellular signal)
   - **Phone Wi-Fi Hotspot + Receiver WebUI Bridge** (connecting CHCNAV i50+ / SOUTH receivers via phone Wi-Fi hotspot for onboard NTRIP, Base setup, UHF tuning, and static recording), plus **Phone-Relay Base NTRIP Push**.

---

## 2. Goals, Non-Goals, and Anti-Goals

### Goals
- **Zero-License Team Freedom:** Unlimited installs, local Room/SQLite database, portable `.zip` deployment backup & restore, no vendor cloud lock-in.
- **Reliable Connectivity for CHC/CHCNAV (i50+) & SOUTH:**
  - Transports: **Bluetooth Classic SPP (RFCOMM)**, **BLE UART**, **Wi-Fi TCP Client/Server** (including Phone Wi-Fi Hotspot subnet discovery), **Android Internal GPS**, and **Built-in RTK Simulator**.
  - Universal **NMEA-0183** parser (`GGA`, `GST`, `GSA`, `GSV`, `RMC`, `VTG`) + **Built-in NTRIP 1.0/2.0 Client** (Mountpoint Source Table browser, Basic Auth, periodic GGA uplink, RTCM3 forwarding to receiver) + **NTRIP Server/Source Base Relay** (`SOURCE` / `POST` for pushing RTCM3 from Base through the phone to a Caster).
  - **Three-Channel Receiver Control Strategy:**
    1. **Universal NMEA + RTCM3** (works across all SOUTH & CHC/CHCNAV units in RTK Fixed mode).
    2. **Direct Serial Drivers + Raw Terminal**: `SouthSicDriver` (`#SIC,,SET,...` / `#SIC,,GET,...` for Rover/Base/UHF/Static/Device Info) and `ChcNavDriver` (configurable ASCII/OEM command profiles + NMEA re-enable helper if LandStar left a receiver in binary mode + live **Raw NMEA/RTCM Terminal** for field tuning).
    3. **Built-in Receiver Wi-Fi WebUI Bridge** inside the `Config` tab (`192.168.1.1` for CHCNAV i50+, `192.168.10.1` for SOUTH, plus custom/hotspot-discovered IP) so surveyors can reliably configure factory-locked binary settings (internal UHF radio, onboard 4G/Wi-Fi NTRIP via phone hotspot, Base mode, and internal static file management) without ever leaving the app.
- **Vertical-Pole RTK Fixed Precision *(User Confirmed: "Mode fix saja")*:**
  - Standard plumb-pole survey workflow with **Require RTK FIXED** quality gate enabled by default.
  - Preloaded **Antenna Phase Center (APC) Catalog** covering **CHCNAV i50, i73, i73+, i83, i89, i90, i93** and common **SOUTH Galaxy (G1, G1 Plus, G3, G6, G7, Inno7, S82/S86)** plus custom manual vertical/slant offset entry.
  - Explicit safety toggle **"Receiver already reduces pole height (IMU active)"** (default **OFF**) so if a receiver happens to have IMU enabled externally, the surveyor can prevent a silent ~2 m double-subtraction error—without requiring proprietary IMU binary tilt parsing in Phase 1.
- **Accurate Indonesian & International Geodesy:**
  - Built-in **WGS84**, **UTM (46N–54S)**, **Indonesia TM-3° / DGN95 (Zones 46.1–54.2)**, custom Transverse Mercator, 3/7-param Helmert/Bursa-Wolf, 4-param 2D Site Calibration, Single Point Localization, Base Shift, CORS Shift, and optional Geoid grids (`.gtx` / ESRI ASCII `.asc`).
- **Complete 4-Tab + Side-Drawer Parity** across a tested 3-phase roadmap.

### Non-Goals
- **No vendor DRM/activation cracking or firmware flashing:** Vendor-locked menus (*Activate instrument*, *Upgrade firmware*, *My cloud disk* CHC) are replaced with practical license-free tools (*Receiver Drivers & Antenna Catalog*, *Raw Terminal*, *Local/External Sync*).
- **No proprietary IMU tilt sensor fusion in Phase 1:** Per user confirmation (*"Mode fix saja"*), Phase 1 targets vertical-pole RTK Fixed measurements.
- **No on-device RINEX 3.x binary converter:** Static recording triggers the receiver's internal recording (`.sth`/`.hcn`) via `#SIC` or Wi-Fi WebUI (with direct WebUI download over Wi-Fi/Hotspot) plus optional phone NMEA/raw diagnostic logging (clearly labeled as non-RINEX).
- **No iOS build & no merge with Geotaggingku.**

### Anti-Goals
- **Silent coordinate/datum drift:** Every geodetic projection, calibration, and COGO calculation must use `Double` precision verified by automated unit tests to < 1 mm accuracy.
- **Dropped RTK connections on screen lock:** GNSS & NTRIP must run in an Android **Foreground Service** (`connectedDevice|location`) with keep-alive and auto-reconnect.
- **Unreadable UI under tropical sun:** Crisp high-contrast typography and outdoor sunlight mode are mandatory.
- **Silent command failures:** Any rejected/unacknowledged serial command must surface clearly in the UI and Raw Terminal.

---

## 3. Constraints

1. **Verified Local Build Environment (Windows):**
   - JDK 17 (`C:\Program Files\Microsoft\jdk-17.0.21.103-hotspot`)
   - Android SDK (`C:\Users\wahyu\AppData\Local\Android\Sdk` — Platforms 34/35/36, Build-Tools 34.0.0/36.0.0/36.1.0)
   - `adb` (`C:\platform-tools\adb.exe`)
   - Gradle Wrapper (`gradlew.bat`) bundled inside the project (no global Gradle required).
2. **Android 12–15 Permissions:** Runtime requests for `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `POST_NOTIFICATIONS`, `CAMERA`, plus Foreground Service types `connectedDevice|location`.
3. **Offline-First & Zero Google Maps API Key *(Our Call)*:**
   - Every core survey, stakeout, Base/Rover UHF, COGO, and import/export workflow operates with zero internet.
   - Primary map view is a fast offline coordinate grid + vector/CAD canvas; optional imagery supports **local MBTiles import** (for pre-prepared blank-spot satellite/orthophoto maps) plus **user-configurable XYZ tile URLs with local disk caching** (e.g., OSM / Esri World Imagery)—zero Google Maps API key required.

---

## 4. Approaches Considered & Selected

*(Pure Web/PWA was excluded upfront because web browsers cannot open raw Android Bluetooth Classic SPP sockets, stream raw RTCM3 bytes, or run persistent background GNSS foreground services.)*

| Approach | Summary | Trade-offs | Decision |
|---|---|---|---|
| **1. Android Native (Kotlin + Jetpack Compose) — Dual-Mode Architecture, 3-Phase Delivery** | Pure native Android with Room SQLite, Foreground GNSS/NTRIP Service, direct `BluetoothSocket` RFCOMM + BLE + Wi-Fi TCP + WebUI Bridge, modular SOUTH/CHCNAV drivers, native Compose Canvas, shipped in 3 testable APK phases. | Android-only, but best Bluetooth Classic RTK stability, lightest APK for rugged field controllers, zero third-party BT plugin breakage on Android 14/15, fast path to real field testing. | **SELECTED by User** |
| **2. Flutter + Native Kotlin GNSS Engine** | Dart/Flutter UI bridged via Platform Channels to Kotlin Bluetooth/NTRIP/Foreground Service. | Possible future iOS UI sharing (though iOS blocks BT Classic SPP for legacy GNSS anyway), larger APK, dual-language complexity for real-time 1–10 Hz RTK streams. | Rejected |
| **3. Android Native — Big-Bang Single Release (~55 Screens at Once)** | Same stack, but building all ~55 screens before first testable APK. | Delays physical testing with SOUTH & CHCNAV i50+ receivers until late in development, increasing integration risk. | Rejected |

---

## 5. Architecture & Geodetic Invariants

### 5.1 Geodetic Data & Adjustment Pipeline *(Our Call — Industry Standard Invariants)*
To guarantee zero silent datum or elevation errors across all adjustment tools, the app enforces strict separation between **Measured GNSS Points** and **Fixed Grid/Design Points**:

1. **Storage Invariant:**
   - Every **Measured GNSS Point** (Topo, Control, Area, Verified, As-Staked) stores **immutable raw WGS84 `(Lat, Lon, EllipH)`**, antenna height, measure type (Vertical/Slant), APC offset, `receiverReducedHeight` flag, fix quality, HRMS/VRMS/PDOP, satellite count, diff age, **Base Session ID**, and timestamp.
   - Whenever Project CRS, Geoid, Site Calibration, Single Point Localization, Base Shift, or CORS Shift changes, all **Measured GNSS Points** dynamically recompute their local `(N, E, Z)`.
   - **Keyed-in / Imported Control, Design, and Stakeout Grid Points** store fixed `(N, E, Z)` and are never mutated by recalibration.

2. **Deterministic Transformation Pipeline (Strict Order):**
   - **Step 1 — Antenna Reduction:**
     If `receiverReducedHeight == false` (default for vertical-pole mode), reduce raw `EllipH` by `PoleHeight + APC_Offset` (calculating vertical component from slant height when slant mode is chosen). If `true`, skip height subtraction.
   - **Step 2 — Base / CORS Shift (WGS84/ECEF):**
     - If point/live stream uses **Base** and an active **Base Shift** exists for that Base Session (or globally), apply ECEF `(ΔX, ΔY, ΔZ)` translation (derived from known BM vs measured point or old vs new Base coordinates).
     - If source is **CORS/NTRIP** and an active **CORS Shift** exists, apply the stored CORS ECEF/datum shift.
   - **Step 3 — Datum Transform (Optional):**
     Apply 3-param or 7-param Bursa-Wolf Helmert transform if target datum ≠ WGS84/DGN95 (note: Indonesia DGN95 is geodetically equivalent to WGS84 at survey tolerances).
   - **Step 4 — Map Projection:**
     Project `(Lat, Lon)` to preliminary grid `(N0, E0)` using Karney/Krüger Transverse Mercator series (< 1 mm accuracy):
     - **UTM Zones 46N–54S** (`k0 = 0.9996`, `FE = 500000`, `FN = 0` North / `10000000` South)
     - **Indonesia TM-3° DGN95 Zones 46.1–54.2** (`k0 = 0.9999`, `FE = 200000`, `FN = 1500000`, `CM = 94.5° + 3° × zoneIndex`)
     - Custom Transverse Mercator / Local Grid.
   - **Step 5 — Horizontal Calibration (Mutually Exclusive):**
     Apply **either** 4-parameter 2D **Site Calibration** (Scale, Rotation, `ΔN`, `ΔE` around centroid) **or** **Single Point Localization** (`ΔN`, `ΔE` pure translation). Applying Single Point Localization sets a 1-point horizontal calibration rather than silently stacking on top of an older 4-param calibration.
   - **Step 6 — Vertical Adjustment (Geoid + Local Calibration Stack):**
     `Z = EllipH_reduced - N_geoid(optional) + ΔH_local_cal(optional)`
     - Default *(Our Call)*: **Ellipsoidal Height** (`N_geoid = 0`), with automatic `ΔH_local_cal` (constant offset for Single Point Localization, or inclined plane for ≥ 3-point Site Calibration) whenever the surveyor calibrates on local BM(s).
     - Optional **Geoid Grid** loader in *Localization packages* supporting standard **`.gtx`** (BIG INAGEOID2020 / EGM2008 format) and **ESRI ASCII `.asc`** grids (external import so the APK stays lean without tens of MB of bundled grids). No proprietary LandStar/SurvX binary `.loc`/`.cot` parsers are needed; calibration & CRS presets export/import in open JSON/ZIP format.

### 5.2 Layered App Modules
- **`core.geodesy`** *(Pure Kotlin, JVM unit-tested)*: Ellipsoids, Karney TM projection (UTM + TM-3° DGN95), Helmert 3/7-param, 4-param similarity, inclined vertical plane, `.gtx`/`.asc` bilinear geoid interpolator, Base/CORS ECEF shifts.
- **`core.cogo`** *(Pure Kotlin, JVM unit-tested)*: All 17+ COGO tools (Inverse, Gauss Area, Area Subdivision [hinge & parallel], Plot Deed & Bowditch Traverse, Transformation, Angle Conversion, Least-Squares 4/7-Param Solver, Point-to-Line, Offset Distance, Deflection, Rotation, 4x Intersections, Bisect Angle, Divide Line/Arc, Point Average, Delaunay TIN + Volumes, Road Horizontal/Vertical/Clothoid Alignment & Cross-Sections).
- **`core.gnss`** *(Android Foreground Service `GnssForegroundService`)*:
  - Transports: `BluetoothSppTransport`, `BleUartTransport`, `TcpSocketTransport` (with Hotspot gateway/peer scanner), `InternalGpsTransport`, `SimulatedRtkTransport`.
  - Parsers/Streams: `NmeaParser`, `Rtcm3FrameSnooper` (extracts Base Station ID & RTCM 1005/1006 ARP position to power **Warn if Base changes**), `NtripClient` (1.0/2.0 Rover download + Source Table + GGA uplink), `NtripSourceRelay` (Base RTCM3 push via phone internet).
  - Drivers: `UniversalNmeaDriver`, `SouthSicDriver`, `ChcNavDriver` (editable ASCII/OEM templates + NMEA wake command), `ReceiverWebUiBridge` (embedded WebView for `192.168.1.1` CHCNAV / `192.168.10.1` SOUTH / custom Hotspot IP), `RawTerminalBus`, `MockLocationBridge`.
  - **Voice & Audio Prompt Engine (`VoicePromptEngine`)** *(User Requested — Phase 1)*: Android `TextToSpeech` + `ToneGenerator` engine triggered by real-time GNSS & survey state transitions with configurable debounce/anti-spam cooldown (e.g., 2s state stability filter so rapid Float↔Fix flicker does not stutter):
    - **Connection events:** `"BT Success"` / `"Bluetooth tersambung"`, `"BT Disconnected"`, `"Wi-Fi Connected"`, `"CORS Connected"` / `"NTRIP tersambung"`, `"CORS Lost"`.
    - **RTK Fix status transitions:** `"No Signal"`, `"Single"`, `"DGPS"`, `"Float"`, `"Fix"` (RTK Fixed!), `"RTK Lost"`.
    - **Mode & Safety events:** `"Base Started"`, `"Rover Ready"`, `"Static Started"`, `"Warning: Base Changed"`, `"High PDOP / Out of Tolerance"`, `"Low Receiver Battery"`.
    - **Survey & Stakeout events:** `"Point Stored"` / `"Titik tersimpan"`, `"Averaging Complete"`, Stakeout directional/proximity calls (`"Closer"`, `"On Target"` + sonar beep pitch ramp).
    - **Configurable Modes:** `Voice (TTS)` / `Beep Only` / `Off`; Voice Pack selector (**Surveyor Short** `[BT Success, Single, Float, Fix]`, **Bahasa Indonesia**, or **English**); per-event checkboxes; speech rate & volume; **Test Voice** button.
- **`core.io`**:
  - Phase 1: CSV/TXT (custom column/delimiter mapper), ASCII DXF R12/R2000 (`POINT`, `LINE`, `LWPOLYLINE`, `POLYLINE`, `ARC`, `CIRCLE`, `TEXT`, `LAYER`), KML/KMZ, GeoJSON, full `.zip` Deployment Backup/Restore.
  - Phase 2: Streaming DXF upgrade (`BLOCK`/`INSERT` flattening, `MTEXT`, `SPLINE` tessellation, `3DFACE`) + Quadtree spatial index for 50,000+ entity BPN/AutoCAD drawings; ESRI Shapefile (`.shp/.shx/.dbf/.prj`); LandXML (TIN + Road Alignments including `<Spiral>`/`<CrossSects>`); HTML Field Survey Report.
- **`data.local`**: Room SQLite (`Project`, `CoordinateSystem`, `Calibration`, `BaseSession`, `SurveyPoint`, `LineArc`, `Surface`, `RoadAlignment`, `FeatureCode`, `Layer`, `PointImage`, `TrackLog`, `NtripProfile`, `ReceiverProfile`) + Jetpack DataStore (`AppSettings`).
- **`ui.*`**: Jetpack Compose Material 3 with original **"Field Precision"** design system (Deep Survey Teal `#0F766E`, Slate Navy `#1E293B`, Amber `#D97706`, Emerald FIXED `#16A34A`, Outdoor High-Contrast & Dark themes, Bilingual **Bahasa Indonesia / English** toggle — defaulting to **Bahasa Indonesia** *(Our Call)*).

---

## 6. Complete Feature & Menu Mapping (All 5 Screenshots)

### Top Live Status Bar & 4 Bottom Tabs
- **Top Live RTK Bar** (replaces plain "Click to connect"): Displays active receiver/mode, color-coded Fix badge (`FIXED` / `FLOAT` / `SINGLE` / `OFFLINE`), `HRMS / VRMS`, `Sats`, and Link status (`CORS` / `UHF` / `HOTSPOT` + RTCM age). Tapping opens **Connect / One-Click Fixed**.
- **4 Bottom Tabs:** `Project` | `Survey` | `Config` | `Tools` + Left Slide-Out Settings Drawer.

### Tab 1: `Project` (12 Menus + `More`)
| # | Reference Menu | TerraFix RTK Implementation | Phase |
|---|---|---|---|
| 1 | Projects | Create/open/duplicate/delete/search projects with CRS & point summary | Phase 1 |
| 2 | Coordinate system | WGS84, UTM, Indonesia TM-3° DGN95 presets, custom TM, Datum, Geoid, saved templates | Phase 1 |
| 3 | Single point localization | 1-BM local shift (`ΔN, ΔE, ΔH`) dynamically applied to measured points | Phase 1 |
| 4 | Points | Point Library (Survey/Control/Stake/Base/Input), filter/search, detail, edit, jump to Stakeout | Phase 1 |
| 5 | Lines/Arcs | Create & manage Polylines and Circular Arcs (from points, azimuth+dist, 3-pt arc) | Phase 1 |
| 6 | Surfaces | Delaunay TIN Surface builder from point groups / DXF `3DFACE` / LandXML | Phase 2 |
| 7 | Roads | Road Alignments (Tangent, Circular Arc, Clothoid Spiral, Parabolic Profile, Cross-Sections) *(Our Call)* | Phase 2 |
| 8 | Images | Lightweight field photo attachments linked to points (optional coordinate stamp) | Phase 1 |
| 9 | Codes | Feature Code Library with Indonesian cadastral/topo presets (Patok/BM, Batas, Jalan, Bangunan, dll.) | Phase 1 |
| 10 | Layers | Layer visibility, lock, color, active layer manager (Survey + CAD) | Phase 1 |
| 11 | Import | CSV/TXT, DXF, KML/KMZ, GeoJSON (Ph 1); Shapefile `.shp`, LandXML, advanced DXF blocks (Ph 2) | Phase 1 & 2 |
| 12 | Export | CSV/TXT, DXF, KML/KMZ, GeoJSON (Ph 1); Shapefile `.shp`, HTML Survey Report (Ph 2) | Phase 1 & 2 |
| + | More | Customize visible/pinned tiles and order on Project tab | Phase 1 |

### Tab 2: `Survey` (16 Menus + `More`)
| # | Reference Menu | TerraFix RTK Implementation | Phase |
|---|---|---|---|
| 1 | Map survey | Full-screen offline Grid + Vector/CAD Canvas + optional MBTiles/XYZ basemap + live crosshair + quick measure + linework | Phase 1 |
| 2 | Point survey | High-speed topo capture (large N/E/Z, Fixed-only gate, HRMS/VRMS/PDOP limit, antenna height, code bar, epoch average, volume-key store) | Phase 1 |
| 3 | Visual survey | *(Our Call — no ARCore/GMS dependency)* Phone Camera + Compass/Gyro Azimuth Crosshair + manual tape/laser distance offset + geotagged photo | Phase 2 |
| 4 | Control survey | Multi-epoch high-precision observation (configurable epochs, multi-round check, RMS stats, Fix-only gate) | Phase 2 |
| 5 | Verified survey | Double-occupation / known-BM verification with pass/fail ΔN/ΔE/ΔZ tolerance check | Phase 2 |
| 6 | Point stakeout | Map + Bullseye navigation, N/E or L/R/Fwd/Back cues, Cut/Fill ΔZ, voice/beep guidance, auto-next, store as-staked | Phase 1 |
| 7 | Line/Arc stakeout | Real-time Station/Chainage, Left/Right perpendicular offset, Cut/Fill along polyline/arc | Phase 1 |
| 8 | Surface stakeout | Live Cut/Fill elevation guidance over selected TIN surface | Phase 2 |
| 9 | Area survey | Live perimeter walk/pick with real-time Area (m²/Ha), Perimeter, closure preview | Phase 1 |
| 10 | CAD view | Interactive 2D DXF viewer with Quadtree spatial culling (50k+ entities), layer toggle, snap vertex/line directly to Stakeout/Inverse *(Our Call)* | Phase 2 |
| 11 | Road stakeout | Centerline station/offset, superelevation cross-section & design Cut/Fill | Phase 2 |
| 12 | Site calibration | Multi-point (≥ 3–4 BM) 4-param horizontal + vertical plane calibration with mm residual table & point toggle | Phase 1 |
| 13 | Base shift | Per-session or global Base shift (by known BM or old/new Base coords) | Phase 1 |
| 14 | CORS shift | Compute & store CORS-to-local BM shift parameters | Phase 1 |
| 15 | Sideslope stakeout | Iterative Cut/Fill catch-point (hinge/toe/top) slope stakeout | Phase 2 |
| 16 | Foundation stakeout | Building axis/column grid generator & corner/pile stakeout | Phase 2 |
| + | More | Customize shortcuts + Continuous Track Survey & Offset Capture | Phase 1 & 2 |

### Tab 3: `Config` (9 Menus + `More`)
| # | Reference Menu | TerraFix RTK Implementation | Phase |
|---|---|---|---|
| 1 | Connect to instruments | BT Classic SPP, BLE, Wi-Fi TCP (with Hotspot scan), Internal GPS, RTK Simulator + Brand Driver picker (`Universal`, `SOUTH #SIC`, `CHCNAV i50+`, `Custom`) | Phase 1 |
| 2 | One-Click fixed | Single-tap sequence: connect saved receiver → launch saved NTRIP/CORS or UHF Rover profile → live step indicator to `FIXED` | Phase 1 |
| 3 | GNSS rover | Datalink: Phone NTRIP/CORS (Source Table, auto-GGA, InaCORS presets), Internal UHF Radio (channel/freq/protocol/power), or Hotspot/WebUI quick-config; elevation mask, constellations, antenna height/catalog, IMU safety toggle | Phase 1 |
| 4 | GNSS base | Base Startup (Known Point / Auto-Average), RTCM 3.2/3.0, Internal UHF Radio, Phone-Relay NTRIP Server Push, OR Receiver Hotspot/WebUI Bridge | Phase 1 |
| 5 | GNSS static recording | Start/Stop receiver static recording (via `#SIC` or Receiver WebUI Bridge + direct file download link over Wi-Fi/Hotspot) + local NMEA/raw diagnostic capture | Phase 1 |
| 6 | Instrument info | Live Skyplot + SNR bars (GPS/GLO/BDS/GAL), RTCM age/rate, Base ID & distance, Battery/Serial/FW (when driver supports) | Phase 1 |
| 7 | Activate instrument | *(License-Free Replacement)* **Drivers, Antenna Catalog & WebUI Bridge**: manage CHCNAV i50+ / SOUTH antenna offsets, editable command profiles, and 1-tap Receiver WebUI (`192.168.1.1` / `192.168.10.1` / custom Hotspot IP) | Phase 1 |
| 8 | Upgrade | *(License-Free Replacement)* **Raw NMEA / RTCM Terminal**: live RX/TX ASCII & Hex viewer, manual command sender, NMEA wake helper, save trace log for Phase 3 receiver tuning | Phase 1 |
| 9 | Advanced | Mock Location provider bridge (feed RTK to other Android apps), PDOP/HRMS alerts, BT auto-reconnect/keep-alive, receiver reset commands | Phase 1 |
| + | More | Customize Config shortcuts | Phase 1 |

### Tab 4: `Tools` (17 COGO Menus + `More`)
- **Phase 1 Core Tools (4):** `Inverse`, `Area`, `Transformation`, `Angle conversion`.
- **Phase 2 Full COGO Suite (13 + `More`):** `Map adjustment`, `Volumes`, `Plot deed`, `Area subdivision` (hinge & parallel parcel split), `Parameter calculation` (4-param & 7-param), `Point to line dist.`, `Offset distance`, `Deflection`, `Rotation`, `Intersection` (4 modes), `Bisect angle`, `Divide line`, `Point average`, `More` (customize shortcuts).

### Side Navigation Drawer (Settings & Utilities)
- **Local Operator Profile** (editable name & avatar, zero login/license) + Active Project quick switcher.
- **Software settings:** Units, coordinate order (`N,E,Z` / `E,N,Z`), survey tolerances (default Fixed-only), auto-naming, keep-screen-on, volume-key measure button, Language (**Bahasa Indonesia / English**).
- **Deployment backup and restore:** Portable `.zip` export/import of all projects, CRS, NTRIP, receiver profiles, codes, and settings.
- **Interface style:** Modern Grid / Compact List / Outdoor High-Contrast Sunlight Mode + Light/Dark theme.
- **Audio prompt:** Full `VoicePromptEngine` (Android TTS + sonar beeps) with 3 voice packs — **Surveyor Short** (`"BT Success"`, `"Single"`, `"Float"`, `"Fix"`, `"CORS Connected"`, `"Point Stored"`, `"Base Changed"`), **Bahasa Indonesia**, and **English** — plus `Voice / Beep / Off` mode, per-event toggles, flicker debounce, and Test Voice button.
- **Warn if Base changes (Toggle):** Monitors RTCM Base ID & 1005/1006 ARP coordinates and alerts visually + audibly if Base changes/shifts.
- **Local / External Sync** *(replaces vendor Cloud Disk)*: Export/share bundles via Android Storage Access Framework / Drive / WhatsApp.
- **Team Share** *(replaces vendor Collaborative Work)*: Offline QR / JSON / ZIP sharing of control points, CRS, NTRIP profiles, and Base setup.
- **Upload position (Toggle):** Opt-in webhook/TCP telemetry to user's own URL (disabled by default).
- **Localization packages:** Import/manage `.gtx`/`.asc` Geoid grids, Indonesian CRS presets, and JSON calibration files.
- **Record track (Toggle):** Background/foreground GPX/CSV track logger by time or distance interval.
- **Field Guide** *(replaces vendor Video Help)*: Offline quick guide for CHCNAV i50+ / SOUTH Bluetooth, Hotspot/WebUI, NTRIP/InaCORS, and TM-3°.
- **Show quick-access float button (Toggle):** Draggable edge button for quick jump to GNSS Status / Raw Terminal / Measure.
- **Diagnostics & Export Log** *(replaces vendor Feedback)*: Export crash/session/NMEA trace logs.

---

## 7. Phased Delivery Plan

1. **Phase 1 — Field-Ready Core APK:**
   - Complete app shell (4 tabs + side drawer + customizable grid + original Teal/Amber Field Precision UI + ID/EN switch).
   - `core.geodesy` (WGS84, UTM, TM-3° DGN95, Helmert, Site Calibration, Localization, Base/CORS shift, `.gtx`/`.asc` Geoid) + comprehensive JVM unit tests (< 1 mm verification).
   - `core.gnss` (`GnssForegroundService`, BT SPP, BLE, Wi-Fi TCP + Hotspot scan, Internal GPS, RTK Simulator, NMEA parser, NTRIP Client + Base NTRIP Push + RTCM Base-change monitor, `SOUTH #SIC` driver, `CHCNAV i50+` driver + Embedded Wi-Fi WebUI Bridge, Raw Terminal, Mock Location bridge, and full `VoicePromptEngine` announcing BT Success / Single / Float / Fix / CORS / Base / Point Stored / Stakeout cues).
   - Full `Config` tab, Core `Project` tab (incl. CSV/DXF/KML/GeoJSON I/O), Core `Survey` tab (Map/Point/Area Survey, Point/Line Stakeout, Site Calibration, Base/CORS Shift), Core `Tools` (Inverse, Area, Transformation, Angle Conversion), and Side Drawer Settings (incl. TTS Audio, Base Warning, Track Recorder, ZIP Backup/Restore).
   - **Deliverable:** Tested, installable `.apk` ready for immediate field validation on user's SOUTH & CHCNAV i50+ receivers.
2. **Phase 2 — Full COGO, CAD & Engineering Suite:**
   - All 13 remaining COGO tools in `Tools` (with JVM unit tests), streaming DXF + Quadtree `CAD View` (50k+ entities, `BLOCK`/`INSERT`, `MTEXT`, `SPLINE`), `Surfaces` (TIN) + `Volumes` + `Surface Stakeout`, `Roads` (Clothoid/Parabolic/Cross-Sections) + `Road/Sideslope/Foundation Stakeout`, `Control/Verified/Visual Survey`, Shapefile (`.shp`), LandXML, and HTML Field Report.
3. **Phase 3 — Physical Hardware Tuning:**
   - Refine SOUTH & CHCNAV i50+ serial command templates and WebUI shortcuts using real Raw Terminal traces captured from the user's receivers.

---

## 8. What's Left to the Builder

- Exact Gradle/Kotlin/Compose dependency versions, Gradle Wrapper setup, manual lightweight DI (`AppContainer`), and Room schema migrations.
- Pure-Compose offline grid/vector/MBTiles/XYZ canvas engine implementation details.
- Exact implementation of Karney Transverse Mercator series, Delaunay triangulation, Bowditch adjustment, Quadtree CAD culling, and DXF/Shapefile/LandXML codecs (all verified by automated unit tests).
- Custom Compose vector icon set aligned to the Field Precision Teal/Amber identity (visually distinct from LandStar 8).
