# DIOMEDES MODS — v0.2.0

**Personal Android AI assistant** · Kotlin · Jetpack Compose · Red / Black / Silver

Native Android app. No Flutter and no WebView.

## v0.2.0

- ThirtyStore/OpenAI-compatible chat endpoint and model picker (`GET /v1/models`).
- Encrypted local storage for both ThirtyStore and ElevenLabs API credentials using Android Keystore AES-GCM.
- Voice engine selector: Android Text-to-Speech or ElevenLabs.
- ElevenLabs API settings inside the app: API key, Voice ID, and model ID. Default model ID: `eleven_multilingual_v2`.
- AI tool calling (if the selected provider/model supports OpenAI-compatible tools) with a strict local allowlist:
  - Open supported app aliases (WhatsApp, YouTube, Chrome, Telegram, Instagram, Spotify, Camera, Settings).
  - Toggle flashlight.
  - Set media volume.
  - Open Android Settings.
  - Read local time.
- Toggle AI device tools and spoken replies in Settings.
- GitHub Actions workflow builds a debug APK and uploads it as an artifact.
- Previous red Compose UI, voice input and manual control panel retained.

## Build with GitHub Actions

1. Create a GitHub repository and upload/push this project to the repository root.
2. Open the **Actions** tab.
3. Select **Build Diomedes Mods APK**.
4. Press **Run workflow**, or push to `main` / `master`.
5. Open the completed workflow run and download artifact `DiomedesMods-debug-<commit>`.
6. Extract the artifact ZIP; install `app-debug.apk` on your Android device.

The workflow uses JDK 17, Android SDK 36 and Gradle 8.13. It does not need your API keys or signing secrets to build the debug APK. Do not add provider API keys to GitHub repository files or workflow variables.

## Configure ThirtyStore

In app → Settings:
- API Key: your personal ThirtyStore key.
- Base URL: `https://api.thirtystore.com/v1`
- Model ID: `thirty/gpt-6-sol` (or fetch the exact model ID from the model list).
- Tap **Muat daftar model** and select the model you have access to.

## Configure ElevenLabs

In app → Settings → Voice Engine → ElevenLabs:
- API Key: paste your ElevenLabs API key.
- Voice ID: paste the ID of the voice you want.
- TTS Model ID: `eleven_multilingual_v2` is the default.
- Enable **Bacakan balasan AI** and save.

ElevenLabs is optional. If its API call fails, the app falls back to Android TTS for that reply. Availability, free quota, and pricing depend on the user's current ElevenLabs account; verify in the ElevenLabs dashboard. The API key is stored encrypted locally, but the app calls ElevenLabs directly from the device.

## AI device actions

Enable **Izinkan AI memanggil tool perangkat** in Settings. The model can choose from the built-in allowlist. The app does not expose arbitrary shell commands, arbitrary code execution, silent message sending, purchases, file deletion, or security-setting changes.

This is not unrestricted remote control of Android. Android deliberately restricts cross-app interaction. Full-screen tap/swipe automation requires a separate, visible, user-enabled Accessibility Service and careful safeguards; it is not included in this version.

## Voice and privacy

- Push-to-talk uses Android SpeechRecognizer after microphone permission is granted.
- Wake phrase prototype only runs while the app is foregrounded.
- ElevenLabs sends the text selected for speech to ElevenLabs. Use Android TTS if you do not want cloud voice synthesis.
- API keys are not embedded in source code or GitHub Actions. They are saved in encrypted app preferences using Android Keystore.
- For personal sideload use only. A public multi-user app should proxy provider requests through a backend you control.

## Requirements

- Android Studio with JDK 17.
- Android SDK Platform 36.
- Android device API 26+.

## Local build

```bash
gradle --version
gradle :app:assembleDebug
```

Or open the project in Android Studio and run Gradle sync. The project includes Gradle wrapper properties; the GitHub Actions workflow installs Gradle 8.13 directly.
