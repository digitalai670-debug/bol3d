# Bol3D — Real-Time Multilingual 3D Avatar Voice Call App

**Bol3D** is an Android application built with Kotlin, Jetpack Compose, and Firebase that enables real-time multilingual voice calls featuring an interactive lip-synced 3D avatar and live Gemini AI translation.

## Features

- **Real-Time Multilingual Translation**: Live speech translation powered by Gemini AI (`GeminiTranslationService`).
- **Interactive Lip-Synced 3D Avatar**: Animated 3D avatar view (`Avatar3DView`) driven by real-time audio visemes (`SpeechAndVisemeEngine`).
- **Voice Capture & Call Flow**: Full call lobby (`LobbyScreen`), active call screen (`CallScreen`), and audio capture manager (`AudioCaptureManager`).
- **Authentication & Cloud Sync**: Firebase Authentication, Cloud Firestore, and App Check integration with Firestore security rules (`firestore.rules`).
- **Language Picker**: Dedicated language selection sheet (`LanguagePickerSheet`) for seamless multilingual conversations.
- **Automated APK Builds**: GitHub Actions workflow (`.github/workflows/build-apk.yml`) automatically builds and publishes a debug APK release on every push to `main`.

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose, Material 3
- **AI & Translation**: Firebase AI (Gemini)
- **Backend**: Firebase Auth, Cloud Firestore, Firebase App Check
- **Build & Testing**: Gradle (Kotlin DSL), JDK 17, JUnit, Robolectric

## Setup & Run Locally

**Prerequisites:** [Android Studio](https://developer.android.com/studio) (JDK 17 recommended)

1. Clone the repository:
   ```bash
   git clone https://github.com/digitalai670-debug/bol3d.git
   cd bol3d
   ```
2. Open the project in **Android Studio** and allow Gradle sync to complete.
3. Create a `.env` file in the project root and add your Gemini API key (see `.env.example`):
   ```env
   GEMINI_API_KEY=your_api_key_here
   ```
4. Build the debug APK:
   ```bash
   ./gradlew assembleDebug
   ```
5. Run unit tests:
   ```bash
   ./gradlew testDebugUnitTest
   ```

## Automated Builds (GitHub Actions)

Every push to `main` triggers `.github/workflows/build-apk.yml`, which compiles the project with JDK 17, uploads `bol3d-debug-apk` as a workflow artifact, and publishes a new GitHub Release (`v1.0.<run_number>`) containing the APK.

## Project Info

- **Application ID**: `com.aistudio.bol3d.qrvtnk`
- **Minimum SDK**: API 24 (Android 7.0)
- **Target / Compile SDK**: API 37
- **AI Studio**: https://ai.studio/apps/4a709fde-2bf0-471a-a7dd-9838658e4f5c
