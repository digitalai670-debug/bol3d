# Bol3D — GitHub APK End-to-End Readiness & Hardening Plan

This plan covers every real issue we found across authentication, GitHub Actions APK signing, voice capture, speech playback, translation, and live room sync so Bol3D runs reliably when built on GitHub and installed on a physical Android phone.

## User Review & Critical Decisions

> [!IMPORTANT]
> **Confirmed Choices**
> - **Deployment path**: APK is built on GitHub and downloaded directly to a physical Android phone.
> - **Scope**: Full end-to-end readiness check and hardening before daily use.
> - **Auth & persistence policy**: Keep strict Google Sign-In with Firebase Firestore sync (no anonymous login or offline bypass).

> [!WARNING]
> **#1 Remaining External Blocker (GitHub Signing Key)**
> Even after all app-side code fixes, Google Sign-In will **only** work on your phone if the APK downloaded from GitHub is signed with a keystore whose SHA-1 fingerprint is registered in Firebase (`google-services.json`). Today, only AI Studio's debug key SHA-1 (`2E:DD:58:95:...`) is registered. In your GitHub build, you must either decode the existing repository debug keystore before building a debug APK, or register your GitHub release/debug keystore's SHA-1 fingerprint in Firebase Console and update the downloaded config.

---

## 1. Overview & Core Concept

- **What It Does**: Bol3D delivers real-time multilingual voice translation inside a dark-mode mobile experience featuring an interactive, lip-synced 3D avatar (**Zain** or **Aisha**), shareable 2-person rooms, and live streaming subtitles.
- **Target Audience / Persona**: Mobile users testing and running live cross-language calls directly from an APK installed on physical Android phones (including Samsung One UI devices).
- **Key Value**: Eliminates silent sign-in failures, Android 11+ voice synthesizer dropouts, audio-buffer race conditions, double-submitted translations, ignored caption sync errors, and broken room deep links.

---

## 2. User Experience & Visual Design

- **Key User Flows**:
  1. **Sign-In & Diagnostics**: Launch -> silent session check -> tap **Sign in with Google** -> if blocked by a mismatched GitHub APK signature, see a clear explanation **plus the phone APK's exact SHA-1 fingerprint** with a one-tap copy option so it can be pasted directly into Firebase Console.
  2. **Lobby Setup**: Shows signed-in Google account email -> pick **Display name**, equal-height **I speak** / **I hear** selectors, and **Zain** / **Aisha** 3D avatar -> launch **Start Live Test**, **Create Room**, or **Join Room** (also works when tapping a `bol3d://room/...` link while the app is already open).
  3. **Live Call & Translation**: Tap center Speak button (grants mic permission on first use) -> live waveform + auto-silence stop -> safe single-flight Gemini audio translation -> lip-synced avatar + spoken TTS output -> synced captions with replay -> clean handling if the partner ends the call or connection drops.
- **Visual Identity & Theme**:
  - *Aesthetic Direction*: Sleek dark studio call stage built for high contrast and low-bandwidth mobile reliability.
  - *Color Palette & Mood*: Obsidian background and layered surfaces paired with electric cyan primary actions, violet secondary highlights, emerald live-listening cues, amber warnings, and coral end-call/error accents.
  - *Typography & Hierarchy*: Bold geometric display headings paired with crisp body text and monospace room codes.
  - *Component Styling & Layout*: Material 3 adaptive containers with generous `8.dp` grid spacing, `48.dp+` touch targets, rounded floating call dock, and balanced card heights.
- **Interactive Feedback & Motion**:
  - Clear busy/disabled states on the center Speak button while translating so users never accidentally double-submit.
  - Non-blocking loading feedback, copyable SHA-1 diagnostic card only when a signature mismatch occurs, explicit partner-ended-call notice, and clean recovery back to Sign-In whenever a session expires.

---

## 3. Key Product Decisions & Trade-Offs

- **Decision 1: Show APK SHA-1 Diagnostic Only on Signature Mismatch**
  - *Chosen Approach*: Compute the installed APK's signing SHA-1 at runtime (supporting both modern and legacy Android signing APIs) and display a compact copyable card on the Sign-In screen **only** when Google Sign-In reports a developer/signature error.
  - *Why*: Because you build on GitHub and install directly on your phone, you won't have to guess which keystore signed the downloaded APK. Normal users never see it.
  - *Alternatives Considered*: Leaving a generic error message (leaves you guessing which SHA-1 to register in Firebase).

- **Decision 2: Strict Auth + Fail-Loud Cloud Sync**
  - *Chosen Approach*: Keep Google Sign-In strictly enforced and route every Firestore error (including posting captions, updating room languages/avatar, and ending calls) through typed error handling with timeouts and automatic session-expiry redirect.
  - *Why*: Matches your confirmed preference and ensures silent caption drops or endless spinners never happen on flaky mobile data.
  - *Alternatives Considered*: Ignoring write failures (causes misleading UI where captions look sent locally but never sync to your partner).

