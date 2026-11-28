# OneVoice

Voice-first mobile assistant for blind users (Scaler × Wispr Flow hackathon — Everyday access).

## Product focus: Android app

The real product lives in [`android/`](android/):

- Vision via **OpenRouter Vision** (CameraX frames → multimodal model)
- Voice (SpeechRecognizer + TTS)
- ML Kit only as offline / no-key fallback
- Later: WhatsApp → shopping → UPI

Open `android/` in **Android Studio** and run on a phone. See [android/README.md](android/README.md).

**Download APK:** [v1.0.0-debug release](https://github.com/2505-Labs/OneVoice/releases/tag/v1.0.0-debug)

### OpenRouter Vision (primary)

In `android/local.properties`:

```properties
OPENROUTER_API_KEY=sk-or-v1-...
OPENROUTER_MODEL=openai/gpt-4o-mini
```

No key → app still launches, says key not set, falls back to ML Kit. Never crashes.

## Hackathon web stub (Docker)

Judges need `docker compose up` on port 3000. Root folder still has a Next.js landing that starts without secrets:

```bash
docker compose up --build
# http://localhost:3000
```

Or locally: `npm install && npm run dev`

## Build order

1. Vision navigation (current)
2. WhatsApp messaging by voice
3. Shopping
4. UPI payments (QR + fingerprint confirm)

## Safety

Assistive aid only — not a cane/guide-dog replacement. Never promises a clear path.
