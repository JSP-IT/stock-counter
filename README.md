# Stock Counter

[![CI](https://github.com/JSP-IT/stock-counter/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/JSP-IT/stock-counter/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/JSP-IT/stock-counter)](https://github.com/JSP-IT/stock-counter/releases)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)

An Android app for **stock counts** in small shops, warehouses and storerooms. Import your product list from
a **CSV file**, **scan barcodes** with the phone camera or type them in, and count with big buttons. Every
change is saved at once on the phone, so you can stop and continue later. The app compares the counted
quantities with the expected ones, highlights **shortages and surpluses**, and exports a **discrepancy report
as CSV** for your spreadsheet, cash register or ERP. The app is in **Finnish and English**, with light and dark
themes.

The app works **completely offline**. It has no internet permission, needs no account and sends your product
or count data nowhere.

![A count in progress: products with their counted and expected quantities and statuses](docs/screenshots/02-count-list.png)

> **Status: v0.1.1.** A security update of the first release. See the [changelog](CHANGELOG.md).
>
> Stock Counter does not change any other inventory system. Importing the exported report into your own
> system is always your decision.

## Contents

- [Features](#features)
- [Screenshots](#screenshots)
- [Installation](#installation)
- [Usage](#usage)
- [Product lists (CSV import)](#product-lists-csv-import)
- [Discrepancy report (CSV export)](#discrepancy-report-csv-export)
- [Supported barcode formats](#supported-barcode-formats)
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
- **Finnish and English** interface, following the phone language or chosen in the app. Light, dark or system
  theme.
- **Autosave**: every change is stored at once in a local database; nothing is lost if the phone rings or the
  app is closed.

## Screenshots

| Counts | Counting | Count sheet |
| --- | --- | --- |
| ![Counts in progress and completed](docs/screenshots/01-sessions.png) | ![Count list with statuses](docs/screenshots/02-count-list.png) | ![Counting one product](docs/screenshots/03-count-sheet.png) |

| Scanning | Summary | Dark theme | Finnish |
| --- | --- | --- | --- |
| ![Scanner with the last scanned product](docs/screenshots/04-scanner.png) | ![Summary with values and differences](docs/screenshots/05-summary.png) | ![Count list in the dark theme](docs/screenshots/06-dark.png) | ![Count list in Finnish](docs/screenshots/07-finnish.png) |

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
- An APK named `stock-counter-<version>-test-signed.apk` is signed with a test key made for that build only. It
  installs normally, but a later version cannot be installed over it: **export your counts to CSV first**, then
  uninstall the old version and install the new one. Uninstalling removes the counts stored in the app.

The certificate SHA-256 fingerprint of each release is in its release notes.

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

Tips:

- A Bluetooth or USB barcode scanner in keyboard mode works in the scanner's **Type a code** dialog and in the
  search field: a code followed by Enter opens the product.
- Long product lists: search by part of the name, SKU or barcode, and use **Not counted** to see what is left.
- **Undo** in the scanner reverts the last change to a count, including the one a scan made.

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

## Sample files

The [`samples`](samples) folder has product lists to try the app with:

- [`products-fi.csv`](samples/products-fi.csv): a small café shop in Finnish format (22 products, 5 locations,
  unit costs, one product with a carton code). The same list is behind **Try with example data**.
- [`products-en.csv`](samples/products-en.csv): the same kind of list in English format (12 products).
- [`warehouse-fi-format.csv`](samples/warehouse-fi-format.csv): a warehouse export with different column names
  (`Item number`, `EAN`, `Description`, `Bin`, `Qty`) and an extra column that is ignored.

The barcodes in the samples use in-store number ranges (prefixes 200–229), so they do not belong to real
products. Print one from any barcode generator to try scanning.

## Privacy and data

- **No internet**: the app does not have the internet permission, so it cannot send anything anywhere. No
  analytics, advertising, crash reporting or accounts.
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

Screenshots for this README are rendered by a test:

```bash
./gradlew testDebugUnitTest -Pscreenshots --tests "*ScreenshotTest*"
```

## Architecture

```text
app/src/main/java/fi/jspit/stockcounter/
├── model/       Quantity (exact, in thousandths), statuses, differences, summaries, barcode matching
├── csv/         CSV reading and writing, product import, discrepancy report
├── data/        Room database (sessions and items) and the repository
├── settings/    Theme, CSV format, scanning options; language through Android's per-app language
└── ui/          Compose screens: counts, count list and sheet, scanner, summary, settings; navigation
```

- **Quantities** are whole thousandths (`Long`), never floating point, so 0.1 + 0.2 is exactly 0.3. Values are
  calculated in cents.
- **Single activity**, Jetpack Compose with Material 3 and Navigation. One `SessionViewModel` is shared by the
  count list, scanner and summary of a count.
- **Room** stores every change at once; count changes run in a transaction and in order, so quick taps and
  scans are never lost.
- **CameraX** delivers frames to **zxing-cpp** on a background thread; repeated reads of the same code are
  ignored for a moment so one scan adds one.
- **Tests**: model, CSV and repository tests, and Compose UI tests of the counting workflows, run on the JVM
  with Robolectric.

The libraries and their licences are listed in [docs/dependency-licenses.md](docs/dependency-licenses.md) and
in the app under **Settings → Open-source licences**.

## License

[MIT](LICENSE) © JSP-IT
