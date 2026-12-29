# Weekly Pot

A small Android app that records a savings plan: week 1 puts in 10,000 ₫, week 2 puts in 20,000 ₫, and so on.
A side pot records any extra money. The app only keeps records. It never moves money and never goes online.

- **Records:** one SQLite file in the app's private storage. Uninstalling the app deletes them, and there is no backup.
- **Plan:** 52 weeks from the day the app is first opened. The sliders icon changes the amount, the length and the start.
- **Runs on:** Android 8.0 (API 26) and later. It targets API 36 and asks for no permissions.

## Code

Everything is in `app/src/main/java/app/weeklypot`, in plain Java with no libraries.

- `Plan`: the week arithmetic.
- `Snapshot`: totals, missed weeks and what is due.
- `Store`: the saved data.
- `MainActivity`: the screen. `StairsView` draws the bars.

## Building

Open the folder in Android Studio and press Run. The Gradle files are written for that but have not been run yet.
`build.sh` is what made the ready APK. It uses Ubuntu's own Android packages instead of the Android SDK.

`signing/` holds the key that signs the app. An update must be signed with the same key to install over the old
version and keep its records, so keep a copy and don't publish it. `.gitignore` leaves it out of Git.

## Tests

`PlanTest` covers the arithmetic. `AppTest` drives the real screen and database with Robolectric, which runs
Android's own framework code (8.0, 13, 16 and 17) on a computer. Neither is a run on a phone.
