<p align="center">
  <img src="docs/banner.svg" alt="Tempo, your study plan on an alarm clock" width="100%">
</p>

<p align="center">
  <a href="https://github.com/IhtiyarDev/study-planner/releases/latest/download/Tempo.apk"><img alt="Download APK" src="https://img.shields.io/badge/Download-Tempo.apk-15171C?style=for-the-badge&logo=android&logoColor=3DDC84"></a>
  &nbsp;
  <a href="https://github.com/IhtiyarDev/study-planner/actions/workflows/android.yml"><img alt="Android CI" src="https://github.com/IhtiyarDev/study-planner/actions/workflows/android.yml/badge.svg"></a>
</p>

<p align="center">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-1.13-4285F4?logo=jetpackcompose&logoColor=white">
  <img alt="Material 3" src="https://img.shields.io/badge/Material%203-1.5-757575?logo=materialdesign&logoColor=white">
  <img alt="Android" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Offline" src="https://img.shields.io/badge/works-offline-0E7C66">
  <img alt="Languages" src="https://img.shields.io/badge/UI-English%20%C2%B7%20T%C3%BCrk%C3%A7e-BE185D">
</p>

<p align="center">
  <b>Tempo</b> turns a long, detailed study plan into something you can actually follow.<br>
  It knows which block you should be in <i>right now</i>, rings a full-screen alarm when the next one starts,<br>
  tracks every topic you tick off and shows how your mock-exam scores move, subject by subject.
</p>

<p align="center">
  <img src="docs/showcase.png" alt="Tempo screens: Program, Topics, Today, Alarm, Progress" width="100%">
</p>

<p align="center">
  Ships with a complete <b>December 2026 → February 2029</b> plan in four parts:
  <img src="https://img.shields.io/badge/-KPSS-2B4AD6"> <img src="https://img.shields.io/badge/-English-0E7C66">
  <img src="https://img.shields.io/badge/-Modeling-BE185D"> <img src="https://img.shields.io/badge/-Project-6D3FC0">
</p>

---

## ✨ A tour

<table>
<tr>
<td width="42%"><img src="docs/frames/today.png" alt="Today screen"></td>
<td>

### ⏱️ Today: always know what's next
- The **active block** with a live progress bar and time left
- One tap for **Topic done ✓** or **Break**, so the rest of the day stays on track
- Your **next alarm** and its heads-up time, always visible
- All four blocks of the day with their live status: *now · started · unfinished · done · skipped · missed*
- Tap any block to mark it done, started or skipped

</td>
</tr>
<tr>
<td>

### 🔔 A real alarm clock
- Exact alarms via `AlarmManager.setAlarmClock`, which wake the phone even from deep sleep
- **Full-screen alarm over the lock screen**, playing on the alarm audio stream with vibration
- **Start**, **Snooze 5 min** or **Skip block**, right from the alarm or the notification
- Tick off the **previous block** in the same tap
- Re-schedules itself after **reboot**, app updates and **clock or time-zone changes**

</td>
<td width="42%"><img src="docs/frames/alarm.png" alt="Full-screen alarm"></td>
</tr>
<tr>
<td><img src="docs/frames/program.png" alt="Program screen"></td>
<td>

### 📅 Program: the whole plan, browsable
- Every period → **week 1–4** → **weekday**, with today highlighted
- Each block's time, subject and topic for that exact week
- A **bell on every block** mutes or unmutes that subject's alarms
- Multi-month periods are split into four equal "weeks", exactly as the plan defines them
- The long break in the middle of the sample plan shows its own lightweight plan

</td>
</tr>
<tr>
<td>

### ✅ Topics: tick lists for every subject
- **KPSS**: Turkish, Math, History, Geography, Civics and Current affairs (72 topics)
- **English A1→C1** and **Modeling**, each with duration and timing, plus a **Project** list you fill yourself
- Topics picked in the program are **linked**: multi-day topics show **1/3 → 2/3 → 3/3** and tick themselves after the last day
- Satisfying animated check boxes and per-section progress

</td>
<td><img src="docs/frames/topics.png" alt="Topics checklist"></td>
</tr>
<tr>
<td><img src="docs/frames/progress.png" alt="Progress screen"></td>
<td>

### 📈 Progress: see it add up
- **Unbroken streak**: days with work done and nothing skipped
- **This week**: hours studied against the plan's target
- **Per-subject progress** across all topic lists
- **Mock exams**: ready templates (KPSS, TYT, AYT…), correct / wrong per subject and a trend chart (see below)

</td>
</tr>
<tr>
<td>

