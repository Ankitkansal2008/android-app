# Testing Guide — StudySetu

This document describes the automated test suite, how to run it, what it covers, and what is intentionally left outside automated unit tests.

## Quick Commands

Run from the repository root (`/home/antigravity/Ankitkansal2008/android-app` or your clone root):

```bash
# Run all JVM, Room, mocked Gemini API, and Robolectric Compose UI unit tests
./gradlew test

# Run only debug unit tests (includes all 17 Compose UI tests)
./gradlew testDebugUnitTest

# Run Android Lint checks
./gradlew lint

# Build the debug APK
./gradlew assembleDebug
```

Run a single test class or method:

```bash
./gradlew testDebugUnitTest --tests "com.studysetu.app.RoomMigrationsTest"
./gradlew testDebugUnitTest --tests "com.studysetu.app.ui.CoreScreensUiTest.subjectsScreen_emptyStateAndAddSubject"
```

> **Release unit test note:** `testReleaseUnitTest` runs all 75 non-UI tests (logic, Room DAOs/migrations, and mocked Gemini API tests) and excludes `com.studysetu.app.ui.*` because `androidx.compose.ui:ui-test-manifest` is scoped to `debugImplementation` so release APKs never ship the test `ComponentActivity`.

## Test Suite Summary

All tests run offline on the JVM using JUnit 4, Robolectric `4.14.1` (SDK 35), in-memory Room SQLite databases, an embedded `java.net.ServerSocket` mock HTTP server, and Jetpack Compose UI Test.

