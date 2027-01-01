# Stock Counter

[![CI](https://github.com/JSP-IT/stock-counter/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/JSP-IT/stock-counter/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/JSP-IT/stock-counter)](https://github.com/JSP-IT/stock-counter/releases)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)

> **Part of [Business Suite](https://github.com/JSP-IT/jsp-business-suite)**: JSP-IT business apps as one self-hosted suite, with single sign-on, a shared dashboard and one Docker Compose setup. People install Stock Counter from the suite dashboard's download page, and it also works on its own, as described below.

An Android app for **stock counts** in small shops, warehouses and storerooms. Import your product list from
a **CSV file**, **scan barcodes** with the phone camera or type them in, and count with big buttons. Every
change is saved at once on the phone, so you can stop and continue later. The app compares the counted
quantities with the expected ones, highlights **shortages and surpluses**, and exports a **discrepancy report
as CSV** for your spreadsheet, cash register or ERP. The app is in **Finnish and English**, with light and dark
themes. In Finnish it is called *Inventaariolaskuri*.

The app works **offline**. Counting from CSV files needs no account and sends your product or count data
nowhere. Organisations that use **Business Suite** can also, optionally, **count the equipment of
Equipment Checkout** by their QR labels and send the result back as an inventory record; that is the only part of
the app that uses the network, and it is off until you set it up.

![A count in progress: products with their counted and expected quantities and statuses](docs/screenshots/02-count-list.png)

> **Status: v0.3.0.** Differences of a count can be saved as tasks for Business Checklists. Version 0.2.0 added
> counting equipment from Business Suite. **Coming from v0.1.x?** Export your counts to CSV, uninstall the
> old app once, then install this version; see [Installation](#installation). See the [changelog](CHANGELOG.md).
>
> Stock Counter does not change any other inventory system on its own. Importing the exported report into your
> own system is always your decision; an equipment count is sent to Equipment Checkout only when you tap
> **Send**.

## Contents

- [Features](#features)
- [Screenshots](#screenshots)
- [Installation](#installation)
- [Usage](#usage)
- [Operating Modes and Deployment Options](#operating-modes-and-deployment-options)
- [Integrations with other JSP-IT applications](#integrations-with-other-jsp-it-applications)
- [Product lists (CSV import)](#product-lists-csv-import)
- [Discrepancy report (CSV export)](#discrepancy-report-csv-export)
- [Follow-up tasks (JSON export)](#follow-up-tasks-json-export)
- [Supported barcode formats](#supported-barcode-formats)
- [Counting equipment from Business Suite](#counting-equipment-from-business-suite)
- [Sample files](#sample-files)
- [Privacy and data](#privacy-and-data)
- [Building from source](#building-from-source)
- [Architecture](#architecture)
- [License](#license)

## Features

- **Counting sessions**: start a count, give it a name, and come back to it at any time. Counts in progress are
  listed first, with progress and the number of differences. Mark a count completed to make it read-only, or
  reopen it.
- **CSV import** of the product list (SKU, barcodes, name, location, unit, expected quantity, unit cost) with
  Finnish and English column names, semicolon, comma or tab separators and the usual encodings. Importing again
  updates the list and keeps what you have already counted.
- **Barcode scanning** with the camera (CameraX and zxing-cpp), with a torch button. Each scan adds one, or turn
  that off to only find the product. Codes can also be typed or entered with a Bluetooth or USB scanner that
  works as a keyboard.
- **Fast counting**: large −1 / +1 buttons, +5 / +10 / +25, "As expected", or type the quantity. Decimals are
  allowed (up to three, for example 2.25 kg). Undo the last change.
- **Search** by name, SKU or barcode, and **filter** by location, "not counted" or "differences".
- **Manual products**: a scanned code that is not in the list can be added as a new product on the spot. It is
  marked "not in list" in the report.
- **Notes** on any product, for example "two bags opened".
- **Comparison**: every product shows OK, Short, Over, Not counted or Not in list, with an icon and a text as
  well as a colour.
- **Summary**: progress, counts per status, per location, the value of the differences (when the list has unit
  costs), and the list of differences. Optionally treat products not counted as missing.
- **CSV export** of the whole count or only the differences, in Finnish (semicolon, decimal comma) or English
  (comma, decimal point) format.
- **Follow-up tasks** (optional): choose differences of a completed count and save them as a file that
  [Business Checklists](https://github.com/JSP-IT/business-checklists) turns into tasks. See
  [Follow-up tasks](#follow-up-tasks-json-export).
- **Finnish and English** interface, following the phone language or chosen in the app. Light, dark or system
  theme.
- **Autosave**: every change is stored at once in a local database; nothing is lost if the phone rings or the
  app is closed.
- **Equipment counts from Business Suite** (optional): sign in with your suite account, download the
  items of Equipment Checkout, scan their QR labels without a network, see what was found, what is on loan and
  what is missing, and send the result back as an inventory record. See
  [Counting equipment from Business Suite](#counting-equipment-from-business-suite).

## Screenshots

| Counts | Counting | Count sheet |
| --- | --- | --- |
| ![Counts in progress and completed](docs/screenshots/01-sessions.png) | ![Count list with statuses](docs/screenshots/02-count-list.png) | ![Counting one product](docs/screenshots/03-count-sheet.png) |

| Scanning | Summary | Follow-up tasks | Dark theme | Finnish |
| --- | --- | --- | --- | --- |
| ![Scanner with the last scanned product](docs/screenshots/04-scanner.png) | ![Summary with values and differences](docs/screenshots/05-summary.png) | ![Follow-up tasks of a completed count: two differences chosen, what the file has, and the button that saves it](docs/screenshots/12-follow-up-tasks.png) | ![Count list in the dark theme](docs/screenshots/06-dark.png) | ![Count list in Finnish](docs/screenshots/07-finnish.png) |

| Equipment count | Equipment count, dark | Equipment count result | Equipment count result, dark |
| --- | --- | --- | --- |
| ![An equipment count in progress: 6 of 9 items found, each item marked found, on loan or not found yet](docs/screenshots/08-equipment.png) | ![An equipment count in progress in the dark theme](docs/screenshots/11-equipment-dark.png) | ![The result of an equipment count: found, on loan, missing and unknown codes](docs/screenshots/09-equipment-result.png) | ![The result of an equipment count in the dark theme](docs/screenshots/10-equipment-result-dark.png) |

## Installation

Requirements: an Android phone or tablet with **Android 8.0 or later**. A camera is needed only for scanning;
without one, codes can be typed or entered with an external scanner.

1. Download the APK from the [latest release](https://github.com/JSP-IT/stock-counter/releases/latest) on the
   phone, and optionally check it against `SHA256SUMS`.
2. Open the file. Android asks you to allow installing apps from your browser or file manager; allow it for
   this install.
3. Open **Stock Counter**.

The app is not in Google Play. The release notes say how the APK is signed:

- An APK named `stock-counter-<version>.apk` is signed with the project key, and later versions install over it.
  **v0.2.0 is the first release signed with the project key.**
- An APK named `stock-counter-<version>-test-signed.apk` is signed with a test key made for that build only. It
  installs normally, but a later version cannot be installed over it. v0.1.0 and v0.1.1 were signed this way.

**Updating from v0.1.0 or v0.1.1** (once): Android cannot install v0.2.0 over a test-signed build.

1. In the old app, open each count you want to keep and **export it to CSV** (Summary → Export CSV report).
   Uninstalling removes the counts stored in the app.
2. Uninstall the old Stock Counter.
3. Install the latest version. From then on, new versions install over it and keep your counts.

Every release from v0.2.0 on is signed with the same project certificate, whose SHA-256 fingerprint is:

```
801d5dc191197e5f5d0902e26486e22c05ce72f097d1776a2e4f65753704b1f5
```

Check an APK with `apksigner verify --print-certs stock-counter-<version>.apk`; each release's notes also give the
fingerprint, under **Signing**.

## Usage

1. **Start a count**: tap **New count** and give it a name, or try the app with **Try with example data**.
2. **Import the product list**: in the count, choose **Import product list (CSV)** (also in the ⋮ menu). The app
   shows how many products were added and updated, and lists rows it skipped and why.
3. **Count**:
   - Tap **Scan**, point the camera at a barcode, and each scan adds one. The last product stays on screen with
     −1 / +1, so you can correct quickly.
   - Or tap a product in the list and use the buttons or type the quantity. **Done** saves and closes.
   - Choose a location in the filter to count one shelf at a time; scans then prefer products in that location.
   - A code that is not in the list can be added as a new product.
4. **Check the summary** (chart icon at the top): what is still missing, what is short or over, and the value of
   the differences.
5. **Export CSV report** from the summary: the whole count or only the differences, in Finnish or English format.
   Choose where to save the file.
6. **Mark the count complete** from the summary or the ⋮ menu when you are done. A completed count is read-only
   and can be reopened.
7. **Make follow-up tasks** (optional) from the summary of a completed count: choose the differences that someone
   should look into and save them as a file. See [Follow-up tasks](#follow-up-tasks-json-export).

Tips:

- A Bluetooth or USB barcode scanner in keyboard mode works in the scanner's **Type a code** dialog and in the
  search field: a code followed by Enter opens the product.
- Long product lists: search by part of the name, SKU or barcode, and use **Not counted** to see what is left.
- **Undo** in the scanner reverts the last change to a count, including the one a scan made.

## Operating Modes and Deployment Options

Stock Counter works on its own on one phone, without Business Suite, an account or a server. That is the
default. Counting the suite's equipment is an extra that you turn on yourself.

| Mode | Support | In this app |
| --- | --- | --- |
| Standalone | Supported | The default. Install the APK and count from your own CSV product lists. |
| Server | Not supported | The app has no server part. Each phone has its own counts; they are not shared between phones. |
| Local | Not applicable | Meant for apps that run in a browser. This is a phone app; see Offline. |
| Offline | Supported | Importing, scanning, counting, the summary, the CSV report and the follow-up task file need no network at all. An equipment count needs it for signing in, downloading the list and sending the result, not for scanning. |
| Isolated | Not applicable | A setting for servers. In this app all network use is off until you set up equipment counting, and off again when you turn it off. |
| Headless | Not supported | Counting is done with the camera and by hand, so there is no command-line version. |
| Suite-integrated | Supported | Optional equipment counts with Equipment Checkout, signed in with the suite account or an API token. |

| | |
| --- | --- |
| Needs a server | No. Equipment counts need your organisation's Equipment Checkout. |
| Internet | Not for counting. Equipment counts need a network that reaches the two addresses you enter; they can be inside your organisation. |
| Sign-in | None for counting. Only the equipment connection has one. |
| Where the data is | In the app's private database on the phone |
| Data this app owns | Stock counts with their product lists, quantities and notes, and an equipment count until it has been sent |
| Synchronization | None. The equipment list is downloaded once per count, and the result is sent once when you tap **Send**. |
| Backup and restore | No cloud backup and no file that brings the counts back. Export the CSV report of each count you want to keep; see [Privacy and data](#privacy-and-data). |

### When something is not available

- **No network**: counting goes on. Downloading and sending say that the server could not be reached, and nothing
  is lost.
- **Equipment Checkout does not answer while you send**: the finished result stays unchanged on the phone. Trying
  again sends the same request, so Equipment Checkout records it once.
- **The sign-in has expired**: the app asks you to sign in again. The count stays on the phone.
- **The Equipment Checkout address was changed during a count**: the count is not sent to
  either address. The app tells you to change the address back or to start a new count.
- **Equipment counting is turned off**: the addresses, the sign-in and the equipment count on the phone are
  forgotten, also when the count has not been sent. The app asks first. Counts from CSV files stay.
- **The phone is lost or the app is uninstalled**: counts that were not exported or sent are lost.

### Examples

- **A small shop, one phone, no network**: export the product list from the cash register as CSV, copy it to the
  phone, count, and bring the CSV report back. Nothing has to be set up.
- **Two people count a warehouse**: give each phone the part of the product list for its own shelves. The app does
  not combine counts, so each phone gives its own report.
- **The equipment of an organisation**: enter the Equipment Checkout address and the suite's sign-in address once,
  download the list in the office, scan in a storeroom without a signal, and send the result when the phone is
  online again.

**Limits**: one equipment count at a time; the equipment list is as old as its download; results of product counts
are never sent anywhere, only exported as files. How the modes work in the whole suite:
[operating modes](https://github.com/JSP-IT/jsp-business-suite/blob/main/docs/operating-modes.md).

## Integrations with other JSP-IT applications

Stock Counter has two integrations, and both are optional. Equipment Checkout is connected over the network and off
until you set it up. Business Checklists gets a file that you save and carry yourself.

| Application | Integration | Data exchanged | Requirements |
| --- | --- | --- | --- |
| Equipment Checkout | Item list, to this app | Items with the codes of their labels, location, and whether they are on loan or missing | Equipment Checkout 0.5.0 or later, its address, and the suite account or an API token |
| Equipment Checkout | Count result, from this app | Time, location, and the found, missing, on-loan and unknown codes | The same; an API token needs write access |
| Business Checklists | Follow-up tasks, from this app as a file | The chosen differences: product code, name, location, unit, expected and counted quantity, and the count's name and completion time | A version of Business Checklists that has *Import tasks*; no address, account or network in this app |

**Example**: once a year the storeroom is counted. You download its items, scan the labels and send the result.
Equipment Checkout records the count and marks the items nobody found as missing, for follow-up.

- **Setting up, signing in and counting** step by step:
  [Counting equipment from Business Suite](#counting-equipment-from-business-suite).
- **Roles**: with the suite account you have the rights you have in Equipment Checkout. A sign-in or a token is only
  used with the address it was given for.
- **Who owns the data**: Equipment Checkout owns the items and the recorded counts. Stock Counter keeps a copy of
  the list for one count, and changes nothing in Equipment Checkout except by sending a result.
- **When Equipment Checkout is away**: a new list cannot be downloaded, and a finished count waits on the phone.
  With its isolated mode on, Equipment Checkout does not accept the suite sign-in, but its own API tokens work.
- **Follow-up of a stock count**: the December count shows two coffee bags too few. You choose that row, save the task
  file and import it in Business Checklists, where it becomes the task *Investigate missing stock*. Neither app
  changes any stock quantity.
- **Files**: [product lists](#product-lists-csv-import) come in and
  [discrepancy reports](#discrepancy-report-csv-export) go out as CSV. They are for your cash register, ERP or
  spreadsheet, and are not tied to any JSP-IT app.

How the apps of the suite work together:
[app connections](https://github.com/JSP-IT/jsp-business-suite/blob/main/docs/app-connections.md).

## Product lists (CSV import)

The first row must contain column names. Columns can be in any order, extra columns are ignored, and names are
matched without regard to case, accents and punctuation (for example `Yksikköhinta`, `yksikkohinta` and
`Unit price` all work). Each row needs a name or an SKU.

| Column | Recognised names (English) | Recognised names (Finnish) |
| --- | --- | --- |
| SKU | sku, code, product code, item code, item number, item no, article, article number, product id | tuotekoodi, koodi, tuotenumero, nimikekoodi, artikkeli, tuote id |
| Barcode | barcode, barcodes, ean, ean13, ean code, gtin, upc | viivakoodi, viivakoodit, ean koodi |
| Name | name, product, product name, item, item name, description, title | nimi, tuote, tuotenimi, tuotteen nimi, kuvaus, nimike |
| Location | location, bin, shelf, warehouse, place, storage | sijainti, hylly, varasto, paikka, hyllypaikka, varastopaikka |
| Unit | unit, uom, unit of measure | yksikkö, mittayksikkö |
| Expected quantity | expected, quantity, qty, stock, on hand, in stock, balance, book quantity, expected quantity | saldo, määrä, odotettu, varastosaldo, kirjanpitosaldo, odotettu määrä, kirjasaldo |
| Unit cost | cost, unit cost, price, unit price, purchase price | hinta, yksikköhinta, ostohinta, hankintahinta |

- **Separators**: semicolon, comma or tab, detected from the first row. Quoted cells (`"Box, large"`) are supported.
- **Numbers**: with semicolon or tab separators the decimal separator is a comma (`2,5`); with commas it is a
  point (`2.5`). Quantities may have up to three decimals. Currency signs in costs (`€`, `EUR`, `$`, `£`) are
  ignored.
- **Barcodes**: one product may have several codes in one cell, separated by `|`, spaces or commas (for example
  the code of a single bottle and of the carton).
- **Encodings**: UTF-8 (with or without BOM), UTF-16 with BOM, and Windows-1252 (older Excel exports).
- **The same product in several locations**: a product is identified by its SKU (or name) **and** location, so
  the same SKU on two shelves becomes two rows to count. A scan asks which one when it cannot tell.
- **Importing again** into the same count updates names, codes, expected quantities and costs from the columns
  the file has, adds new products and keeps your counts and notes.
- **Limits**: 10 MB per file, 50,000 rows, 200 columns, 10,000 characters per cell. Rows with problems are skipped
  and reported with their line numbers; the rest are imported.

Example (Finnish format):

```csv
Tuotekoodi;Viivakoodi;Nimi;Sijainti;Yksikkö;Saldo;Yksikköhinta
KAH-001;2000123000015;Kahvipavut tumma paahto 1 kg;Hylly A;kg;12;18,90
MAI-001;2000123000138|2000999000010;Kaurajuoma barista 1 l;Kylmiö;l;36;1,95
```

## Discrepancy report (CSV export)

The report has one row per product, sorted by location and name:

| English header | Finnish header | Content |
| --- | --- | --- |
| SKU | Tuotekoodi | |
| Barcode | Viivakoodi | Several codes separated by `\|` |
| Name | Nimi | |
| Location | Sijainti | |
| Unit | Yksikkö | |
| Expected | Odotettu | Empty when the product was not in the list |
| Counted | Laskettu | Empty when not counted (or 0 with "treat not counted as missing") |
| Difference | Erotus | Counted − expected, with a sign |
| Status | Tila | OK, Short, Over, Not counted, Not in list |
| Unit cost | Yksikköhinta | Only when the list had costs |
| Difference value | Erotuksen arvo | Only when the list had costs |
| Note | Huomautus | |
| Counted at | Laskettu klo | Date and time of the last change |

- **Finnish format**: semicolon separators, decimal comma. **English format**: comma separators, decimal point.
  Choose the default in Settings; the export dialog lets you change it for one file.
- UTF-8 with BOM and Windows line endings, so Excel opens it with the right characters.
- Text starting with `=`, `+`, `-`, `@` or a tab is prefixed with an apostrophe so that spreadsheets do not run
  it as a formula.

## Follow-up tasks (JSON export)

A difference often needs someone to look into it: find the missing stock, check a shelf, correct a mistake. Stock
Counter can save the differences you choose as a file, and
[Business Checklists](https://github.com/JSP-IT/business-checklists) turns the file into tasks.

1. Mark the count complete. The differences of a count that is still going on can change, so tasks are made only of a
   completed one.
2. In the summary, tap **Make follow-up tasks** and choose the differences, at most 200 for one file. Nothing is chosen
   for you. With *Treat products not counted as missing* on, they are in the list too and are marked *not counted*.
3. **Show the content of the file** shows exactly what will be saved.
4. **Save file**, and take the file to the computer the way you take your CSV reports.
5. In Business Checklists: **Checklists → Import tasks**. You see the tasks first, can edit their texts, and choose the
   checklist.

- **What is in the file**: the count's name and completion time, and of each chosen product the SKU (the barcode only
  when there is no SKU), name, location, unit, and the expected and counted quantity with their difference. Costs, notes
  and the other products are left out.
- **No duplicates**: every difference has an id that stays the same in each export of the same count, so importing it
  again does not make the task twice. The id has a random part made on the phone for each count, and tells nothing about
  the phone or its user. If you reopen a count and count a product again, its task is still the same task.
- **Format**: JSON, version 1, defined in
  [docs/discrepancy-tasks.md](https://github.com/JSP-IT/business-checklists/blob/main/docs/discrepancy-tasks.md) of
  Business Checklists. Example:
  [`stock-counter-discrepancy-tasks.json`](samples/stock-counter-discrepancy-tasks.json).
- The equipment counts of [Business Suite](#counting-equipment-from-business-suite) are not included: they go to
  Equipment Checkout, which follows up missing items itself.

## Supported barcode formats

Reading is done on the phone by [zxing-cpp](https://github.com/zxing-cpp/zxing-cpp):

- **Retail**: EAN-13, EAN-8, UPC-A, UPC-E
- **Logistics and industry**: Code 128 (including GS1-128), Code 39, Code 93, Codabar, ITF (including ITF-14),
  GS1 DataBar, GS1 DataBar Expanded
- **2D codes**: QR Code, Data Matrix (including GS1 DataMatrix), PDF417, Aztec

Codes are matched flexibly: UPC-A and EAN-13 match each other (`012345678905` and `0012345678905`), a GTIN-14
with a leading zero matches its EAN-13 or UPC-A, and the GTIN in a GS1 code (application identifier 01, as on
cartons) finds the product that has that GTIN. A code can also be an SKU. Cartons with their own GTIN-14 are
found when that code is in the product's barcode list.

## Counting equipment from Business Suite

Organisations that run [Business Suite](https://github.com/JSP-IT/jsp-business-suite) can count the
equipment of its **Equipment Checkout** app with Stock Counter: walk round with the phone, scan the QR labels
printed by Equipment Checkout, and send the result back. Items that were not found and are not on loan are then
marked **missing** in Equipment Checkout for follow-up; the mark ends when the item is found in a later count,
checked out or returned.

**Setting up** (once): **Settings → Set up equipment counting**.

- **Equipment Checkout address**, for example `https://equipment.example.com`.
- **Sign-in**: either your **Business Suite account** (enter the suite's sign-in address, the issuer, for
  example `https://auth.example.com/realms/jsp-suite`), or an **Equipment Checkout API token** with write access,
  for organisations that use Equipment Checkout without the suite's single sign-on.
- Only HTTPS addresses are accepted. The entry **Count equipment from the suite** appears on the counts screen
  once this is set up; turning it off in the same place forgets the addresses, the sign-in and the equipment
  count on the phone.

**Counting**:

1. **Sign in**: the suite's sign-in page opens in the browser (a Custom Tab), and you come back to the app.
2. **Download** the item list, optionally of one location only. The list is kept on the phone.
3. **Scan** the QR labels. This works without a network. The QR label's address finds the item (also when the
   label was printed under another address of the same register), and so does the asset tag, typed or from a
   barcode. Codes that match no item are kept as **unknown codes**. Items can also be marked found by hand, for
   example when a label is damaged.
4. **Result**: found, on loan (not found but checked out), missing, and unknown codes.
5. **Send to Equipment Checkout**. The count is recorded with an `Idempotency-Key`, so trying again after a
   network error never records it twice; until it has been sent, the result is kept unchanged on the phone.
   After sending, **Open in Equipment Checkout** shows the recorded count.

**How it works with the suite**:

- The app is a public OpenID Connect client of the suite (client id `stock-counter`, redirect URI
  `fi.jspit.stockcounter:/oauth2redirect`, authorization code flow with PKCE S256, scopes
  `openid profile email`). The suite's realm gives its access tokens the `equipment-checkout` audience, so
  Equipment Checkout accepts them with the person's own roles. No client secret is in the app.
- Endpoints of Equipment Checkout used: `GET /api/v1/inventory/items` (the items with the codes of their QR
  labels, location, on-loan and missing state) and `POST /api/v1/inventory/counts` (the inventory record:
  count time, location, found, missing, on loan and unknown codes). Equipment Checkout 0.5.0 or later is needed.
- Errors are shown with what to do: no network (nothing is lost, try again), sign-in expired (sign in again),
  no access, or Equipment Checkout's own message.
- The tokens are encrypted with a key in the Android Keystore and never logged; see [SECURITY.md](SECURITY.md).

## Sample files

The [`samples`](samples) folder has product lists to try the app with:

- [`products-fi.csv`](samples/products-fi.csv): a small café shop in Finnish format (22 products, 5 locations,
  unit costs, one product with a carton code). The same list is behind **Try with example data**.
- [`products-en.csv`](samples/products-en.csv): the same list in English format (the same 22 products, codes,
  quantities and prices, with English names).
- [`warehouse-fi-format.csv`](samples/warehouse-fi-format.csv): a warehouse export with different column names
  (`Item number`, `EAN`, `Description`, `Bin`, `Qty`) and an extra column that is ignored.
- [`stock-counter-discrepancy-tasks.json`](samples/stock-counter-discrepancy-tasks.json): a file of two
  [follow-up tasks](#follow-up-tasks-json-export), to try the import of Business Checklists with.

The barcodes in the samples use in-store number ranges (prefixes 200–229), so they do not belong to real
products. Print one from any barcode generator to try scanning.

## Privacy and data

- **Network only for the suite integration**: counting from CSV files never uses the network, and product
  counts are never sent anywhere. The optional equipment counting connects only to the Equipment Checkout and
  suite addresses you enter, only over HTTPS, and only when you sign in, download or send. No analytics,
  advertising or crash reporting.
- **Sign-in data**: the suite sign-in or the API token is stored encrypted with a key that stays in the phone's
  keystore. It is not backed up or copied to a new phone.
- **Camera only when scanning**: the camera permission is asked the first time you open the scanner, and
  everything else works without it. Camera images are processed in memory to read the barcode and are never
  saved.
- **Local storage**: counts are stored in the app's private database on the phone. **Cloud backup is turned
  off** for the app, so the data is not copied to Google's backups (a direct transfer to a new phone that you
  start when setting it up may include it). Export your counts to CSV to keep a copy.
- **Files**: the app reads only the file you choose to import and writes only where you choose to save an
  export, through Android's file picker. It has no storage permission.
- **Uninstalling** the app deletes its data.

See [SECURITY.md](SECURITY.md) for reporting security problems.

## Building from source

Requirements: JDK 21 and the Android SDK (platform `android-37.2`, build tools 37). Android Studio works too.

```bash
./gradlew assembleDebug           # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest       # unit, database and Compose UI tests (Robolectric, no emulator needed)
./gradlew lint checkLicenses      # Android lint and the dependency licence check
./gradlew assembleRelease         # minified release APK, unsigned unless a key is given (below)
```

To sign a release build, set `STOCK_COUNTER_KEYSTORE` (path to the keystore), `STOCK_COUNTER_KEYSTORE_PASSWORD`,
`STOCK_COUNTER_KEY_ALIAS` and `STOCK_COUNTER_KEY_PASSWORD`. The release workflow does this from repository
secrets, or signs with a throwaway test key when there are none.

Screenshots for this README are rendered by a test, together with their Finnish versions in `docs/screenshots/fi`
(same file names, same data in Finnish):

```bash
./gradlew testDebugUnitTest -Pscreenshots --tests "*ScreenshotTest*"
```

## Architecture

```text
app/src/main/java/fi/jspit/stockcounter/
├── model/       Quantity (exact, in thousandths), statuses, differences, summaries, barcode matching
├── csv/         CSV reading and writing, product import, discrepancy report
├── data/        Room database (sessions and items, equipment counts) and the repositories
├── tasks/       The file of follow-up tasks for Business Checklists
├── settings/    Theme, CSV format, scanning options; language through Android's per-app language
├── suite/       Business Suite: OpenID Connect with PKCE, encrypted token store, Equipment Checkout API
└── ui/          Compose screens: counts, count list and sheet, scanner, summary, settings, equipment; navigation
```

- **Suite integration** without extra libraries: the sign-in is a small OpenID Connect client (discovery,
  PKCE, code exchange, refresh) over `HttpURLConnection`, the browser is opened as a Custom Tab through the
  standard intent extra, and secrets are encrypted with AES-GCM using a key in the Android Keystore.

- **Quantities** are whole thousandths (`Long`), never floating point, so 0.1 + 0.2 is exactly 0.3. Values are
  calculated in cents.
- **Single activity**, Jetpack Compose with Material 3 and Navigation. One `SessionViewModel` is shared by the
  count list, scanner and summary of a count.
- **Room** stores every change at once; count changes run in a transaction and in order, so quick taps and
  scans are never lost.
- **CameraX** delivers frames to **zxing-cpp** on a background thread; repeated reads of the same code are
  ignored for a moment so one scan adds one.
- **Tests**: model, CSV and repository tests, the database migration, the sign-in and API client against a fake
  server, and Compose UI tests of the counting workflows and the equipment count, run on the JVM with
  Robolectric.

The libraries and their licences are listed in [docs/dependency-licenses.md](docs/dependency-licenses.md) and
in the app under **Settings → Open-source licences**.

## License

[MIT](LICENSE) © JSP-IT
