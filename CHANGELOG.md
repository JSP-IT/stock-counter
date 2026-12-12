# Changelog

All notable changes to this project are documented in this file. The format is based on
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project follows
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.1.1] - 2026-12-12

### Added

- CI writes the resolved runtime dependencies to a `gradle.lockfile` and checks them for known vulnerabilities with
  OSV-Scanner.

### Security

- Guava, which comes in through CameraX, is raised from 33.3.1 to 33.8.0 (GHSA-xxph-c9ww-hj94). The newer Guava no
  longer brings `checker-qual` and `jsr305` into the app, so they are removed from the open-source licence notice.

## [0.1.0] - 2026-12-06

### Added

- Android app (Android 8.0 or later) built with Kotlin, Jetpack Compose and Material 3.
- Counting sessions: create, rename, complete, reopen and delete; counts in progress listed first with their
  progress and number of differences.
- CSV import of product lists with Finnish and English column names, automatic separator and encoding detection,
  several barcodes per product, locations, units, expected quantities and unit costs. Importing again updates the
  list and keeps counts and notes. Rows with problems are skipped and reported with line numbers.
- Barcode scanning with CameraX and zxing-cpp (EAN, UPC, Code 128, Code 39, Code 93, Codabar, ITF, GS1 DataBar,
  QR Code, Data Matrix, PDF417, Aztec), with torch, sound and vibration, flexible matching of UPC, EAN, GTIN and
  GS1 codes, and typed codes for keyboard-mode scanners.
- Counting with large −1 / +1 buttons, +5 / +10 / +25, "as expected", typed quantities with up to three decimals,
  and undo.
- Search by name, SKU or barcode; filters by location, not counted and differences.
- Products added during the count, including from an unknown scanned code.
- Notes on products.
- Statuses OK, Short, Over, Not counted and Not in list, each with an icon and a text.
- Summary with progress, counts per status and location, the value of the differences, and an option to treat
  products not counted as missing.
- CSV discrepancy report of the whole count or only the differences, in Finnish or English format, with
  formula-injection protection.
- Finnish and English interface with Android's per-app language; light, dark and system themes.
- Example data of a small café shop and sample CSV files.
- Offline-first local storage in Room with every change saved at once; no internet permission and no backup to
  the cloud.
- Unit, database and Compose UI tests with Robolectric; CI with lint, tests, licence check and APK builds;
  release workflow that builds, signs and publishes the APK with a checksum.

[Unreleased]: https://github.com/JSP-IT/stock-counter/compare/v0.1.1...HEAD
[0.1.1]: https://github.com/JSP-IT/stock-counter/compare/v0.1.0...v0.1.1
[0.1.0]: https://github.com/JSP-IT/stock-counter/releases/tag/v0.1.0
