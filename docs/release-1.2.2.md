# Command Atlas 1.2.2

These unsigned test builds cover Windows, macOS and Linux. The application still uses the existing `.uicmd` data folder. Back up that folder before trying a test build with existing data.

## Changes since 1.2.1

- Search fields, program input and output expose their current text through the JavaFX accessibility API. Collection, library and workflow selectors report the selected value alongside the control name.
- Editing an invalid field clears the outdated error in the command editor.
- Runs shorter than one second now describe the elapsed time in milliseconds to accessibility tools.

## Verification

On Windows 11 x64, 59 tests passed, including 19 JavaFX desktop tests. The two skipped tests require Unix executable permissions or the macOS Finder environment. The extracted launcher passed its self-test and all 251 expected payload files matched. An isolated test product upgraded from 1.2.1 to 1.2.2 and uninstalled successfully.

On GitHub Actions, Apple Silicon and Intel Macs each passed all 61 tests and verified the app copied from the DMG. The Windows MSI, Ubuntu DEB and Fedora RPM jobs also passed. The [verification report](verification.md) identifies the local MSI by checksum. Rebuilt installers have their own checksums. Check the matching file supplied with each build.

## Checking a GitHub Actions run

Open **Actions → Build and verify Command Atlas** and select the run for the commit under review. Check each job's summary and download its JUnit results. A complete run has five native jobs.

| Runner | Expected installer | Allowed test skips |
| --- | --- | --- |
| Windows x64 | MSI | Unix permissions and Finder PATH |
| macOS Apple Silicon | DMG | None |
| macOS Intel | DMG | None |
| Ubuntu | DEB | Finder PATH |
| Fedora container | RPM | Finder PATH |

Keep each installer with its checksum and dependency notices. Windows also includes the signature audit and extraction report. The workflow has read-only repository permissions and does not publish a release.

## Before distribution

Check the [native CI results](https://github.com/Tatto2005/command-atlas/actions/workflows/build.yml) for the candidate commit. The local MSI described above predates the fix for a closed output stream during cancellation. Check the production upgrade and shortcuts on a clean Windows system, test Finder launch and Linux tray fallback, and complete the [keyboard and screen reader review](verification.md#keyboard-and-screen-reader-checks). Review the [dependency inventory](dependencies.md), [privacy draft](privacy.md) and [signing checklist](microsoft-store.md). Signing, antivirus scanning and publisher approval remain open.
