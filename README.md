# StudySetu

An offline-first study planner built for Indian college students. Core data lives locally on-device in Room with no login required. Network access is used **only** when you explicitly trigger an AI action (**Import timetable**, **Generate study plan**, **Generate quiz**, **Generate flashcards**, or **AI Doubt Chat**) via the Gemini API.

## Tech Stack
- **Language:** Kotlin 2.1
- **UI:** Jetpack Compose + Material 3 (Blueprint drafting grid theme, light/dark modes, Barlow Condensed uppercase headings, monospace labels, custom `Canvas` analytics charts)
- **Persistence:** Room 2.7 (`studysetu.db`, schema v11 with explicit `MIGRATION_1_2` → `MIGRATION_10_11`) + KSP
- **Reminders:** Local `AlarmManager` + `NotificationCompat` channels (API 33+ runtime permission)
- **AI Features:** On-device **ML Kit Text Recognition** (`16.0.1`) + Android `PdfRenderer` + **Gemini REST API** (multimodal timetable vision + strict JSON schema output & multi-turn doubt chat)
- **Navigation:** Navigation Compose
- **Package:** `com.studysetu.app`
- **SDK:** `minSdk 24` · `compileSdk 36` · `targetSdk 36`

## Features

### v1 Core
- **Home Dashboard:** Today's classes, overall attendance % (reflecting your chosen target %), next exam countdown in days, **study streak** card, due tasks with inline completion checkboxes, and quick-access pills for secondary screens. Includes an optional one-tap **Load sample semester** action on first launch.
- **Subjects** *(top-bar menu)*: Add, edit, and delete subjects (name, teacher, credits) with total credits tracking.
- **Exams** *(top-bar menu)*: Add, edit, and delete exams (subject, date, `Internal` / `End-Sem` type) with filter chips, live countdowns, and a Past section.
- **Attendance:** Overall and subject-wise % with a dynamic target threshold marker. One entry per subject per date (with overwrite prompt), **future dates blocked**, Snackbar **Undo**, and tap a subject card to view/edit/delete past records.
- **Tasks:** Add assignments with an optional subject and due date, mark done/undone, and view them automatically grouped under **Overdue**, **Today**, **Upcoming**, and a collapsible **Completed** section.

### v2 Additions
- **Attendance "Skip Calculator":** Configure a custom target % (default `75%`, presets `60%–90%`, slider up to `100%`) for **overall attendance** and **per subject**. Shows exactly how many classes you can still skip while staying at or above the target, or how many consecutive classes you must attend to reach it (including impossible `100%` targets after an absence).
- **Offline Reminders** *(top-bar menu)*: Local notifications scheduled via `AlarmManager`:
  - **Before class starts** (configurable 5 / 10 / 15 / 30 min lead time, repeating weekly Mon–Sat)
  - **1 day before an exam** (configurable alert time, default 9:00 AM)
  - **On a task's due date** (configurable alert time, default 8:00 AM; skipped when marked done)
  - Requests `POST_NOTIFICATIONS` runtime permission on Android 13+, reschedules after reboot or time/timezone changes, and includes a **Send test notification** button.
- **SGPA / CGPA Calculator** *(top-bar menu)*: Standard Indian 10-point CBCS grading scale (`O=10`, `A+=9`, `A=8`, `B+=7`, `B=6`, `C=5`, `P=4`, `F=0`). Add courses with credits and grades per semester, compute credit-weighted **SGPA per semester** and overall **CGPA**, and optionally import your existing subjects into a semester.
- **Timetable Week View:** Switch between **Day** (`Mon`–`Sat` tabs) and **Week** (horizontally scrollable, color-coded full-week time grid). Tap any class block in Week view to edit or delete it.

### v3 Additions — AI Timetable Import
- Tap **Import timetable** on the **Timetable** screen.
- Pick a **photo** or **PDF** of your college timetable (PDFs up to 5 pages are rendered locally with `PdfRenderer`).
- **ML Kit Text Recognition** extracts a column-aligned text grid and teacher legend on-device, and sends the resized page image(s) with the OCR hint to the **Gemini API** so drawn borders, empty cells, lab names, and teacher codes (`TA`, `TB`, etc.) are read row by row without shifting columns.
- Request returns strict JSON `[{day, subject, startTime, endTime, room, teacherCode, teacher}]`.
- Review the **Preview & Edit** screen (with per-day class counts, duplicate/blank warnings, and editable teacher names) before saving to Room. Teacher names are saved to new subjects and backfilled on existing subjects with blank teachers.

