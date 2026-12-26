# Verify the MSI's administrative image without replacing an existing installed application.
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')
$msi = @(Get-ChildItem target/installers -Filter '*.msi')
if ($msi.Count -ne 1) { throw 'Expected one MSI.' }
$path = $msi[0].FullName
$hash = (Get-FileHash -LiteralPath $path).Hash
if ((Get-Content target/installer.sha256 -Raw).Trim() -ne "$hash  $($msi[0].Name)") {
    throw 'MSI checksum or name changed since packaging.'
}
# Check the authored shortcuts even when this machine already has an older release.
function Read-AtlasMsiRows($Database, $Query) {
    $view = $Database.OpenView($Query)
    $view.Execute()
    try {
        while ($row = $view.Fetch()) {
            [pscustomobject]@{ Id = $row.StringData(1); Name = ($row.StringData(2) -split '\|')[-1] }
        }
    } finally { $view.Close() }
}
$database = (New-Object -ComObject WindowsInstaller.Installer).OpenDatabase($path, 0)
$menu = @(Read-AtlasMsiRows $database "SELECT ``Directory``, ``DefaultDir`` FROM ``Directory`` WHERE ``Directory_Parent`` = 'ProgramMenuFolder'" |
    Where-Object Name -eq 'Command Atlas')
$links = @(Read-AtlasMsiRows $database 'SELECT `Directory_`, `Name` FROM `Shortcut`' | Where-Object Name -eq 'Command Atlas')
if ($menu.Count -ne 1 -or $links.Count -ne 2 -or $links.Id -notcontains 'DesktopFolder' -or
    $links.Id -notcontains $menu[0].Id) { throw 'Expected desktop and Command Atlas Start menu shortcuts.' }
$database = $null
$dest = (New-Item -ItemType Directory -Path ('target/msi-check-' + [guid]::NewGuid().ToString('N'))).FullName
$log = Join-Path $dest 'administrative.log'
$arguments = "/a `"$path`" /qn /norestart TARGETDIR=`"$dest`" /L*v `"$log`""
$process = Start-Process msiexec.exe -ArgumentList $arguments -WindowStyle Hidden -Wait -PassThru
if ($process.ExitCode -ne 0) { throw "Administrative extraction failed with code $($process.ExitCode). See $log" }
$launcher = @(Get-ChildItem -LiteralPath $dest -Filter 'Command Atlas.exe' -Recurse -File)
if ($launcher.Count -ne 1) { throw 'Expected exactly one packaged launcher.' }
$root = $launcher[0].DirectoryName
$source = (Resolve-Path 'target/images/Command Atlas').Path
$count = 0
foreach ($file in Get-ChildItem -LiteralPath $source -File -Recurse -Force) {
    $relative = $file.FullName.Substring($source.Length + 1)
    if ($relative -eq 'app\.jpackage.xml') { continue } # Build metadata is excluded by jpackage.
    $copy = Join-Path $root $relative
    if ((Get-FileHash -LiteralPath $file.FullName).Hash -ne (Get-FileHash -LiteralPath $copy).Hash) {
        throw "Changed MSI payload file $relative"
    }
    $count++
}
$report = Join-Path $dest 'extracted-report.txt'
$check = Start-Process -FilePath $launcher[0].FullName -ArgumentList @('--self-test', ('"' + $report + '"')) -WindowStyle Hidden -Wait -PassThru
if ($check.ExitCode -ne 0 -or (Get-Content -LiteralPath $report -Raw).Trim() -ne 'Command Atlas package self-test passed') {
    throw 'Extracted application self-test failed.'
}
"Verified $count payload files and extracted launcher self-test for $hash" | Tee-Object -FilePath target/msi-check.txt
