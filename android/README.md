# OneVoice Android

Native Android app (Kotlin + Jetpack Compose) — voice-first vision assistant for blind users.

**Phase 1 (now):** vision + voice + optional OpenRouter AI  
**Later:** WhatsApp → shopping → UPI

## Why Android first

- Best path for later WhatsApp / UPI automation (Accessibility Service)
- Lowest memory & lag vs React Native / Flutter for camera + ML
- TalkBack-compatible Compose UI

iPhone can come later for vision/voice; controlling WhatsApp/UPI on iOS is heavily restricted.

## Stack

| Layer | Tech |
|---|---|
| UI | Kotlin, Jetpack Compose |
| Camera | CameraX (~2 fps analysis, 480px frames) |
| Primary vision | **OpenRouter Vision** (describe, OCR, find, obstacles, people) |
| Fallback vision | ML Kit Object Detection + Text Recognition (offline / no key) |
| Voice in | Android SpeechRecognizer |
| Voice out | Android TextToSpeech + haptics |

## Prebuilt debug APK

Download from GitHub Releases (file is ~104MB, too large for git):

**https://github.com/2505-Labs/OneVoice/releases/tag/v1.0.0-debug**

```bash
adb install -r onevoice-debug.apk
```

Local rebuild output (gitignored): `android/dist/onevoice-debug.apk`

## Open in Android Studio

1. Install [Android Studio](https://developer.android.com/studio) (includes JDK + SDK)
2. **File → Open** → select the `android/` folder
3. Let Gradle sync
4. Copy `local.properties.example` → `local.properties`
5. Add your OpenRouter key (recommended — primary vision path):

```properties
OPENROUTER_API_KEY=sk-or-v1-...
OPENROUTER_MODEL=openai/gpt-4o-mini
```

6. Run on a phone or emulator (Camera + Mic permissions)

The app **still starts without a key** (shows “key not set” and uses ML Kit fallback). For the intended experience, set OpenRouter Vision.

## Guide setup → blind-first use

**First launch** shows a *Guide setup* screen for a sighted helper (family, carer, trainer):

1. Allow microphone (required) and camera.
2. Pick a listening mode:
   - **Tap to talk**: tap anywhere on the screen, speak one command; tap again to cancel listening or stop OneVoice talking.
   - **Always listening**: the mic re-opens automatically after every answer while the app is open; tap the screen to pause / resume, or say “pause listening”. Keeps the screen on.
3. Set the speaking speed (with a test button), auto-start camera, and keep-screen-on.
4. **Finish setup and hand over.** Settings are saved; later launches go straight to the assistant.

**After setup** the whole screen is one large button with big status text (Tap to talk / Listening / Thinking / Speaking / Paused). Everything is spoken aloud with vibration feedback. To return to guide settings, **hold the screen for 3 seconds** (TalkBack: double-tap and hold), then press Back to leave without saving.

With TalkBack on, a single tap only reads the screen; **double-tap** performs the tap action.

## Demo journey

1. Finish guide setup (Tap to talk or Always listening)
2. “Describe what's around me”  
3. “Read this sign”  
4. “Find my bottle”  
5. “Take me to reception”  
6. “Camera off” / “Camera on” / “Pause listening”  
7. “Stop” / “Repeat” / “Slower”

## Safety

Assistive aid only. Never claims a path is clear. Not a replacement for cane, guide dog, or O&M training.

## Hackathon note

Root repo still has a Dockerized web landing for Scaler submission rules (`docker compose up` → port 3000). The **product** is this Android app.
