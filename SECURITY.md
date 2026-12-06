# Security policy

## Reporting a vulnerability

Please **do not open a public issue** for security problems. Report them privately through GitHub's
[private vulnerability reporting](https://github.com/JSP-IT/stock-counter/security/advisories/new) for this
repository. Include the affected version, the Android version and device, a description and, if possible, steps
to reproduce (for a problem with an imported file, a minimal example file helps).

We aim to acknowledge reports within 5 business days and will agree on a fix and disclosure timeline with you.

## Supported versions

| Version | Supported |
| --- | --- |
| 0.1.x | Yes |

## Scope

Stock Counter is an offline, single-user Android app. Of particular interest: formula injection through CSV
exports, crashes or resource exhaustion caused by an imported CSV file or a scanned code, data readable by other
apps, data leaving the device, and the app using permissions it should not need.

## How the app protects your data

- **No network:** the app does not have the `INTERNET` permission (the manifest removes it even if a library
  would add it), so it cannot connect anywhere. No analytics, ads, crash reporting or accounts.
- **Permissions:** only `CAMERA`, requested the first time the scanner is opened. Everything else works without
  it. Camera frames are read in memory and never saved. (The manifest also lists
  `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, which AndroidX defines to keep the app's internal broadcasts
  private; it grants nothing to the app.)
- **Storage:** counts are in the app's private Room (SQLite) database, which other apps cannot read. Cloud
  backup is turned off for the app, so the data is not copied to Google's backups. A direct transfer to a new
  phone that you start when setting it up may include it.
  Database queries use bound parameters only.
- **Files:** the app reads only the file the user picks for import and writes only to the location the user
  picks for export, through the Storage Access Framework. It has no storage permission.
- **CSV import:** files are limited to 10 MB, 50,000 rows, 200 columns and 10,000 characters per cell; text
  fields are limited in length; numbers are validated for range and decimals. Rows with problems are skipped and
  reported.
- **CSV export:** values that a spreadsheet would run as a formula (starting with `=`, `+`, `-`, `@`, tab or
  carriage return) are prefixed with an apostrophe.
- **Release builds** are minified with R8 and built by GitHub Actions from the tagged source. The APK is
  published with a SHA-256 checksum and its signing certificate fingerprint.

## Recommendations

- Install only APKs from this repository's releases, and verify them against `SHA256SUMS` and the certificate
  fingerprint in the release notes.
- Use a screen lock on the phone: the app has no password of its own, and the database is protected by Android's
  app sandbox and device encryption, not by the app.
- Exported reports may contain stock and cost information. Store and share them accordingly.

## Known limitations

- v0.1.0 may be signed with a test key made for that build only (the release notes say which). Such a build
  cannot be updated in place: export your counts, uninstall and install the new version.
- There is no password protection inside the app; anyone who can unlock the phone can open the counts.
