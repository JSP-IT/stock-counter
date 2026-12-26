Stock Counter 0.2.1 fixes a security problem in counting equipment from Equipment Checkout. Updating is recommended if you use the app with more than one Equipment Checkout address, or change the address. Counting from CSV files is as before.

## Security

- An equipment count is only sent to the Equipment Checkout address it was counted from, with the sign-in or API token given for that address. Earlier, when the address was changed while a count was waiting on the phone, the count went to the old address with the new token. Now it stays on the phone, and the app tells you to change the address back or to start a new count.

## Fixed

- Missing spaces in two Finnish messages about Equipment Checkout refusing a request.

## Changed

- The app calls the suite **Business Suite**, as the suite itself does.

## Installation

Requires Android 8.0 or later. Download the APK below on your phone, open it and allow the install. It installs over v0.2.0 and keeps your counts. The app is not in Google Play. Verify the download with `SHA256SUMS`.

Coming from v0.1.0 or v0.1.1: Android cannot install this version over them. Export your counts to CSV, uninstall the old app and install this one.
