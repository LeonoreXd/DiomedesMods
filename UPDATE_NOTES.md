# Diomedes v5.5 update

Apply this patch from the repository root.

New AI GitHub tools:
- github_read: inspect repository files and folders.
- github_write: create or update a text file and create a Git commit.
- github_create_branch: create a branch from the configured branch.

Write and branch actions require an explicit user confirmation in chat. Configure a fine-grained GitHub token with Contents read/write permission for the selected repository. Keep the token private.

This patch does not add OAuth browser sign-in, pull-request creation, GitHub Actions log retrieval, or full local git command execution. Those are future extensions. Build and device testing are required.