### ⚙️ Alarms your way
- Choose **when the alarm rings**: on time and/or 5, 10, 15, 30, 60 min early. Every choice rings its own alarm
- **Per-subject alarm**: on or off, its own alarm times, its **own sound** and its own end-of-block alarm
- **End-of-block alarm** that tells you it's break time, and a **quiet Sunday** with one gentle reminder
- **Breaks** (holiday, illness, a long trip…) pause the alarms for those days
- **Any alarm sound** from your phone, optionally **fading in** over 30 seconds, with snooze and ring length
- A guided **Permissions** checklist (in Settings): notifications, exact alarms,
  full-screen alarm, battery and a step-by-step **autostart guide** for Oppo / ColorOS, Xiaomi, Samsung, Huawei and Vivo
- **Test alarm** that rings in 5 seconds, and an optional **Clock-app backup** that mirrors every ringing alarm,
  then turns into **Sync** and **Delete** once it's set up (see the FAQ)

</td>
<td><img src="docs/frames/alarms.png" alt="Alarm settings"></td>
</tr>
</table>

<table>
<tr>
<td width="42%"><img src="docs/frames/subjects.png" alt="Subjects screen"></td>
<td>

### 🧩 Everything is editable
- **Subjects** (built-in or new): rename, recolor or delete them
- **Categories**: add your own sub-lists like KPSS → *Matematik*, with an optional question count
- **Topics**: name, details, duration, timeframe and category (or no category at all)
- **Tap any topic** to read its full text, edit it or delete it
- **Program blocks**: change the topic (*this week* or *all weeks*), subject or time, or pick the topic straight from the tick list
- **Hide** blocks you don't need, **fill free slots**, or **add weekly blocks** on any days
- **Periods**: add, delete, rename or re-date them (optionally moving every later period too), and add, remove or retime their daily slots
- Every delete or hide asks for **confirmation**, and *Restore built-ins* / *Reset to plan* undo the big changes
- **Backup & restore** everything to a JSON file when changing phones

</td>
</tr>
</table>

### 📝 Mock exams, subject by subject

<p align="center">
  <img src="docs/exams.png" alt="Exam chart and list, exam entry, and the topic congratulations prompt" width="100%">
</p>

- **Ready templates**: KPSS GY-GK, KPSS Educational Sciences, TYT, AYT (SAY / EA / SÖZ), YDT, LGS, ALES, DGS, YDS and MSÜ.
  Each one can be edited (sections, subjects, question counts, wrong-answer rule) and reset to default.
- **Your own templates** for any mock: e.g. a 40-question physics test where 4 wrongs cancel 1 correct.
- **Correct / wrong per subject**: blanks and net are worked out as you type, with a warning if you go over the question count.
  Leave a subject empty if you didn't take it. Add a **note** for what to review.
- **Approximate score** for KPSS (Bachelor / Associate / High-school), TYT and LGS.
- **Trend chart**: Total, a section or one subject, **by time** (1 week → 1 year) or **by count** (last 5 → 100).
  It swipes sideways, tap a point for details, long ranges become weekly averages. Average, best and change sit on top.
- **Exam list** at the bottom: 10 rows, then it scrolls. Tap one to open it in place: D / Y / B / net per subject,
  the estimate, your note, **Edit** and **Delete**.

### 🎉 "Well done!" after a topic block
When a block linked to a topic ends, Tempo asks how it went: *Finished today's part* (or *Finished the topic* on its last day)
or *I couldn't finish*. The prompt comes back each time you open the app until you answer or tick the topic yourself.
*I couldn't finish* opens make-up planning right away: the next block of that subject, tomorrow, another day, or the make-up list.

### 🏖️ Breaks & make-up, without losing a topic
- **Breaks** (holiday, illness, trip…): unlimited single days or ranges, with an optional *every year* repeat.
  For each break, choose whether its topics are **made up**, the **plan is postponed**, or the topics are **skipped**.
- **Make-up list**: missed blocks (1 h after they end), blocks skipped from the alarm and break topics wait there until you decide.
  Nothing is ever dropped silently. You can plan them into the **next block of the same subject**, a **weekly make-up slot**,
  **another day's block** or a **new one-off block**, or mark them *already done* or *skipped*.
- Planned make-ups show inside their block ("+ Make-up: …"). If one is missed again, it returns to the list.
- The **Today card**, the **Program badge** and an optional **evening summary** (with *Plan all*) keep waiting topics visible.

### 🔔 Notifications your way
- **Heads-ups** at any combination of 5, 10, 15, 20, 30, 45 or 60 minutes before a block
- **Per-subject overrides**: *Default* follows the general heads-up choice (shown right there), *Custom* gives that
  subject its own heads-ups or none at all
- **Buttons on every notification**: *Start now · Skip block* before a block, *Done ✓ · Not done* when it ends
- Block end, evening summary, back-from-break reminder and quiet Sunday, each with its own switch

