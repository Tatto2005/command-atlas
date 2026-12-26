# Command Atlas project guidance

## Conversion context

Command Atlas is the cross-platform JavaFX conversion of the original UiCmd command manager. Keep the `uicmd` Java packages and `~/.uicmd` data location for compatibility. The application serves beginners as well as experienced command-line users.

The saved-command manager and command reference library are separate. The reference is bundled in `src/main/resources/uicmd/catalog/commands.txt`. Its entries include a name, OS support, category, plain-language description, example and optional note. Maintain accurate OS labels and explain shell built-ins, optional tools and potentially destructive operations. Consult official documentation when adding unfamiliar commands.

The library supports immediate, case-insensitive substring search and OS filtering. Additional local executables are discovered from the command path without running them. Mark unknown descriptions honestly. Never imply that every possible command is included, and never execute examples when browsing or copying them.

Keep guidance friendly. Explain what a command does and where to run it. When a command produces no output, distinguish a successful exit from a failure and explain that some programs do not print terminal output. Never run a user's saved commands for diagnosis.

## Scope

Support Windows, Linux and macOS for every change. Keep OS-specific shell execution, process control, encoding, executable lookup and file locations in one platform package. Test each platform's behavior.

## Data and execution

Preserve existing `~/.uicmd/commands.txt` commands. Test migration and write failures using temporary directories. Keep a backup and show errors to the user. Never run a user's saved commands as tests.

Use direct execution for ordinary commands and explicit shell mode for pipes and redirects. Flag nonportable commands without silently rewriting them. Stop and Close must clean up descendants, including processes started during cancellation. Test macOS Finder PATH and Linux tray fallback.

## Verification and delivery

Use Maven and JUnit for automated checks. Build native installers on their target OS, including both Linux formats. Report actual local and CI results separately and identify untested systems.

Work in phases with bug fixes first, restructuring second, and selected features afterward. Report test results and ask before starting the next implementation phase. Unanswered feature choices remain unapproved.
