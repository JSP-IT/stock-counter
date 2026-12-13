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
| 0.2.x | Yes |
| 0.1.x | No: update to 0.2.x |

## Scope

Stock Counter is an offline-first, single-user Android app. Of particular interest: formula injection through
CSV exports, crashes or resource exhaustion caused by an imported CSV file or a scanned code, data readable by
other apps, data leaving the device, the sign-in to JSP-IT Business Suite (redirect handling, PKCE, token storage)
and the app using permissions it should not need.

## How the app protects your data

- **Network only for the suite integration:** counting from CSV files never uses the network. The optional
  "Count equipment from the suite" is off until the user enters the Equipment Checkout address; it then connects
  only to that address and the suite's sign-in address, only over HTTPS (cleartext traffic is not allowed and
  redirects are not followed), and only when the user downloads the item list, signs in or sends a result. No
  analytics, ads or crash reporting.
- **Sign-in:** OpenID Connect authorization code flow with PKCE (S256) in the system browser (a Custom Tab), as
  RFC 8252 recommends for apps; the app never sees the password. The redirect is accepted only with the `state`
  of a sign-in the app started in the last ten minutes, and each `state` is used once. The access and refresh
  tokens, or an Equipment Checkout API token, are encrypted with AES-256-GCM using a key that is created in the
  Android Keystore and cannot be exported. They are never logged, shown, backed up or copied to a new phone.
- **Permissions:** `CAMERA`, requested the first time the scanner is opened, and `INTERNET` for the suite
  integration. Everything else works without them. Camera frames are read in memory and never saved. (The manifest also lists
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

- v0.1.0 and v0.1.1 were signed with a test key made for each build only. Such a build cannot be updated in
  place: export your counts to CSV, uninstall and install v0.2.0, the first release signed with the project key.
  Later versions install over it.
- Signing out forgets the tokens on the phone but does not end the session in the suite's browser sign-in.
- There is no password protection inside the app; anyone who can unlock the phone can open the counts.
