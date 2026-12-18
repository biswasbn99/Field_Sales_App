# Field Sales App (Native Android – Kotlin)

An offline-first native Android application built with **Kotlin, Jetpack Compose, Hilt, Room, WorkManager, and Firebase (Authentication + Cloud Firestore)** for FMCG field sales representatives and managers. Sales reps can check in at shops with GPS + live photo proof and take/edit orders even in airplane mode; all data is stored transactionally in Room and synced automatically to Cloud Firestore when connectivity returns.

---

## Recruiter Checklist Compliance

| Requirement | Status | Implementation |
| --- | --- | --- |
| Native Android app (Kotlin) | Complete | Kotlin, Jetpack Compose, Material 3, MVVM + Hilt |
| Backend API (Firebase) | Complete | Firebase Auth, Cloud Firestore, Security Rules, Indexes |
| Shop check-in with GPS + live photo | Complete | `FusedLocationProviderClient` + `TakePicture` + `ImageCompressor` (≤ 300 KB) |
| Take orders from product list | Complete | 80-product catalog, search, qty stepper, `Long` paisa math, price snapshot |
| Works fully offline & auto-syncs | Complete | Room single source of truth + `sync_queue` outbox + WorkManager |
| Conflict resolution | Complete | Quoted-price + `PRICE_CHANGED` flag; server-wins on cancelled/edited orders |
| Manager view (today's visits & orders per rep) | Complete | In-app `manager` role with real-time Firestore listeners, photos, Maps links, Cancel/Review |
| Setup steps, APK download & Decisions | Complete | Included below |

---

## APK Download

- **Direct APK Download (GitHub Release v1.0.0):** https://github.com/biswasbn99/Field_Sales_App/releases/download/v1.0.0/FieldSalesApp-v1.0.0.apk
- **GitHub Release Page:** https://github.com/biswasbn99/Field_Sales_App/releases/tag/v1.0.0
- **Local Repo APK:** [`release/fieldsales-debug.apk`](release/fieldsales-debug.apk)
- **Installation:** On Android 8.0+ (API 26+), enable **Install unknown apps** when prompted, open the APK, and tap **Install**.

---

## Demo Accounts

All demo accounts are pre-provisioned in Firebase Auth and Firestore (`users/{uid}`):

- **Password (all accounts):** `Demo1234!`
- **Sales Reps:** `rep1@demo.com`, `rep2@demo.com`, `rep3@demo.com`, `rep4@demo.com`, `rep5@demo.com`, `rep6@demo.com`
- **Managers:** `manager@demo.com`, `manager1@demo.com`, `manager2@demo.com`, `manager3@demo.com`

---

## Features

- **Splash & Auto-Role Routing:** Caches authenticated user session and role (`rep` or `manager`) locally so offline app launches route directly to the user's dashboard without re-login.
- **Shop List (40 Seeded Shops):** Search by name/address, filter chips (`All`, `Not Visited`, `Visited`, `Order Taken`), nearest-first sorting using last-known GPS, and visit timestamps.
- **Shop Check-In (Proof of Visit):** Captures a high-accuracy single GPS fix (20s timeout, 30-min stale fallback, mock detection) and a live camera photo stamped with shop name, date/time, and coordinates, compressed to ≤ 300 KB.
- **Order Taking & Editing (80 Seeded Products):** Searchable catalog, quantity stepper (1–9,999), live total in BDT (`Long` paisa), price snapshot (`unitPricePaisa` + `priceVersion`), and editing for `PLACED` orders.
- **Today's History:** Interactive Visit and Order detail dialogs showing full visit proof, coordinates, order line items, and sync states; history restores from Firestore after logout/re-login.
- **Manager Dashboard:** Date selector (`Asia/Dhaka`), per-rep daily summary (visits, orders, total BDT, last sync, rep's last online GPS link), visit photo viewer with **Open in Maps**, and **Cancel Order** / **Mark Reviewed** actions.

---

## Setup Steps

### 1. Requirements
- Android Studio (Narwhal / Ladybug or newer)
- JDK 21 (project compiles with Java 11 compatibility)
- Android 8.0+ (API 26+) physical device or emulator

### 2. Clone the Repository
```bash
git clone https://github.com/biswasbn99/Field_Sales_App.git
cd Field_Sales_App
```

### 3. Firebase Configuration
The project is pre-configured with `app/google-services.json` for Firebase project `field-sales-app-747fa`, along with:
- Security Rules: [`firebase/firestore.rules`](firebase/firestore.rules), [`firebase/storage.rules`](firebase/storage.rules)
- Composite Indexes: [`firebase/firestore.indexes.json`](firebase/firestore.indexes.json)
- Seed Data: [`firebase/seed/shops.json`](firebase/seed/shops.json), [`firebase/seed/products.json`](firebase/seed/products.json), [`firebase/seed/users.md`](firebase/seed/users.md)

If you want to connect your own Firebase project:
1. Create a Firebase project and register Android app `com.bnbiswas.fieldsalesapp`.
2. Replace `app/google-services.json` with your downloaded config.
3. Enable **Authentication → Email/Password** and **Cloud Firestore**.
4. Deploy `firebase/firestore.rules` and `firebase/firestore.indexes.json`.
5. Create `users/{uid}` documents with `role: "rep"` or `"manager"`, and seed `shops` and `products`.

### 4. Build & Run Tests
```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
```

---

## How to Test Offline & Sync

1. Log in as `rep1@demo.com` / `Demo1234!` while online (automatically pulls all 40 shops, 80 products, and today's history into Room).
2. Turn on **Airplane Mode**.
3. Open **View Assigned Shops**, select a shop, capture GPS + live photo, and place an order.
4. Check the top-bar **Sync Badge** (shows `Offline (2)`) and **Today's History**.
5. Turn off **Airplane Mode** — `WorkManager` automatically syncs the check-in and order to Firestore in FIFO order.
6. Log in as `manager@demo.com` / `Demo1234!` (or check Firestore Console) to verify the visit photo, GPS coordinates, and order.

*(See [`docs/test-checklist.md`](docs/test-checklist.md) for the full manual test script including conflict scenarios.)*

---

## Architecture

See [`docs/architecture.md`](docs/architecture.md) for the full diagram.

- **MVVM + Repository + Light Clean Architecture:** UI (`Compose`) observes `StateFlow` from `ViewModel`s; `ViewModel`s invoke `UseCase`s / `Repository`s; `Room` is the single source of truth for all rep flows.
- **Transactional Outbox (`sync_queue`):** Saving a check-in or order writes the entity, queue operation, and `sync_logs` entry inside a single Room `@Transaction`.
- **Sync Engine (`CoreSyncDispatcher`):** Runs under a `Mutex` via `WorkManager` (`ExistingWorkPolicy.KEEP`) in strict order: **Auth Check → Delta Pull (`PullSyncer`) → Conflict Resolution (`ConflictResolver`) → FIFO Push (`PushSyncer`)**.
- **Testability:** `RemoteDataSource` has both `FirebaseRemoteDataSource` (production) and `FakeRemoteDataSource` (JVM unit tests for FIFO order, exponential backoff, `REJECTED`/`BLOCKED` isolation, idempotency, and conflicts).

---

## Decisions

### Assumptions
- Accounts are provisioned by an admin in Firebase Auth + `users/{uid}` (no public self-registration, preventing unauthorized users from choosing a `manager` role).
- GPS hardware works without internet; shop coordinates are approximate.
- Currency is **BDT** (stored as `Long` paisa = BDT × 100); business timezone is **`Asia/Dhaka`**.
- Managers have internet access when reviewing daily dashboards.

### Key Decisions & Why

| Decision | Choice Made | Why |
| --- | --- | --- |
| **Offline storage & sync** | Room + transactional `sync_queue` outbox instead of Firestore offline cache | Gives deterministic FIFO (`seq`) upload order, explicit retry/backoff, `REJECTED`/`BLOCKED` isolation, and atomic `@Transaction` guarantees. |
| **Check-in far from shop** | 100 m = `VERIFIED`; > 100 m = allowed with `OUT_OF_RANGE` flag + mandatory reason; > 2 km = `FAR_AWAY` + mandatory note | Shop coordinates and indoor GPS often drift; hard-blocking stops legitimate field work, while flagging preserves auditability. |
| **Stale / Missing / Mock GPS** | 20s high-accuracy fix; fallback to last-known ≤ 30 min (`STALE_LOCATION`); `MOCK_LOCATION` flagged; hard-block only if no usable location exists | Balances fraud visibility with real-world GPS unreliability; a visit with zero location cannot be verified. |
| **Price changed while offline** | Honor quoted snapshot price (`unitPricePaisa`, `priceVersion`) and flag `PRICE_CHANGED` | Rejecting loses a real customer order; auto-repricing changes what the customer agreed to. Flagging keeps the manager in control. |
| **Manager cancels order while rep is offline** | Server wins: pull-before-push marks local order `CANCELLED`, discards pending `UPDATE_ORDER`, and alerts the rep | Prevents zombie edits on cancelled orders and keeps the rep informed via in-app alert + local notification. |
| **Order without check-in** | Disallowed; order must link to a same-day check-in at the same shop | Ensures every order is backed by GPS + live photo proof. |
| **Photo proof & storage** | Live camera only, stamped, compressed ≤ 300 KB; Firebase Storage with automatic Firestore Base64 sub-doc fallback (`checkins/{id}/photo/main`) | Prevents reusing old gallery photos, saves mobile data, and works on Firebase's free Spark plan even if Storage isn't provisioned. |
| **Idempotency** | Client-generated UUIDs used as Firestore document IDs with `set()` | Retries after crashes or timeouts overwrite the same document cleanly with zero duplicates. |
| **Logout guard** | Logout blocked when offline or when unsynced items remain | Prevents accidental data loss of offline visits/orders. |
| **Manager view** | In-app role-based screens (`role = "manager"`) | Single maintainable Kotlin codebase meeting the brief's "web page or in-app role" requirement. |

---

## What I Would Improve With More Time & Future Work

- **Cloud Functions:** Authoritative server-side order validation, total recalculation, and automated price/geofence flagging.
- **Firebase App Check & Tighter Storage Rules:** Restrict API access to genuine app binaries and enforce role-based Storage read rules.
- **Route Map & Geofencing:** Interactive `osmdroid` map of remaining shops and Play Services geofence reminders when a rep approaches an unvisited shop.
- **Web Dashboard & Exports:** Dedicated React/Next.js manager web portal with CSV/Excel export and analytics.
- **Push Notifications (FCM):** Real-time push alerts to reps when a manager cancels or reviews an order.
- **Advanced Order & Proof Features:** Customer signature pad on orders, stock/inventory checks, discounts/VAT, and photo EXIF/duplicate-image verification.
- **Security & Quality:** SQLCipher local database encryption, Jetpack Compose UI tests, and GitHub Actions CI/CD for automated test & APK builds.

---

## Known Limitations
- Manager dashboard requires network connectivity for live Firestore snapshot listeners (Firestore local persistence caches recently viewed data).
- `Release` APK in `release/` is debug-signed for immediate recruiter installation; Play Store distribution requires signing with a private release keystore.
