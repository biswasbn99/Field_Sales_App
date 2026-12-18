# Manual Offline Test Checklist

1. **Cold Offline Start:** Log in once online, kill app, enable Airplane Mode, relaunch -> Splash routes directly to Rep Home.
2. **Offline Check-In & Order:** In Airplane Mode, check in at a shop (GPS + live photo ≤ 300 KB) and place an order. Verify SyncBadge shows pending count.
3. **Reconnect Auto-Sync:** Turn off Airplane Mode -> WorkManager syncs check-in then order; Firestore shows 1 check-in and 1 order with no duplicates.
4. **Far-Away Check-In:** Check in > 100 m from shop -> `OUT_OF_RANGE` flag + reason required; > 2 km -> `FAR_AWAY` + note required.
5. **Price Conflict:** Change a product `pricePaisa` & `priceVersion` in Firestore while rep is offline, place order offline, reconnect -> order keeps quoted total and shows `PRICE_CHANGED` flag.
6. **Manager Cancel Conflict:** Manager cancels a synced order while rep edits it offline -> on sync, order becomes `CANCELLED`, pending edit is discarded, and rep receives an alert + notification.
7. **Debug Export:** Settings -> tap App Version 3 times -> Export Sync Logs JSON (no tokens/emails/photos).
