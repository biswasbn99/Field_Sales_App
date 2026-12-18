# Architecture & Sync Flow

## MVVM + Offline-First Single Source of Truth
```
UI (Jetpack Compose)
   │ observes StateFlow
   ▼
ViewModel
   │ invokes UseCase / Repository
   ▼
Room Database (SQLite — Single Source of Truth)
   ├── checkins / orders / order_lines
   └── sync_queue (Outbox) ──► WorkManager (SyncWorker)
                                  │
                                  ▼
                         CoreSyncDispatcher
                           1. Auth Check
                           2. PullSyncer (delta pull -> Room)
                           3. ConflictResolver (server-wins / flags / alerts)
                           4. PushSyncer (FIFO seq, PhotoUploader -> RemoteDataSource)
```

- **UI never reads Firebase directly** (for rep flows); all rep screens observe Room `Flow`s.
- **Idempotency:** Client-generated UUIDs are used as Firestore document IDs with `set()`, so retries after crashes or timeouts never create duplicates.
