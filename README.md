# Cafe POS

Offline-first Android café POS assessment using Kotlin, Jetpack Compose, Room, Coroutines/Flow, Hilt, and WorkManager. The UI provides guided item customization, a complete price breakdown, cash/card/split checkout, a live order board, and the required 20 November sales summary.

## Setup
1. Open this directory in Android Studio with JDK 17 or newer.
2. Run all JVM tests with `./gradlew test`.
3. Build with `./gradlew :app:assembleDebug`.
4. Install `app/build/outputs/apk/debug/app-debug.apk`, or use the included `artifacts/cafe-pos-debug.apk`.
5. Launch **Cafe POS**. Appendix B is seeded only when the database is empty.

The **New sale** tab contains the complete workflow: select a product, satisfy its rules, review the basket and promotions, then choose a tender. **Orders** exposes sync state and Retry. **Summary** switches between the seed day and the current server business day.

## Architecture
- **UI:** `MainActivity.kt`, `PosScreen.kt`; Material 3 Compose screens with three sale steps.
- **Presentation:** `PosViewModel.kt`; basket/payment state, server-time updates, Room-backed StateFlows, and WorkManager scheduling.
- **Domain:** `Pricing.kt` and `Payment.kt`; pure catalog validation, data-driven promotions, exact poisha arithmetic, and tender validation. No Android classes are used by the pricing engine.
- **Data:** `PosRepository.kt`, `RoomEntities.kt`; transactional receipts and drafts, immutable line/payment snapshots, non-destructive migrations, and server-clock caching.
- **Integrations:** `CardPayment.kt` wraps the unchanged Java terminal. `FakeApi.kt` implements latency/failures, idempotent posts, catalog v2 and server-time test hooks. Its clock uses elapsed realtime plus a 150-second offset.
- **Sync:** `SyncWorker.kt`; network-constrained ordered sync with exponential backoff, five-attempt failure state, full snapshot JSON, and duplicate-safe client IDs.
- **DI:** `AppModule.kt` provides the singleton Room database, fake API, terminal, and card wrapper through Hilt.

## Validation
`./gradlew test` runs all Section 8 acceptance scenarios: pricing and validation, replacement-catalog behavior, Appendix B answers, exact split-tender calculations, real terminal decline/duplicate-callback/timeout behavior, ordered offline sync, duplicate-post recovery, five-attempt failure/retry, Room summary queries, and interrupted-card recovery. Robolectric provides an Android-backed Room test environment and Mockito isolates worker parameters. `AppendixAnswersTest` prints Q1-Q6 values. GitHub Actions runs the same command on every push and pull request.

## Trade-offs and unfinished items
The fake API and terminal state are in memory as required; a full OS process restart resets that fake external state, while Room retains the local order and card ref for recovery. Cash and card drafts are persisted before terminal contact but excluded from sales totals until approved. The optional fake-WebSocket board is not implemented; the existing order board is live through Room Flow instead. No recording is included.

Actual hours spent: 6.
