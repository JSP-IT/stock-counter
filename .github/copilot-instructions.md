# Instructions for developers and AI agents

Stock Counter is an Android app (Kotlin, Jetpack Compose, Room) for stock counts from CSV product lists, with an
optional equipment count for Equipment Checkout. It is one of the JSP-IT Business Suite apps.

## Build and test

```bash
./gradlew testDebugUnitTest            # all tests on the JVM (Robolectric), no emulator needed
./gradlew lint testDebugUnitTest checkLicenses assembleRelease   # what CI runs
```

JDK 21 and the Android SDK are needed. Details: [CONTRIBUTING.md](../CONTRIBUTING.md).

## Lasting rules

- **Works alone.** Every feature except the equipment count works without the suite, an account or a network.
  Never make counting depend on a server.
- **Operating modes**: standalone, offline and suite-integrated. Do not add a server, sync between phones, a
  command-line version or a PWA without a decision by the maintainers.
- **Data**: this app owns its stock counts. Equipment Checkout owns the equipment items and the recorded counts. No
  shared database and no two-way sync.
- **Sending is one way and happens once**: a result is fixed at the first try and every retry sends the same body
  with the same `Idempotency-Key` (`EquipmentRepository.prepareSend`).
- **One gate for the network**: all requests go through `HttpTransport` in `suite/Http.kt`, HTTPS only, without
  redirects. No network code outside the package `suite`. There is no `ISOLATED_MODE` in a phone app: everything is
  off until the person sets up equipment counting, and `SuiteIntegration.remove()` turns it off again.
- **Credentials** go only to the address they were given for (`SuiteIntegration.accessToken`), are encrypted with
  `SecureStore`, and are never logged or shown.
- **No** telemetry, crash reporting, Google Play services, or content loaded from the web.
- **Integrations are optional** and are never advertised in the app or the README before they exist.
- **Permissions**: do not add one without a decision. The camera is asked for only when the scanner is opened.
- **Quantities and money** are whole thousandths and cents, never `Float` or `Double`.
- **Texts** in English (`values/strings.xml`) and Finnish (`values-fi/strings.xml`), always both.
- **Accessibility**: large touch targets, content descriptions, never colour alone. Check the light and dark themes.
- **Released database schemas** are never edited: a new version needs a migration and a test.

## In the same change

- Tests for the changed behaviour, and a line under *Unreleased* in [CHANGELOG.md](../CHANGELOG.md).
- When a mode, an integration or its data changes: the README sections *Operating Modes and Deployment Options* and
  *Integrations with other JSP-IT applications* with their tables, and the suite's registry (`internal/modules` in
  [jsp-business-suite](https://github.com/JSP-IT/jsp-business-suite)).
- Commit messages are plain English sentences, with no `Co-authored-by` or AI attribution lines.

## Rules of the whole suite

- [New app checklist](https://github.com/JSP-IT/jsp-business-suite/blob/main/docs/new-app-checklist.md)
- [Operating modes](https://github.com/JSP-IT/jsp-business-suite/blob/main/docs/operating-modes.md)
- [Data ownership](https://github.com/JSP-IT/jsp-business-suite/blob/main/docs/data-ownership.md)
- [Integration contract](https://github.com/JSP-IT/jsp-business-suite/blob/main/docs/integration.md)
