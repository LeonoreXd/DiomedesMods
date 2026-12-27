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


## v5.4 Core Selection Update

- Removed the hard dependency on Provider A as the primary chat endpoint.
- Added Core AI selection: Auto, Provider A, Provider B, or Local Model.
- Auto selects an endpoint only when exactly one configured endpoint is ready; if multiple endpoints are ready, Diomedes asks the user to select the Core explicitly instead of silently preferring A or B.
- Added optional API key support for OpenAI-compatible local model endpoints.
- Local model testing and local planner requests now use the optional local API key when supplied.
- Provider B review and local planning remain optional collaboration features, independent from the selected Core.
