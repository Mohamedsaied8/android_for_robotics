# RC Navigator

A GPS navigation app for cars running Android Automotive (Android 17).
It shows a map, finds a route, tells you the next turn, and shows the car's speed.
While the car is moving, you can't type a new destination (to keep the driver safe).

Robotics Corner · Author: Mohamed Saied

![Demo: open the app, get GPS, pick a destination, drive](docs/media/demo.gif)

▶ [Watch the demo video (MP4, 36 s)](docs/media/demo.mp4)

---

## The steps at a glance

![Steps from getting the code to driving with the app](docs/media/flow.svg)

---

## What you need

- A Linux PC (Ubuntu 22.04 or 24.04)
- About **400 GB** of free disk space (Android source + build)
- **32 GB RAM** or more (64 GB builds faster)
- KVM turned on, so the emulator can run. Check with:

  ```bash
  ls /dev/kvm
  ```

  If you see `/dev/kvm`, you are good.
- The Cuttlefish host tools. Follow Google's guide:
  <https://source.android.com/docs/devices/cuttlefish/get-started>

---

## Step 1: Get the code

**1.1 Get Android 17 (AOSP).** Skip this if you already have it.

```bash
mkdir ~/A17 && cd ~/A17
repo init -u https://android.googlesource.com/platform/manifest -b android17-release
repo sync -c -j8
```

This downloads a lot. It can take several hours.

**1.2 Get this app** into the `vendor` folder of the Android tree.
Pick **one** of the two ways:

**Way A: git clone (simplest)**

```bash
cd ~/A17
git clone -b develop https://github.com/Mohamedsaied8/android_for_robotics.git \
    vendor/roboticscorner/apps/RCNavigation
```

**Way B: let `repo` manage it**

Create the file `~/A17/.repo/local_manifests/roboticscorner.xml`:

```xml
<manifest>
  <remote name="rc" fetch="https://github.com/Mohamedsaied8/" />
  <project name="android_for_robotics" remote="rc" revision="develop"
           path="vendor/roboticscorner/apps/RCNavigation" />
</manifest>
```

Then run:

```bash
cd ~/A17
repo sync vendor/roboticscorner/apps/RCNavigation
```

**1.3 Add the app to the car image.** Open
`device/google/cuttlefish/vsoc_x86_64_only/auto/aosp_cf.mk` and add this line:

```make
PRODUCT_PACKAGES += RCNavigation
```

---

## Step 2: Build the image

```bash
cd ~/A17
source build/envsetup.sh
lunch aosp_cf_x86_64_auto trunk_staging userdebug
m
```

- The first build takes a few hours. Later builds are much faster.
- If your PC runs out of memory, use `m -j8` instead of `m`.
- To build only the app: `m RCNavigation`

When it finishes, the app is here:
`out/target/product/vsoc_x86_64_only/system_ext/priv-app/RCNavigation/RCNavigation.apk`

---

## Step 3: Start the car emulator (Cuttlefish)

In the same terminal (after `lunch`):

```bash
launch_cvd --daemon
adb wait-for-device
```

Wait until Android has fully started. This command prints `1` when it is ready:

```bash
adb shell getprop sys.boot_completed
```

To see the screen, open <https://localhost:8443> in Chrome and click **cvd-1**.

To stop the emulator later: `stop_cvd`

---

## Step 4: Give the car a GPS position

The emulator has no real GPS. We give it a fake position (Tahrir Square, Cairo).
**Do this before you open the app.**

```bash
adb root
adb shell cmd location set-location-enabled true --user 10
adb shell cmd location providers add-test-provider gps
adb shell cmd location providers set-test-provider-enabled gps true
adb shell cmd location providers set-test-provider-location gps --location 30.0444,31.2357
```

`--user 10` is the driver's account on Android Automotive.
The numbers are `latitude,longitude`.

---

## Step 5: Set the routing server

