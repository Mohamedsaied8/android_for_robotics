# RC Navigator — Automotive GPS Navigation (Android 17)

Robotics Corner · Author: Mohamed Saied

A distraction-optimized navigation app for Android Automotive OS. It shows a MapLibre map with
the live GNSS position, plans routes with OSRM, gives a turn-by-turn banner, displays VHAL speed,
falls back to dead reckoning when the GPS fix drops, and only allows destination entry while parked
(Car UX restrictions).

| | |
|---|---|
| Package | `com.roboticscorner.navigator` |
| Soong module | `RCNavigation` (privileged, `system_ext`) |
| Map | MapLibre Android `org.maplibre.gl:android-sdk-opengl:13.7.1`, tiles from OpenFreeMap (no API key) |
| Routing | OSRM: `persist.rc.osrm_url` if set, else `@string/osrm_url` (`http://192.168.1.10:5000`) |
| Car APIs | `CAR_SPEED` (VHAL), `CarUxRestrictionsManager` |

## Demo

Demo recording and screenshots are coming. See "Recording the demo" below for how they're captured.
Once the files are in `docs/media/`, uncomment this block:

<!--
![Demo](docs/media/demo.gif)

| Waiting for fix | Route planned | Driving (entry locked) |
|---|---|---|
| ![](docs/media/01_waiting_fix.png) | ![](docs/media/02_route.png) | ![](docs/media/03_driving.png) |
-->

## Repository layout

| Path | What it is |
|---|---|
| `Android.bp` | `android_app` `RCNavigation`, built from source: platform-signed, privileged, `system_ext`, native libs kept uncompressed in the APK |
| `proguard.flags` | R8 rules: keeps `InnerClasses`/`EnclosingMethod` and the MapLibre/OkHttp classes that `libmaplibre.so` calls by name |
| `libs/` | Third-party prebuilts AOSP doesn't ship (MapLibre, OkHttp 4, Timber, GeoJSON/Turf), with versions, licenses and upgrade steps in [`libs/README.md`](libs/README.md) |
| `AndroidManifest.xml` | Automotive feature, location/speed permissions, `CAR_LAUNCHER`, distraction-optimized activity |
| `default-permissions-rcnavigator.xml` | Grants location + `CAR_SPEED` at first boot |
| `src/.../navigator/` | `MainActivity`, `NavEngine` (maneuvers, off-route), `OsrmClient`, `CarSignals` (GNSS/VHAL/UX flows), `GeoMath` |
| `res/` | Layout (map + banner/speed/hint overlays) and strings |

## How to build

The app is built by Soong inside the AOSP 17 tree. You don't need Gradle or a prebuilt APK. It
lives at `vendor/roboticscorner/apps/RCNavigation`. androidx, kotlinx.coroutines and `android.car`
come from the tree. Everything else is in `libs/`.

`RCNavigation` is already listed in `PRODUCT_PACKAGES` for:

- `device/google/cuttlefish/vsoc_x86_64_only/auto/aosp_cf.mk` (Cuttlefish Auto)
- `device/google/trout/aosp_trout_arm64.mk` (Trout)

For another product, add:

```make
PRODUCT_PACKAGES += RCNavigation
```

Build:

```bash
source build/envsetup.sh
lunch aosp_cf_x86_64_auto trunk_staging userdebug
m RCNavigation        # just the app
m                     # full image
```

The app ends up at `out/target/product/vsoc_x86_64_only/system_ext/priv-app/RCNavigation/RCNavigation.apk`
(about 14 MB, x86_64 `libmaplibre.so` inside).

## How to run

### Cuttlefish Auto

```bash
launch_cvd --daemon
adb wait-for-device
adb shell am start -n com.roboticscorner.navigator/.MainActivity
```

Quick iteration without reflashing:

```bash
m RCNavigation && adb root && adb remount && adb sync system_ext && adb reboot
```

Point it at your OSRM server without rebuilding:

```bash
adb shell setprop persist.rc.osrm_url http://<host>:5000
adb shell am force-stop com.roboticscorner.navigator
```

A self-hosted OSRM for Egypt (Docker) is in `rc-android17-gps-nav/routing/`.

### Feeding a GPS position

The app does nothing until it gets a fix ("Waiting for GPS fix…").

- **Cuttlefish:** use a test location provider. `adb emu geo fix` only works on the goldfish
  emulator, not on Cuttlefish. The AAOS driver is user 10.

  ```bash
  adb root
  adb shell cmd location set-location-enabled true --user 10
  adb shell cmd location providers add-test-provider gps
  # If that fails with a SecurityException naming a UID:
  #   adb shell appops set <UID> android:mock_location allow   and repeat the line above
  adb shell cmd location providers set-test-provider-enabled gps true
  adb shell cmd location providers set-test-provider-location gps --location 30.0444,31.2357   # lat,lon (Cairo)
  ```

  Run `set-test-provider-location` again with new coordinates to move the car. The same steps
  are in `rc-android17-gps-nav/tools/test_provider.sh`.
- **Raspberry Pi + UART GPS:** see the GNSS HAL in `rc-android17-gps-nav/gnss/`.

### Using it

1. Wait for the blue location puck.
2. **Long-press** the map to choose a destination (works only while parked).
3. The route is drawn and the banner shows the next maneuver, distance and km left.
4. While driving, destination entry is locked and the hint shows it. If you leave the route, it
   reroutes once.

Simulate speed / gear on Cuttlefish to see the driving state:

```bash
adb shell cmd car_service inject-vhal-event 0x11600207 0 20      # PERF_VEHICLE_SPEED = 20 m/s
adb shell cmd car_service inject-vhal-event 0x11400400 0 8       # GEAR_SELECTION = DRIVE
```

## Recording the demo

```bash
mkdir -p docs/media
# Cuttlefish Auto has several displays; pick the main one with -d
D=$(adb shell dumpsys SurfaceFlinger --display-id | head -1 | grep -oE 'Display [0-9]+' | cut -d' ' -f2)
adb shell screencap -p -d $D /sdcard/01_waiting_fix.png && adb pull /sdcard/01_waiting_fix.png docs/media/
adb shell screenrecord --time-limit 60 /sdcard/demo.mp4     # Ctrl+C to stop early
adb pull /sdcard/demo.mp4 docs/media/
ffmpeg -i docs/media/demo.mp4 -vf "fps=10,scale=960:-1" docs/media/demo.gif
```

Keep the GIF under ~10 MB so GitHub renders it inline.

## Contributing

We follow the Robotics Corner branching strategy:

1. Branch from `develop` as `<initials>_<feature_name>`, e.g. `ms_reroute_fix`. Open the PR against `develop`.
2. Every commit message says what changed and includes the ticket number or link.
3. Open a **draft** PR while you're working, mark it **Ready for review** when it's done, and send
   the PR link to the code owner.
4. A PR is merged only with tests (unit, component integration, or manual acceptance), a green
   CI, and no regressions.
5. Never add AI/tool signatures (e.g. `Co-Authored-By` lines for AI assistants) to commit messages.
