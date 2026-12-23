<!-- repo-card:start -->
<p align="center"><img src=".github/repo-card/cover.jpg" alt="Ægentica AI: Android AI assistant with transcription, notes, voice and a phone agent" width="100%"></p>

<h2><img src=".github/repo-card/logo.png" width="34" height="34" align="absmiddle" alt=""> Ægentica AI</h2>

**The Android app for Ægentica: an AI assistant on the phone that transcribes speech word for word, keeps notes, talks back by voice, has its own keyboard and can tap and type in other apps for you, always asking first.**

**Vision:** one AI agent ("the genie") reachable from every surface of the phone, sharing the same memory, chats and tasks as aegentica.se. Select text in any app, press the assistant gesture or the Ægentica key on the keyboard, and the same agent picks up the conversation.

| | |
|---|---|
| **Status** | Preview APK published through GitHub Releases, not on Google Play yet. Companion app to [aegentica.se](https://aegentica.se) |
| **Code quality** | ★★★★★ 5/5. 41 test files (about 7,000 lines of tests), CI runs lint, unit tests and builds before each release, detailed docs |
| **Size** | About 27,400 lines of own code, 41 test files |
| **Stack** | Native Kotlin Android (no third-party libraries in the core), Gemini Nano on device, Gemini Live, OpenRouter, LiveKit; Python LiveKit voice agent |
| **What works** | On-device word-for-word transcription, speaker labels with Gemini, assistant sheet that sees the current screen, "Hands" agent that taps and types with confirmations, custom keyboard with the agent built in, real-time voice over your notes, Markdown vault mirror, reminders, widgets, Quick Settings tiles, OpenRouter sign-in |
| **Worth reusing** | `app/src/main/java/com/caceras/surfacelab/Hands.kt` + `HandsService.kt` (accessibility phone agent with stop guards); `AegenticaKeyboard.kt` + `KeysView.kt` (dependency-free Swedish/English keyboard); `GeminiTranscribe.kt` (transcription with per-speaker timestamps) |
| **Renamed** | Was `my-surface-app` until 25 Nov 2026 |

<p align="center">
<img src=".github/repo-card/screenshot.jpg" width="90%" alt="Ægentica AI chat, voice and dark mode screens">
</p>
<p align="center"><sub>Images from this repo: docs/images/chat.png, voice.png and chat-night.png (renders from the app's test fixture, not a real device)</sub></p>
<!-- repo-card:end -->

---

# Ægentica AI

A native Kotlin Android workspace for **Today · AI · Library**, now **transcription first**: capture spoken words verbatim, let AI polish a copy, connect ideas, plan your day, and think by typing or speaking. Gemini Nano, dictation, notes and local reminders need no account. Optional connected AI and scheduled generation use your own provider; calendar and Beeper access are explicit choices.

**[Second-brain guide](docs/second-brain.md)** · [Research, Oct 2026](docs/research/2026-10-second-brain.md) · [Everyday guide](docs/everyday-workspace.md) · [Implementation and limits](docs/everyday-assistant-plan.md) · [Workspace acceptance](docs/audits/2026-09-16-workspace.md)

[![Android checks](https://github.com/Caceras/aegentica-android/actions/workflows/build.yml/badge.svg?branch=main)](https://github.com/Caceras/aegentica-android/actions/workflows/build.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-70CEFA.svg)](LICENSE)

**[Download the Nano preview APK](https://github.com/Caceras/aegentica-android/releases/download/debug-latest/aegentica-ai-nano.apk)** · [What changed](docs/preview-notes.md) · [Phone setup](docs/getting-started.md) · [Android plan](docs/android-native-plan.md) · [Deep audit](docs/audits/2026-09-15.md) · [Test/process audit](docs/audits/iteration-efficiency.md) · [Iteration workflow](docs/iteration-workflow.md) · [Contribute](CONTRIBUTING.md)

> The **Ægentica AI** workspace is now merged into `main`. Use the build-specific link in the release notes for the exact version being tested. This preview is not a Play Store release. Export your workspace before any reinstall (conversation export on older builds).

## The experience

- **Transcribe verbatim.** One tap (or the Quick Settings tile) starts on-device, time-stamped transcription that keeps going with the screen locked; the original stays untouched while **Polish** cleans a copy and **Show changes** marks every edited word.
- **Keep the audio, get the speakers.** *Record audio* keeps the recording itself on the phone; **Transcribe with Gemini** returns time-stamped lines per speaker (Swedish/English detected automatically) and **Name speakers** puts real names on them. Share audio files in from Recorder or messages.
- **Your phone's assistant.** From **Phone → Digital assistant**, choose Ægentica. Invoke it over an app, check the attached screen and model, and tap **Explain**, **Summarize** or **Draft a reply**. Scroll back through answers and ask follow-ups even on device. [Assistant controls](docs/getting-started.md#use-the-digital-assistant). Its own agent answers on **OpenRouter** with the screen and screenshot attached (sign in once in Settings → *Phone agent*; Claude Sonnet 5.5 by default, any model that sees and uses tools). Hold the mic to talk, talk again to steer it, and hear the answer read aloud. Gemini Nano answers when there is no connection. [Shared playbook](docs/playbook.md). **Chat about this** opens a new chat on aegentica.se with the screen's text and screenshot in the message box, ready for your question. **Agent voice** adds a real-time LiveKit agent that can see a screen you share and suggests actions you confirm.
- **It can use your phone.** Turn on **Ægentica hands** and the assistant gesture brings up a floating bar with the rabbit over any app. It reads the screen and taps, types, scrolls and opens apps for you while the rabbit shows each move. It asks before acting, always asks before sending, calling, paying or deleting, never types passwords, and stops at once with Stop or a touch on the screen. [Hands and the floating bar](docs/hands.md) · [North star](docs/NORTH_STAR.md).
- **A browser in the sheet.** The agent opens web pages right in the sheet, reads them and clicks or types for you after you allow it, while you watch and can take over by tapping the page. Buying, sending and submitting always ask; passwords are never typed.
- **Ægentica on aegentica.se.** Connect once (Settings → *Connect to Ægentica*) and the phone agent checks your memory, reads your Inbox and drafts replies you send yourself, proposes tasks, and hands long jobs to the server agent. Watch a job in the floating bar, the sheet and a live notification: its steps, tables filling in, pictures, files, the cost, and Ægentica's browser live, which you can take over. A step that costs money shows its price and is approved by a tap, or by voice after the amount is read back. Phone chats continue in Ægentica's chat history. [Back office on the phone](docs/backend.md).
- **Talk to your notes.** Real-time voice with Gemini Live that can search and read your notes (read-only) and saves the conversation verbatim. **Insights** proposes people, projects, tasks and a summary for you to approve, linked back to the source.
- **Capture and remember.** Autosaved notes, originals, full-text search, pinning, Trash/undo and whole-workspace backups. Questions recall matching notes with citations; an optional Markdown vault mirrors everything for Obsidian or Git.
- **Connect ideas.** People, projects, linked tasks and collections with typed fields and a table view over the same records.
- **Plan your day.** Selected-calendar agenda, reviewed reminders, local AI routines and separately approved connected routines.
- **Read while walking.** Sentence highlighting, playback speed, pause/resume and native background media controls.

- **Write naturally.** A roomy composer, editable dictation, and conversation context for follow-up questions.
- **Talk and listen.** Pause to send in Voice, hear sentences as they become available, and enable **Keep talking** for a continuous foreground session.
- **Stay in control.** Stop generation, quiet playback, copy or share answers, and read earlier messages without chat pulling you to the bottom.
- **Return to a thought.** New saves the conversation you leave. Search saved conversations, inspect previews, resume, or delete individual entries.
- **Do the everyday.** Set a timer or alarm, draft a calendar event, find a place, or open the dialer through Android apps.
- **Make it yours.** Pin Chat/Voice, resize the widget, choose answer previews, and enable Private screen.
- **Feel at home.** Sky-blue light and dark themes, readable formatting, restrained motion, and a composer that follows the keyboard transition.

<p>
  <img src="docs/images/chat.png" alt="Ægentica AI chat with starters and a spacious composer" width="260">
  <img src="docs/images/voice.png" alt="Voice response with quiet and stop controls" width="260">
  <img src="docs/images/chat-night.png" alt="Ægentica AI chat in dark mode" width="260">
</p>

Curated native framework illustrations from the original Ægentica AI branding pass (see the [audit](docs/quality-audit.md#evidence)), using the deterministic core test fixture. These are core test fixtures, not real Nano responses or Pixel system chrome. For current screens, download the release’s **aegentica-evidence.zip** and open **review.html**.

## Try it on a Pixel

1. Download **`aegentica-ai-nano.apk`** from the preview link above and open it on the phone. Allow installation from your browser if Android asks.
2. Open **Ægentica AI**: it opens aegentica.se, your own agent, with the same chats, agents, tasks and memory as on the computer. Sign in with your aegentica.se password (Google Password Manager can fill it). **Phone** in the side menu opens notes, recording, voices, the Ægentica bar for browsing, and settings. Check the build number in **Settings** against the [preview release](https://github.com/Caceras/aegentica-android/releases/tag/debug-latest).
3. Select **Check / prepare on-device model**. Initial model and speech downloads need an internet connection.
4. Type a short question. Then open **Settings → Set up voice & test playback** to choose your language, download offline speech, and test the speaker.
5. Tap the round **Voice** button in the empty message box, speak, and pause. Use **Type** to return to the shared chat. Enable **Keep talking** only when you want the microphone to reopen after the reply.

If an update reports a package/signature conflict, **export first**, uninstall the existing Ægentica AI, install the new APK, then restore. Do not uninstall to troubleshoot before preserving the data you want. [Update and signing guide](docs/delivery.md).

The Pixel 10 Pro XL is listed in Google's Prompt API support table. Availability still depends on the device configuration and AICore readiness. The app checks readiness at runtime. [Google's current device support](https://developers.google.com/ml-kit/genai#device_support).

## Within reach

| Entry point | What happens | Setup |
|---|---|---|
| App | Opens aegentica.se. The Phone menu also offers Ask Ægentica without sharing the screen | Open Ægentica AI |
| Voice | Opens the foreground voice conversation | Chat → Voice |
| Pixel Quick Tap | Opens chat with a back-of-phone double tap | Android Settings → System → Gestures → Quick Tap → Open app |
| Assistant gesture | Opens the assistant sheet or floating bar with the screen Android shares | Phone → Digital assistant |
| Quick Settings | **Ægentica** tile opens Ægentica and says what it is doing (Working, Waiting for you, Answer ready); Voice tile opens Voice; **Transcribe** tile starts or opens a transcript | Add the tiles from Android's tile editor |
| Home widget | **Ægentica** (2×1): the rabbit and what Ægentica is doing, tap to ask; the classic widget: Capture/Talk, pinned-note or last-answer preview only when enabled | Long-press the home screen → Widgets → Ægentica AI |
| Launcher shortcuts | **Ask Ægentica** (Ægentica over the home screen), Transcribe, Voice, History and Capture note; Chat/Voice can be pinned | Long-press the launcher icon |
| Transcribe | Long-form verbatim transcription with a Pause / Stop & save notification | Today or Notes → Transcribe |
| Share sheet | **Ask Ægentica**: links, text, pictures, screenshots, PDFs (first page) and text files open Ægentica over the app with them as context. **Ægentica AI**: shared text becomes a new chat's draft on aegentica.se | Share → Ask Ægentica or Ægentica AI |
| NFC tag | Tap a tag and Ægentica starts on what you wrote on it; only tags this phone wrote start at once, others show their words and wait for *Start* | Settings → *NFC tag* → type the request, hold a tag to the phone |
| Ægentica keys | A full keyboard (Svenska å ä ö or English, numbers, symbols, emoji, accents on long press, dictation) that can replace Gboard, with Ægentica inside: **Æ** turns the keys into Ægentica, live, working on what you are writing (steps, streaming answer, Insert / Replace cards, Allow for actions), drag up for the full sheet over the app | Settings → *Ægentica keys* → Turn on, then Choose keyboard (two taps); also in aegentica.se's Phone menu |
| Text selection | The *Ægentica* sheet opens with the selection. Choose an edit or ask a question, then *Replace* puts an answer back in an editable field. On Ægentica's own pages (aegentica.se and its bar) *Ægentica* is first in the selection toolbar | Select text → *Ægentica* (first on our pages; in other apps it sits in the ⋮ menu, after Android's own smart action) |

Ægentica AI does not implement a wake word, unattended phone automation (Ægentica hands acts only on a request you made, visibly, with Stop), background Nano inference, web browsing, Wear OS, or Android Auto. Calendar and Beeper are optional permission-gated integrations. Background connected routines require explicit provider and routine approval. [Ægentica AI behavior and limits](docs/surfaces.md).

## Private, with clear boundaries

Nano and speech use on-device APIs by default. Transcribe runs a microphone service only after you start it, with a persistent notification; it stores recognised text, not audio. Connected AI (including the Gemini preset) is explicitly configured and sends scoped input to your chosen provider; it is never a silent fallback. There is no app analytics service. System services manage initial downloads and have their own policies.

Notes, relationships, typed fields, chats and drafts are stored in app-private SQLite. Settings and encrypted provider configuration are separate. Notes have no automatic archive eviction. Up to 40 completed exchanges are kept in the current chat, and up to 12 recent conversations are archived within a soft size budget. Uninstalling removes local data. Manual exports are readable JSON and can include sensitive text; the file location and any syncing are controlled by the document provider you choose. Widget content previews are off by default. Whole-workspace exports use a separate versioned JSON format; credentials are excluded. Private screen can hide Recents previews and block screenshots; clipboard copies carry sensitive-preview metadata. [Privacy and data guide](docs/privacy.md).

## Build and test

The project is Kotlin with Android framework views. `main` and `core` declare no third-party UI or AI libraries; `nano` adds ML Kit. There is no Gradle wrapper.

**Pinned toolchain:** JDK 21, Gradle 9.7.1, Android SDK/build-tools 36, AGP 9.3.2. [Version reference](docs/versions.md).

```bash
git clone --branch main https://github.com/Caceras/aegentica-android.git
cd aegentica-android
python tools/check.py
gradle testCoreDebugUnitTest lintCoreDebug lintNanoDebug assembleCoreDebug assembleNanoDebug --no-daemon
```

| Variant | Purpose | Application ID |
|---|---|---|
| `nano` | The actual Gemini Nano assistant | `com.caceras.surface.nano` |
| `core` | Deterministic demo and UI tests; uppercase output, no AI model | `com.caceras.surface` |

APKs appear under `app/build/outputs/apk/{core,nano}/debug/`. Native screenshots appear under `app/build/screenshots/`. App/tooling candidates run one shared Android job for JVM tests, lint and both builds. Known documentation-only changes run preflight; canonical draft PRs defer duplicate merge checks until ready-for-review. Successful runs generate a source-linked evidence bundle and verified build-specific APK links; failed runs retain diagnostics. Tests exercise the core variant, so green CI does **not** establish Nano quality, real speech latency, or device gesture behavior. [Testing and device checklist](docs/testing.md).

## Documentation

| Guide | Covers |
|---|---|
| [Second brain](docs/second-brain.md) | Transcribe, verbatim originals, Polish, recall, Gemini preset, Markdown vault, limits and roadmap |
| [Agent voice](docs/agent.md) | Your own LiveKit agent: costs, setup, privacy and what is verified |
| [Research: assistant, Oct 2026](docs/research/2026-10-assistant.md) | Android assistant role, OpenRouter, LiveKit and local-model findings with sources |
| [Research, Oct 2026](docs/research/2026-10-second-brain.md) | Latest Android, Gemini Nano, Gemini API, knowledge-store, cost and legal findings |
| [Test/process audit](docs/audits/iteration-efficiency.md) | Test necessity, measured CI costs, request-to-install gaps and fixes |
| [Everyday guide](docs/everyday-workspace.md) | Notes, tables, sources, playback, calendar, Beeper, connected routines and backups |
| [Everyday assistant plan](docs/everyday-assistant-plan.md) | Product direction, delivery status and remaining acceptance boundaries |
| [Iteration workflow](docs/iteration-workflow.md) | Pipeline audit, automated evidence, verified releases and feedback loop |
| [Deep audit and fixes](docs/audits/2026-09-15.md) | Prioritized repair register, current flow evidence and open acceptance gates |
| [Cohesion audit](docs/cohesion-audit.md) | Current cross-flow fixes, fresh baseline and remaining device gates |
| [Android capability plan](docs/android-native-plan.md) | 40+ capability areas, delivery contracts, follow-on priorities and gates |
| [Native actions](docs/native-actions.md) | Clock, Calendar, Maps, Dialer and keyboard/shortcut behavior |
| [Design system](docs/design-system.md) | Æ identity, sky-blue tokens, icon rules and accessibility |
| [Getting started](docs/getting-started.md) | Installation, daily controls, speech setup, and common problems |
| [Architecture](docs/architecture.md) | UI boundaries, generation lifecycle, streaming, and storage |
| [Privacy](docs/privacy.md) | Permissions, retained data, exports, and deletion |
| [Testing](docs/testing.md) | Reproducible checks and the physical-device release checklist |
| [Quality audit](docs/quality-audit.md) | Evidence, fixed issues, and remaining risks |
| [Delivery](docs/delivery.md) | Preview releases, updates, signing, and Play distribution limits |
| [Voice](docs/voice.md) | Recognition, speech output, cancellation, and interruption |
| [AI](docs/ai.md) | Prompt construction, AICore readiness, and model boundaries |
| [Surfaces](docs/surfaces.md) | Android entry points and unsupported integrations |

The original surface generator remains available in `tools/scaffold.py`; it generates a minimal framework app, not this complete assistant. [Contributor guide](CONTRIBUTING.md).

## Status

An actively developed personal preview, not a claim of production readiness or guaranteed model accuracy. Hardware validation is required before wider distribution. Issues and focused contributions are welcome. Use **Settings → Help & feedback → Copy app info**, then include the steps to reproduce and redacted screenshots. **MIT licensed.**