### 🚀 First launch
Start with the **sample plan** (on its own dates, from a date you choose, or from a specific period) or **start empty**.
The whole plan can be moved to a new start date later, and the program can be cleared or brought back from *Settings → Plan*.

### 📱 Made for tablets too

<p align="center">
  <img src="docs/tablet.png" alt="Tempo on a tablet: two panes in landscape, a centred column in portrait" width="100%">
</p>

On large screens (tablets in landscape) Tempo switches to **two panes** with a **side navigation rail**:

- **Today**: the active block, next alarm, **today's progress** (blocks done, time studied) and a **weekly bar chart** on the left;
  the day's flow and **tomorrow's blocks** on the right
- **Program**: period, week and day pickers on the left, that day's blocks on the right
- **Topics**: the subject and its **sub-categories with progress bars** on the left, the selected sub-category's topics on the right
- **Progress**: streak, weekly hours and topic progress on the left, the exam chart and list on the right

<p align="center">
  <img src="docs/tablet_landscape.png" alt="Today, Program, Topics and Progress on a landscape tablet" width="100%">
</p>

Tablets in portrait and unfolded phones get a centred, readable column with the bottom bar, and the full-screen alarm stays
phone-sized. Phones look exactly as before.

<p align="center">
  <img src="docs/tablet_portrait.png" alt="Today, Program and Progress on a portrait tablet" width="85%">
</p>

### 🌗 Light, dark & two languages

<p align="center">
  <img src="docs/themes.png" alt="Light and dark themes" width="85%">
</p>

Pages open on top of each other like a real stack (e.g. Today → Settings → Alarms, or Topics → Subjects): each new
page slides over the previous one and **Back** (gesture or ←) slides it away to reveal the page beneath, one page at a time.
The home screen never flashes through between two pages.

A warm paper-white theme and a deep graphite dark theme, either following the system or chosen by hand. The interface is
fully available in **English** and **Turkish** and can be switched in-app, with Android 13+ per-app language support. Every button,
chip, switch and tab has **hover, focus, pressed and ripple states**, and the press gives a subtle squish.

<p align="center">
  <img src="docs/frames/settings.png" alt="Settings" width="34%">
  <img src="docs/frames/settings_dark.png" alt="Settings in dark mode" width="34%">
</p>

---

## 📲 Install (straight from your phone)

