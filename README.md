# Weekly Pot

A small Android app that records a savings plan: week 1 puts in 10,000 ₫, week 2 puts in 20,000 ₫, and so on.
A side pot records any extra money. The app only keeps records. It never moves money.

- **Records:** one SQLite file and the transfer pictures, in the app's private storage. Uninstalling the app deletes
  them, and there is no backup.
- **Plan:** 52 weeks from the day the app is first opened. The sliders icon changes the currency, the amount, the
  length and the start.
- **Runs on:** Android 8.0 (API 26) and later. It targets API 36. Its only permission is internet access.

## Going online

The app goes online for one thing, exchange rates, and only when the calculator is opened, when "Update rates" is
pressed or when the plan's currency is changed. It asks at most every 12 hours unless "Update rates" is pressed.

The rates come from [Frankfurter](https://frankfurter.dev), which blends the rates central banks publish and needs no
account or key. The request is the same for everyone (every rate against the US dollar), so it says nothing about the
person's savings or which currencies they use. The last rates stay on the phone for offline use, with their dates,
and a rate can be typed by hand. As of December 29, 2026, Frankfurter's list had all 154 currencies in the app.

## Currencies

Amounts are whole numbers of a currency's smallest part, with the decimals ISO 4217 gives it: none for VND and JPY,
two for USD, three for KWD. The pot has one currency at a time.

Changing it converts every record, after showing the rate and the new total. Each record also keeps the amount and
currency it was first added with, so going back to that currency restores the first amounts exactly.

## Transfer pictures

A week or a side pot entry can have one picture. The camera app takes it, or the system's picker hands over the one
chosen, so the app needs no camera or storage permission. The app saves its own copy without the photo's location,
and deletes it with the entry.

## Code

Everything is in `app/src/main/java/app/weeklypot`, in plain Java with no libraries.

- `Plan`, `Snapshot`, `Entry`: the week arithmetic, the totals and what is due.
- `Unit`, `Money`: the currencies, and writing, reading and converting amounts.
- `Rates`, `RateSource`: the exchange rates and their download.
- `Store`: the saved data. `onUpgrade` brings records from 1.0 along.
- `Proofs`, `ShotProvider`: the transfer pictures.
- `MainActivity`, `ChartActivity`, `RatesActivity`, `ProofActivity`: the screens, on top of `Screen`.
- `StairsView`, `ChartView`, `CelebrationView`, `ZoomView`: what they draw.

## Building

Open the folder in Android Studio and press Run. The Gradle files are written for that but have not been run yet.
`build.sh` is what made the ready APK. It uses Ubuntu's own Android packages instead of the Android SDK.

`signing/` holds the key that signs the app. An update must be signed with the same key to install over the old
version and keep its records, so keep a copy and don't publish it. `.gitignore` leaves it out of Git.

## Tests

`PlanTest` covers the arithmetic, the currencies and the rates. `AppTest` drives the real screens, database and
pictures with Robolectric, which runs Android's own framework code (8.0, 13, 16 and 17) on a computer. It opens a
database written by version 1.0 to check that an update keeps every record. No test goes online or runs on a phone.
