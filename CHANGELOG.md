# Diomedes 5.5

## GitHub Autonomous Agent

- Added GitHub repository file read, create, and update tools to the multi-model function-calling workflow.
- Added branch creation from the configured base branch.
- Added explicit confirmation before file writes/commits and branch creation.
- Added safe repository path validation and a 500 KB limit for direct text-file writes.
- Reuses the configured GitHub token, repository, and branch from Settings.
- Existing manual ZIP/file Push to GitHub remains available.
- No GitHub OAuth browser flow is added; current authentication continues to use a GitHub fine-grained PAT or OAuth access token supplied in Settings.
