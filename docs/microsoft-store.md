# Publishing Command Atlas on the Microsoft Store

## Current Windows build

The Windows 1.2.2 MSI is an unsigned test build. A scan of 140 files found 128 valid embedded signatures and 12 unsigned files. The latter include the launcher, MSI, seven JavaFX DLLs and three JNA DLLs. The scan checks loose EXE and DLL files, direct EXE and DLL entries in JARs in the app image, and the MSI signature. It does not inspect nested archives, arbitrary PE extensions or internal MSI custom actions. Inspect the finished installer separately before submission.

Review the [verification report](verification.md) and [dependency review](dependencies.md) before release. Defender was stopped during testing. Scan the signed installer on a machine with current antivirus protection and test the signed upgrade in a disposable Windows account before following the [certification process](https://learn.microsoft.com/en-us/windows/apps/publish/publish-your-app/msi/app-certification-process).

## Building on Windows

Run `./packaging/package.ps1` for a test MSI, `target/windows-signatures.csv` and `target/installer.sha256`. CI uploads unsigned test artifacts only. Keep the installer and matching report together. A clean build replaces target.

For a signed build, use a controlled Windows build machine with Windows SDK SignTool on PATH, a trusted code signing certificate with its private key in the current user's personal certificate store, and your provider's HTTPS RFC 3161 timestamp endpoint. Supply approved copies of `javafx-graphics-25.0.1-win.jar` and `jna-5.17.0.jar` containing signed native libraries, with the exact filenames, outside target. Verify their provenance, versions and redistribution permissions before use. A signed JAR alone does not sign the embedded DLLs.

```powershell
./packaging/package.ps1 -Release -Thumbprint $env:ATLAS_CERT_THUMBPRINT -TimestampUrl $env:ATLAS_TIMESTAMP_URL -SignedDependencies $env:ATLAS_SIGNED_JARS
```

Release mode substitutes only the staged JAR copies, signs and timestamps the launcher, checks native signatures, runs the image self-test, builds and signs the MSI, then checks signatures again. Discard artifacts from any failed build. No secret key belongs in this repository. The positive signing path still requires a credentialed test. See [Microsoft SignTool](https://learn.microsoft.com/en-us/windows/win32/seccrypto/signtool).

## Listing materials

Use the [square logo](previews/store-logo.png) and eight sample-data screenshots showing [saved commands](previews/saved.png), [the reference](previews/lib.png), [Windows filtering](previews/ping.png), [Linux network tools](previews/network.png), [history](previews/history.png), [output tabs](previews/outputs.png), [the welcome screen](previews/welcome.png) and [compact mode](previews/small.png). Check the [Store image guidance](https://learn.microsoft.com/en-us/windows/apps/publish/publish-your-app/msi/screenshots-and-images) and review the [draft privacy notice](privacy.md) before publishing.

## Release checklist

1. Set up an eligible publisher account in Partner Center and reserve the product name if available. Choose the MSI/EXE submission route for the existing installer. See [Microsoft's submission guide](https://learn.microsoft.com/en-us/windows/apps/publish/publish-your-app/msi/create-app-submission).
2. Confirm the publisher name, support contact, redistribution rights for dependencies, license terms and release version. Review the [Store policies](https://learn.microsoft.com/en-us/windows/apps/publish/store-policies). Document that the app runs user-selected programs with the user's permissions. Explain direct execution, explicit shell mode, local executable discovery and the risks of untrusted commands.
3. Prepare a public privacy notice. Describe saved arguments, environment values, working directories, backups, exports and local history under `~/.uicmd`. History retains up to 50 runs with up to 100,000 output characters each. Explain how to remove local data and that programs users launch may access files or communicate over the network. Avoid secrets in demonstrations and screenshots.
4. Use the opt-in release build described above. Use a trusted code signing certificate and timestamp signatures. Verify all bundled PE files, including native libraries inside Java dependencies. Resolve unsigned dependencies before packaging. Sign the generated launcher after the app image is created and before MSI creation. Sign the finished MSI last. Verify signatures again against the final payload. Keep signing credentials out of source control. See [Microsoft's MSI requirements](https://learn.microsoft.com/en-us/windows/apps/publish/publish-your-app/msi/app-package-requirements).
5. On a disposable Windows runner run the existing silent install, self-test and uninstall check in `packaging/verify-windows.ps1`. Also test upgrade from the previous release, standard-user launch, offline use, keyboard navigation, display scaling and data preservation with temporary accounts. Use the actual signed release file for the last pass.
6. Host the standalone MSI at a permanent, version-specific direct HTTPS URL. Verify a fresh download against the signed artifact. Never replace the bytes at a submitted URL. Each update needs a new URL and submission.
7. In Partner Center complete availability, age ratings, properties, installer details, listing, screenshots and support details. Submit for certification and resolve any findings. Verify installation through the Store after publication.

## Draft listing

**Command Atlas** saves frequently used commands and helps you look up unfamiliar ones. Organize commands into collections, mark favorites, and search an offline reference with examples for Windows, Linux and macOS. Fill in templates, queue commands in order, send text to programs that read standard input, and compare results in separate tabs. Review recent runs locally or turn history off. Some examples require separate tools or a specific shell.

## Suggested reviewer walkthrough

Command Atlas installs per user and includes its Java runtime. The reference library works offline. Browsing and copying examples never runs them. Users can launch commands and workflows with their own account permissions. These programs may change files, use the network or wait for input. Some finish without printing output. Check the exit status or use Stop to end a running command.

Open Command library, search for ping and switch operating systems. The example changes without starting a process. Return to Saved commands and add a test command with executable `whoami.exe` and no arguments on Windows. Run it to display the current account. Check History and remove the test entry from Saved commands. Use a disposable account because output can contain local account information.