- **Decision 3: Hardware-Safe Audio & Android 11+ Voice Playback**
  - *Chosen Approach*: Add the Android 11+ TTS service visibility query declaration, handle both modern and legacy TTS error callbacks, synchronize PCM audio buffer access, and add a single-flight lock to prevent duplicate audio translation requests when auto-silence and manual Stop fire together.
  - *Why*: Prevents missing voices on Samsung Android 13–16 devices, eliminates corrupted WAV uploads, and avoids double AI requests and duplicate captions.

- **Decision 4: Defensive AI Output Parsing & Live Room Lifecycle**
  - *Chosen Approach*: Strip accidental markdown fences before parsing structured audio translation JSON, skip auto-speaking historical captions when first opening an existing room, notify cleanly when a partner ends the call, handle hot deep links in the running activity, and guard the Share sheet against missing handlers.
  - *Why*: Makes multi-turn live calls predictable and crash-free across real-world Android phones.

---

## 4. Technical Architecture & Data Strategy *(Technical Reference)*

- **Architecture & Component Diagram**:
```text
┌────────────────────────────────────────────────────────────────┐
│                        Android Phone App                       │
│                                                                │
│  ┌──────────────────┐    ┌──────────────────────────────────┐  │
│  │  Auth & Signing  │───▶│  App Shell & Deep-Link State     │  │
│  │  (Credential Mgr │    │  (Auth listener + ON_RESUME +    │  │
│  │  + SHA-1 Helper) │    │   cold & warm room deep links)   │  │
│  └──────────────────┘    └───────────────┬──────────────────┘  │
│                                          │                     │
│                       ┌──────────────────▼──────────────────┐  │
│                       │           Bol ViewModel             │  │
│                       │  (Single-flight translation lock,   │  │
│                       │   room/caption sync, auth guard)    │  │
│                       └───┬──────────────┬──────────────┬───┘  │
│                           │              │              │      │
│           ┌───────────────▼──┐    ┌──────▼──────┐   ┌───▼───┐  │
│           │  Audio & Viseme  │    │  Translate  │   │ Cloud │  │
│           │  (Thread-safe    │    │  Service    │   │ Repo  │  │
│           │   16kHz PCM +    │    │  (Gemini AI │   │ (Auth │  │
│           │   TTS + queries) │    │   Logic +   │   │ +     │  │
│           │                  │    │   fence     │   │ timed │  │
│           │                  │    │   cleanup)  │   │ writes│  │
│           └──────────────────┘    └─────────────┘   └───────┘  │
└────────────────────────────────────────────────────────────────┘
```

- **Data Model & State**:
  - **Auth & Session**: Active Google-authenticated Firebase user, email, optional redirect notice, and optional runtime APK SHA-1 diagnostic string (only when signature error occurs).
  - **Call & Room State**: Room metadata (`WAITING`, `ACTIVE`, `ENDED`), member IDs, spoken/target language choices, avatar selection, live streaming captions, synced utterance history (tracking initial load so old captions are not re-spoken on join), and busy/translating locks.
- **Interactive Component & State Mapping**:
  - **Sign-In Screen**: Tapping **Sign in with Google** triggers Credential Manager -> verifies Firebase session -> on signature/developer error, reads the installed APK SHA-1 and offers a copy action -> on success, enters the Lobby.
  - **Lobby Screen**: Cold or warm `bol3d://room/{CODE}` intents auto-fill the join box; **Start Live Test** / **Create Room** / **Join Room** run non-blocking profile sync with timed room creation/join and automatic redirect to Sign-In if auth expires.
  - **Call Screen**: Speak button guards against re-entry while translating; synchronized PCM buffer builds a valid WAV on Stop or auto-silence (single-flight locked); TTS speaks translated text using Android 11+ visible engine binding with graceful fallback notice if a language pack is missing; Firestore caption/settings/end-call writes report failures explicitly; when the partner ends a room, the UI surfaces a clear ended status and prompts returning to the Lobby.
  - **Share Action**: Chooser launch wrapped against `ActivityNotFoundException` so restricted phones never crash.
- **Key Sequences & Integrations**:
  - **GitHub Build Note**: After approving and applying these hardening fixes, confirm your GitHub build signs the APK with the keystore whose SHA-1 matches Firebase (either the repository's `debug.keystore` decoded from secret/base64, or your release keystore SHA-1 added in Firebase Console + refreshed config). Also confirm release App Check (reCAPTCHA Enterprise) is allowed for your production package/key in Firebase Console if you build a **release** APK rather than a **debug** APK.
