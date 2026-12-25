# Run only on a disposable Windows CI runner.
$ErrorActionPreference = 'Stop'
$msi = @(Get-ChildItem 'target/installers/*.msi')
if ($msi.Count -ne 1) { throw 'Expected one MSI.' }
$path = '"' + $msi[0].FullName + '"'
$install = Start-Process msiexec.exe -ArgumentList "/i $path /qn /norestart" -WindowStyle Hidden -Wait -PassThru
if ($install.ExitCode -notin @(0, 3010)) { throw "MSI installation failed: $($install.ExitCode)" }
try {
    $root = Join-Path $env:LOCALAPPDATA 'CommandAtlas'
    $launcher = @(Get-ChildItem -LiteralPath $root -Recurse -Filter 'Command Atlas.exe')
    if ($launcher.Count -ne 1) { throw "Installed launcher missing under $root" }
    $report = Join-Path $env:RUNNER_TEMP 'atlas-installed-check.txt'
    $check = Start-Process -FilePath $launcher[0].FullName -ArgumentList @('--self-test', ('"' + $report + '"')) -WindowStyle Hidden -Wait -PassThru
    if ($check.ExitCode -ne 0 -or -not (Test-Path $report)) { throw 'Installed MSI self-test failed.' }
    Get-Content $report
} finally {
    $uninstall = Start-Process msiexec.exe -ArgumentList "/x $path /qn /norestart" -WindowStyle Hidden -Wait -PassThru
    if ($uninstall.ExitCode -notin @(0, 3010)) { throw "MSI uninstall failed: $($uninstall.ExitCode)" }
}
