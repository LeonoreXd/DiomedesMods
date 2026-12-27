# Diomedes v5.3 UI update

## Changes
- Bottom navigation is now Home, Chat, Models, Settings.
- The old Control tab is removed from navigation and its standalone screen is removed. Device actions remain available to the assistant through voice/chat tools.
- The old Memory tab is replaced by Settings. Hybrid Memory is retained and described in the Memory section inside Settings.
- Models page provides a compact test chat for Provider A, Provider B, and the local OpenAI-compatible endpoint.
- Models page shows whether the selected provider has a configured model and credential without revealing secret key values.
- Provider A and Provider B both support loading `/models`; selected IDs can be applied to settings.
- Top-right gear opens quick device access controls for microphone, Accessibility, notifications, and battery optimization. Toggles open Android's system permission/settings screens because Android does not permit apps to grant or revoke these permissions silently.
- Full Settings retains provider API keys/base URLs/model IDs, local endpoint, voice/STT/TTS, skill ZIP manager, device automation, GitHub token/repository/branch, memory context, and system prompt.

## GitHub note
The existing GitHub integration uses a bearer access token. The token field now explicitly accepts a GitHub OAuth access token or fine-grained PAT. This UI update does not implement a browser-based OAuth sign-in/authorization-code exchange.

## Version
Version name remains 5.3; Android version code increments to 10.
