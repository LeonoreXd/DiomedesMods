# v5.3 UI update

- Replace the Control bottom tab with Model Testing.
- Replace the Memory bottom tab with a full-screen Settings page; Hybrid Memory remains part of the AI core and is documented in Settings.
- Add a compact Model Testing chat for Provider A, Provider B, and the local endpoint.
- Show whether each provider's model/API key configuration is present without exposing secret values.
- Add model discovery for Provider B in both Model Testing and Settings, matching Provider A's existing model-list workflow.
- Move Accessibility, microphone, notification, and battery-related shortcuts into the top-right quick permissions panel with status toggles.
- Keep the comprehensive settings page for provider credentials, base URLs, voice, skills, GitHub token/repository/branch, and personality settings.
- Preserve the existing chat, voice, skill manager, provider routing, and encrypted settings storage.

## Notes

- GitHub token field accepts a GitHub OAuth access token or fine-grained personal access token. This update does not add a browser-based OAuth authorization-code flow; it keeps the existing secure token-based GitHub integration.
- Android permission switches open the relevant system settings/permission prompt; Android does not allow the app to silently grant or revoke these permissions.
- Build and device testing are still required before production use.

# v5.3

- Add Provider B configuration with independent base URL, API key, and model ID.
- Add optional Provider B answer review; reviewer cannot call device or file tools.
- Add optional local OpenAI-compatible planner endpoint (for example llama.cpp llama-server in Termux).
- Add Skill Manager ZIP import, installed skill listing, and removal.
- Skill ZIP requires manifest.json and SKILL.md; rejects path traversal, oversized entries, and executable/script payloads.
- Installed SKILL.md instructions can be added to the assistant context when enabled.
- Provider A / existing ThirtyStore gateway remains the primary model and default behavior remains unchanged.

## Skill ZIP format

```text
my-skill.zip
├── manifest.json
└── SKILL.md
```

Example manifest:

```json
{
  "id": "my-skill",
  "name": "My Skill",
  "version": "1.0.0",
  "description": "Short description"
}
```

Scripts and executable extensions are intentionally not run in v5.3. A sandboxed tool runtime and explicit tool API contract are required before executable skills can be enabled.

## Notes

- Provider B review and local planning are opt-in to avoid unexpected API usage.
- Local planner requires a running OpenAI-compatible server reachable from the Android device.
- Build and device testing are still required before production use.
