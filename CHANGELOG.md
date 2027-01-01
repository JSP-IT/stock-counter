# Changelog

All notable changes to this project are documented in this file. The format is based on
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project follows
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.3.0] - 2027-01-01

### Added

- **Follow-up tasks** (optional): choose differences of a completed count and save them as a file that Business Checklists
  turns into tasks. The app shows the exact content before you save it. The file has no costs, notes or other products,
  works without a network and is not sent anywhere.
- Database version 3 with a random id for each count that is exported this way; existing counts are kept.

### Fixed

- Importing a product list no longer keeps the apostrophe that other programs put in front of a text starting with `=`,
  `+`, `-` or `@`, so that spreadsheets do not run it as a formula. The product code `'-K1` is now read as `-K1`.

## [0.2.1] - 2026-12-26

### Security

- An equipment count is only sent to the Equipment Checkout address it was counted from, with the sign-in or API
  token given for that address. Earlier, when the address was changed while a count was waiting on the phone, the
  count went to the old address with the new token. Now it stays on the phone, and the app tells you to change the
  address back or to start a new count.

### Fixed

- Missing spaces in two Finnish messages about Equipment Checkout refusing a request.

### Changed

- The app calls the suite **Business Suite**, as the suite itself does. Before it was JSP-IT Business Suite.

## [0.2.0] - 2026-12-13

The first release signed with the project key. Builds of v0.1.0 and v0.1.1 were signed with test keys and cannot
be updated in place: export your counts to CSV, uninstall the old app once and install this version. Later
versions install over it.

### Added

- Count equipment from JSP-IT Business Suite (optional, off until set up in Settings): sign in with the suite
  account through the system browser (OpenID Connect authorization code flow with PKCE, in a Custom Tab) or use
  an Equipment Checkout API token, download the items of Equipment Checkout (optionally of one location), scan
  their QR labels or asset tags without a network, mark items found by hand, see the result (found, on loan,
  missing, unknown codes) and send it to Equipment Checkout as an inventory record with an Idempotency-Key, with
  a retry that never records it twice. Needs Equipment Checkout 0.5.0 or later.
- Tokens are encrypted with AES-256-GCM using a key in the Android Keystore, never logged, and excluded from
  backups and device transfers.
- Database version 2 with the equipment count; counts of version 1 are kept.

### Changed

- The app has the internet permission, used only by the equipment counting and only over HTTPS to the addresses
  entered. Counting from CSV files still never uses the network; the privacy texts in the app say so.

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

[Unreleased]: https://github.com/JSP-IT/stock-counter/compare/v0.3.0...HEAD
[0.3.0]: https://github.com/JSP-IT/stock-counter/compare/v0.2.1...v0.3.0
[0.2.1]: https://github.com/JSP-IT/stock-counter/compare/v0.2.0...v0.2.1
[0.2.0]: https://github.com/JSP-IT/stock-counter/compare/v0.1.1...v0.2.0
[0.1.1]: https://github.com/JSP-IT/stock-counter/compare/v0.1.0...v0.1.1
[0.1.0]: https://github.com/JSP-IT/stock-counter/releases/tag/v0.1.0
