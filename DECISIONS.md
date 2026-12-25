# Decisions and checkpoints

## D1 — Server time
Fetch the fake API server time through catalog/order responses and cache it with `SystemClock.elapsedRealtime()` at fetch. While offline, advance the cached server time by monotonic elapsed time, so changing the phone clock has no effect. A restart restores the cache and successful API calls resynchronize it. The final sale uses a server-time snapshot.

## D2 — Order states
A card sale starts as `CARD_PENDING`; cash sales and approved card sales become `PENDING` only after full coverage is saved in Room. A declined or unrecovered card becomes `PAYMENT_FAILED` and never enters totals or sync. The cashier sees `PENDING` as "Saved · pending", `SYNCED` as "Synced", and `FAILED` as "Sync failed · Retry"; incomplete payment remains visible.

## D3 — IDs and storage
Generate and persist the client ID, card ref, lines and planned payments in one Room transaction before the terminal call. Approval changes that draft to paid and records the auth code atomically. A retry after decline gets a new ref; recovery only calls `queryStatus()` on the old ref and never calls `charge()` again.

## D4 — Split tender order
Card is attempted first, so no cash is taken until approval. If declined, the planned cash part remains only on an excluded unpaid draft; no paid sale or cash total is recorded, and the cashier may choose another tender.

## D5 — Unsynced catalog changes
Keep the original line snapshot (product name, size, modifiers, quantity, unit price) in Room. Sync and print that snapshot; never re-price old orders against a changed catalog.

## D6 — Room schema and JSON
Room has `orders`, `order_lines`, and `payments`; foreign keys cascade, and a transaction inserts all three. Sync JSON carries `clientId`, receipt number, original business date, line snapshots, payable poisha, and payment parts. Server responses carry `serverOrderNo`, server time, and duplicate.

## C1 — Double and VAT rounding
A binary `Double` cannot represent decimal currency exactly, so repeated arithmetic can cross a half-cent boundary; `1094.31` is also not necessarily stored as exactly 1094.31. Poisha uses `Long`. 47.025 BDT = 4702.5 poisha. Round half-up in poisha to 4703 poisha, but in TC-06 the engine's 5% VAT is 52.11 BDT exactly as 5211 poisha.

## C2 — Card callbacks
One callback is terminal and recorded once. Two callbacks use the first result and ignore later duplicates. Never callback: after 15 seconds query status before taking further action. A cancelled coroutine leaves the terminal charge in place and does not call `charge()` again; any later callback is ignored once the persisted idempotency state is decided.

## C3 — POST acknowledged but process killed
The order already exists in Room PENDING with its client ID. The POST may have been saved server-side. On relaunch WorkManager retries it; the fake API recognizes the client ID and returns duplicate=true with the same server order number. The app marks SYNCED and never creates a second server order.

## C4 — Phone clock versus business day
The new sale belongs to the server-derived Dhaka business date, even if the phone says 19 November. The app caches the server clock and advances it by monotonic elapsed realtime, independent of the phone clock.
