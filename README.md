# Command Atlas

Command Atlas is a JavaFX desktop command manager for Windows, Linux and macOS. Save commands, organize them by category, run them with parameters and review their output.

## Getting started

Install JDK 25, Maven 3.9 or newer and Git. JavaFX, JNA, Jackson and JUnit are downloaded by Maven.

```sh
java -version
mvn -version
git --version
mvn clean verify
mvn javafx:run
```

Open the project folder in VS Code to use the Java extensions and the **Debug Command Atlas** launch configuration. The package name and the `.uicmd` data directory remain unchanged for compatibility.

## Using the application

Choose **Explore command library** for the built-in offline reference. Type any part of a command name or description to filter immediately, and use the operating system selector to narrow results. Select an entry to see its example and notes, or copy the example. Browsing never runs commands.

The library includes 277 reference entries covering common operating system tools, shell commands and optional development tools. It also scans the local command path for additional installed executables without running them. Locally discovered entries are marked **Installed locally** and have no description until one is added to the reference file. Availability varies by OS version and installed software. The library cannot enumerate every possible program or command option. Consult the tool's own help for complete syntax.

Reference sources include [Microsoft Windows commands](https://learn.microsoft.com/en-us/windows-server/administration/windows-commands/windows-commands), [GNU Coreutils](https://www.gnu.org/software/coreutils/manual/html_node/), and [Apple's guide to manual pages](https://developer.apple.com/documentation/technotes/tn3215-reading-man-pages).

- Add or edit commands with an executable and separate arguments. Use double quotes for arguments containing spaces.
- Search the list, filter by category or favorites, and use the Commands menu or right-click a command to duplicate, reorder or favorite it. Clear filters before reordering.
- Set a working directory, environment variables and a timeout in the command editor. A timeout of zero means no timeout.
- Use placeholders such as `{host}` in arguments, working directories or environment values. Values are requested before each run.
- Enable confirmation in the editor for commands that need it. The app also prompts for a small set of recognizable risky commands and for shell execution. Detection is heuristic, so review commands before running them.
- Open the Run menu for shell execution and output encoding. Output windows support search, copy and saving. **File → Run history** lets you review recent runs.
- Use **File → Import commands** and **Export commands** to transfer versioned JSON. Both show a preview. Exact duplicate entries are skipped on import.
- The View menu controls light mode and optional system tray access. The main window remains available when the desktop has no tray support.

Shortcuts use Ctrl on Windows/Linux and Command on macOS. Search is Shortcut+F, add is Shortcut+N, edit is Shortcut+E, duplicate is Shortcut+D, run is Shortcut+R and history is Shortcut+Shift+H. Shortcut+Shift+Up/Down reorders commands. Enter or double-click runs a selected command. Delete removes it after confirmation.

### Shells and portability

Direct execution passes arguments to the executable without shell expansion. Pipes, redirects and variables require explicit shell execution.

| OS | Shell mode |
| --- | --- |
| Windows | `cmd.exe /d /s /c` interprets cmd syntax, including `&`, `|`, `>` and `%NAME%`. PowerShell syntax requires explicitly starting PowerShell. |
| Linux | `/bin/sh -c` interprets POSIX shell syntax. Bash-specific syntax requires explicitly starting Bash. |
| macOS | `/bin/sh -c` interprets POSIX shell syntax, regardless of the user's interactive shell. |

Review the shell command before confirming it. Shell quoting rules differ across systems. The app flags known `ping` count differences and never silently rewrites saved commands.

Finder launches may have a limited PATH. On macOS the app adds common Homebrew and system directories. For additional locations, set the JVM property `uicmd.extraPath` to a colon-separated list. Output decoding defaults to the Windows OEM code page or UTF-8 on Linux/macOS. Use **Run → Output encoding** for programs that use another charset.

Stop and Close terminate the managed process session or Windows job. A process that deliberately detaches from a Unix session can escape process-group cleanup. OS permissions can also limit termination.

### Saved data

Data lives under `~/.uicmd` on all three systems.

- `commands.txt` is the original legacy file. Migration leaves it untouched.
- `commands.json` is the current versioned store. A previous JSON version is retained as `commands.json.bak` on save.
- `history.json` keeps up to 50 runs and up to 100,000 characters per run. The live output view is also bounded.

Commands, environment values and output can contain secrets. These files and exports are local, unencrypted files. Review them before sharing. If loading fails, editing is disabled to protect the existing store. Back up the files before attempting manual recovery.

## Native packages

Build each installer on its target OS with JDK 25 and Maven. The scripts run tests and a bundled-runtime self-test before producing installers in `target/installers`.

### Windows

Install WiX Toolset 3 with `candle.exe` and `light.exe` on PATH. The script also detects the local portable WiX directory used during development. Then run PowerShell from the project root.

```powershell
./packaging/package.ps1
```

Use `./packaging/package.ps1 -ImageOnly` to build the application image without WiX. The MSI is per-user.
Windows 10 or newer is required for the system Universal CRT. The packaging script removes the redundant bundled `ucrtbase.dll` to avoid a Windows Installer copy failure.

### macOS

Install the Xcode command-line tools if needed, then run

```sh
xcode-select --install
bash packaging/package.sh dmg
```

The DMG contains a drag-to-install application. Builds are unsigned and unnotarized. Distribution outside a trusted environment may require an Apple Developer identity and notarization.

### Linux

For Debian/Ubuntu, install `fakeroot` and `dpkg-dev`. For RPM distributions, install `rpm-build` and `rpm`. Build each format on its matching distribution.

```sh
bash packaging/package.sh deb
bash packaging/package.sh rpm
```

Each invocation cleans `target` first. Copy the first installer elsewhere before building the second, or build both together on a system with both toolchains using `bash packaging/package.sh deb rpm`.

## CI and verification

The GitHub Actions workflow builds and tests Windows, macOS on Apple Silicon and Intel, Ubuntu DEB and Fedora RPM. It installs and removes MSI/DEB/RPM packages on disposable runners and mounts and copies the macOS app from its DMG. Successful jobs upload native installers as workflow artifacts.

The package self-test checks the bundled runtime, process guardian, JSON round trip and stylesheet. It does not replace a desktop check. On each target OS, also verify the following by hand.

- [ ] Launch from the desktop or Finder and run a harmless command.
- [ ] Stop a command with descendants and close its output window.
- [ ] Check Unicode output, paths with spaces and shell pipes.
- [ ] Confirm saved commands survive restart and legacy migration.
- [ ] Check search, favorites, ordering, placeholders and timeouts.
- [ ] Verify the tray fallback on Linux without a supported tray.
- [ ] Install and uninstall the package without removing user data.

Native installers are currently unsigned. GitHub Actions runs require a repository with Actions enabled. The workflow does not publish releases or sign packages automatically.

See [release verification](docs/verification.md) for the checks actually completed and the remaining platform checks.
