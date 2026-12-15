# Third-party libraries (RCNavigation)

Prebuilts that AOSP doesn't ship, downloaded from Maven Central and checked against its SHA-1 files.
Everything else (androidx, kotlin-stdlib, kotlinx.coroutines, gson, okio) comes from the AOSP tree.

| Module | Artifact | Version | License | Maintainer |
|---|---|---|---|---|
| `rc-maplibre-android-sdk-opengl` | `org.maplibre.gl:android-sdk-opengl` | 13.7.1 | BSD (per POM) | TBD |
| `rc-maplibre-android-gestures` | `org.maplibre.gl:maplibre-android-gestures` | 0.0.4 | BSD (per POM) | TBD |
| `rc-maplibre-android-sdk-geojson` | `org.maplibre.gl:android-sdk-geojson` | 6.0.1 | Apache-2.0 | TBD |
| `rc-maplibre-android-sdk-turf` | `org.maplibre.gl:android-sdk-turf` | 6.0.1 | Apache-2.0 | TBD |
| `rc-okhttp4` | `com.squareup.okhttp3:okhttp` | 4.12.0 | Apache-2.0 | TBD |
| `rc-timber` | `com.jakewharton.timber:timber` | 5.0.1 | Apache-2.0 | TBD |

The MapLibre AAR was trimmed to the `x86_64` and `arm64-v8a` native libraries:

```bash
zip -d android-sdk-opengl-13.7.1.aar 'jni/armeabi-v7a/*' 'jni/x86/*'
```

To upgrade a library, replace the file, update the file name in `Android.bp` and this table, and check
the new version's POM for any change in its dependencies.
