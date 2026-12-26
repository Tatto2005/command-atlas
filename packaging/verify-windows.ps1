# Run only on a disposable Windows CI runner.
$ErrorActionPreference = 'Stop'
$root = Join-Path $env:LOCALAPPDATA 'CommandAtlas'
if (Test-Path -LiteralPath $root) { throw 'Use a clean, disposable runner without Command Atlas installed.' }
$installer = New-Object -ComObject WindowsInstaller.Installer
foreach ($related in $installer.RelatedProducts('{717181AD-5479-3154-A62D-7BFAC88405C5}')) {
    throw 'An existing Command Atlas product is registered. Use a clean runner.'
}
if (-not $env:RUNNER_TEMP) { throw 'Use a disposable CI runner.' }
function Get-AtlasShortcuts {
    Get-ChildItem -LiteralPath ([Environment]::GetFolderPath('DesktopDirectory')) -Filter 'Command Atlas.lnk' -File
    Get-ChildItem -LiteralPath ([Environment]::GetFolderPath('Programs')) -Filter 'Command Atlas.lnk' -File -Recurse
}
if (Get-AtlasShortcuts) { throw 'Existing shortcuts found. Use a clean runner.' }
$msi = @(Get-ChildItem 'target/installers/*.msi')
if ($msi.Count -ne 1) { throw 'Expected one MSI.' }
$path = '"' + $msi[0].FullName + '"'
$install = Start-Process msiexec.exe -ArgumentList "/i $path /qn /norestart" -WindowStyle Hidden -Wait -PassThru
if ($install.ExitCode -notin @(0, 3010)) { throw "MSI installation failed: $($install.ExitCode)" }
try {
    if (-not (Test-Path -LiteralPath (Join-Path $root 'app/notices/jars.sha256'))) { throw 'Dependency inventory missing.' }
    $launcher = @(Get-ChildItem -LiteralPath $root -Recurse -Filter 'Command Atlas.exe')
    if ($launcher.Count -ne 1) { throw "Installed launcher missing under $root" }
    $links = @(Get-AtlasShortcuts)
    $menu = Join-Path ([Environment]::GetFolderPath('Programs')) 'Command Atlas'
    if ($links.Count -ne 2 -or $links[0].DirectoryName -ne [Environment]::GetFolderPath('DesktopDirectory') -or
        $links[1].DirectoryName -ne $menu) {
        throw 'Expected desktop and Start menu shortcuts.'
    }
    $shell = New-Object -ComObject WScript.Shell
    foreach ($link in $links) {
        if ($shell.CreateShortcut($link.FullName).TargetPath -ne $launcher[0].FullName) {
            throw "Incorrect shortcut target for $($link.FullName)"
        }
    }
    $report = Join-Path $env:RUNNER_TEMP ('atlas-installed-' + [guid]::NewGuid() + '.txt')
    $check = Start-Process -FilePath $launcher[0].FullName -ArgumentList @('--self-test', ('"' + $report + '"')) -WindowStyle Hidden -Wait -PassThru
    if ($check.ExitCode -ne 0 -or -not (Test-Path $report)) { throw 'Installed MSI self-test failed.' }
    Get-Content $report
} finally {
    $uninstall = Start-Process msiexec.exe -ArgumentList "/x $path /qn /norestart" -WindowStyle Hidden -Wait -PassThru
    if ($uninstall.ExitCode -notin @(0, 3010)) { throw "MSI uninstall failed: $($uninstall.ExitCode)" }
    if (Test-Path -LiteralPath $root) { throw 'Uninstall left the application directory behind.' }
    if (Get-AtlasShortcuts) { throw 'Uninstall left a shortcut behind.' }
    foreach ($related in $installer.RelatedProducts('{717181AD-5479-3154-A62D-7BFAC88405C5}')) {
        throw 'Uninstall left a registered product behind.'
    }
}
