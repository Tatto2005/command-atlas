# Command Atlas

Command Atlas is a JavaFX desktop command manager for Windows, Linux and macOS. Save commands, organize them by category, run them with parameters and review their output.

**1.2.2 is an unsigned test build.** Read the [release notes](docs/release-1.2.2.md) for changes, platform coverage and the checks still needed before distribution.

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

Choose **Help → Getting started** to reopen the quick tour. The sidebar gives you access to saved commands, favorites, history, the library and collections. At narrower widths the collection selector and favorites checkbox move beside search. Use **Reset** to return to all commands.

To create a collection, add or edit a command and type a new name in **Collection**. Choose an existing name to move the command there. Collections use the existing category field, so old commands and exports stay compatible. Empty collections disappear automatically.

Drag a row to a collection in the sidebar to move it. To change saved order, choose **Reset**, then drop a row above or below another command. You can also use the Commands menu or the keyboard shortcuts below.

**Filter & sort** can sort by name or collection without changing saved order. Combine **Has parameters**, **Confirmation enabled** and **OS-specific** with search and favorites. These check for named placeholders, the saved confirmation setting and recognized portability warnings respectively. Portability detection currently covers ping count flags. A command without a warning may still require a particular OS or shell.

Each run opens a separate tab in **Command output**. An activity indicator and elapsed time show which tasks are running. Use **Stop** to end one run and keep its output visible. **Close** removes that tab and stops its run. Closing the output window ends all its active runs.

### Input, templates and workflows

[Workflow preview](docs/previews/workflow.png) · [Template preview](docs/previews/inputs.png) · [Shortcut editor](docs/previews/shortcuts.png)

Ordinary runs close standard input immediately. Choose **Run → Run with input** for programs that read lines from standard input. Press Enter or **Send** for each line. **End input** sends end-of-file after the queued lines. Input uses the output encoding and is visible while you type. Avoid passwords. Programs that require a real terminal, raw keyboard control or full-screen display need a separate terminal.

Use a placeholder such as `{folder}` in the editor. All named inputs appear together when you run the command. Each name is requested once per step, even if used several times. Direct mode preserves argument boundaries. Review substituted shell commands carefully because the shell interprets special characters.

Choose **Workflow** to build a one-time sequence from the current filtered and sorted view. Add steps individually or use **Add all**, then move or remove steps before choosing **Run workflow**. Each step opens a separate tab with its own settings. Parameters, warnings and shell review still apply. A nonzero exit, cancellation, timeout or declined prompt ends the sequence. Previous changes made by programs are not rolled back. Workflow steps run without interactive input. To reuse a sequence, keep the commands in a collection and use **Add all** in saved order.

### Command settings

Choose **Command library** for the built-in offline reference. Type part of a command name or description to filter immediately. Narrow results by operating system or category. Select a result to read the example and notes alongside the list. **Include local tools** adds executable names found on this computer. Browsing and copying never run commands.

[Saved commands preview](docs/previews/saved.png) · [Library preview](docs/previews/lib.png) · [Light theme preview](docs/previews/ping.png)

The library includes 277 reference entries covering common operating system tools, shell commands and optional development tools. It also scans the local command path for additional installed executables without running them. Locally discovered entries are marked **Installed locally** and have no description until one is added to the reference file. Availability varies by OS version and installed software. The library cannot enumerate every possible program or command option. Consult the tool's own help for complete syntax.

