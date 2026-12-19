# expense

A simple, no-nonsense expense tracker for Android. Offline only: no network permission,
no accounts, no analytics, no ads, no cloud backup. Your data stays on the phone unless
you export it.

Kotlin, Jetpack Compose (Material 3), Room, MVVM, single activity. minSdk 26 (Android 8).
Works on small screens (down to about 240×320) and on keypad phones with a D-pad.

## Get the APK

**Latest build:** <https://github.com/plaintextlab/expense/releases/latest/download/expense.apk>
(direct download, no sign-in). All builds: [Releases](https://github.com/plaintextlab/expense/releases).

Every push runs [the build workflow](.github/workflows/build.yml): unit tests, then a debug
APK. A push to `main` also publishes it as a release `v0.1.N`. Builds of other branches are
only kept as run artifacts under **Actions** (a zip with `app-debug.apk` inside).

Debug builds are signed with the committed `app/debug.keystore` and numbered by run, so
each new APK installs as an update and keeps your data.

## Build locally

Needs JDK 17 and the Android SDK (platform 35). Point `local.properties` at the SDK
(`sdk.dir=/path/to/Android/Sdk`) or set `ANDROID_HOME`, then:

```bash
./gradlew testDebugUnitTest   # unit tests
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
```

## Using it

- **Add**: date (today by default; ‹ › step a day, tap it for a picker), amount, optional
  description, category. Save clears the form and keeps the date. Undo from the snackbar.
- **History**: kept short so it stays fast: every entry of the last 3 days, daily totals for
  the last 7 days (tap one to open that day), and monthly totals for the last 12 months.
  Any other day: **Go to date…** and type the date, then ‹ › to step day by day. Totals
  leave out transfer categories, which are shown separately as "excl.".
  Tap an entry for **Edit** or **Delete**. You can also swipe it, or press Delete/Clear on a
  focused entry. Every delete asks for confirmation, and Undo is offered afterwards.
- **Settings**: add, rename, recode, reorder (drag ≡, or ↑ ↓), exclude from totals,
  archive or delete categories; export and import CSV.

### Home-screen widgets

- **Spending summary** (2×2, resizable): spent today, this week and this
  month, excluding transfer categories. Tap it to open History. It updates whenever you
  add, edit, delete or import, and again just after midnight.
- **Add expense** (1×1): opens the app on Add with the amount field ready.

Some keypad-phone launchers have no widget support; the app works the same without them.

A category that has entries can't be deleted, only archived: it disappears from Add but
still shows in History. Unused categories can be deleted.

## CSV format

```
Date,Amount,Description,Category
2026-12-19,120.50,"Tea, ""masala"" & samosa",FF
2026-12-19,5000,ATM,W
```

- Header row first. RFC 4180: comma separated, CRLF line endings, UTF-8. A field with a
  comma, double quote or line break is wrapped in double quotes, and quotes inside it
  are doubled.
- **Date**: `yyyy-MM-dd`.
- **Amount**: rupees, plain digits with up to two decimals (`120`, `120.5`, `120.50`).
  On import, `₹` and grouping commas inside a quoted field are tolerated.
- **Description**: free text, may be empty.
- **Category**: the category code (matched ignoring case).

Import:

- Unknown category codes are created automatically (name = code; rename them in Settings).
- Exact duplicates of entries already in the app (same date, amount, description and
  category) are skipped. Duplicates are counted per copy: re-importing an export changes
  nothing, and importing an export into an empty app recreates it exactly, including
  repeated identical entries.
- Rows with a bad date, amount or column count are skipped and reported by line number.
- The result shows imported, skipped and invalid counts.

## Project layout

```
app/src/main/java/app/simpleexpense/
  data/     Room entities, DAOs, database (+ seed categories, migrations), repository
  domain/   Pure logic: money formatting, periods, totals, CSV, input rules
  ui/       Compose screens: add/, history/, settings/, common/, theme/
  widget/   Home-screen widgets (plain RemoteViews, no extra library)
app/src/test/   JVM unit tests for domain/
app/schemas/    Exported Room schemas, one JSON per database version
```

## Database migrations

The schema is versioned from v1 and every version is exported to `app/schemas/`. There is
no destructive fallback, so a missing migration fails loudly instead of wiping data. To
change the schema: bump `AppDatabase.VERSION`, add a `Migration(n, n + 1)` to
`Migrations.ALL`, and test it with `MigrationTestHelper` against the exported JSON.
