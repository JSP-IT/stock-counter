Stock Counter can now count the equipment of JSP-IT Business Suite's Equipment Checkout by their QR labels and send the result back as an inventory record. This is also the first release signed with the project key.

## Before you install: coming from v0.1.0 or v0.1.1

v0.1.0 and v0.1.1 were signed with test keys made for those builds only, so Android cannot install this version over them. Once:

1. In the old app, open each count you want to keep and export it to CSV (Summary, then Export CSV report). Uninstalling removes the counts stored in the app.
2. Uninstall the old Stock Counter.
3. Install this version.

From this version on, new releases are signed with the same project key and install over the old one, keeping your counts. The project certificate's SHA-256 fingerprint is under Signing below; check an APK with `apksigner verify --print-certs`.

## Added

- **Count equipment from the suite** (optional, off until set up in Settings): enter the Equipment Checkout address once, sign in with your JSP-IT Business Suite account in the browser (OpenID Connect with PKCE), or use an Equipment Checkout API token instead.
- Download the items to count, optionally of one location, and count without a network: scan the QR labels printed by Equipment Checkout or type an asset tag. Codes that match no item are kept as unknown codes, and items can be marked found by hand.
- The result shows what was found, what is on loan, what is missing and the unknown codes. Send it to Equipment Checkout with one tap; if the network fails, the result stays on the phone and sending again never records it twice. Equipment Checkout marks the missing items for follow-up.
- Requires Equipment Checkout 0.5.0 or later. The suite's administrator adds the `stock-counter` client to the suite's sign-in (see the suite's integration guide).

## Changed

- The app now has the internet permission. It is used only by the equipment counting, only over HTTPS to the addresses you enter, and only when you sign in, download or send. Counting from CSV files never uses the network.
- The sign-in and API tokens are encrypted with a key in the Android Keystore, never logged, and not backed up or copied to a new phone.

## Installation

Requires Android 8.0 or later. Download the APK below on your phone, open it and allow the install. The app is not in Google Play. Verify the download with `SHA256SUMS`.
