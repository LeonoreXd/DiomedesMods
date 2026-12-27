# Diomedes v5.4 Core Selection Update

This patch keeps the release at v5.4 and increments Android versionCode to 12.

Core AI options:
- Auto: automatically uses the only configured and ready endpoint. If multiple endpoints are ready, asks the user to select one; it does not silently default to Provider A.
- Provider A: uses Provider A Base URL, API Key, and Model ID.
- Provider B: uses Provider B Base URL, API Key, and Model ID.
- Local: uses Local Base URL and Model ID; API Key is optional for local servers that require authentication.

Provider B review and Local planner are optional collaborators. They do not determine the Core unless selected as Core AI.

Apply from the repository root. Build and device test are still required.