### v4 Additions — AI Study Plan
- Open **Study Plan** from the top-bar `⋮` menu or the **Study Plan** shortcut on Home.
- Pick upcoming **exams** and **subjects**, enter optional **chapters / topics**, set **daily study hours** (`1`–`10 hr/day`) and **days available** (`1`–`45` days).
- Calls Gemini for strict JSON `[{date, subject, topic, minutes}]`, displays it date-wise with checkboxes and progress bars, and saves it in Room (`study_plan_sessions`) so it works offline.

### v5 Additions — Study Tools
- **New `Study` bottom-navigation tab** with **Timer** and **Syllabus** modes:
- **Study Timer (Pomodoro):** `25/5` and `50/10` modes linked to a subject (or `General`), root-scoped monotonic countdown that keeps ticking across tabs, and every completed focus session saved in Room (`study_sessions`).
- **Study Streak:** Counts consecutive days with ≥ 1 completed focus session (keeping yesterday's streak alive until the end of today); shown on **Home**.
- **Syllabus / Chapter Tracker:** Add single or bulk chapters per subject, edit/delete, tick as done, and track **subject-wise progress %** and overall syllabus completion %.

### v6 Additions — AI Quiz & Flashcards
- **AI Quiz Generator:** Launch from the top-bar `⋮` menu (**Quiz & Flashcards**), the **Quiz & Cards** shortcut on Home, or directly from any **Subject** or **Syllabus chapter**. Generates **5 MCQs** via Gemini as strict JSON `[{question, options[4], correctIndex, explanation}]`.
- **Quiz Player:** One question at a time with progress bar, final **score**, retake option, and **review wrong answers** (showing your choice, correct answer, and explanation). Saved in Room (`quizzes` & `quiz_questions`).
- **Flashcard Generator:** From a **topic or pasted notes**, generates **10 flashcards** as strict JSON `[{front, back}]`.
- **Flip Card Study Screen:** Smooth 3D **tap-to-flip** cards, **`Known`** / **`Again`** buttons persisted in Room (`flashcard_decks` & `flashcards`), **`Again`-only** review filter, and reset progress.
- **Offline & Missing Key Handling:** Clearly explains when `GEMINI_API_KEY` is missing or there is no internet while keeping all previously saved quizzes and flashcard decks playable offline.

### v7 Additions — Revisions, Analytics & AI Doubt Chat
- **Spaced-Repetition Revision Planner:** Whenever you mark a chapter **done** in the Syllabus tracker, StudySetu automatically schedules revision cards at **+1 day, +3 days, +7 days, and +15 days** in Room (`revision_items`, without duplicating intervals if unchecked/re-checked). Open **Revisions** from the top-bar `⋮` menu or Home pill to see **Missed** (with one-tap **Move to today**), **Due today**, **Upcoming**, and collapsible **Done** sections. The Home **Revisions** pill shows your live due count (missed + due today).
- **Analytics Screen:** Zero-dependency Jetpack Compose `Canvas` charts and KPI summary covering:
  - **Study hours per subject** (horizontal bar chart)
  - **Attendance trend** (cumulative % line & area chart with dashed target threshold line)
  - **Chapters completed** (donut chart + per-subject progress bars)
  - **Quiz scores** (vertical column chart of your last 8 attempted quizzes)
- **AI Doubt Chat:** Multi-turn Gemini tutor screen with optional **subject context filter chips**, quick starter prompts, clear error banners for missing API key / offline / rate limits, clear-history confirmation, and local Room persistence (`chat_messages`, retaining the latest **100** messages offline).

### v8 Additions — Widget, Dark Mode & Attendance Quick Mark
- **Home Screen Widget (`StudySetu Today`):** Classic `AppWidgetProvider` + `RemoteViews` widget showing today's classes (up to 4 rows + overflow count) and overall attendance % badge colored by your target threshold. Automatically adapts to light/dark themes, refreshes whenever subjects/timetable/attendance/target change (plus date/timezone changes), and opens the app on tap.
- **Dark Mode Setting:** Choose **System**, **Light**, or **Dark** under **Settings → Appearance**. Stored locally, updates system status/navigation bar icons dynamically, and drives all screen palettes (including Timetable week-view subject blocks).
- **Daily Low-Attendance Alerts:** Sends a local notification **once per day per subject** whenever a subject's attendance drops strictly below its target (default `75%`, toggleable in **Reminders**).
- **Quick Mark from Notification:** Each attendance alert includes **Present** and **Absent** action buttons powered by `AttendanceActionReceiver` so you can mark today's attendance directly from the notification shade without opening the app (updating Room and the home screen widget immediately).

### v10 Additions — Optional Cloud Sync & Account Login (Supabase)
- **Optional Email + Password Auth (`Settings → Account & Cloud Sync`):** Sign up, sign in, or sign out using Supabase Auth. Login is completely optional — without signing in, StudySetu stays 100% offline with zero network calls and identical behavior.
- **Full Data Sync (15 tables):** On sign-in, all local data (`subjects`, `timetable_entries`, `attendance_records`, `exams`, `tasks`, `gpa_entries`, `study_plan_sessions`, `study_sessions`, `syllabus_chapters`, `quizzes`, `quiz_questions`, `flashcard_decks`, `flashcards`, `revision_items`, `chat_messages`) is uploaded with your `user_id`, and any existing account data is downloaded into Room in parent → child order.
- **Automatic Last-Write-Wins Sync:** Pushes local changes (debounced) when online, pulls on app start, uses `updated_at` epoch millis + `is_deleted` tombstones for conflict resolution, auto-refreshes tokens, and displays **Last synced** time with a **Sync now** button. Signing out keeps all local data safely on your device.
- **Security (Row Level Security):** See [supabase/schema.sql](supabase/schema.sql) for all 15 PostgreSQL tables with `(user_id, local_id)` composite primary keys, active unique daily attendance index, and strict `ENABLE` + `FORCE ROW LEVEL SECURITY` policies so users can only read/write their own rows.

#### Supabase Setup
1. Create a project at [supabase.com](https://supabase.com) and run [supabase/schema.sql](supabase/schema.sql) once in **SQL Editor**.
2. Add your project URL and publishable/anon key to `local.properties` (gitignored):
   ```properties
   SUPABASE_URL=https://<your-project>.supabase.co
   SUPABASE_ANON_KEY=<your-publishable-or-anon-key>
   ```
   *(If left empty, the app builds cleanly and runs strictly offline.)*

### v11 Additions — Backup & Restore, Marks Tracker & Semester Archive
- **JSON Backup & Restore (`Settings → Backup & Restore`):** Export all 19 Room tables (including marks, archived semesters, notes, and attachment metadata) to a local `.json` file using the Android file picker (`CreateDocument`), and import it back (`OpenDocument`). Imported files are validated before any data changes (JSON syntax, app identifier, schema version, required fields, and foreign-key references), and a confirmation dialog summarizes record counts and backup date before overwriting device data atomically.
- **Internal Marks Tracker** *(top-bar menu)*: Record **Test 1**, **Test 2**, and **Assignment** scores (with customizable max marks) per subject. Automatically computes subject-wise totals & percentages and the overall internal marks average.
- **Semester Archive** *(top-bar menu)*: Start a new semester by saving an immutable snapshot of your current subjects, attendance, internal marks, and SGPA/CGPA (with an option to keep cumulative GPA history). Active semester tables reset cleanly while archived semesters remain browsable separately offline with full subject and GPA breakdowns.

### v12 Additions — Subject Notes, Attachments, Custom Pomodoro & Revision Timings
- **Notes per Subject** *(top-bar menu)*: Add, edit, and delete offline text notes organized under each subject (`subject_notes` table with FK cascade on subject delete), filter by subject chip, and search live inside note titles, bodies, attachment names, and subject names. Included automatically in JSON backup & restore.
- **Image & PDF Attachments (`Notes` → tap note):** Pick images or PDFs from your phone (copied into app-private storage under `files/note_attachments/`), view images full-screen or flip through PDF pages inside the built-in `PdfRenderer` viewer, and delete attachments cleanly (removing both the DB record and local file).
- **Generate Quiz / Flashcards from Note:** Inside any note, tap **Quiz** or **Flashcards** to generate 5 MCQs or 10 flip cards from the note text and/or attached images/PDF pages (up to 3 pages sent via Gemini multimodal `inlineData`), saved locally for offline study.
- **Custom Pomodoro Durations (`Study → Timer`):** Besides `25/5` and `50/10`, tap the **tune** icon next to the mode chips to set custom **focus (1–180 min)** and **break (1–60 min)** durations. Saved locally across launches and logged accurately with session history and streaks.
- **Custom Revision Reminder Timings (`Revisions`):** Tap the **tune** icon in the **Revisions** top bar (or **Customize intervals** in the empty state) to choose your own spaced-repetition intervals (1–8 whole days between 1–365, presets for **Default `1, 3, 7, 15`**, **Exam sprint `1, 2, 4, 7`**, and **Long term `1, 7, 14, 30`**). Applied whenever you complete a chapter in **Study → Syllabus**.
- **Debug-only test controls:** `"Load sample semester"` (**Home** & **Subjects**) and `"Send test notification"` (**Reminders**) are gated behind `BuildConfig.DEBUG` so they never appear in release builds.

### v13 Additions — Upload-First Notes, On-Device Extraction & AI Teach
- **File Upload as Primary Flow:** Pick **PDF**, **image**, **PPT/PPTX**, or **DOC/DOCX** files directly from the **Upload note** button or FAB in **Notes**, assign a subject & title, and store them offline under app-private storage (`files/note_attachments/`). Typed text notes remain available via **Write text note**.
- **On-Device Text Extraction:** Automatically extracts text when a file is uploaded or attached (stored in `subject_notes.extractedText` and `note_attachments.extractedText`, schema v11 `MIGRATION_10_11`):
  - **PDF:** Lightweight embedded Flate/`BT`–`ET` text extraction with `PdfRenderer` + **ML Kit OCR** fallback for scanned PDFs (up to 6 pages).
  - **Images:** On-device **ML Kit Text Recognition**.
  - **PPTX / DOCX:** Zero-dependency ZIP + XML slide/paragraph parsing (numerically sorted slides for `.pptx`, paragraphs & line breaks for `.docx`).
  - **PPT / DOC (legacy):** Best-effort UTF-16LE / ASCII text extraction.
- **Extracted-Text Search & Viewer:** Live search covers note titles, typed content, attachment names, **and extracted file text**. Note cards show file-kind badges (`PDF`, `Image`, `PPTX`, `PPT`, `DOCX`, `DOC`), the note detail dialog shows a collapsible **Extracted text** preview, and tapping Office attachments opens an in-app extracted-text viewer (alongside the existing image and paginated PDF viewers).
- **AI Teach from This Note (`NoteTeachScreen`):** Tap **AI teach from this note** inside any note to open a dedicated chat/tutor screen grounded strictly in that note's text, extracted content, and attached images/PDF pages (up to 3 pages). Quick action chips include **Explain**, **Summarise**, **Make quiz**, and **Make flashcards**, plus a free-form doubt box (**"Ask a doubt from this note…"**). Generated quizzes and flashcards are saved offline in Room.

### v14 Additions — Timetable Share, Google Calendar Sync & Global Search
- **Timetable Share (PNG):** Tap the **Share** icon in the **Timetable** top bar to render your full Mon–Sat weekly timetable (matching light/dark theme with color-coded blocks, timings, and room numbers) to a crisp PNG (`studysetu-timetable.png`) and share it via the Android share sheet using `FileProvider`.
- **Google Calendar Sync (`.ics` & One-Tap Add):**
  - Tap the **Calendar export** icon on **Exams** or **Tasks** to generate an RFC 5545 `.ics` file (`studysetu-exams.ics`, `studysetu-tasks.ics`, or combined `studysetu-calendar.ics`) with all-day events, deterministic UIDs (re-importing updates instead of duplicating), and reminders (`-P1D` for exams, `PT8H` for tasks).
  - When editing any existing **Exam** or **Task**, tap **Add to Google Calendar** to open Google Calendar's event composer (`Intent.ACTION_INSERT`) pre-filled with the date and details.
- **Global Search:** Tap the **Search** icon on **Home** (or **Search** in any screen's `⋮` menu) to search across **Subjects** (name & teacher), **Tasks** (title & subject), **Notes** (title, body, attachment filenames & extracted file text), and **Exams** (subject, type & date) from one place, with live category filter chips and result counts.

### v15 Additions — Calm Design System Redesign
- **One Reading Edge:** Left-aligned headings, empty states, loading/error cards, and flashcard text across screens.
- **Single Accent (Teal) + Neutrals:** Replaced competing multi-colour cards, quick-access pills, and week-view palettes with one teal brand accent (`#1A6B6B` / dark `#79C4C2`) + calm neutral ramp (semantic tones reserved strictly for real status alerts).
- **Bigger, Shorter Headings:** Updated typography scale (`headlineSmall` 24sp Bold, `titleLarge` 22sp Bold) with concise 2–4 word titles.
- **Strict 8 / 16 / 24 dp Spacing & Unified Radii:** Centralized tokens in `DesignTokens.kt` (`StudySpacing`, `StudyRadius`, `StudyMedia`), flattened nested cards, and applied consistent `16:9` / `1:1` media aspect ratios with `8 dp` media corners.
- **Material Rounded Icons Only:** Replaced every remaining `Icons.Outlined.*` icon across navigation and all 22 screens with `Icons.Rounded.*`.
- **Keyboard Reachability & Feedback:** Added `imePadding()` across input screens, realistic Indian college copy hints, ripple press feedback, and snackbars/status banners on actions.
- **Loading, Empty & Error States:** Added shared `StudyLoadingState` and `StudyErrorState` (backed by Room Flow `.catch`) alongside left-aligned `EmptyStateCard` on list screens (`Home`, `Subjects`, `Timetable`, `Attendance`, `Tasks`, `Exams`, `Notes`, `Global Search`, `SGPA/CGPA`, `Internal Marks`, `Archive`, `Revisions`).

### v16 Additions — Blueprint Design Direction
- **Blueprint Palette (Light / Dark):** Crisp architectural drafting theme while keeping all features and behaviour unchanged:
  - Light: background `#F2F6FB`, `60dp` grid `#DCE6F4` (`1dp`), surface `#FFFFFF`, border `#B7C8E2` (`1dp`), text `#0A204A`, secondary `#51648A`, accent `#1F6FEB` (`#FFFFFF` on accent).
  - Dark: background `#0A204A`, `60dp` grid `#143773` (`1dp`), surface `#0E2A5C`, border `#2C4E8E` (`1dp`), text `#E8F0FF`, secondary `#9FB7D8`, accent `#6FD3FF` (`#062038` on accent).
- **4dp Sharp Corners Everywhere:** Updated `StudyRadius`, `StudySetuShapes`, cards, chips, buttons, dialogs, progress tracks, media previews, timetable PNG exports, and the home screen widget to crisp `4dp` corners with `1dp` borders.
- **Condensed Uppercase Headings & Monospace Labels:** Bundled offline **Barlow Condensed** (`barlow_condensed_bold.ttf` / `barlow_condensed_semibold.ttf`) for uppercase condensed headings and switched small labels, badges, tabs, subtitles, and metadata to monospace.
- **Blueprint Drafting Grid (`BlueprintGrid.kt`):** Subtle `60dp` cell, `1dp` grid drawn behind every screen (plus exported weekly timetable PNGs), framed by `1dp` top-bar and bottom-navigation dividers.
- **Home Screen Widget & Charts:** Restyled `StudySetu Today` widget (`values/colors.xml`, `values-night/colors.xml`, `widget_*.xml`) and `AnalyticsScreen` charts to match Blueprint light/dark palettes, sharp bar caps, and uppercase chart headers.
- **All 10 UI Rules Preserved:** Left reading edge, single accent + neutrals, bigger short headings, `8/16/24dp` spacing, flat non-nested cards, Material Rounded icons only, real copy, unified media radius, `imePadding()` keyboard safety, and instant tap feedback.

### v17 Additions — Onboarding, Motion, Feedback, Icon, Splash & Shortcuts
- **First-Launch Onboarding (`OnboardingScreen`):** 4 Blueprint slides covering (1) Offline planner, (2) Attendance & skip calculator, (3) AI tools, and (4) Optional cloud sync with **Skip**, **Next**, and **Get started**, shown once (`onboarding_completed`). Finishes with a clear notification permission explanation before requesting `POST_NOTIFICATIONS` on Android 13+.
- **Sound Effects & Haptics (`StudyFeedbackManager`):** Zero-asset synthesized PCM-16 tap click, success chime, and error buzz paired with safe vibration haptics across attendance marks, quiz answers, task ticks, and key actions. Both toggles live under **Settings → Sound & Haptics**.
- **Motion & Tactile Polish (`BlueprintMotion.kt`):**
  - Smooth screen slide/fade transitions in `StudySetuRoot`
  - Animated attendance % count-up (`Home` & `Attendance`), active study streak flame pulse (`Home`), smooth Pomodoro timer ring (`Study`), animated chart reveals (`Analytics`), staggered enter / press-scale helpers, and pull-to-refresh on `Home`
- **Loading & AI States:** Blueprint shimmer skeleton loaders (`StudySkeletonCard` / `StudySkeletonList`) inside `StudyLoadingState`, shimmer AI banners (`"Generating quiz…"`, `"Generating flashcards…"`, `"Generating study plan…"`, `"Thinking…"`, `"Thinking from your note…"`) in `PracticeHub`, `StudyPlan`, `DoubtChat`, and `NoteTeach`, plus disabled spinner buttons (`StudyLoadingButton`).
- **Adaptive App Icon & Splash Screen:** Blueprint navy drafting-grid adaptive launcher icon (`ic_launcher_background` + cyan/white book-and-bridge `ic_launcher_foreground` + Android 13+ monochrome layer) and AndroidX `core-splashscreen` (`Theme.StudySetu.Splash`).
- **Long-Press App Shortcuts (`res/xml/shortcuts.xml`):** **Add task** (opens Tasks + Add dialog), **Mark attendance**, and **Study timer**.

### v18 Additions — Updates, Legal, Account Delete, Hindi/English & Backup Reminder
- **In-App Update Check (`AppUpdateChecker.kt`):** Checks the latest GitHub release (`https://api.github.com/repos/Ankitkansal2008/android-app/releases/latest`) at most **once every 24 hours** on app start, compares semantic versions against `BuildConfig.VERSION_NAME`, and shows a Blueprint **"New version available"** banner on **Home** with direct `.apk` download and dismiss controls.
- **Privacy Policy, Terms & About Screens (`AppInfoScreens.kt`):** Accessible from **Settings → Support & Info**, documenting on-device Room storage, optional Supabase cloud sync, and Gemini AI requests (direct key or Cloudflare Worker proxy), plus a manual **Check for updates** button on **About**.
- **Delete Cloud Account (`Settings → Account & Cloud Sync`):** Signed-in users can permanently delete their synced Supabase rows via RLS (plus optional `delete_my_account` RPC) and sign out after a confirmation dialog while keeping all local Room data safe on device.
- **Feedback, Rate & Share:** Quick rows in **Settings → Support & Info** for **Report a bug / Feedback** (GitHub Issues), **Rate app** (GitHub repo), and **Share app** (Android share sheet).
- **What's New & Help / FAQ:** One-time **"Updated to v18.0.0"** banner on **Home** after an update pointing to the changelog screen (**v18 → v14**), plus an expandable **Help / FAQ** screen covering offline mode, skip math, AI routing, cloud sync, and backups.
- **Hindi / English Language Toggle (`AppLocale.kt`):** Switch between **English** and **हिन्दी** under **Settings → Language** with live `CompositionLocal` updates (`values/strings.xml` and `values-hi/strings.xml`).
- **Accessibility:** Explicit content descriptions on action icons and scalable typography across screens without clipped headers.
- **Backup Reminder:** Shows a subtle **Home** reminder banner if no JSON backup has been exported for **14+ days** (with **Back up now** and 7-day **Remind later** snooze).

### v19 Additions — Timetable Tools, Reports, XP, Share, App Lock, Quick Add & Quotes
- **Timetable Clash Detection, Copy Previous Semester & Bulk Add (`TimetableScreen`):** Warns inline when a new or edited class overlaps an existing class on the same day (`[start, end)` half-open check, ignoring back-to-back classes), adds **Bulk add** to schedule a subject across multiple days at once, and adds **Copy prev sem** to restore the previous semester's timetable snapshot saved during Semester Archive.
- **Attendance Report Export (PDF & CSV):** Export overall and subject-wise attendance summaries from **Attendance** using **Export PDF** (`PdfDocument` in Blueprint palette) or **Export CSV** (RFC 4180 escaped) via the Android share sheet (`FileProvider`).
- **Weekly Report Notification:** Sunday evening local notification summarizing study hours, session count, and weekly attendance % (toggleable under **Reminders → Weekly report**, with a debug-only **Send weekly report now** button).
- **Achievements, Badges, XP & Streak Freeze (`AchievementsScreen`):** Earn XP from study sessions, completed tasks, syllabus chapters, quizzes, and streaks; track level progress and 8 unlockable badges from **Home → Badges & XP**. Includes a **Streak Freeze** that bridges 1 missed day to keep your study streak alive.
- **Share Note as Text or Image:** Share any note directly from **Notes → Note detail** as formatted plain text or a Blueprint PNG note card.
- **Optional App Lock (PIN or Biometric):** Protect StudySetu under **Settings → App Lock** with a salted SHA-256 4–6 digit PIN and optional Android 9+ biometric unlock (`BiometricPrompt`). Off by default.
- **Quick-Add Task Notification:** Optional persistent notification with inline `RemoteInput` reply (**Reminders → Quick-add task notification**) to add tasks due today without opening the app.
- **Daily Motivation Quote:** Offline rotating **DAILY QUOTE** Blueprint card on **Home** (32 quotes cycling deterministically by day).

## Navigation Structure
- **Bottom navigation:** `Home` · `Timetable` · `Attendance` · `Study` · `Tasks`
- **Top-bar actions & overflow menu (`⋮`):** `Search` · `Subjects` · `Exams` · `Study Plan` · `Quiz & Flashcards` · `Revisions` · `Analytics` · `AI Doubt Chat` · `SGPA / CGPA` · `Internal Marks` · `Semester Archive` · `Notes` · `Reminders` · `Settings` (also accessible from the Home quick-access pills)
- **Timetable screen:** `Day` / `Week` toggle + `Import timetable` button
- **Study screen:** `Timer` / `Syllabus` toggle (+ per-subject `Quiz`/`Cards` & per-chapter `Quiz` buttons)

## Prerequisites
- **JDK 17+** (JDK 21 works)
- **Android SDK** with Platform `android-36` and Build Tools `35.0.0` (or newer)
- **Android Studio** (optional, for IDE runs and emulators)

## AI Key & Cloudflare Worker Proxy Setup

StudySetu routes AI requests in this order:
1. **User's saved key in Settings** → calls Gemini directly with that key (unlimited by the proxy; stored locally in `SharedPreferences`, masked, never logged).
2. **`BuildConfig.AI_PROXY_URL`** (if configured) → calls the Cloudflare Worker `POST /generate` with header `X-Device-Id` (`Settings.Secure.ANDROID_ID`). Each device gets **25 free requests per UTC day**; after that the app shows `"Aaj ki free AI limit khatam ho gayi. Apni free key daalo Settings me (2 min)"` with an **Open Settings** button.
3. **`BuildConfig.GEMINI_API_KEY`** (dev fallback when no saved key or proxy URL is set; leave empty in public builds).
4. **None configured** → AI screens show `"Add your API key in Settings"` with an **Open Settings** button.

### Option A: Deploy the Cloudflare Worker Proxy (`cloudflare-worker/`)
So users can use AI features without pasting their own key by default (25 requests/device/day in KV, 2-day TTL, no prompt or key logging):

```bash
cd cloudflare-worker

# 1. Sign in to Cloudflare
npx wrangler login

# 2. Create the KV namespace for daily per-device counters
npx wrangler kv namespace create RATE_LIMIT_KV
# Copy the printed namespace id into cloudflare-worker/wrangler.toml

# 3. Store your Gemini API key as a Worker secret (never commit it)
npx wrangler secret put GEMINI_API_KEY

# Optional: add a shared app token checked against X-Proxy-Token / Authorization Bearer
# npx wrangler secret put AI_PROXY_TOKEN

# 4. Deploy the Worker
npx wrangler deploy
```

Then configure `local.properties` in the Android project root:
```properties
sdk.dir=/path/to/your/android-sdk
AI_PROXY_URL=https://studysetu-ai-proxy.<your-subdomain>.workers.dev
# Optional (only if you set the AI_PROXY_TOKEN Worker secret):
# AI_PROXY_TOKEN=your_shared_proxy_token
```

### Option B: Direct Gemini API Key (Local Dev / In-App Settings)
> Never commit your API key. `local.properties` is already in `.gitignore`, and the key is read into `BuildConfig.GEMINI_API_KEY` at build time.

1. Get a free API key from [Google AI Studio](https://aistudio.google.com/apikey).
2. Either paste it directly inside **StudySetu → Settings → Gemini API key** (tap **Test key** to verify), **or** add it to `local.properties` for a local dev build:
   ```properties
   sdk.dir=/path/to/your/android-sdk
   GEMINI_API_KEY=your_gemini_api_key_here
   # Optional: override the default model (defaults to gemini-3.5-flash-lite)
   # GEMINI_MODEL=gemini-3.5-flash-lite
   ```
   *(Alternatively, set `GEMINI_API_KEY`, `AI_PROXY_URL`, or `AI_PROXY_TOKEN` as environment variables before running Gradle.)*
3. Rebuild the app so `BuildConfig` picks up the values.

If neither a saved key, proxy URL, nor `GEMINI_API_KEY` is configured, the app still builds and all offline features work normally; previously saved plans, quizzes, flashcards, and chat history remain available offline.

## Build Steps

```bash
# 1. Run unit tests
./gradlew test

# 2. Run Android Lint
./gradlew lint

# 3. Build the debug APK
./gradlew assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk

# 4. Install on a connected device or emulator (optional)
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

See [TESTING.md](TESTING.md) for full test coverage details.

## Project Layout
```text
cloudflare-worker/
├── wrangler.toml                      # Worker name, entry point, KV binding
└── src/index.js                       # POST /generate Gemini proxy + 25/day KV limit

app/src/main/java/com/studysetu/app/
├── StudySetuApp.kt                    # App container (Room, prefs, scheduler, repo)
├── MainActivity.kt                    # Edge-to-edge host + Android 13+ permission prompt
├── data/
│   ├── local/                         # Room v7 DB, migrations 1→2→...→7, entities, DAOs
│   ├── preferences/                   # SharedPreferences for target %, reminders & API key
│   └── repository/                    # StudyRepository + offline persistence
├── settings/                          # GeminiApiKeyHelper, AiTarget router & proxy client
├── importer/                          # ML Kit OCR, PdfRenderer, Gemini timetable parser
├── studyplan/                         # Gemini AI study plan generator & JSON parser
├── practice/                          # Gemini AI quiz & flashcard generator & parsers
├── chat/                              # Gemini multi-turn AI doubt chat client
├── notifications/                     # Notification channels, AlarmManager, receivers
├── ui/
│   ├── StudySetuRoot.kt               # Scaffold, 5-tab bottom nav, NavHost
│   ├── navigation/                    # Route definitions
│   ├── theme/                         # Calm academic Material 3 theme
│   ├── components/                    # Top bars, cards, badges, empty states, pickers
│   └── screens/                       # Home, Timetable (+ Import), Attendance, Study,
│                                      # Tasks, Subjects, Exams, Study Plan, Practice,
│                                      # Revisions, Analytics, Doubt Chat, SGPA/CGPA,
│                                      # Reminders, Settings
└── util/
    ├── StudyCalculators.kt            # Skip calculator, 10-pt GPA, reminder & date math
    ├── StudyToolsCalculators.kt       # Study streak, syllabus progress %, Pomodoro helpers
    ├── V7Calculators.kt               # Spaced repetition, analytics trends, chat windowing
    └── PlainTextFormatter.kt          # Strips markdown/LaTeX from AI text
```

## Privacy & Permissions
- `POST_NOTIFICATIONS` & `RECEIVE_BOOT_COMPLETED`: local reminders only.
- `INTERNET` & `ACCESS_NETWORK_STATE`: used **only** when you explicitly invoke an AI feature (timetable import sends the resized timetable image + OCR hint, study plan generation, quiz/flashcard generation, or AI doubt chat).
