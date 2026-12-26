# Command Atlas privacy notice

Draft for publisher review. Add the publisher's identity, effective date and privacy contact before publication.

## What stays on your computer

Command Atlas stores saved commands in the .uicmd folder in your home directory. Commands may include executable names, arguments, folder paths and environment variables. The app keeps up to three previous versions and preserves the original commands.txt file when migrating from UiCmd. Restoring over unreadable JSON keeps an additional copy named before-restore-*.json until you remove it.

Run history can contain names, dates, exit information and terminal output. The app retains up to 50 runs and the last 100,000 characters of output per run. A program may print personal information or secrets. Saved commands, backups, history and exported files are not encrypted by Command Atlas.

Theme, text size, accent color, shortcuts and tray preferences use your operating system's user preferences. The command library reads filenames from folders on your command search path to identify local tools. It does this even when local results are hidden. Browsing the library does not start those tools.

## When information can leave your computer

The desktop app has no built-in analytics or account sign-in. Programs you run can use your permissions to read, change or transmit data. Review commands, imported files and shell scripts before running them. Avoid putting passwords or tokens in saved commands.

Program input is visible while you type. Command Atlas sends it to the program without separately saving it as a transcript. The program may echo it into recorded output or write it to other files. Workflow step lists are temporary. Individual runs follow your history setting.

Copying sends text to your system clipboard. Clipboard history, cloud sync, shared folders and backups may keep additional copies. You choose where to save exported commands and output files. Check them before sharing.

## Managing data

Open History and turn off Save run history to stop recording. Recording is on by default. Your choice is saved in user preferences. Turning recording off leaves earlier runs intact. Clear history asks for confirmation and removes the full local history file, even if you filtered the list. Turning recording off or clearing history excludes runs already in progress. Open output windows and exported files remain available.

Remove commands from the saved list using Remove. Earlier versions may remain in backups, legacy files or exports. Uninstalling the app may leave your data in place. Manage copies you exported or synced separately.