Reference sources include [Microsoft Windows commands](https://learn.microsoft.com/en-us/windows-server/administration/windows-commands/windows-commands), [GNU Coreutils](https://www.gnu.org/software/coreutils/manual/html_node/), and [Apple's guide to manual pages](https://developer.apple.com/documentation/technotes/tn3215-reading-man-pages).

- Add or edit commands with an executable and separate arguments. Use double quotes for arguments containing spaces.
- Search the list, filter by collection or favorites, and use the Commands menu or right-click a command to duplicate, reorder or favorite it. Clear filters before reordering.
- Set a working directory, environment variables and a timeout in the command editor. A timeout of zero means no timeout.
- Use placeholders such as `{host}` in arguments, working directories or environment values. Values are requested before each run.
- Enable confirmation in the editor for commands that need it. The app also prompts for a small set of recognizable risky commands and for shell execution. Detection is heuristic, so review commands before running them.
- Open the Run menu for shell execution and output encoding. Output windows support search, line wrapping, copying and saving. **File → Run history** lets you review recent runs.
- **Save run history** starts enabled. Turn it off before running sensitive commands. Turning it off leaves older runs intact. **Clear history** removes all local runs after confirmation, even when a search hides some results. Both actions exclude runs already in progress from future recording.
- Use **File → Import commands** and **Export commands** to transfer versioned JSON. Both show a preview. Exact duplicate entries are skipped on import.
- The View menu controls light mode, text size, accent color and optional system tray access. Appearance settings apply to open windows and persist between sessions. The main window remains available when the desktop has no tray support.

Change dashboard shortcuts under **View → Keyboard shortcuts**. Duplicate assignments prevent saving. Use **Restore defaults** and then **Save** to reset them. Defaults use Ctrl on Windows/Linux and Command on macOS. Search is Shortcut+F, add is Shortcut+N, edit is Shortcut+E, duplicate is Shortcut+D, run is Shortcut+R and history is Shortcut+Shift+H. Shortcut+Shift+Up/Down reorders commands. Enter or double-click runs a selected command. Delete removes it after confirmation. Ctrl+F (Command+F on macOS) focuses search in History or the active output tab. Escape closes History or the command library.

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
- `commands.json` is the current versioned store. Up to three previous versions are retained in `commands.json.bak`, `commands.json.bak.2` and `commands.json.bak.3`.
- Choose **File → Restore backup** to preview a copy and confirm replacement. Back up any unsaved changes first. Recovery preserves unreadable JSON separately as `before-restore-*.json`. Restoring does not change the original legacy commands.txt or execute anything.
- `history.json` keeps up to 50 runs and up to 100,000 characters per run. The live output view is also bounded.

Commands, environment values and output can contain secrets. These files and exports are local, unencrypted files. Review them before sharing. If loading fails, editing is disabled to protect the existing store. Back up the files before attempting manual recovery.

## Native packages

Build each installer on its target OS with JDK 25 and Maven. The scripts run tests and a bundled-runtime self-test before producing installers in `target/installers`.

### Windows

Install WiX Toolset 3 with `candle.exe` and `light.exe` on PATH. The script also detects the local portable WiX directory used during development. Then run PowerShell from the project root.

```powershell
./packaging/package.ps1
```

Use `./packaging/package.ps1 -ImageOnly` to build the application image without WiX. The MSI is per-user. See the [Microsoft Store release checklist](docs/microsoft-store.md) for signing, testing and submission.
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

The [GitHub Actions workflow](.github/workflows/build.yml) targets Windows, macOS on Apple Silicon and Intel, Ubuntu DEB and Fedora RPM. It installs and removes MSI/DEB/RPM packages on disposable runners and mounts and copies the macOS app from its DMG. Successful jobs upload native installers as workflow artifacts.

After `mvn clean verify`, run `java packaging/VerifyTests.java` to apply the same test checks as CI. The check requires a desktop test report and rejects unexpected skips. On Linux, use `xvfb-run -a mvn clean verify` if you have no graphical session.

The package self-test checks the bundled runtime, process guardian, JSON round trip and stylesheet. It does not replace a desktop check. On each target OS, also verify the following by hand.

- [ ] Launch from the desktop or Finder and run a harmless command.
- [ ] Stop a command with descendants and close its output window.
- [ ] Check Unicode output, paths with spaces and shell pipes.
- [ ] Confirm saved commands survive restart and legacy migration.
- [ ] Check search, favorites, ordering, placeholders and timeouts.
- [ ] Follow the [keyboard and screen reader checks](docs/verification.md#keyboard-and-screen-reader-checks) at the largest text size.
- [ ] Verify the tray fallback on Linux without a supported tray.
- [ ] Install and uninstall the package without removing user data.

Native installers are currently unsigned. GitHub Actions runs require a repository with Actions enabled. The workflow does not publish releases or sign packages automatically.

See [release verification](docs/verification.md) for completed checks, isolated upgrade instructions and remaining platform checks. Review the [dependency notices](docs/dependencies.md) and [Microsoft Store checklist](docs/microsoft-store.md) before distributing a build.
