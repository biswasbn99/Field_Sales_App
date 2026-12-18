# Field Sales App

Offline-first native Android (Kotlin + Jetpack Compose + Hilt + Room + WorkManager + Firebase) application for FMCG field sales reps and managers. Reps can check in at shops with GPS + live photo proof and take/edit orders in airplane mode; WorkManager syncs reliably when connectivity returns, resolving conflicts transparently.

## Demo Accounts
- `rep1@demo.com` / `Demo1234!` (Sales Rep)
- `rep2@demo.com` / `Demo1234!` (Sales Rep)
- `manager@demo.com` / `Demo1234!` (Manager)

> In debug builds, `LoginScreen` also provides **Preview Rep** and **Preview Manager** buttons for instant local UI inspection.

## APK
- Download: [`release/fieldsales-debug.apk`](release/fieldsales-debug.apk)
- Enable **Install unknown apps** on Android 8.0+ before installing.

## Features
- **Splash & Role Routing:** Cached offline session routes directly to Rep or Manager flows.
- **Shop Check-In (GPS + Live Photo):** High-accuracy single GPS fix (20s timeout, 30m stale fallback, mock detection), 100m/2km geofence flags, live camera capture stamped with shop/time/coords and compressed to ≤ 300 KB.
- **Order Taking & Editing:** Product search, quantity stepper (1–9,999), exact `Long` paisa arithmetic, price snapshot (`unitPricePaisa` + `priceVersion`), edit `PLACED` orders with `baseServerVer`.
- **Offline-First Sync Engine:** Transactional Room outbox (`sync_queue`), pull-before-push `CoreSyncDispatcher`, exponential backoff `RetryPolicy`, `REJECTED`/`BLOCKED` isolation, idempotent UUID document IDs.
- **Conflict Resolution:** Quoted-price honored + `PRICE_CHANGED` flag, server-wins on manager-cancelled/modified orders with rep alerts & local notifications.
- **Manager Dashboard:** Real-time Firestore listeners per rep, date picker (`Asia/Dhaka`), visit photo viewer + `geo:` Maps intent, Cancel Order & Mark Reviewed actions.

## Setup Steps
1. **Requirements:** Android Studio (Narwhal / Ladybug+), JDK 21 (source/target Java 11), Android 8.0+ (API 26+).
2. **Clone:** `git clone <repo-url>`
3. **Firebase:**
   - Open your Firebase project (`field-sales-app-747fa`) and register Android app `com.bnbiswas.fieldsalesapp`.
   - Download `google-services.json` and place it in `app/google-services.json`.
   - Enable Email/Password Auth, Cloud Firestore, and Cloud Storage.
   - Apply `firebase/firestore.rules`, `firebase/storage.rules`, `firebase/firestore.indexes.json`, and seed `users`, `shops`, and `products` per `firebase/seed/users.md`.
4. **Build & Test:**
   - `./gradlew testDebugUnitTest`
   - `./gradlew assembleDebug`

## How to Test Offline
1. Log in as `rep1@demo.com` (with internet on) to pull assigned shops and products.
2. Enable **Airplane Mode**.
3. Open **Assigned Shops**, check in at a shop (GPS + live photo), and place an order.
4. Disable **Airplane Mode** — watch the top-bar **SyncBadge** sync automatically via WorkManager, then verify the visit & order in **Manager Dashboard**.

## Architecture
See [`docs/architecture.md`](docs/architecture.md) for the MVVM + Room single-source-of-truth diagram and `CoreSyncDispatcher` flow.

## Decisions

### Assumptions
- Each shop is assigned to one rep; master data (`shops`, `products`) is managed in Firebase Console.
- GPS works without internet; shop coordinates are approximate.
- Currency is BDT (stored in `Long` paisa); business timezone is `Asia/Dhaka`.

### Key Decisions & Why
- **Room + Outbox instead of Firestore offline cache:** Gives deterministic FIFO (`seq`) upload order, explicit retry/backoff, `REJECTED`/`BLOCKED` isolation, and atomic `@Transaction` guarantees across check-ins, orders, and queue items.
- **100 m Geofence Flag (not hard block):** Shop coordinates and indoor GPS drift; blocking stops real work. Flagging `OUT_OF_RANGE` (>100 m) with a mandatory reason and `FAR_AWAY` (>2 km) with a mandatory note keeps data honest.
- **Stale / Missing / Mock GPS:** Single 20s fix, 30-min last-known fallback (`STALE_LOCATION`), `MOCK_LOCATION` flag instead of silent block, hard block only when no usable location exists.
- **Quoted Price + `PRICE_CHANGED` Flag:** Honors what the customer agreed to offline while flagging the price delta for manager review.
- **Server-Wins on Cancelled / Version-Changed Orders:** Prevents zombie edits to cancelled orders; drops pending `UPDATE_ORDER` and alerts the rep.
- **Photo Storage Fallback:** Primary `FirebaseStorage`, with automatic fallback to `checkins/{id}/photo/main` Base64 in Firestore if Storage requires Blaze billing.
- **No Cloud Functions:** Conflict detection runs in `ConflictResolver` + Firestore transactions so the project stays on Firebase's free Spark plan.

### What I Would Improve With More Time
- Cloud Functions for authoritative server-side order validation and total calculation.
- Firebase App Check and stricter Storage read rules.
- Route map (osmdroid) and Play Services geofence reminders.
- Compose UI tests and GitHub Actions CI.

## Known Limitations
- `google-services.json` is excluded from git; you must place your project's `google-services.json` in `app/` to connect to live Firebase.
- Manager dashboard requires network connectivity for real-time Firestore listeners (with Firestore persistence enabled for recent cache).
