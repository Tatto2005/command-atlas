# Command Atlas 1.2.2 verification

**Decision: hold Microsoft Store submission.** The Windows build is suitable for local evaluation. Signing and publisher review remain open.

## Local Windows 11 x64 results

The Phase 9 Windows 1.2.2 test installer is `Command Atlas-1.2.2.msi`. Its SHA-256 is `61CF8520204CAA0D821DAB0EF3C48AF60F1E4BCA844CE15F622544EC03CF3306`. Rebuilding can change this digest. Retain the checksum generated alongside each build.

| Check | Result |
| --- | --- |
| Maven clean verify, JDK 25 | 59 passed, 0 failures, 0 errors, 2 native-only skips |
| JavaFX desktop tests included above | 19 passed |
| MSI creation and application image self-test | Passed |
| Administrative extraction of the actual MSI | All 251 expected files matched the application image by SHA-256. Build-only .jpackage.xml is excluded. The extracted launcher passed its self-test. |
| MSI shortcut records | The installer database contains the expected desktop shortcut and Command Atlas Start menu entry. |
| Separate per-user test installation | 1.2.1 installed silently and passed its launcher self-test |
| Upgrade in the separate test installation | 1.2.2 installed silently and passed its self-test. The old registration and JAR were gone. |
| Removal of the separate test installation | Uninstall succeeded. The test registration and folder were gone. |
| Signature audit | Release blocked. 12 unsigned files out of 140 checked. |
| Antivirus scan | Not run. The Windows Defender service was stopped. |
| Screen reader and native high-DPI review | Not performed |

The isolated upgrade test used a unique product name, install folder and upgrade family for 1.2.1 and 1.2.2. Both launchers passed their self-tests. The production MSI was extracted and checked separately. Its installation, upgrade, shortcuts and uninstall still need testing on a clean Windows runner.

## UI and storage coverage

The suite exercises temporary stores, migration, backup recovery, failed writes, filters, ordering, large text, appearance, template inputs, history privacy, shortcut conflicts, workflow failure and cancellation, Unicode input, shell and direct modes, and independent process trees. It checks that closing the dashboard ends a disposable process tree when tray mode is disabled. The 1.2.2 suite checks large text in the compact header, output and history windows, keyboard navigation in the reference and history windows, and separate results and elapsed times for silent runs. JavaFX tests read back search terms, program input, live and recorded output, and library filter selections through the accessibility API. Editing the invalid field clears the stale error. Tests also cover non-affirmative confirmation defaults, invalid-input focus, search shortcuts and Escape in secondary windows.

Earlier smoke checks used temporary data for the workflow builder, keyboard settings, library filtering, damaged-file recovery and history deletion. No user-saved commands were run. Earlier 1.1.0 Windows checks covered pointer-based drag and drop. A 1.1.0 smoke benchmark with 10,000 synthetic entries across 30 collections measured 10.9 ms median and 19.1 ms at the 95th percentile for a query change plus forced CSS and layout across 50 measured changes. It excluded screen painting.

## Keyboard and screen reader checks

Use a disposable account and temporary test data. Use Narrator on Windows, VoiceOver on macOS or Orca on Linux. Record the OS, reader, display scale and any clipped or missing text. JavaFX attribute tests alone cannot confirm what a reader announces.

1. Choose the largest text size and narrow the dashboard. Use Tab and Shift+Tab to move between controls. Check that focus stays visible.
2. With the default shortcuts, press Ctrl+F (Command+F on macOS). Type a word with accented letters. Read back the field and confirm that the current query is available.
3. Open the command library. Change the operating system and category with the keyboard. Check that each filter reports its name and new selection. Return to search and press Escape to close the library.
4. Open Add command and choose Save with the executable blank. Focus should return to the executable field. Type a value, check that the old error clears, then cancel without saving.
5. With synthetic run history, review multiline output. Search for a word, choose Find next and read the selected text. Check that the reader can access the output beyond the field description.

## CI and other platforms

[GitHub Actions run 51959588102](https://github.com/Tatto2005/command-atlas/actions/runs/51959588102) passed all five jobs for commit `7faa2c6`. Each job ran 19 JavaFX desktop tests, included in the totals below.

| CI environment | Passed | Skipped | Package checks |
| --- | ---: | ---: | --- |
| [macOS Apple Silicon](https://github.com/Tatto2005/command-atlas/actions/runs/51959588102/job/161500732891) | 61 | 0 | DMG mounted, app copied, JARs verified and launcher self-test passed |
| [macOS Intel](https://github.com/Tatto2005/command-atlas/actions/runs/51959588102/job/160649565397) | 61 | 0 | DMG mounted, app copied, JARs verified and launcher self-test passed |
| Windows Server 2025 x64 | 59 | 2 | MSI extraction, installation, shortcut checks, self-test and removal |
| Ubuntu x64 | 60 | 1 | DEB installation, JAR checks, self-test and removal |
| Fedora x64 | 60 | 1 | RPM installation, JAR checks, self-test and removal |

The initial Apple Silicon job expired while waiting for a hosted runner. Its retry used the same commit and test suite. Both Macs ran the Finder PATH and Unix executable permission tests. Windows skipped both. Linux skipped only Finder PATH.

The local Windows results above refer to an earlier MSI. Manual Finder launch, live Linux tray fallback, screen reader checks and high-DPI review remain open.

## Phase 8 packaging checks

On Windows, Git Bash passed the shell syntax checks and the synthetic tests in `packaging/test-check-package.sh`. The tests accepted matching files and rejected modified and duplicate installers, changed or extra JARs and a changed inventory. The workflow YAML parsed locally. Native package managers and the macOS hash utility still need native runs.

The workflow saves JUnit XML even on failed builds. Each DMG, DEB and RPM job records a SHA-256 checksum, checks it before mounting or installing, then compares the packaged JAR inventory and JAR contents with the staged build. Linux jobs check removal of the package, launcher and inventory. Windows CI checks installed shortcut targets and removal of shortcuts and product registration. These checks compare build outputs and do not establish publisher identity.

## Repeating the checks

1. Run `mvn clean verify` with a desktop display. JavaFX tests skip headless environments. Use a virtual display on Linux.
2. On Windows run `./packaging/package.ps1` and then `./packaging/verify-msi-content.ps1`. Store evidence outside target before cleaning.
3. To exercise an upgrade, retain the previous trusted `target/package-input` outside target before the new build. After packaging, run `./packaging/verify-upgrade.ps1 -BaselineInput <path-to-previous-input>`. The script installs and removes only its uniquely named test products. Use `-BuildOnly` to skip installation.
4. Use `./packaging/verify-windows.ps1` only on a clean disposable Windows CI runner. Test the final signed package and the actual previous version there, including start menu and desktop shortcuts, preservation of synthetic data, standard-user launch, and uninstall.
5. On native macOS and Linux runners run the workflow jobs and review artifacts. Exercise Finder launch, PATH lookup, tray fallback, cancellation during startup and keyboard navigation. Check screen readers and display scaling on the supported desktops.
