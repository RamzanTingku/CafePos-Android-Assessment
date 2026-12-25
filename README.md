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
The app uses feature-first clean architecture. Feature domain layers contain only Kotlin models, contracts, and use cases; Android, Room, Compose, WorkManager, and the terminal SDK stay outside those domain packages. Dependencies point toward domain contracts, and each feature owns its Hilt module so it can later move into a separate Gradle module.

- **`catalog/`**: catalog models and gateway, item-rule validation, Appendix A factory, and catalog DI. Products, modifiers, rules, and promotion configuration remain data-driven.
- **`order/`**: order/receipt models, exact poisha pricing, server business dates, order contracts, Room entities/DAO/mappers, transactional repository, seed data, and monotonic server-clock storage.
- **`payment/`**: tender planning, checkout and interrupted-card recovery use cases, card gateway, unchanged Java terminal integration, and payment DI. Checkout orchestration is outside the ViewModel.
- **`sales/`**: daily summary models, repository contract, and Room-backed sales repository.
- **`sync/`**: sync gateway contract and network-constrained ordered WorkManager synchronization with exponential backoff, five-attempt failure state, full snapshot JSON, and duplicate-safe client IDs.
- **`pos/`**: `PosViewModel` coordinates feature use cases and exposes UI state. Compose is split into catalog, basket, payment, orders, summary, and reusable components.
- **`core/`**: shared fake API infrastructure implementing catalog, server-clock, and sync gateways. It provides latency/failures, idempotent posts, catalog v2, and server-time test hooks using elapsed realtime plus a 150-second offset.

Presentation depends on feature contracts and use cases. Data implementations depend on those contracts; domain code does not depend on data or presentation.

## Validation
`./gradlew test` runs all Section 8 acceptance scenarios: pricing and validation, replacement-catalog behavior, Appendix B answers, exact split-tender calculations, real terminal decline/duplicate-callback/timeout behavior, ordered offline sync, duplicate-post recovery, five-attempt failure/retry, Room summary queries, and interrupted-card recovery. Robolectric provides an Android-backed Room test environment and Mockito isolates worker parameters. `AppendixAnswersTest` prints Q1-Q6 values. GitHub Actions runs the same command on every push and pull request.

## Trade-offs and unfinished items
The fake API and terminal state are in memory as required; a full OS process restart resets that fake external state, while Room retains the local order and card ref for recovery. Cash and card drafts are persisted before terminal contact but excluded from sales totals until approved. The optional fake-WebSocket board is not implemented; the existing order board is live through Room Flow instead. No recording is included.

Actual hours spent: 6.
