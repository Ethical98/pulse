# Pulse: recovery, strain, sleep and true active calories for Fitbit Air + Pixel

A native Android app (Kotlin + Jetpack Compose) for the Pixel 9 Pro. It reads your Google Fitbit Air / Pixel Watch data
from **Health Connect**, the on-device health API that the Google Health app syncs into. It then works out the metrics
Google Health doesn't show you. Everything is processed on the phone. The app has no internet permission.

## Features

| Area | What you get |
|---|---|
| **Active calories** | Hourly *active* energy = total − BMR (the definition Apple and Garmin use), a 24-hour chart, a 14-day trend vs your goal, a split between workout and everyday activity, a heart-rate cross-check (Keytel 2005) and energy balance against logged food |
| **Recovery** (Whoop-style) | A 0–100% score from HRV, resting HR, sleep performance, respiratory rate and skin temperature, each compared with your own 30-day baseline. Shows green/yellow/red, what drove the score, and HRV/RHR trends with your normal range shaded |
| **Strain** (Whoop-style) | Day strain from 0 to 21 (Banister TRIMP on heart-rate reserve), a strain target based on your recovery, time in heart-rate zones with bpm ranges, a day heart-rate chart coloured by zone, and strain plus calories for each workout |
| **Sleep** | Sleep performance against a personal need (baseline + strain + debt − naps), stages, restorative sleep, efficiency, consistency, disturbances, sleep debt, and lowest and average HR |
| **Sleep coach** | Tonight's bedtime for Peak (100%), Perform (85%) and Get by (70%) based on your wake time |
| **Stress monitor** | 0–3 stress every 5 minutes while you're awake and still, plus guided 4-in/6-out breathwork |
| **Journal** | Log 16 behaviours (alcohol, late caffeine, screens, meditation and more). Pulse shows how each one changes your next-day recovery |
| **Health age** | A Whoop Age-style estimate from RHR, VO₂ max, HRV, steps, sleep, consistency and zone minutes, with pace of ageing |
| **Trends** | 7/30/90-day trends for 11 metrics, each compared with the previous period |
| **Notifications** | Morning recovery, a bedtime reminder and optional high-stress nudges (hourly background sync) |

## Build the APK (no Android Studio needed)

1. Push this folder to a GitHub repo.
2. **Actions → Build APK** runs on push. It runs the engine unit tests and builds both APKs.
3. Download the `pulse-apk` artifact and install `app-release.apk` on your Pixel.

Or build locally with Android Studio (Ladybug or newer, JDK 17): open the folder and run `./gradlew assembleRelease`.

## First run

1. In the **Google Health app**, open profile → Settings → Health Connect and turn on sharing for **all** data types.
2. Open Pulse, tap **Connect Health Connect** and allow everything, including *past data* and *background* access.
3. Go to **More → Profile & settings** and set your birth year, sex, height and wake time. These drive BMR, heart-rate zones
   and the sleep coach.
4. Pulse backfills 30 days of data (90 if you granted past-data access). Recovery calibrates after 4 nights with data.

## How the numbers work

- **Active kcal**: `Σ hours max(0, total_h − BMR/24)`. BMR comes from Google Health if it's shared, otherwise from Mifflin–St Jeor.
- **Strain**: `21·(1 − e^(−TRIMP/170))`, with `TRIMP = Σ min·HRr·0.64·e^(1.92·HRr)` (women: 0.86, 1.67) and `HRr = (HR − rest)/(max − rest)`.
- **Recovery**: `100·logistic(0.6 + 1.2·z)`, where z weights HRV 50%, RHR 20%, sleep 20% and respiration 10% against your baseline. Skin-temperature deviation is a penalty.
- **Sleep need**: `baseline + 4 min × (strain − 8) + ⅓ of the 3-night debt − naps`.

All formulas live in `app/src/main/java/com/devansh/pulse/engine/` as plain Kotlin with unit tests. Tune them there.

## Data caveats

Pulse can only use what the Google Health app writes to Health Connect. If HRV or resting HR aren't shared, recovery falls back
to the signals it has, and resting HR is estimated from your lowest sleeping heart rate. The cloud **Google Health API** (the
successor to the Fitbit Web API) exposes more data types. It needs a Google Cloud project with OAuth and a restricted-scope
review, so this app uses the on-device route.
