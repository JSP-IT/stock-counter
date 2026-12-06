# Dependency license review

Stock Counter is released under the [MIT License](../LICENSE). Before choosing MIT, the licenses of everything
that is distributed in the APK were reviewed: the libraries on the release runtime classpath, including the
native code some of them contain.

## How it is checked

`./gradlew checkLicenses` reads the license of every library in the release APK from its Maven POM (following
parent POMs), writes the list to `app/build/reports/licenses.txt`, and fails if a license is not on the allow list
(Apache, MIT, BSD, public domain). It also fails if the notice shown in the app
(`app/src/main/assets/third-party-licences.txt`, **Settings → Open-source licences**) does not list exactly
those libraries; `./gradlew updateLicenceNotice` regenerates it. CI runs the check on every change.

## Result for v0.1.0

| License | Libraries | Compatible with MIT distribution |
| --- | --- | --- |
| Apache-2.0 | 167: AndroidX (Activity, AppCompat, Core, Lifecycle, Navigation, Room, SQLite, CameraX and others), Jetpack Compose (runtime, UI, foundation, Material 3, icons), Kotlin standard library, kotlinx-coroutines, zxing-cpp, Guava, Dagger, JSpecify, Error Prone annotations | Yes; the license text is included in the app's notice |
| Apache-2.0 and BSD-3-Clause | 1: `androidx.camera:camera-core` | Yes |
| MIT | 1: `org.checkerframework:checker-qual` (annotations) | Yes; its copyright notice is included in the app's notice |

Libraries with native code:

- **zxing-cpp** (`io.github.zxing-cpp:android`, Apache-2.0): the barcode reader, a C++ library with a Kotlin
  wrapper, built for arm64-v8a, armeabi-v7a, x86 and x86_64.
- **CameraX** and **Compose graphics** (Apache-2.0): small JNI helpers for image processing.

There are no copyleft (GPL, LGPL, AGPL, MPL) or unknown licenses among the libraries. No Google Play services,
Firebase, ML Kit or other proprietary SDKs are used. Test and build tools (JUnit, Robolectric, Roborazzi, the
Compose test library, the Gradle plugins, KSP and the Room compiler) are not distributed in the APK.

## Assets

- The app icon, the colours and the sample product lists were made for this project and are covered by the MIT
  License.
- The interface icons are Material Symbols from `androidx.compose.material:material-icons-extended`
  (Apache-2.0).
