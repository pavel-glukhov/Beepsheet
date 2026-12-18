# Beepsheet

**English** · [Русский](README.ru.md)

**A free, offline Android app that scans QR codes and barcodes into spreadsheets.**

Build a sheet with the columns you need, fill it in with the camera and export it to CSV or Excel. No ads, no subscriptions, no analytics and no internet access: the app simply has no `INTERNET` permission.

The interface is available in English, Russian, French, Spanish and Kazakh.

<p align="center">
  <img src="docs/screenshots/en/data.png" width="200" alt="Data entry and table">
  <img src="docs/screenshots/en/fields.png" width="200" alt="Pinned field, list and Yes/No">
  <img src="docs/screenshots/en/chooser.png" width="200" alt="Choosing a code when several are in view">
  <img src="docs/screenshots/en/search.png" width="200" alt="Searching rows">
</p>

---

## Contents

- [Why](#why)
- [Features](#features)
- [How to use](#how-to-use)
- [Languages](#languages)
- [Supported codes](#supported-codes)
- [Export](#export)
- [Privacy](#privacy)
- [Building from source](#building-from-source)
- [Architecture](#architecture)
- [Project structure](#project-structure)
- [Tests](#tests)
- [Roadmap](#roadmap)
- [License](#license)

## Why

Stocktaking, goods receiving, cataloguing books, equipment or badges often come down to the same thing: scan a lot of codes and get a spreadsheet. Ready-made apps for this are usually paid, show ads or send your data to the cloud. Beepsheet does the same job entirely on the phone, for free.

The full specification (in Russian) is in [docs/SPEC.md](docs/SPEC.md).

## Features

### Sheets
- The home screen lists sheets with their name, number of rows and columns, and last change.
- Create, open, edit the structure, duplicate the structure without data, export, and delete to the archive.
- **Archive**: a deleted sheet is not lost, it moves to the archive (the box icon at the top of the sheet list). The first time, the app explains where it went; after that, a "moved to the archive · Undo" bar appears for 5 seconds. From the archive a sheet can be restored with all its rows, deleted for good, or the whole archive can be emptied. How long sheets are kept is set in Settings → Archive: 7, 30 (default) or 90 days, or Always. Older sheets are deleted when the app starts. Auto-export leaves archived sheets alone.

<p align="center"><img src="docs/screenshots/en/archive.png" width="200" alt="Sheet archive"></p>

### Sheet editor
- The sheet name is required, at least one column is needed, and column names must be unique.
- Column types:

  | Type | How it is filled in | In the export |
  |---|---|---|
  | **Text** | Keyboard or scan | Text, leading zeros kept |
  | **Number** | Numeric keyboard or scan, validated | Number |
  | **Date** | Calendar picker | Date (`YYYY-MM-DD`) |
  | **Date and time (auto)** | Set automatically when the row is saved | Date and time |
  | **Yes/No** | "Yes" and "No" buttons | The word "Yes" or "No" in the app language |
  | **List** | Tap one of the options defined in the editor | The option's text |

- List options are added in the editor one by one or several at once separated by ";" (for example `Warehouse A; Warehouse B; Showroom`) and removed with a cross.
- **Scannable** flag: the field gets a scanner button and joins the queue of the main Scan button.
- **Unique** flag: a repeated value is caught right away, before the row is saved.
- **Pin** flag: the field keeps its value after the row is saved (see below).
- Columns are reordered by dragging the handle.
- **Counting mode** (off by default): pick a code column and a numeric quantity column. Scanning the same code again adds 1 to its quantity instead of warning about a duplicate.
- Columns of a sheet that already has data can be added, renamed and reordered without losing anything. Values are stored by column id, not by name. Deleting a column with data asks for confirmation.

### Data entry
- A compact form in column order on top, the table of rows below. The border between them can be dragged.
- The **Scan** button fills every empty scannable field in turn. The scanner shows which field it is waiting for and how many are left ("2 of 3").
- Every scannable field also has its own scanner button.
- **Save** checks numbers and duplicates, writes the row to the database immediately and clears the form.
- If a unique column already has the value, the app beeps and vibrates, then offers three options: **skip**, **add anyway** or **open the existing row**.
- **Pinned values.** The pin next to a field keeps its value: set "Warehouse A" once and scan 300 items, the location stays in the form after every save. Tap the pin right in the form or set the flag in the editor. The Scan button skips pinned fields. In counting mode new rows get the pinned values too.
- Yes/No and List fields are filled with one tap; tapping again clears the field. A Date field opens a calendar.

### Counting mode
- Handy for stocktaking and receiving when there are many identical items: scan every item in a row and the table ends up with one row per code with the total quantity.
- A new code is saved straight away as a row with quantity 1, and the camera stays open. The scanner shows what happened: "New row · 1" or "+1 · total 5".
- In counting mode the same code is accepted again after just one second.
- With manual entry, the quantity from the form (for example `12` or `2.5`) is added to the existing row and the other filled fields are updated. The result can be undone within 5 seconds.
- If the mode is turned on without a numeric column, the editor adds a "Qty" column itself.

### Table
- Row numbers, striped rows and a grid, like in Excel.
- Sort by any column by tapping its header: ascending, descending, back to default (newest first). Numbers sort as numbers, dates as dates.
- Tap a row to edit it. A long press only selects the row and deletes nothing: more rows can then be marked with taps, or all of them selected. The trash button at the top deletes the selection, and an Undo bar appears for 5 seconds. Back or the cross clears the selection.
- **Search** (magnifier in the top bar) looks through all columns or one chosen column, ignoring case. Dates and Yes/No are matched the way they appear in the table. Below the sheet name you see "Found 4 of 24".
- Built for sheets of up to 50,000 rows.

<p align="center"><img src="docs/screenshots/en/selection.png" width="200" alt="Selected rows"> <img src="docs/screenshots/en/deleted_undo.png" width="200" alt="Deleted, can be undone"></p>

### Scanner
- Powered by [zxing-cpp](https://github.com/zxing-cpp/zxing-cpp): it reads Micro QR and rMQR, which ML Kit does not, and works without a network.
- Torch, zoom with a slider or pinch, autofocus and tap to focus, an aiming frame.
- Scan confirmation: sound, vibration and the value shown on screen for a second.
- Protection against double reads: the same code is not accepted again for 2 seconds (1 second in counting mode).
- **Several codes in view** (neighbouring shelf labels, a box with several stickers): the frame freezes, the codes are outlined and numbered, and you tap the right one on the picture or in the list below. The app never guesses: while more than one code is in view, it accepts nothing by itself. This can be turned off in Settings (Scanner); then the code nearest the centre of the frame is taken at once.
  - A lone code is accepted once it has stayed alone in view for about a third of a second: the camera often reads neighbouring labels a frame later, and without this pause whichever code was read first would be taken.
  - When there are several codes, the app searches again, more thoroughly: first the frozen frame (whole and by enlarged quarters), then the camera focuses on the centre, takes a photo of about 12 MP and searches that. This finds small dense barcodes on labels (S/N, P/N, MAC). While it searches, a bar runs above the picture with "Looking for more codes…", and the list grows as codes are found.
- **Higher camera resolution** (Settings → Scanner, off by default): a 1920×1440 live stream instead of 1280×960. Useful for small dense codes such as serial numbers on boxes; on weak phones recognition may get slower. If the camera cannot do this resolution, the nearest smaller one is used.
- **Photo and find**: a button at the bottom of the scanner. The camera focuses on the centre, takes a photo of about 12 MP and searches it thoroughly. Use it for small codes the live view cannot make out (for example a narrow S/N on a box). One code is filled in straight away, several open the chooser.
- **Scan from a photo**: the gallery icon on the scanner opens the system photo picker. One code is filled in straight away, several are shown in the same chooser. No photo permission is needed, and the button works even without camera permission.
- Formats you do not need can be turned off in Settings to reduce false reads.

### Interface
- Five languages: English (default), Russian, French, Spanish and Kazakh.
- Light and dark theme following the system setting.
- A dense layout for one-handed work in a warehouse: the form and the table take as little space as possible.

## How to use

1. Tap **+** on the home screen and enter a sheet name.
2. Add columns, for example "Asset no." (Text, scannable, unique), "Item" (Text), "Qty" (Number), "Time" (Date and time, auto).
3. Tap **Save**: the sheet opens straight into data entry.
4. Tap **Scan**, point the camera at a code, then tap **Save**. The row appears in the table.
5. When you are done, tap the export icon, pick CSV or Excel, and save the file or share it by mail, Telegram or Drive.

## Languages

| Language | Code |
|---|---|
| English (default) | `en` |
| Русский | `ru` |
| Français | `fr` |
| Español | `es` |
| Қазақша | `kk` |

By default the app follows the system language, and falls back to English if that language is not available. The language can be chosen in the app's settings. On Android 13 and newer it also appears in the system settings (App languages).

All button and chip labels shrink their font automatically when a translation is longer than the English text, so nothing gets cut off. Every screen in every language is rendered by a screenshot test on a narrow 360 dp phone:

<p align="center"><img src="docs/screenshots/languages.png" width="900" alt="Data entry screen in five languages"></p>

### Adding a translation

1. Copy `app/src/main/res/values/strings.xml` to `app/src/main/res/values-<code>/strings.xml` and translate the strings. `app_name` does not need translating.
2. Add the language code to `localeFilters` in `app/build.gradle.kts`, to `app/src/main/res/xml/locales_config.xml` and to the `AppLanguage.options` list.
3. Add a test to `ScreenshotTest.kt`, run `./gradlew :app:testDebugUnitTest` and look at the screenshots in `app/build/screens/<code>/`.

## Supported codes

| 2D | 1D |
|---|---|
| QR Code | EAN-8, EAN-13 |
| Micro QR | UPC-A, UPC-E |
| rMQR | Code 128 |
| Data Matrix | Code 39, Code 93 |
| Aztec | ITF |
| PDF417 | Codabar |

## Export

The file is named `<sheet>_<YYYY-MM-DD_hhmm>.csv` or `.xlsx`. It can be saved to any folder through the system dialog or sent with Share.

If a search is active, the export dialog offers a choice: **found rows only** (selected by default) or **all rows**. Rows are exported in the order they were created. Auto-export to a folder always writes the whole sheet.

### Auto-export to a folder
- Turned on in Settings. Pick any folder through the system dialog: phone storage, an SD card, or a folder synced by Nextcloud, Google Drive, Syncthing or another client. That way the data reaches your server while the app itself still has no internet access.
- Each sheet is written to one file, `<sheet>.xlsx` and/or `<sheet>.csv` (the format is selectable), overwritten 3 seconds after the last change. If two sheets have the same name, the second one gets its number appended.
- Changes that had no time to be written (for example, the app was closed) are written on the next start.
- Settings show the time of the last export and an error if access to the folder was lost. There is an "Export all now" button.

### CSV
- UTF-8 with BOM, so Excel shows Cyrillic and other non-Latin text correctly on double-click.
- The default separator is ";" with a decimal comma, which Russian and European versions of Excel read. Settings can switch to "," with a decimal point.
- **Protect codes for Excel** (on by default). When Excel opens a CSV it turns `00123` into `123` and long codes into `4.60123E+12`. So such values are written as `="00123"`, and Excel shows them unchanged. The protection can be turned off in Settings.
- Date and time are written as `YYYY-MM-DD hh:mm:ss`, dates without time as `YYYY-MM-DD`.

### XLSX
- Its own streaming generator without Apache POI: the APK is tens of megabytes smaller, and 50,000 rows export in a fraction of a second.
- The first row holds bold, frozen headers.
- Numbers are written as numbers, dates and date-times as real Excel dates, codes as text with the "@" format, so leading zeros are kept.
- Files are checked in LibreOffice Calc and openpyxl.

## Privacy

- The only permission the user is asked for is the camera. The app also uses `VIBRATE`, a normal system permission that needs no prompt: it is used for a noticeable duplicate alert.
- There is no `INTERNET` permission. It is explicitly removed from the final manifest even if some library wants to add it.
- Data is stored only in a local SQLite database on the phone. Android system backup is off (`allowBackup="false"`).
- No analytics, ads or third-party SDKs.

## Building from source

You need:
- JDK 17 or newer;
- Android SDK: Platform 36 and Build-Tools 35.0.1 (easiest through Android Studio).

```bash
git clone https://github.com/pavel-glukhov/Beepsheet.git
cd Beepsheet
echo "sdk.dir=/path/to/Android/Sdk" > local.properties   # Android Studio creates this file itself

./gradlew :app:assembleDebug          # debug build
./gradlew :app:testDebugUnitTest      # unit and screenshot tests
./gradlew :app:assembleRelease        # release with R8, about 7 MB
```

The APK ends up in `app/build/outputs/apk/`.

### Release signing

The signing key is not in the repository. Put a `keystore.properties` file next to `settings.gradle.kts`:

```properties
storeFile=release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Without this file the release build is signed with the debug key.

## Architecture

| Component | Choice |
|---|---|
| Language and UI | Kotlin, Jetpack Compose, Material 3 |
| Camera | CameraX |
| Recognition | zxing-cpp (Android wrapper) |
| Storage | SQLite through Room |
| XLSX | Own generator (XLSX is a zip of XML) |
| Architecture | MVVM, single Activity, Navigation Compose |
| Minimum version | Android 8.0 (API 26) |

The data model has four tables:

- `sheets`: id, name, created and changed dates, counting mode settings (code and quantity columns), date moved to the archive;
- `columns`: id, sheet, position, name, type, scannable, unique and pinned flags, list options;
- `data_rows`: id, sheet, created and changed dates;
- `cells`: row, column, value, with an index on (column, value) for instant duplicate checks.

Every row is written to the database as soon as it is saved, so data survives closing the app and restarting the phone.

## Project structure

```
app/src/main/java/app/beepsheet/
├── BeepsheetApp.kt            # Application: database, repository, settings, export
├── MainActivity.kt
├── data/                      # Room: entities, DAO, repository, settings
├── export/                    # CsvWriter, XlsxWriter, Exporter, AutoExporter
├── scan/                      # Scanner (CameraX + zxing-cpp), code chooser, photo scan
└── ui/
    ├── sheets/                # Sheet list and archive
    ├── editor/                # Sheet editor
    ├── data/                  # Data entry and table
    ├── settings/              # Settings
    ├── common/                # Shared components, export dialog, language picker
    └── theme/                 # Colours, typography, shapes
docs/
├── SPEC.md                    # Specification (Russian)
└── screenshots/
```

## Tests

```bash
./gradlew :app:testDebugUnitTest
```

- **Export**: BOM, quoting and escaping in CSV, code protection, XLSX archive parts, cell types, Excel dates, file and sheet names.
- **Counting mode**: repeated scans add up, a new code creates a row, manual entry adds the quantity; auto-export file names.
- **Database migration**: a version 1 database built from the exported schema opens with the current version without losing data.
- **Delete and archive**: row selection and delete with undo; an archived sheet keeps its rows, can be restored and is purged after its period.
- **Scanner**: a lone code is accepted only after the pause, if no neighbours show up.
- **Entry logic**: number normalisation (`12,5`, `1 000`), type-aware sorting, sorting 50,000 rows.
- **Performance**: XLSX and CSV generation for 10,000 and 50,000 rows; sample files are written to `app/build/export-samples/`.
- **Screenshots**: Robolectric and Roborazzi render every screen and dialog in five languages and in dark theme into `app/build/screens/<language>/`, so layout and translations can be checked without a phone.

## Roadmap

| Version | Contents |
|---|---|
| 0.2 | Sheets, editor, scannable and unique columns, form and Scan button, table with sorting, editing and deleting, all code formats, CSV and XLSX export |
| 0.3 | Interface in English, Russian, French, Spanish and Kazakh; in-app language picker; button labels that never get cut off |
| 0.4 | Counting mode (scanning again adds to the quantity); auto-export of sheets to a chosen folder for syncing with a server |
| 0.5 | Pinned values; Date, Yes/No and List types; tap to choose when several codes are in view; row search and export of found rows only; scan from a gallery photo |
| 0.5.1 | Safe delete: a long press selects rows (one or several), the trash button deletes them with undo for 5 seconds |
| 0.5.2 | More reliable code choice: a lone code waits a moment for neighbours before it is accepted |
| 0.5.3 | Several codes in view: a full-resolution photo finds small barcodes on labels; 1080p scanner stream |
| 0.5.4 | Second search of the frozen frame and of enlarged quarters; focused, full-quality photo for the chooser; Photo and find button for small codes; gallery photos searched the same way |
| 0.5.5 | Higher camera resolution setting (1920×1440; off by default: 1280×960) |
| **0.6.0 (current)** | Archive of deleted sheets: undo, restore from the archive, keep period in Settings (30 days by default), explanation on the first delete |
| Later | Continuous scan (rows save themselves); import CSV/XLSX as a reference list (a scan fills in the name); backup of all sheets to a file; support for hardware scanners (Urovo, Zebra) |

## License

[GNU General Public License v3.0](LICENSE).

Libraries used: zxing-cpp (Apache 2.0), AndroidX and Jetpack Compose (Apache 2.0).
