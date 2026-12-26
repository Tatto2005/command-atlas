# Make a disposable per-user MSI pair with a new name, upgrade family and installation folder.
# No production MSI is installed here. Supply only a trusted, local previous package-input directory.
param([Parameter(Mandatory)][string]$BaselineInput, [switch]$BuildOnly)
$ErrorActionPreference = 'Stop'
$previous = (Resolve-Path -LiteralPath $BaselineInput).Path
Set-Location (Join-Path $PSScriptRoot '..')
$current = (Resolve-Path target/package-input).Path
$runtime = (Resolve-Path 'target/images/Command Atlas/runtime').Path
$dest = (New-Item -ItemType Directory -Path ('target/upgrade-' + [guid]::NewGuid().ToString('N'))).FullName
$family = [guid]::NewGuid()
$name = 'AtlasQA' + $family.ToString('N').Substring(0, 12)
$root = Join-Path $env:LOCALAPPDATA $name
$installer = New-Object -ComObject WindowsInstaller.Installer
if (Test-Path -LiteralPath $root) { throw 'Test path already exists.' }
if (-not (Get-Command candle.exe -ErrorAction SilentlyContinue)) {
    $env:Path = (Join-Path $env:LOCALAPPDATA 'UiCmd-tools/wix3141') + ';' + $env:Path
}
function New-AtlasTestPackage([string]$InputDir) {
    $jars = @(Get-ChildItem -LiteralPath $InputDir -Filter 'command-atlas-*.jar' -File)
    if ($jars.Count -ne 1) { throw 'Expected exactly one command-atlas JAR per input.' }
    $jar = $jars[0]
    $version = [version]$jar.BaseName.Substring('command-atlas-'.Length)
    & jpackage --type msi --name $name --app-version $version --vendor 'Command Atlas QA' `
        --runtime-image $runtime --input $InputDir --dest $dest --main-jar $jar.Name `
        --main-class uicmd.ui.Launcher --win-per-user-install --install-dir $name `
        --win-upgrade-uuid $family.ToString() --java-options '--enable-native-access=ALL-UNNAMED' | Out-Host
    if ($LASTEXITCODE -ne 0) { throw "Test MSI build failed for $version" }
    $path = Join-Path $dest "$name-$version.msi"
    $db = $installer.OpenDatabase($path,0)
    $view = $db.OpenView('SELECT * FROM Property')
    $view.Execute()
    $properties = @{}
    while ($record = $view.Fetch()) { $properties[$record.StringData(1)] = $record.StringData(2) }
    $view.Close()
    if ($properties.ProductName -ne $name -or [guid]$properties.UpgradeCode -ne $family -or
        $properties.ProductVersion -ne $version.ToString() -or -not $properties.ProductCode) {
        throw 'Unexpected test package identity.'
    }
    if ($installer.ProductState($properties.ProductCode) -ne -1) { throw 'Refusing an existing product.' }
    [pscustomobject]@{ Path=$path; Code=$properties.ProductCode; Version=$version; Jar=$jar.Name }
}
function Invoke-AtlasMsi([string]$Operation, $Package) {
    $log = Join-Path $dest "$Operation-$($Package.Version).log"
    $arguments = "/$Operation `"$($Package.Path)`" /qn /norestart /L*v `"$log`""
    $p = Start-Process msiexec.exe -ArgumentList $arguments -WindowStyle Hidden -Wait -PassThru
    if ($p.ExitCode -ne 0) { throw "MSI $Operation returned $($p.ExitCode). See $log" }
}
function Test-AtlasInstalled($Package) {
    $report = Join-Path $dest "check-$($Package.Version).txt"
    $exe = Join-Path $root "$name.exe"
    if ($installer.ProductState($Package.Code) -ne 5 -or
        -not (Test-Path -LiteralPath (Join-Path $root "app/$($Package.Jar)"))) { throw 'Missing installed version.' }
    $p = Start-Process -FilePath $exe -ArgumentList @('--self-test', ('"' + $report + '"')) -WindowStyle Hidden -Wait -PassThru
    if ($p.ExitCode -ne 0 -or (Get-Content -LiteralPath $report -Raw).Trim() -ne 'Command Atlas package self-test passed') {
        throw "Installed self-test failed for $($Package.Version)"
    }
    Write-Host "Installed $($Package.Version) and passed its self-test."
}
$old = New-AtlasTestPackage $previous
$new = New-AtlasTestPackage $current
if ($old.Version -ge $new.Version -or $old.Code -eq $new.Code) { throw 'Expected two distinct increasing versions.' }
Write-Host "Isolated test family $family under $root. Evidence in $dest"
if ($BuildOnly) { return }
try {
    Invoke-AtlasMsi i $old
    Test-AtlasInstalled $old
    Invoke-AtlasMsi i $new
    Test-AtlasInstalled $new
    if ($installer.ProductState($old.Code) -ne -1 -or (Test-Path -LiteralPath (Join-Path $root "app/$($old.Jar)"))) {
        throw 'Upgrade left the previous version installed.'
    }
} finally {
    foreach ($package in $new,$old) {
        if ($installer.ProductState($package.Code) -eq 5) { Invoke-AtlasMsi x $package }
    }
}
if ((Test-Path -LiteralPath $root) -or $installer.ProductState($new.Code) -ne -1) {
    throw 'Uninstall left a product registration or installation directory.'
}
Write-Host 'Upgrade and uninstall verified.'
