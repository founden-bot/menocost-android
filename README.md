# MenoCost for Android

The Android app of [MenoCost.com](https://menocost.com): estrogen patch and pill reminders, a menopause symptom log, and what a refill costs today.

- **Today**: which patch, pill, gel or ring is due, the next spot to use, and a warning before the box runs out.
- **Symptoms**: hot flashes, night sweats, sleep, mood and more, with charts and a report for a visit.
- **Refills**: today's cash price and stock at a US pharmacy for the same medicine and strength.

Kotlin and Jetpack Compose, Android 8 and later. No account, no ads, no analytics: what is logged stays in one file on the phone, in the same format as the iPhone app's. It keeps records and compares prices. It is not a medical device, gives no diagnosis and never says what dose to take.

## Data

`app/src/main/assets/catalog.json` holds the FDA-approved medicines the app knows, from their labels. Prices come from the public list at `https://menocost.com/api/v1/refills`, the same for everybody: the phone reads the whole list and looks up the medicine itself.

## Build

`gradle assembleDebug` with Gradle 9.9 and JDK 21. Every push runs the tests, builds the release, walks through it on an emulator (`scripts/walk.py`) and keeps the unsigned bundle and the pictures as a release.
