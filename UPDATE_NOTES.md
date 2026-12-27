# Diomedes v5.7.3 - Voice Pipeline Fix

This incremental patch fixes microphone ownership handoff in VoiceStandbyService. Previously, the Android SpeechRecognizer could start while the standby AudioRecord was still recording, causing Talk and wake-word-triggered capture to fail. The service now requests the external recognizer only after the audio loop stops AudioRecord.

Version: 5.7.3 (versionCode 16).

After installing, grant microphone permission, install the Vosk wake model in Settings, enable standby, say “Hey Diomedes”, wait for the listening indicator, then speak a short command. Also test manual Talk while standby is enabled.
