---
name: uicmd-platform-check
description: Review UiCmd changes for Windows, Linux and macOS process cleanup, command portability, encoding, storage safety and native packaging. Use when changing or testing this project across operating systems.
---

# UiCmd platform checks

Read the repository's AGENTS.md for current scope and approval boundaries.

1. Trace execution through the platform abstraction. Check direct argument execution and explicit shell mode separately.
2. Exercise Stop and Close with a process that starts descendants, including cancellation during startup. Check for surviving processes on the host OS.
3. Check paths with spaces, Unicode output, Finder launch PATH handling, and the `ping` flag differences. Preserve original saved commands and flag portability issues.
4. Test failed loads and writes against temporary directories. Verify backups and migration without modifying the user's real command store.
5. Run available tests on the host and inspect CI results for other operating systems. Report each OS as tested or untested, including installer formats and tray fallback.

Use native CI jobs for installer builds. Treat a successful build separately from an installation test.
