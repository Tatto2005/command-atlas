# Release verification

## Local Windows verification

On 2026-12-26, Windows 11 x64 completed the following checks.

- Maven clean verify passed all 19 tests.
- The bundled application image passed its self-test.
- The rebuilt MSI installed successfully, and the installed launcher passed its self-test.
- The MSI uninstalled successfully and its installation directory was removed.
- The existing legacy commands file was unchanged during installation verification.

The initial MSI failed with Windows Installer error 1310 while copying the bundled Universal CRT. The Windows packaging script now uses the Windows system copy. The successful results above apply to the rebuilt MSI.

## Platform checklist

| Check | Windows | macOS | Linux DEB | Linux RPM |
| --- | --- | --- | --- | --- |
| Maven tests | Passed locally | Not run | Not run | Not run |
| Native package build | Passed locally | Not run | Not run | Not run |
| Install and bundled self-test | Passed locally | Not run | Not run | Not run |
| Uninstall or remove copied app | Passed locally | Not run | Not run | Not run |
| Interactive desktop checks | Not run | Not run | Not run | Not run |

The workflow defines native checks for each platform, including Intel and Apple Silicon macOS. A workflow run is still needed to verify those jobs. Installer self-tests do not cover interactive desktop behavior.

## Desktop checks

On each OS, launch from the desktop, run a harmless command with spaces and Unicode, check explicit shell pipes, and stop a process with descendants. Verify search, favorites, ordering, placeholders, timeouts, and command persistence. On macOS check Finder launch and executable lookup. On Linux check the tray fallback when no tray is available. Use temporary data for migration and failure tests.
