# expense

A simple, no-nonsense expense tracker for Android. Offline only: no network permission,
no accounts, no analytics, no ads, no cloud. Your data stays on the phone, plus an optional
daily backup into a folder you choose.

Kotlin, Jetpack Compose (Material 3), Room, MVVM, single activity. minSdk 26 (Android 8).
Works on small screens (down to about 240×320) and on keypad phones with a D-pad.

## Get the APK

**Latest build:** <https://github.com/plaintextlab/expense/releases/latest/download/expense.apk>
(direct download, no sign-in). All builds: [Releases](https://github.com/plaintextlab/expense/releases).

Every push runs [the build workflow](.github/workflows/build.yml): unit tests, then the
release APK (R8-shrunk and optimised: much faster than a debug build, and about 1.5 MB). A
push to `main` also publishes it as a release `v0.1.N`. Builds of other branches are only
kept as run artifacts under **Actions**.

APKs are signed with the committed `app/debug.keystore` and numbered by run, so each new
APK installs as an update and keeps your data. That key is public, which is fine for
personal use; anything distributed more widely needs a private release key.

## Build locally

Needs JDK 17 and the Android SDK (platform 35). Point `local.properties` at the SDK
(`sdk.dir=/path/to/Android/Sdk`) or set `ANDROID_HOME`, then:

```bash
./gradlew testDebugUnitTest   # unit tests
./gradlew assembleRelease     # app/build/outputs/apk/release/app-release.apk
```

## Using it

- **Add**: date (today by default; ‹ › step a day, tap it for a picker), amount,
  description, category. Save clears the form and keeps the date. Undo from the snackbar.
  - **Description** suggests what you've typed before, most used first; picking one also
    picks the category you usually use with it.
  - **Paid with**: Bank / cash or one of your cards (see Credit cards below).
  - **Category** is a search box: type `ff` and FF – Fast food is first. Matches codes,
    word initials ("ff" → Fast food) and names; most used categories first. Done on the
    keyboard picks the top match and saves.
  - Below the form, the chosen day's entries and total, so you can see what's already in
    before adding. Changing the date shows that day's entries.
- **History** opens on a summary of this month:
  - spent today, spent this month, and spent on credit cards this month (totals include
    card purchases; transfers such as cash withdrawals and card bills are left out)
  - the top 5 expenses this month (tap one to edit or delete it)
  - spending by category: a ring, and under it every category you spent in this month with its
    colour, amount and share. Tap a category, or its slice, for its entries
  - credit cards: what's due and unbilled
  - **Calendar**: the current month, each day showing its total. Tap a day for its entries;
    tap the month name to zoom out to the year (12 months with totals), then tap a month.
    ‹ › step a month, or a year. Weeks start on Sunday.
  In a day, tap an entry for **Edit** or **Delete**; you can also swipe it, or press
  Delete/Clear on a focused entry. Every delete asks first, and Undo is offered afterwards.
- **Settings**: **Credit cards** (names, statement and due days), **Categories** (add, rename,
  recode, recolour, reorder by dragging ≡ or with ↑ ↓, exclude from totals, archive or delete),
  **Backup & data** (daily auto-backup, export all or expenses only, import) and
  **Appearance** (an accent colour, or plain black & white; or **Material theme**, which takes its
  colours from your wallpaper on Android 12 and up, and uses the standard Material colours on
  older phones, for the app and its widgets; a **scrolling date picker**, day, month and year
  wheels in place of the calendar or typed date (the picker's own **Wheels** and **Calendar**
  buttons switch too); and text size from small to extra large, on top of the phone's own
  font size).

Every category has its own colour, and no two look alike. Change it in the category's editor;
picking one that another category has swaps the two. There are 20 colours: beyond 20 categories the
rest show grey.

Emoji work everywhere text does (descriptions, category and card names) and survive CSV
export, import and backups (files are UTF-8).

### Pay period, income and budgets

- **Salary day** (Settings › Budget & salary): the day of the month your pay period starts. History's
  totals, top lists and budgets, and the widget's third line, count from it instead of the 1st
  (empty means the 1st, the calendar month; 31 means the month's last day). The calendar stays a
  plain calendar.
- **Income**: on Add, switch **Expense | Income**. An income marked **Salary** starts a new pay
  period on the day it came, so every budget starts again; pay up to 10 days early counts for that
  salary day. Other income just adds to the period. History shows the period's income and what's
  left after spending; tap it for the list, to edit or delete.
- **Budgets**: give any counted category a budget per pay period (in its editor, or from Budget &
  salary). History lists each one with a bar: spent of budget, **left**, or **over** (in red, listed
  first), then all budgets together with a daily allowance for the days left and anything spent
  without a budget. Add shows what's left in the chosen category's budget, and after this entry.
- **Editing a category** that has entries: a change to its code, name or "exclude from totals"
  shows on every one of its entries, so you're asked first. Typing another category's code offers
  to **merge**: its entries move there and the old category is removed.


### Investments

Log what you invest like any entry, under **INV Investment**. It never counts as spending or towards
a budget. History shows **Invested** this month and in all; tap it for the list. Only what you put
in is tracked: no values, profit or loss. To split it up (stocks, gold, ...), add categories and
turn on **Investment** in their editor.

### Credit cards

On Add, tick **Credit card purchase**. If you have no card set up, one called "Credit card" is made
for you; with several, choose which. What you owe goes up with each purchase and down with each bill
payment, and shows as **Card to pay** in History and on the **Credit card** widget.

To follow bills and due dates, add each card in **Settings › Credit cards** with its **statement day** (the day the bill is
made; 31 means month end) and, optionally, its **due day**. A card's bill covers purchases from
the day after one statement up to the next statement day.

If a card already has an unpaid bill when you start, enter it as **Unpaid bill** with the date
it was owed on. The card then keeps a running total from that date: the balance, plus each
statement since, minus each payment, so an unpaid bill carries into the next statement.
Purchases and payments logged before that date are taken as already included. New cards always
keep a running total. (A card added before v0.1.27 without an unpaid bill counts only its latest
statement, taking older ones as settled; enter an unpaid bill, 0 for none, to change that.)

A card purchase counts as spending on the day you make it, like any other.

- History shows **Card to pay** near the top: everything owed, and what is **due** when.
  Tap it to see each card's last **statement** (with its due date) and what's **unbilled**
  since, which goes on the next bill. Tap either one to list its purchases; ‹ › step through
  past cycles.
- **Paying a bill**: tap **Record payment** under the card (the amount starts at what's left),
  or add it yourself under CC Card bill (with one card it is chosen for you; with several, set
  **Pays bill of**). Each statement
  shows what's left to pay, how much you've paid, and **overdue** if its due date passed
  before it was paid in full. Payments dated after a statement date go towards that statement.
- The summary widget shows **Card due** (left to pay on the latest statements) and
  **Outstanding** (due plus unbilled, less anything paid beyond a bill) across all cards.
- Bill payments are logged under CC Card bill (or another category excluded from totals), so
  the purchases aren't counted twice.
- A card with purchases can only be archived, not deleted.

### Daily auto-backup

Settings › Backup & data › **Back up every day**, then choose a folder (e.g. Documents).
Once a day the app writes two files there:

- `expense-backup-YYYY-MM-DD.csv`: every expense, in the CSV format below
- `expense-categories-YYYY-MM-DD.csv`: every category's code, name, "excluded" flag,
  order, archived state, budget, colour and investment flag
- `expense-cards-YYYY-MM-DD.csv`: every card's name, statement and due days, and unpaid
  bill with its date
- `expense-income-YYYY-MM-DD.csv`: every income entry (`Date,Amount,Description,Salary`)

For a one-off full copy, use **Export all to a folder**: it writes the same four files to a
folder you pick. **Export expenses only** writes just the expenses CSV, which names each
purchase's card but not the card's billing days.

It keeps the newest 14 days and deletes older backup files it made; other files in the
folder are never touched. The files stay if the app is uninstalled. To restore, Import CSV
all four files, in any order. Runs via WorkManager, which needs no network. The salary day is a
setting, not data, so set it again after restoring on a new phone.

### Home-screen widgets

- **Spending summary** (2×2, resizable): spent today, this week and this pay period, and the
  card due and total outstanding (see Credit cards). Spent figures exclude transfer categories.
  Tap it to open History. It updates whenever you add, edit, delete or import, and again
  just after midnight.
- **Credit card** (2×1, resizable): what you owe on cards, and how much is due when.
- **Add expense** (1×1): opens the app on Add with the amount field ready.

Both follow dark mode, and the **Material theme** setting (Settings › Appearance).

Some keypad-phone launchers have no widget support; the app works the same without them.

A category that has entries can't be deleted, only archived: it disappears from Add but
still shows in History. Unused categories can be deleted.

## CSV format

```
Date,Amount,Description,Category,Card,PaysCard
2026-12-19,120.50,"Tea, ""masala"" & samosa",FF,,
2026-12-19,5000,ATM,W,,
2026-12-19,2499,Shoes,X,HDFC,
2026-12-19,18000,HDFC bill,CC,,HDFC
```

- Header row first. RFC 4180: comma separated, CRLF line endings, UTF-8. A field with a
  comma, double quote or line break is wrapped in double quotes, and quotes inside it
  are doubled.
- **Date**: `yyyy-MM-dd`.
- **Amount**: rupees, plain digits with up to two decimals (`120`, `120.5`, `120.50`).
  On import, `₹` and grouping commas inside a quoted field are tolerated.
- **Description**: free text, may be empty.
- **Category**: the category code (matched ignoring case).
- **Card**: the card's name for a card purchase, otherwise empty. Optional on import: files
  with only four columns import as bank / cash. An unknown card name is added as a new card
  (statement at month end; set its days in Settings). `card` / `yes` from v0.1.10 go to your
  first card.
- **PaysCard**: for a card bill payment, the name of the card it pays; otherwise empty. Optional.

Import:

- Unknown category codes are created automatically (name = code; rename them in Settings).
- Exact duplicates of entries already in the app (same date, amount, description and
  category) are skipped. Duplicates are counted per copy: re-importing an export changes
  nothing, and importing an export into an empty app recreates it exactly, including
  repeated identical entries.
- Rows with a bad date, amount or column count are skipped and reported by line number.
- The result shows imported, skipped and invalid counts.
- A backup's categories file (`Code,Name,ExcludeFromTotals,SortOrder,Archived,Budget,Color,Investment`) is recognised
  by its header: existing codes get the file's name, flags, order, budget and
  colour, unknown ones are created. (Files without the Budget, Color or
  Investment column leave those as they are.)
- A backup's income file is recognised by its header; exact duplicates are skipped.
- A backup's cards file (`Name,StatementDay,DueDay,SortOrder,Archived,OpeningBalance,OpeningDate`)
  is recognised the same way and restores each card's days and unpaid bill.

## Project layout

```
app/src/main/java/app/simpleexpense/
  data/     Room entities, DAOs, database (+ seed categories, migrations), repository
  domain/   Pure logic: money, periods, totals, CSV, search and suggestions, backup naming
  ui/       Compose screens: add/, history/, settings/, common/, theme/
  backup/   Daily auto-backup (WorkManager + Storage Access Framework)
  widget/   Home-screen widgets (plain RemoteViews, no extra library)
app/src/test/   JVM unit tests for domain/
app/schemas/    Exported Room schemas, one JSON per database version
```

## Database migrations

The schema is versioned from v1 and every version is exported to `app/schemas/`. There is
no destructive fallback, so a missing migration fails loudly instead of wiping data. To
change the schema: bump `AppDatabase.VERSION`, add a `Migration(n, n + 1)` to
`Migrations.ALL`, and test it with `MigrationTestHelper` against the exported JSON.
