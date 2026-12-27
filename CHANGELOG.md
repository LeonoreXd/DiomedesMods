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
