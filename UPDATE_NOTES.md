# Diomedes v5.7.2 Compile Fix

Fixes the unresolved references reported by GitHub Actions:
- Adds WebAccess.kt required by Assistant.kt.
- Updates DiomedesAccessibilityService.kt with the swipe(direction) API expected by Assistant.kt.

This patch does not change Gradle configuration or app version.
