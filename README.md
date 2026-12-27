# Nexora — Student Productivity & Academic Ecosystem

**Nexora** is a personal student productivity, focus enforcement, and academic management ecosystem built to support university coursework. It combines a native **Android Companion App** (built in Kotlin) with a **Python/Telegram Bot & Mini App Suite** (**Nexora Control Center** and **Nexora Academics & Exam Hall**) to keep study schedules, coursework, and digital habits synchronized.

---

## System Architecture

1. **Nexora Companion (Android — This Repository):**
   - Native Android foreground service and rule engine that enforces app-blocking and web domain filtering during scheduled study blocks and entertainment allowance limits.
   - Syncs real-time focus states, allowance minutes, and schedule overrides with the cloud backend.
2. **Nexora Control Center (Telegram Mini App):**
   - **Dashboard:** Tracks daily entertainment allowance, exam countdowns, 20m/50m deep-work focus streaks, and live schedule adjustments.
   - **Locked Focus & Active Recall:** 20-minute and 50-minute deep-work timers that import course modules (`PDF`/`DOCX`/`TXT`), run a 7/10 AI active-recall quiz to unlock bonus allowance minutes, and store missed questions in a **Spaced-Repetition Mistake Vault**.
   - **Attendance & Schedule:** Tracks daily study blocks and lecture attendance (80% target) with custom schedule blocks in **Ethiopian Local Time (LC)**.
   - **Analytics & Curated News:** Logs screen time (via Digital Wellbeing/StayFree), provides AI study coaching, and aggregates Software Engineering, AI, and scholarship opportunities.
3. **Nexora Academics & Exam Hall (Telegram Mini App):**
   - Tracks semester GPA and credit hours, converts **Ethiopian Calendar (EC)** test/midterm/final dates to **Gregorian Calendar (GC)** automatically, and generates study flashcards and practice exams from uploaded lecture notes.

---

## Android App Key Features

* **App & Domain Focus Guard:** Blocks distracting applications and websites when entertainment allowance reaches zero or during active study blocks.
* **Schedule-Based Rule Engine:** Automatically evaluates daily lecture and study schedules in real time.
* **Configurable Cloud Sync:** Connects securely to a self-hosted REST API backend using user-configured server credentials stored locally on the device.

---

## Tech Stack

* **Android Client:** Kotlin, Android SDK, Foreground Services, SharedPreferences, REST API Sync
* **Backend & Mini Apps:** Python (`python-telegram-bot`), HTML/CSS/JavaScript (Telegram WebApps), Turso (libSQL), Render, Gemini AI API

---

## Android Setup

1. Clone this repository and open it in **Android Studio** (or build via Gradle).
2. Install the APK on your Android device and grant the required Accessibility / Usage Access permissions for focus enforcement.
3. Open **Cloud & Telegram Sync** inside the app and enter your own backend server URL and companion secret.

---

## Author

**Belay Yenew Awoke**  
Freshman Student at **Bahir Dar University** (Preparing for a degree in **Software Engineering**)  
*GitHub:* [github.com/Kingvibe2](https://github.com/Kingvibe2)