| Test File | Layer | Count | What It Verifies |
| --- | --- | ---: | --- |
| `StudyCalculatorsTest.kt` | Pure logic | 10 | Attendance %, skip calculator (can skip / must attend at custom target %), SGPA/CGPA 10-point calculations |
| `StudyToolsCalculatorsTest.kt` | Pure logic | 4 | Pomodoro timer formatting/modes and study streak calculation |
| `V7CalculatorsTest.kt` | Pure logic | 6 | Spaced-repetition revision scheduling (1, 3, 7, 15 days), status grouping (due/upcoming/missed/done), analytics aggregations |
| `GeminiTimetableParserTest.kt` | Pure logic | 11 | Strict timetable JSON parsing, per-day class count validation, lab separation (`Subject 1 Lab` vs `Subject 1`, `Subject 2 Lab` vs `Subject 2`), teacher code legend mapping |
| `GeminiStudyPlanGeneratorTest.kt` | Pure logic | 4 | Study plan JSON parsing, date/duration validation, plain-text cleanup |
| `GeminiPracticeGeneratorTest.kt` | Pure logic | 6 | Quiz MCQ (5 questions, 4 options, `correctIndex`, `explanation`) and flashcard (10 cards `front`/`back`) JSON parsing and quiz scoring |
| `AttendanceRulesTest.kt` | Pure logic | 3 | Future-date blocking and same-day attendance upsert rules |
| `PlainTextFormatterTest.kt` | Pure logic | 3 | Stripping markdown (`**`, `*`, `` ` ``) and converting LaTeX arrows (`$\rightarrow$` → `→`) |
| `RoomDaosTest.kt` | Room DAO & Repository | 16 | In-memory CRUD and queries for all 13 DAOs (`SubjectDao`, `TimetableDao`, `AttendanceDao`, `ExamDao`, `TaskDao`, `GpaDao`, `StudyPlanDao`, `StudySessionDao`, `SyllabusDao`, `QuizDao`, `FlashcardDao`, `RevisionDao`, `ChatDao`) + 3 `StudyRepository` workflow tests (`saveImportedTimetable` dedupe & teacher backfill, `markAttendance` upsert/undo/future-date rejection, `setSyllabusChapterDone` 1/3/7/15 revision scheduling) |
| `RoomMigrationsTest.kt` | Room Migrations | 7 | Executes `MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4`, `MIGRATION_4_5`, `MIGRATION_5_6`, `MIGRATION_6_7`, and full chain `1 → 7` against real SQLite; validates every table, column type, nullability, PK, and index against exported `app/schemas/com.studysetu.app.data.local.StudySetuDatabase/<v>.json`; verifies `MIGRATION_6_7` deduplicates same-date attendance keeping `MAX(id)` and enforces the unique `(subjectId, dateEpochDay)` constraint |
| `GeminiApiMockTest.kt` | Mocked Gemini HTTP | 5 | Local `127.0.0.1` mock server + Robolectric `ShadowNetworkCapabilities` covering all 4 clients (`GeminiTimetableParser`, `GeminiStudyPlanGenerator`, `GeminiPracticeGenerator`, `GeminiDoubtChatClient`) offline: HTTP 200 success (including multimodal JPEG `inlineData`, teacher legend expansion, plain-text cleanup), `MissingApiKey`, `NoInternet`, HTTP 403/429/500 `ApiError`, and malformed JSON `ParseError` |
| `ui/CoreScreensUiTest.kt` | Robolectric + Compose UI | 9 | Empty states, interactions, and item rendering for `HomeScreen`, `SubjectsScreen`, `TimetableScreen`, `TimetableImportScreen`, `AttendanceScreen` (incl. overwrite dialog), `TasksScreen`, `ExamsScreen`, `GpaScreen`, and `RemindersScreen` |
| `ui/StudyAndAiScreensUiTest.kt` | Robolectric + Compose UI | 8 | Empty states, interactions, and cleaned plain-text rendering for `StudyScreen` (timer + syllabus add chapter), `StudyPlanScreen`, `PracticeHubScreen`, `QuizPlayScreen`, `FlashcardStudyScreen` (flip + mark known), `RevisionsScreen`, `AnalyticsScreen`, and `DoubtChatScreen` |

**Totals:**
- `./gradlew testDebugUnitTest`: **92 tests passed, 0 failed, 0 skipped**
- `./gradlew testReleaseUnitTest`: **75 tests passed, 0 failed, 0 skipped**
- `./gradlew lint`: **0 errors, 25 warnings**

## Implementation Notes

- **Mockable Gemini endpoints:** Each Gemini client exposes an `internal var endpointBaseUrl` (defaulting to the production `generativelanguage.googleapis.com` URL) so `GeminiApiMockTest` redirects requests to `http://127.0.0.1:<port>` without any network traffic or production behavior change.
- **Schema validation without APK bloat:** `RoomMigrationsTest` reads exported schema JSON files directly from `app/schemas/` instead of bundling them into `src/main/assets` or `src/debug/assets`.
- **Robolectric + Compose qualifiers:** UI tests use `@Config(sdk = [35], qualifiers = "h1600dp-xhdpi")` (tall viewport so `LazyColumn` items stay composed, default `320dp` width to avoid Robolectric `#8460` where `OutlinedTextField` inside `AlertDialog` hangs `RobolectricIdlingStrategy` when width > 320dp), manual clock stepping (`autoAdvance = false`), and `viewModelScope` `cancelAndJoin()` in `@After` so in-flight Room `Flow` queries stop cleanly before `db.close()`.
- **Maven Central mirror:** `settings.gradle.kts` and `app/build.gradle.kts` configure Google's Maven Central mirror (`https://maven-central.storage-download.googleapis.com/maven2/`) before `mavenCentral()` to avoid HTTP 429 throttling when fetching Robolectric runtime jars.

## Lint Status

`./gradlew lint` reports **0 errors and 25 warnings**:
- Fixed 1 lint error during test setup: `MissingPermission` on `NotificationManagerCompat.notify()` in `ReminderNotificationHelper.kt` (added inline `POST_NOTIFICATIONS` check on API 33+ and `SecurityException` guard).
- Remaining 25 warnings are non-blocking:
  - 2 `AndroidGradlePluginVersion` (Gradle 8.11.1 / AGP 8.10.1 updates available)
  - 14 `GradleDependency` (newer AndroidX / library versions available)
  - 5 `UseKtx` (`SharedPreferences.edit` in `StudyPreferences.kt`, `Bitmap.createBitmap`/`createScaledBitmap` in `TimetableTextExtractor.kt`)
  - 2 `MonochromeLauncherIcon` (`ic_launcher.xml`, `ic_launcher_round.xml`)
  - 1 `ObsoleteSdkInt` (`ReminderScheduler.kt:162`, redundant `SDK_INT >= M` check with `minSdk 24`)
  - 1 `ModifierParameter` (`SubjectDropdown.kt:28`, `modifier` is not the first optional parameter)

## What Is NOT Covered

The following require a physical device, emulator, live backend, or manual verification:
- **Visual & gesture QA on real hardware:** Actual pixel layout, font scaling, dark mode contrast, IME/soft-keyboard insets, edge-to-edge system bars, drag/scroll physics, and small/large screen sizes (Robolectric uses a single `320dp × 1600dp` virtual canvas).
- **On-device ML Kit OCR accuracy:** Real camera photos, skewed/low-light scans, and multi-page PDF timetable extraction via `TimetableTextExtractor` and `PdfRenderer`.
- **Live Gemini API behavior:** Real model output quality, latency, token limits, rate-limit quotas, and API key validity over HTTPS.
- **System alarms & Doze behavior:** Exact `AlarmManager` firing times across device reboots, Doze mode, OEM battery optimization, and notification shade rendering.
- **Runtime permission dialogs:** Interactive `POST_NOTIFICATIONS` system dialog flow on Android 13+ and photo/document picker system intents (`ACTION_OPEN_DOCUMENT` / Photo Picker).
- **Instrumented (`androidTest`) suite:** Only local JVM/Robolectric tests are implemented; there are no Espresso/Compose tests executed on an Android emulator or device.
- **End-to-end `NavHost` navigation flows:** Each screen is tested in isolation via `setContent { ...Screen(...) }` rather than traversing routes through `MainActivity` and `StudySetuNavHost`.