1. Tap **[Download Tempo.apk](https://github.com/IhtiyarDev/study-planner/releases/latest/download/Tempo.apk)**.
2. Open the downloaded file and allow installs from your browser when Android asks.
3. On first launch, allow **notifications**. Then open **Settings → Permissions** and also grant **full-screen alarm** and
   **ignore battery optimization**, so alarms ring on time even in deep sleep.
4. Open **Settings → Alarms** and tap **Test alarm** to hear and see it once.

Updates install **over** the previous version and your progress is kept, because every build is signed with the same key.
Every push to the repository rebuilds the app and publishes it as a versioned release (see the [release notes](docs/releases)); the **[latest release](https://github.com/IhtiyarDev/study-planner/releases/latest)** always holds the newest `Tempo.apk`.

### FAQ

<details>
<summary><b>Does Tempo ring when the app is closed?</b></summary>

Yes. Tempo registers its alarms with Android's `AlarmManager.setAlarmClock`, the same mechanism the stock Clock app uses, so
the system wakes the app at the exact minute even when it's closed or the phone is asleep. On Xiaomi, Oppo, Vivo, Huawei and
some Samsung phones, also enable **Autostart** and set the battery mode to **No restrictions**. *Settings → Permissions*
walks you through it. Force-stopping the app from system settings cancels alarms on every Android phone.
</details>

<details>
<summary><b>Should I also add the alarms to the Clock app?</b></summary>

Usually not, because alarms in the Clock app ring in addition to Tempo's own, so you'd hear every block twice. The Clock-app backup
lives under *Settings → Alarms → Clock app backup* for phones where Tempo's alarms are unreliable. It mirrors **all** of Tempo's alarms:
every heads-up (with each subject's own choice), the block start and the block end.

Once it's set up, the button turns into a status line (green when the Clock app matches your plan, amber when the plan
changed) with two actions:
- **Sync** sends every alarm again, so ones you deleted or switched off come back. Clock apps usually don't add an alarm
  twice if one with the same time and name exists; if you renamed or moved one, the original is added back next to it.
  Alarms that are no longer in your plan are listed so you can delete them.
- **Delete** opens the Clock app so you can delete the alarms whose name starts with "Tempo ·". Android doesn't let one
  app delete or read another app's alarms, so this last step is yours.
</details>

<details>
<summary><b>Can someone else use it with a different plan?</b></summary>

Yes. In *Settings → Plan*, turn off the built-in plan. Then use *Subjects → Start empty* (or edit the built-in subjects), and add weekly blocks in *Program*.
</details>

<details>
<summary><b>Are my changes saved?</b></summary>

Yes. Settings live in DataStore and everything else lives in a Room database on the phone, so they survive restarts and app updates.
Database upgrades use explicit migrations, and every build is signed with the same key, so updating never wipes your data.
Use *Settings → Data → Export backup* before changing phones.
</details>

<details>
<summary><b>Oppo / Realme / OnePlus (ColorOS)</b></summary>

Open *Settings → Permissions → Autostart → How?*. Tempo shows the exact steps for your brand.
On ColorOS, open *App info → Battery usage* and allow **background activity**, **auto launch** and **launch by other apps**.
</details>

---

## 🛠️ Under the hood

### How the alarms work

```mermaid
flowchart LR
    A[plan.json] --> B[AlarmPlanner<br/>next 16 events]
    S[Settings · DataStore] --> B
    L[Block log · Room] --> B
    B --> C[AlarmScheduler]
    C -- ringing alarm --> D["setAlarmClock()"]
    C -- notification --> E["setExactAndAllowWhileIdle()"]
    D --> F[AlarmReceiver] --> G[AlarmService<br/>foreground · alarm stream]
    G --> H[Full-screen AlarmActivity<br/>over lock screen]
    E --> F --> N[Notification with buttons]
    R[BootReceiver<br/>boot · time / zone change · update] --> C
```

The scheduler keeps a rolling window of upcoming events and re-plans after every alarm and after every change to
settings or progress. Blocks already marked *done* or *skipped* don't ring, and snoozes survive restarts.

### The plan data

The whole plan lives in [`app/src/main/assets/plan.json`](app/src/main/assets/plan.json). It starts on Tuesday 8 December 2026
and every day has the same four parts: KPSS, English, Modeling and Project.

| Section | Contents |
|---|---|
| `periods` | 13 periods, each with a date range, its own daily time slots and a topic for every weekday × slot × week |
| `topics` | Checklists per subject (85 items), with KPSS split into six sections |
| `longBreak` | The long break between periods and its lightweight plan |

On first launch, the plan's subjects, categories and topics are copied into Room (`subject`, `category`, `topic`) so they can be edited
like anything else. Schedule changes are stored as an overlay (`cell_edit`, `slot_time`, `custom_block`), and the `Schedule` class merges
that overlay with `plan.json` at runtime.

The sample plan's lesson names are in Turkish, as written (the screenshots show them in English). The interface around it is fully localized.

### Tech stack

| | |
|---|---|
| **UI** | Kotlin 2.4 · Jetpack Compose (BOM 2026.11.01) · Material 3 · custom design system (Inter + Space Grotesk) |
| **Build** | Android Gradle Plugin 9.5 with built-in Kotlin · Gradle 9.9 · version catalog · KSP |
| **Data** | Room 2.8 (progress + customization overlay) · DataStore (settings) · kotlinx.serialization |
| **Platform** | AlarmManager exact alarms · foreground service · full-screen intents · per-app locales · edge-to-edge |
| **Quality** | JUnit unit tests · Robolectric + Roborazzi screenshot tests (every image in this README is rendered by CI) |
| **CI/CD** | GitHub Actions builds, tests, refreshes the README images and publishes an R8-optimized, signed `Tempo.apk` on every push |

```
app/src/main/java/dev/ihtiyar/tempo
├── alarm/          planner, scheduler, receivers, ringing service, full-screen alarm, Clock-app export
├── data/plan/      plan models + PlanEngine (periods, weeks, blocks, topic matching)
├── data/db/        Room entities & DAO
├── data/settings/  DataStore-backed settings
└── ui/             theme, icons, components (with interaction states), screens, view model
```

### Build it yourself

```bash
./gradlew assembleDebug        # → app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # unit tests + screenshots in app/build/outputs/roborazzi
python3 tools/make_showcase.py # phone-framed README images
```

This needs JDK 17+ and an Android SDK with compileSdk 37.1.

---

## 🎨 Design

| Token | Value |
|---|---|
| Background · Ink | `#F5F4EF` · `#15171C` |
| Type | **Space Grotesk** for headings, **Inter** for body text |
| Shape | 14–22 dp corner radii, 44 dp minimum touch target |
| Subjects | ![](https://img.shields.io/badge/KPSS-%232B4AD6-2B4AD6) ![](https://img.shields.io/badge/English-%230E7C66-0E7C66) ![](https://img.shields.io/badge/Modeling-%23BE185D-BE185D) ![](https://img.shields.io/badge/Project-%236D3FC0-6D3FC0) |

<sub>Inter and Space Grotesk are bundled under the SIL Open Font License (see <a href="docs/licenses">docs/licenses</a>).</sub>
