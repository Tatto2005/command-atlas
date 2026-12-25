# UiCmd project guidance

## Scope

Support Windows, Linux and macOS for every change. Keep OS-specific shell execution, process control, encoding, executable lookup and file locations in one platform package. Test each platform's behavior.

## Data and execution

Preserve existing `~/.uicmd/commands.txt` commands. Test migration and write failures using temporary directories. Keep a backup and show errors to the user. Never run a user's saved commands as tests.

Use direct execution for ordinary commands and explicit shell mode for pipes and redirects. Flag nonportable commands without silently rewriting them. Stop and Close must clean up descendants, including processes started during cancellation. Test macOS Finder PATH and Linux tray fallback.

## Verification and delivery

Use Maven and JUnit for automated checks. Build native installers on their target OS, including both Linux formats. Report actual local and CI results separately and identify untested systems.

Work in phases with bug fixes first, restructuring second, and selected features afterward. Report test results and ask before starting the next implementation phase. Unanswered feature choices remain unapproved.
