# Contributing

Thank you for helping to improve Stock Counter. Bug reports, translations, documentation and code are all
welcome.

## Reporting issues

- Search the existing issues first.
- For bugs, describe what you did, what you expected and what happened, and include the app version, the Android
  version and the device. For import problems, attach a small CSV file that shows the problem (remove anything
  confidential). For scanning problems, tell the barcode type and, if you can, attach a photo of the code.
- Report security problems privately as described in [SECURITY.md](SECURITY.md), not in public issues.

## Development setup

Requirements: JDK 21 and the Android SDK with platform `android-37.2` and build tools 37 (Android Studio installs
them). The Gradle wrapper downloads Gradle.

```bash
./gradlew installDebug                 # install on a connected phone or emulator
./gradlew testDebugUnitTest            # all tests on the JVM (Robolectric), no emulator needed
```

The debug and release builds have the same application id, so uninstall one before installing the other.

## Before you open a pull request

```bash
./gradlew lint testDebugUnitTest checkLicenses assembleRelease
```

CI runs the same. If you change the user interface, render the screenshots with
`./gradlew testDebugUnitTest -Pscreenshots --tests "*ScreenshotTest*"` and include the updated images in
`docs/screenshots`. The same run renders the Finnish versions, with the same data in Finnish, into
`docs/screenshots/fi` under the same file names.

## Guidelines

The lasting rules of the app, for people and for AI agents, are in
[.github/copilot-instructions.md](.github/copilot-instructions.md); [AGENTS.md](AGENTS.md) points to the same file.

- **Small, focused pull requests** with a clear description of the change and why it is needed.
- **Tests:** add or update tests with every behaviour change. Counting rules and CSV handling have unit tests in
  `app/src/test`; the counting workflows have Compose UI tests in `CountingFlowTest`.
- **Quantities and money:** use `Quantity` (whole thousandths) and cents, never `Float` or `Double`.
- **Database changes:** bump the Room database version, add a migration and commit the exported schema in
  `app/schemas`. Never edit a released schema.
- **Translations:** every user-visible text is a string resource in both `values/strings.xml` (English) and
  `values-fi/strings.xml` (Finnish). Format numbers with the app's locale helpers.
- **Accessibility:** large touch targets, content descriptions for icons, and never colour alone to show a status.
- **Privacy:** the app must keep working offline. The network is used only by the optional "Count equipment from
  the suite" (package `suite`), only over HTTPS to the addresses the user enters, and never by counting from CSV
  files. Do not add analytics, crash reporting, or libraries that need Google Play services. Tokens are kept
  encrypted with `SecureStore` and are never logged.
- **Dependencies:** avoid new dependencies where possible. New runtime dependencies must have an MIT-compatible
  license (`./gradlew checkLicenses`); then run `./gradlew updateLicenceNotice`, commit the updated notice and
  update [docs/dependency-licenses.md](docs/dependency-licenses.md).
- **Changelog:** add a line under *Unreleased* in [CHANGELOG.md](CHANGELOG.md).

## License

By contributing, you agree that your contributions are licensed under the [MIT License](LICENSE).
