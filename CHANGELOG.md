# Diomedes 5.4

## Autonomous Android Controller

- Added deterministic natural-language routing for clear, low-risk spoken or typed device commands in Indonesian and English.
- Added direct handling for flashlight, media volume, launching installed apps, Android Settings, Back, Home, screen reading, and scrolling.
- Ambiguous requests continue through the existing multi-model tool-calling flow instead of guessing.
- Added volume-step tool support for model-driven actions.
- Preserved the speech-to-speech pipeline, Home/Chat/Models/Settings navigation, Hybrid Memory, and v5.3 provider/skills configuration.
- Accessibility-based UI automation still requires the user to explicitly enable Diomedes Accessibility Service.
- Messages, payments, purchases, deletion, installation, and posting remain subject to confirmation.

## Notes

Source patch only. Complete Android build and device testing through the project workflow.
