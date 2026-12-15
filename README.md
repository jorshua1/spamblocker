# SpamBlocker

Offline, privacy-first Android call blocker (`CallScreeningService`) designed for clarity, auditability, and accessibility.

## Privacy by design

- **Zero `INTERNET` permission** — verified directly in [`app/src/main/AndroidManifest.xml`](app/src/main/AndroidManifest.xml).
- **Zero telemetry, zero cloud sync** (`android:allowBackup="false"`). Your contacts and call history never leave the device.
- **Contacts always win** — saved contacts and your explicit whitelist bypass all blocking rules, with a fail-safe if `READ_CONTACTS` is revoked.

## Architecture

```text
app/src/main/kotlin/com/example/spamblocker/
├── domain/      # Pure, Android-free Kotlin rules, phone normalization, schedule window & reason formatting
├── data/        # Single-source SharedPreferences config, thread-safe rotating call log store, JSON backup
├── telecom/     # Grouped notifications with inline "Allow always" action & optional answer-and-hangup controller
├── ui/          # Material 3 three-tab interface (Home, History, Settings with collapsible Advanced section)
├── MainActivity.kt
├── SpamCallScreeningService.kt
├── ConfigReceiver.kt              # Protected with android.permission.DUMP (ADB-only)
└── NotificationActionReceiver.kt  # Non-exported internal action receiver
```

## Key Features

- **Rule precedence engine (`SpamDecisionEngine`):** Whitelist → Saved contacts → Blacklist (24/7) → Missing-contacts fail-safe → Temporary pause → STIR/SHAKEN failed verification (24/7) → Repeat-caller bypass → Blocked trunks/sub-prefixes (24/7) → Optional schedule gate → Non-contacts / Anomalous & international / Mobile & landline prefixes.
- **Accessible Material 3 UI:**
  - **Home:** High-contrast protection status card, guided missing-permission action, one-tap temporary pause (`15m`, `30m`, `1h`), and daily/weekly/monthly counters.
  - **History:** Blocked/Allowed segmented list with tap-to-act bottom sheet (Allow always, Block always, Block 6-digit series).
  - **Settings:** Everyday switches and managed lists (with Undo snackbar), plus a collapsible *Advanced* section (blocking mode, editable prefixes, STIR/SHAKEN, anomalous/international, `MaterialTimePicker` schedule, JSON export/import).

## Build & Test

Requires **JDK 17+** and **Android SDK API 36**.

```bash
# Run pure JVM unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build R8-shrunk release APK
./gradlew assembleRelease
```

## Requirements

- Android 12+ (`minSdk = 31`, `targetSdk = 36`)
- Assigned as default **Caller ID & spam** app (`ROLE_CALL_SCREENING`)
