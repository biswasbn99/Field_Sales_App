# Firebase User & Seed Setup (`field-sales-app-747fa`)

## 1. Created Auth Users (Password: `Demo1234!`)
- **Manager:** `manager@demo.com` → UID: `uIcx0bGOqBanTmL66sqsexrTfN12`
- **Rep One:** `rep1@demo.com` → UID: `H0c5DCO2npdRTrkECBE9DzclYrk1`
- **Rep Two:** `rep2@demo.com` → UID: `rhyub8o7M9gqsfbseSRvrKQdenn2`

## 2. Firestore `users/{uid}` Documents
Add these 3 documents in the `users` collection in Firestore Console:
- `users/uIcx0bGOqBanTmL66sqsexrTfN12` → `{ "name": "Manager", "email": "manager@demo.com", "role": "manager", "active": true }`
- `users/H0c5DCO2npdRTrkECBE9DzclYrk1` → `{ "name": "Rep One", "email": "rep1@demo.com", "role": "rep", "active": true }`
- `users/rhyub8o7M9gqsfbseSRvrKQdenn2` → `{ "name": "Rep Two", "email": "rep2@demo.com", "role": "rep", "active": true }`

## 3. Seed `shops` & `products`
Seed from `shops.json` (already pre-filled with `rep1` and `rep2` UIDs) and `products.json`.
