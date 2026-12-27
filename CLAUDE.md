# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

UltimateGYM is a workout and supplement tracker for Android and iOS, built with Kotlin Multiplatform and Compose Multiplatform. The UI and logic are shared; all data is local (SQLDelight), with no backend.

## Commands

Run from the directory containing `settings.gradle.kts`. On Windows use `.\gradlew.bat` instead of `./gradlew`.

```shell
./gradlew :androidApp:assembleDebug     # build debug APK
./gradlew :androidApp:installDebug      # install on a connected device/emulator
./gradlew :androidApp:lintDebug         # Android lint (no ktlint/detekt configured)
./gradlew :composeApp:generateCommonMainUGDatabaseInterface   # regenerate SQLDelight code after editing the .sq file

# Tests: macOS only
./gradlew :composeApp:iosSimulatorArm64Test
./gradlew :composeApp:iosSimulatorArm64Test --tests "com.percin.ultimategym.ComposeAppCommonTest.example"
```

- `commonTest` contains only a placeholder test. It can't run on Windows/Linux as configured: the only test-capable target is the iOS simulator, because the `androidLibrary` block in `composeApp/build.gradle.kts` doesn't enable host tests (`withHostTest`).
- iOS: open `iosApp/` in Xcode and run. A build phase calls `:composeApp:embedAndSignAppleFrameworkForXcode`.
- `local.properties` must provide `sdk.dir`. Optional: `feedback.email`, the address feedback mails go to; it is compiled into the generated `FEEDBACK_EMAIL` constant (empty when missing). The repository is public: never commit an email address, `local.properties` or `androidApp/keystore.properties`.

## Modules

- `composeApp`: all shared code, built as an Android library (`com.android.kotlin.multiplatform.library`) and a static iOS framework named `ComposeApp` (what the Swift code imports; the app's own Swift module is already called `UltimateGYM`).
- `androidApp`: thin application module with `MainActivity`, the manifest and launcher icons. The manifest declares receivers (`.notification.*`) whose classes live in `composeApp/src/androidMain`.
- `iosApp`: Swift shell hosting `MainViewController()` from `iosMain`.

The library's Android namespace is `com.percin.ultimategym.shared` and must differ from the app's, so shared code imports `com.percin.ultimategym.shared.R`. AGP 9 has built-in Kotlin support; don't add the `org.jetbrains.kotlin.android` plugin.

## Architecture

**Wiring.** There is no DI framework, ViewModel or navigation library. `MainActivity` and `MainViewController` construct the platform services and pass them to `App()` (`App.kt`), which creates the three repositories and switches between five screens using an `AppScreen` enum. A new platform service needs an `expect` class in `commonMain`, both `actual`s, a parameter on `App()`, and construction in both entry points.

**State.** Most screens are large files that keep their own state in composables. `HistoryScreen` only combines two sections, each with its own state class: `CalendarState` (`HistoryCalendar.kt`) and `SupplementsState` (`HistorySupplements.kt`). `WorkoutState` is created once in `App()` so an active workout and rest timer survive tab switches. Settings changes must go through `ObservableAppSettings` for the UI to recompose; `AppSettings` is the raw platform storage.

**`AppCache` (`data/Appcache.kt`).** A global singleton of in-memory caches, evicted when the date changes. Writes to the DB do not invalidate it. After changing programs, days, exercises or the calendar, call `AppCache.invalidateTodayExercises()`, which also bumps `programVersion`, the observable key that makes the Workout and History screens reload. Clear `programDaysCache`, `programExercisesCache` or `stats` separately where relevant.

**Calendar scheduling.** `CalendarEntry` maps each date (ISO string, unique) to a `ProgramDay`, cycling through the program's days in order. Status values are in `CalendarStatus`: 0 = planned, 1 = completed, 2 = skipped/rest.
- Entries are generated only by `CalendarState.sync` (`HistoryCalendar.kt`), which runs while the History screen is open, from the current month through the displayed one. Browsing months only fills gaps; a rebuild (program, days or `programVersion` changed) deletes future planned entries and recreates every month that had them. The Workout screen only reads them, so a date has no workout until its month has been generated.
- Skipping a day (`markDayAsRestAndShift`) reassigns every future planned entry, pushing the cycle back; `revertDayToPlanned` undoes this.
- The Workout screen calls `markMissedDaysAsRest()` on load, which applies that shift to past planned days in one pass.
- Rest days are identified by `ProgramDay.dayName`, not a flag. `ProgramDay.isRestDay` (`data/RestDay.kt`) matches names containing "rest", "off" or "dinlenme", while `WorkoutScreen` matches exactly "rest".

**Workout sessions.** Each checked set is written to `WorkoutSetLog` immediately. A session with a null `endTime` was interrupted: `tryResume` restores it if it started today and had activity in the last 6 hours, otherwise it is closed or deleted. Finishing a workout copies the completed sets into `ProgramExerciseSet`, which prefills the next workout. `WorkoutState` maps are keyed by `ProgramExercise.id`, not `Exercise.id`, even though parameters are named `exerciseId`.

**Supplement reminders.** The supplement ID doubles as the notification ID. `Supplement.repeatType` holds an interval in days as a string; non-numeric values such as the default `daily` mean 1.
- Android: each alarm schedules the next one when it fires. Alarms are mirrored as JSON strings (`StoredReminder`, which also reads the older `|`-delimited format) in the `reminders` SharedPreferences so `BootReceiver` can restore them.
- "Taken" actions can write to the DB from a broadcast receiver, so `AndroidDatabaseDriverFactory` shares a single driver to keep on-screen Flows updating. Don't create separate drivers.
- `WorkoutRestService` is a plain object using a notification plus an alarm, not an Android `Service`.

**Backup and QR.** `FullBackup` (JSON file) exports programs, exercises and supplements, either saved through the system file browser or shared, and restore merges them into the existing data in one transaction. Restored supplements get new IDs and their reminders are rescheduled; deleted ones and names that already exist are skipped. `QrProgram` uses one-letter field names to keep QR codes small. Both are formats that already-exported data depends on.

## Database

The schema and all queries are in `composeApp/src/commonMain/sqldelight/.../UltimateGym.sq` (database `UGDatabase`).

- There are no `.sqm` migrations yet. Any schema change needs one, or existing installs will break.
- Foreign keys are declared but neither driver enables enforcement, so `ON DELETE CASCADE` does not run. Delete child rows explicitly, as `deleteExercise` does.
- Booleans are `INTEGER` 0/1 (`Long` in Kotlin). Supplements are soft-deleted through `isActive`.

## Localization

The app supports Turkish (default) and English without Compose string resources. Add each string to `AppStrings` and to both `TurkishStrings` and `EnglishStrings`, then read it through `LocalStrings.current`. Code outside the shared composition (notifications, the exit dialog in `MainActivity`) uses inline `if (isEn) … else …` instead; Android notification code gets this from `Context.isEnglish()`, which reads the `app_settings` preferences directly.

Code comments are mostly in Turkish. For accent colors use `appColors()` from `ui/theme/Appcolors.kt`, which has light and dark variants.
