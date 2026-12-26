# Diomedes Mods 0.3.0

Android-native personal assistant by LeonoreMods.

## Included
- Existing Compose UI and ThirtyStore chat/tool foundation preserved.
- Foreground microphone service prototype with persistent notification and Stop action.
- Wake phrase + direct command parsing: "Hey Diomedes, buka TikTok".
- 25-second follow-up conversation window after wake phrase.
- Settings for STT provider/model: Android, ElevenLabs, Deepgram.
- Settings for ElevenLabs TTS model; suggested default `eleven_v4_turbo`.
- Optional realtime voice provider/model settings for future integration.
- API keys stored using Android Keystore encryption; no keys in source or CI.

## Voice limitations
Standby currently uses Android `SpeechRecognizer` and requests offline recognition where available. Android may use an installed network recognizer if on-device recognition is unavailable. This is not a dedicated low-power keyword spotter such as Picovoice Porcupine or an embedded wake-word model. Always-on recognition may consume battery and OEM power management may stop it. Start the service while the app is visible and grant microphone/notification permissions.

STT provider settings and OpenAI/ElevenLabs realtime settings are configuration placeholders; their streaming adapters are not wired yet. Current standby transcription uses Android SpeechRecognizer. ElevenLabs HTTP TTS remains wired for spoken AI replies.

## Build
Open in Android Studio or run `./gradlew assembleDebug` with JDK 17 and Android SDK 36. GitHub Actions builds a debug APK artifact.

## Setup v0.4.0
1. Settings: isi API key ThirtyStore.
2. Download model wake word (Apache-2.0, sekitar 40 MB).
3. STT/TTS: pilih `openrouter` dan isi key, atau pakai `android`.
4. Aktifkan Accessibility Service untuk kontrol aplikasi lain.
5. Tekan ENABLE HEY DIOMEDES.

Ketersediaan dan kuota model `:free` di OpenRouter bisa berubah.