The app asks an [OSRM](https://project-osrm.org/) server for the route.
For a quick test, use the public demo server:

```bash
adb shell setprop persist.rc.osrm_url https://router.project-osrm.org
```

The public server is only for testing. For real use, run your own OSRM server and put its
address here instead (for example `http://192.168.1.10:5000`).

---

## Step 6: Open the app and pick a destination

Open **RC Navigator** from the app list, or run:

```bash
adb shell am start -n com.roboticscorner.navigator/.MainActivity
```

1. The banner says **GPS OK. Choose a destination.** and the map zooms to your position.
2. **Press and hold** a place on the map for about 1 second.
3. A blue route appears.

---

## Step 7: Pretend to drive

These commands tell the car it is in **Drive** and moving at **15 m/s** (54 km/h):

```bash
adb shell cmd car_service inject-vhal-event 0x11400400 0 8     # gear = DRIVE
adb shell cmd car_service inject-vhal-event 0x11600207 0 15    # speed = 15 m/s
```

Now:

- The speed box shows the speed in km/h.
- The banner shows the next turn, the distance to it, and the km left.
- The hint says **Destination entry is disabled while driving**.

To stop, set the speed back to 0 and the gear to Park:

```bash
adb shell cmd car_service inject-vhal-event 0x11600207 0 0
adb shell cmd car_service inject-vhal-event 0x11400400 0 4     # gear = PARK
```

---

## Check that it works

Run these commands. Your output should look like this:

![adb output showing the app is installed, has its permissions, and is on screen](docs/media/06_adb_check.png)

| Command | What it proves |
|---|---|
| `adb shell pm path com.roboticscorner.navigator` | The app is in the image, in `system_ext/priv-app` |
| `adb shell dumpsys package com.roboticscorner.navigator \| grep -oE "(FINE_LOCATION\|CAR_SPEED): granted=true" \| sort -u` | Location and speed permissions were given automatically |
| `adb shell dumpsys activity activities \| grep topResumedActivity` | RC Navigator is the app on screen (`u10` = driver) |
| `adb shell pidof com.roboticscorner.navigator` | The app is running (prints its process ID) |

The full output is in [docs/adb_check.txt](docs/adb_check.txt).

---

## Screenshots

| 1. Car home screen | 2. App opened, no GPS yet | 3. GPS OK |
|---|---|---|
| ![Android Automotive home screen](docs/media/01_home.png) | ![Waiting for GPS fix](docs/media/02_waiting_fix.png) | ![GPS OK, map zoomed to Cairo](docs/media/03_gps_ready.png) |

| 4. Route planned | 5. Driving | 6. adb check |
|---|---|---|
| ![Blue route on the map](docs/media/04_route.png) | ![Turn banner, 57 km/h, entry locked](docs/media/05_driving.png) | ![adb output](docs/media/06_adb_check.png) |

---

## Problems and fixes

| What you see | What to do |
|---|---|
| `lunch` says it can't find the product | Use spaces, not dashes: `lunch aosp_cf_x86_64_auto trunk_staging userdebug` |
| The banner stays on **Waiting for GPS fix…** | Do Step 4 again. Run the last command (`set-test-provider-location`) 2–3 times. |
| The map shows California, not Cairo | The app started before the fake GPS. Do Step 4, then close and open the app again. |
| **No route: …** | Check Step 5. Make sure the destination is on land and not too far away. |
| The map is empty (no streets) | The emulator has no internet. The map tiles come from `tiles.openfreemap.org`. |
| A gray "This screen is for showing initial user notice…" box | That's a normal Android test screen. Tap **Dismiss for now**. |

---

## Change the code and test it quickly

You don't need to rebuild the whole image after a small change:

```bash
m RCNavigation
adb root && adb remount
adb sync system_ext
adb reboot
```

The first time you run `adb remount`, it asks you to reboot. Reboot, then run `adb root && adb remount` again.

---

## What's in this folder

| Path | What it is |
|---|---|
| `Android.bp` | Tells the Android build how to build the app (a privileged system app) |
| `AndroidManifest.xml` | App name, permissions, and "safe to use while driving" flag |
| `default-permissions-rcnavigator.xml` | Gives location and speed permissions at first boot |
| `proguard.flags` | Rules that keep the map library's classes when the app is shrunk |
| `libs/` | Map and network libraries that Android doesn't include (see [libs/README.md](libs/README.md)) |
| `src/.../navigator/` | The Kotlin code: `MainActivity`, `NavEngine`, `OsrmClient`, `CarSignals`, `GeoMath` |
| `res/` | Screen layout and text |
| `docs/` | Screenshots, demo video and the adb check output |

---

## Record your own demo

```bash
# Find the main screen ID (the first number)
adb shell dumpsys SurfaceFlinger --display-id

# Screenshot
adb shell screencap -p -d <screen-id> /sdcard/shot.png && adb pull /sdcard/shot.png

# Video (up to 40 seconds)
adb shell screenrecord --display-id <screen-id> --time-limit 40 /sdcard/demo.mp4
adb pull /sdcard/demo.mp4

# Make a GIF for the README
ffmpeg -i demo.mp4 -vf "fps=8,scale=720:-1" demo.gif
```

---

## How we work (branching)

1. Make a new branch from `develop` named `<your initials>_<feature>`, for example `ms_reroute_fix`.
2. Every commit message says what changed and has the ticket number or link.
3. Open a **draft** pull request into `develop` while you work. Mark it **Ready for review** when done
   and send the link to the code owner.
4. A pull request is merged only with tests (unit, integration, or manual), a green CI, and nothing
   else broken.
