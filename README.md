# VLAS — Virtual Logic Assistant System

<p align="center">
  <img src="assets/vlas-banner.svg" alt="VLAS futuristic blue assistant banner" width="100%" />
</p>

<p align="center"><strong>A futuristic Android AI assistant built with Kotlin and Jetpack Compose.</strong></p>

VLAS is an Android assistant project inspired by cinematic command-center interfaces. The first app foundation is now in the repository: a dark blue dashboard, animated core indicator, system status panel, and listening action placeholder.

## Current implementation

- [x] Android Gradle project and app module
- [x] Kotlin + Jetpack Compose dashboard
- [x] VLAS visual identity and animated core glow
- [x] Initial system status panel
- [ ] Connect the dashboard to a working chat screen
- [ ] Add secure backend integration for the AI provider
- [ ] Add speech recognition and spoken responses
- [ ] Add settings and useful assistant tools

## Tech stack

| Layer | Technology |
| --- | --- |
| Android | Kotlin, Android SDK |
| UI | Jetpack Compose, Material 3 |
| Build | Gradle Kotlin DSL |
| Voice (planned) | Android SpeechRecognizer + TextToSpeech |
| AI (planned) | Groq API through a backend service |

## Open the project

1. Open this repository in Android Studio.
2. Allow Android Studio to sync the Gradle project.
3. Use JDK 17.
4. Run the `app` configuration on an Android device or emulator (Android 8.0 / API 26 or newer).

## AI key security

The Android application must **never contain a real provider API key**. APKs can be inspected, so putting a key in Kotlin source, resources, or BuildConfig is not secure.

The intended architecture is:

```text
VLAS Android app  ->  Your backend  ->  Groq API
                         |
                  GROQ_API_KEY
                  (server secret)
```

Configure `GROQ_API_KEY` as a secret environment variable on the backend host. The app will call your backend; the backend will call Groq. Do not commit real keys to this repository or paste them into chat.

## Repository layout

```text
.
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       └── java/com/cv3x0/vlas/MainActivity.kt
├── assets/vlas-banner.svg
├── build.gradle.kts
├── gradle.properties
└── settings.gradle.kts
```

VLAS is an early work in progress. The current dashboard is a UI foundation; voice and AI actions are not connected yet.
