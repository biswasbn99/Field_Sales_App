# Field Sales App

An offline-first native Android application (**Kotlin, Jetpack Compose, Hilt, Room, WorkManager, Firebase**) built for FMCG field sales teams. Sales representatives can verify shop visits with GPS and live photo proof and place or edit orders without internet connectivity; a transactional outbox syncs all changes to Cloud Firestore when connectivity returns, while managers monitor daily activity in real time.

---

## Download APK

- **Latest Release (v1.0.0):** [Download FieldSalesApp-v1.0.0.apk](https://github.com/biswasbn99/Field_Sales_App/releases/download/v1.0.0/FieldSalesApp-v1.0.0.apk)
- **Release Notes:** [GitHub Releases](https://github.com/biswasbn99/Field_Sales_App/releases/tag/v1.0.0)
- **Local Build:** [`release/fieldsales-debug.apk`](release/fieldsales-debug.apk)

> **Install on Android 8.0+:** Download the APK, enable **Install unknown apps** if prompted, and tap **Install**.

---

## Demo Accounts

All accounts are pre-configured in Firebase Auth and Cloud Firestore with password **`Demo1234!`**:

| Role | Email(s) |
| --- | --- |
| **Sales Rep** | `rep1@demo.com`, `rep2@demo.com`, `rep3@demo.com`, `rep4@demo.com`, `rep5@demo.com`, `rep6@demo.com` |
| **Manager** | `manager@demo.com` |

---

## Core Capabilities

- **Role-Based Offline Session:** Authenticates via Firebase Auth, caches `users/{uid}.role` locally, and routes directly to Rep or Manager screens even offline.
- **Shop Check-In (Proof of Visit):** Captures a single high-accuracy GPS fix (with 30-minute stale fallback and mock detection) and a live camera photo stamped with shop name, timestamp, and coordinates, compressed to ≤ 300 KB.
- **Offline Order Management:** 80-product catalog with search, quantity stepper (1–9,999), `Long` paisa arithmetic, price snapshots (`unitPricePaisa`, `priceVersion`), edit support for `PLACED` orders, and full visit/order history.
- **Reliable Background Sync:** Room-backed transactional outbox (`sync_queue`) processed FIFO by WorkManager (`CoreSyncDispatcher`: Auth → Delta Pull → Conflict Resolution → Idempotent Push).
- **Manager Dashboard:** Real-time Firestore listeners filtered by business date (`Asia/Dhaka`), per-rep daily totals, last online GPS location links, visit photos with Google Maps intent, and order Cancel / Mark Reviewed actions.

---

## Screenshots

### 1. Authentication & Sales Rep Dashboard
<table>
  <tr>
    <th align="center" width="25%">Splash Screen</th>
    <th align="center" width="25%">Login Screen</th>
    <th align="center" width="25%">Rep Dashboard</th>
    <th align="center" width="25%">Assigned Shops</th>
  </tr>
  <tr>
    <td align="center"><img src="assets/images/1.splash_screen.jpeg" width="180" alt="Splash Screen" /></td>
    <td align="center"><img src="assets/images/2.Login_screen.jpeg" width="180" alt="Login Screen" /></td>
    <td align="center"><img src="assets/images/3.Rep_dashboard.jpeg" width="180" alt="Rep Dashboard" /></td>
    <td align="center"><img src="assets/images/4.assign_shop.jpeg" width="180" alt="Assigned Shops" /></td>
  </tr>
</table>

### 2. Shop Check-In & Rep History
<table>
  <tr>
    <th align="center" width="25%">Check-In (GPS & Photo)</th>
    <th align="center" width="25%">Check-In (Outcome)</th>
    <th align="center" width="25%">Visit History</th>
    <th align="center" width="25%">Order History</th>
  </tr>
  <tr>
    <td align="center"><img src="assets/images/5.shop_prove_1.jpeg" width="180" alt="Check-In GPS & Photo" /></td>
    <td align="center"><img src="assets/images/6.shop_prove_2.jpeg" width="180" alt="Check-In Outcome" /></td>
    <td align="center"><img src="assets/images/7.rep_view_visit_history.jpeg" width="180" alt="Visit History" /></td>
    <td align="center"><img src="assets/images/8.rep_view_order_history.jpeg" width="180" alt="Order History" /></td>
  </tr>
</table>

### 3. Visit/Order Details and Manager Dashboard & Inspection
<table>
  <tr>
    <th align="center" width="25%">Visit Details</th>
    <th align="center" width="25%">Order Details</th>
    <th align="center" width="25%">Manager Dashboard</th>
    <th align="center" width="25%">Rep Visits</th>
  </tr>
  <tr>
    <td align="center"><img src="assets/images/9.rep_view_visit_shop_details.jpeg" width="180" alt="Visit Details" /></td>
    <td align="center"><img src="assets/images/10.rep_view_order_details.jpeg" width="180" alt="Order Details" /></td>
    <td align="center"><img src="assets/images/11.manager_dashboard.jpeg" width="180" alt="Manager Dashboard" /></td>
    <td align="center"><img src="assets/images/12.manager_viewed_rep_shop_visits_details.jpeg" width="180" alt="Rep Visits" /></td>
  </tr>
</table>

### 4. Manager Inspection & Settings
<table>
  <tr>
    <th align="center" width="25%">Rep Orders</th>
    <th align="center" width="25%">Visit Proof & Map</th>
    <th align="center" width="25%">Order Review & Cancel</th>
    <th align="center" width="25%">Settings & Logout</th>
  </tr>
  <tr>
    <td align="center"><img src="assets/images/13.manager_viewed_rep_ordered_details.jpeg" width="180" alt="Rep Orders" /></td>
    <td align="center"><img src="assets/images/14.manager_view_rep_shop_info.jpeg" width="180" alt="Visit Proof & Map" /></td>
    <td align="center"><img src="assets/images/15.manager_view_shop_ordered_details.jpeg" width="180" alt="Order Review & Cancel" /></td>
    <td align="center"><img src="assets/images/16.logout_screen.jpeg" width="180" alt="Settings & Logout" /></td>
  </tr>
</table>

---

## Setup & Build

### Prerequisites
- Android Studio (Narwhal / Ladybug or newer)
- JDK 21 (Java 11 bytecode target)
- Android 8.0+ (API 26+) device or emulator

### Quick Start
```bash
git clone https://github.com/biswasbn99/Field_Sales_App.git
cd Field_Sales_App
```

1. **Firebase:** The repo includes `app/google-services.json` linked to `field-sales-app-747fa` along with [`firebase/firestore.rules`](firebase/firestore.rules), [`firebase/firestore.indexes.json`](firebase/firestore.indexes.json), and seed data in [`firebase/seed/`](firebase/seed/users.md). To use your own Firebase project, replace `app/google-services.json`, enable Email/Password Auth + Firestore, and deploy the rules and indexes.
2. **Test & Build:**
   ```powershell
   .\gradlew.bat testDebugUnitTest
   .\gradlew.bat assembleDebug
   ```

### Testing Offline Flow
1. Sign in online as `rep1@demo.com` (`Demo1234!`) to cache the 40 shops and 80 products locally.
2. Enable **Airplane Mode**, check in at a shop (GPS + live photo), and place an order.
3. Disable **Airplane Mode** — WorkManager automatically syncs queued items to Firestore.
4. Sign in as `manager@demo.com` to inspect the synced visit, photo, GPS coordinates, and order.

---

## Architecture

Details and diagrams are in [`docs/architecture.md`](docs/architecture.md) and [`docs/test-checklist.md`](docs/test-checklist.md).

- **MVVM + Repository:** Compose UI observes `StateFlow` from `ViewModel`s; Room is the single source of truth for all rep flows.
- **Atomic Outbox:** Check-ins and orders write their domain record, `sync_queue` entry, and `sync_logs` row inside a single Room `@Transaction`.
- **Testability:** `RemoteDataSource` is abstracted behind an interface with `FirebaseRemoteDataSource` (production) and `FakeRemoteDataSource` (JVM unit tests for FIFO ordering, exponential backoff, `REJECTED`/`BLOCKED` isolation, idempotency, and conflicts).

---

## Decisions

### Assumptions
- Accounts are provisioned by an admin in Firebase Auth and `users/{uid}` (no public self-registration, preventing unauthorized role escalation).
- GPS hardware operates offline; shop coordinates are approximate.
- Currency is **BDT** (stored in `Long` paisa to avoid floating-point rounding errors); business timezone is **`Asia/Dhaka`**.

### Key Decisions & Why

| Area | Decision | Rationale |
| --- | --- | --- |
| **Offline Engine** | Room + transactional `sync_queue` outbox | Guarantees deterministic FIFO upload order, explicit retry/backoff, `REJECTED`/`BLOCKED` isolation, and atomic local writes. |
| **Geofencing** | 100 m = `VERIFIED`; > 100 m = allowed with `OUT_OF_RANGE` + reason; > 2 km = `FAR_AWAY` + mandatory note | Shop pins and indoor GPS drift; blocking stops real field work, while flagging keeps records auditable. |
| **GPS Availability** | 20s single fix; ≤ 30 min last-known fallback (`STALE_LOCATION`); block only if no usable fix exists | Balances reliability in low-signal areas with visit verification integrity. |
| **Price Conflicts** | Honor quoted snapshot price and flag `PRICE_CHANGED` on sync | Preserves the customer's agreed price while surfacing changes for manager review. |
| **Order Cancellations** | Server wins on manager-cancelled or modified orders; local pending edits are discarded and the rep is alerted | Prevents stale offline edits from overwriting manager decisions. |
| **Photo Storage** | Live camera only, stamped, compressed ≤ 300 KB; Firebase Storage with Firestore Base64 fallback | Prevents gallery reuse, minimizes bandwidth, and works on Firebase's free Spark plan. |
| **Idempotency** | Client-generated UUIDs as Firestore document IDs with `set()` | Safe retries after network drops or process death without duplicates. |
| **Logout Guard** | Blocked while offline or when unsynced items exist | Prevents accidental loss of un-uploaded field data. |
| **Manager View** | In-app role-based dashboard (`role = "manager"`) | Single Kotlin codebase meeting the brief cleanly within project scope. |

### Future Improvements
- **Cloud Functions** for server-side order total validation and authoritative conflict checks.
- **Firebase App Check** and stricter Storage read rules.
- **Route Map & Geofencing** (`osmdroid` map of remaining shops + proximity reminders).
- **Web Dashboard & FCM** for manager analytics/CSV exports and real-time rep push notifications.
- **Security & CI** via SQLCipher local encryption, Compose UI tests, and GitHub Actions.

---

## Known Limitations
- The Manager Dashboard requires internet connectivity for real-time Firestore snapshot listeners (Firestore persistence caches recently viewed data).
- The distributed APK is debug-signed for immediate evaluation; Play Store release requires a private signing keystore.
