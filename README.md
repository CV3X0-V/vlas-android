# VLAS — Virtual Logic Assistant System

<p align="center"><img src="assets/vlas-banner.svg" alt="VLAS futuristic blue assistant banner" width="100%" /></p>
<p align="center"><strong>A futuristic Android AI assistant built with Kotlin, Jetpack Compose, and a secure Groq backend.</strong></p>

## Implemented

- [x] Android Gradle project (Kotlin + Jetpack Compose)
- [x] Dark blue VLAS dashboard with animated core
- [x] Chat screen with message bubbles, loading state, and error handling
- [x] HTTPS backend client (OkHttp)
- [x] Node.js backend that proxies requests to Groq
- [x] API key kept server-side in environment variables
- [x] Speech-to-text input with runtime microphone permission
- [x] Dedicated Voice Command Center with explicit tap-to-listen controls, transcript preview, backend submission, and spoken replies
- [x] Text-to-speech playback for assistant replies
- [x] Voice response lifecycle feedback for listening, transcript readiness, backend processing, speaking, completion, and playback errors
- [x] Stop-speaking control for active voice playback
- [x] Smart Command Router for explicit local commands from chat and voice (settings, Wi-Fi, Bluetooth, battery, camera, calendar, and clock); unsupported requests continue to the AI backend
- [x] User-configurable backend URL / settings screen (saved on device; HTTPS-only validation)
- [x] Backend connection test using the `/health` endpoint with a clear status result
- [x] Connection diagnostics panel with live network state and persisted last successful health-check time
- [x] Local system activity log for backend checks and chat success/failure events (last 100 entries)
- [x] Notification center with unread badge, network/backend/chat alerts, read-all and clear-all controls
- [x] Notification center with unread count, important backend/network/chat alerts, read-all and clear-all controls
- [x] Persistent on-device chat history (last 100 messages)
- [x] Clear conversation control
- [x] Configurable assistant personality (Balanced, Concise, Detailed, Study mode)
- [x] Server-side personality prompts with a safe Balanced fallback
- [x] Conversation-aware prompts that use supplied recent chat history
- [x] Context budget that retains the newest messages when history is too long
- [x] Clarification guidance for missing context and age-appropriate response guidance
- [x] Command Center dashboard with device model and Android API information
- [x] Battery percentage and validated network connectivity status
- [x] Quick links to Android Wi-Fi, Bluetooth, battery, and general settings
- [x] App launcher shortcuts for camera, calendar, and clock (when available)
- [x] Customizable dashboard widgets with locally saved visibility preferences
- [x] Chat quick-prompt suggestions for explanations, planning, brainstorming, and summaries
- [x] One-tap copy action for assistant responses
- [x] Share conversation transcript through the Android share sheet
- [x] Timestamp chat messages with calendar dates and times
- [x] Include a titled, export-dated transcript with full message dates when sharing
- [x] Retry action for failed assistant requests without retyping the message
- [x] Live chat connectivity indicator with offline guidance and retry-after-reconnect messaging
- [x] Automatic chat scroll to the newest message
- [x] Confirmation dialog before clearing saved conversation history
- [ ] Physical-device testing and release packaging

## Architecture

```text
Android app --HTTPS--> VLAS backend --HTTPS--> Groq API
                            |
                      GROQ_API_KEY
                      server secret
```

The Android app never receives or stores the Groq API key.

## Run the backend

Requirements: Node.js 20 or newer.

1. Open the `backend` directory.
2. Install dependencies with `npm install`.
3. Copy `.env.example` to `.env` and set your own `GROQ_API_KEY`.
4. Start the server with `npm start`.
5. Check `GET /health`; the service should return `{"status":"ok","service":"vlas-backend"}`.

### Deploy with Render (Blueprint)

This repository includes `render.yaml`, so Render can configure the backend automatically:

1. Open [Render](https://render.com/) and sign in with GitHub.
2. In the Render dashboard, choose **New + → Blueprint**.
3. Select the `CV3X0-V/vlas-android` repository and deploy the Blueprint.
4. When Render asks for `GROQ_API_KEY`, enter the Groq key in Render's environment-variable prompt. This value is a secret; do not put it in GitHub, the Android app, or chat.
5. Wait for the service to finish deploying. Open its `/health` URL and confirm it returns a JSON status of `ok`.
6. Copy the service's HTTPS address and add `/chat` in VLAS Settings.

The free Render web service can spin down after 15 minutes without traffic, so its first request after inactivity may take a little time to wake up. See the [Render deployment guide](https://render.com/docs/your-first-deploy) and [environment-variable guide](https://render.com/docs/configure-environment-variables).

## Connect Android to the backend

Open VLAS, tap the Settings gear, and enter your deployed backend HTTPS URL ending in `/chat`. The URL is saved on the device and validated before use. Do not enter or store a provider API key in the Android app. For local device testing, the Android emulator can reach the host machine through `10.0.2.2`; a physical phone needs a reachable LAN address and a development-only cleartext configuration or, preferably, HTTPS.

## Build Android app

Open the repository in Android Studio, use JDK 17, allow Gradle sync, then run the `app` configuration on an Android 8.0+ device or emulator. This repository currently does not include a Gradle wrapper; Android Studio can import the Gradle project.

## Security notes

- Keep `GROQ_API_KEY` only in backend environment secrets.
- Never commit `.env`, keys, or provider credentials.
- Use HTTPS, authentication, request limits, and rate limiting before public deployment.
- The backend validates message length, caps retained conversation context at 24,000 characters, and avoids returning provider error details to clients.
- Conversation continuity is limited to the recent messages sent by the Android app; it is not cross-device or account-level memory.

## Repository structure

```text
app/       Android Kotlin + Compose app
backend/   Node.js Groq proxy service
assets/    VLAS branding
```

VLAS is under active development. The chat UI, server-side Groq proxy, and on-device backend connection settings are implemented. Backend deployment remains. Voice input and spoken-response controls are implemented, including a dedicated Voice Command Center with explicit tap-to-listen, transcript preview, backend submission, clear response lifecycle states, stop-speaking control, and text-to-speech playback; device-level testing is still required. The Command Center reads battery and network status and opens Android system settings pages; it does not silently toggle radios or change protected system settings. The Smart Command Router handles a small allowlist of explicit on-device open commands from both chat and voice, and sends other requests to the backend; it does not execute arbitrary shell commands or change protected settings. Chat history is stored locally on the device (up to 100 messages), automatically follows the newest message, and requires confirmation before being cleared.
