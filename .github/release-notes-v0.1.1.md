A security update of Stock Counter. Updating is recommended.

## Security

- **Guava 33.8.0:** the Guava library, which comes into the app through the camera library CameraX, is raised from 33.3.1 to 33.8.0 to fix a known vulnerability (GHSA-xxph-c9ww-hj94). The newer Guava no longer brings `checker-qual` and `jsr305` into the app, so they are removed from the open-source licence notice.

## Changed

- CI now checks the app's runtime dependencies for known vulnerabilities with OSV-Scanner.

## Installation

Requires Android 8.0 or later. Download the APK below on your phone, open it and allow the install. The app is not in Google Play. Verify the download with `SHA256SUMS`.
