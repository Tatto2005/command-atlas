[CmdletBinding(DefaultParameterSetName='Test')]
param(
    [Parameter(ParameterSetName='Test')][switch]$ImageOnly,
    [Parameter(ParameterSetName='Release')][switch]$Release,
    [Parameter(ParameterSetName='Release')][ValidatePattern('^[a-fA-F0-9]{40}$')][string]$Thumbprint,
    [Parameter(ParameterSetName='Release')][uri]$TimestampUrl,
    [Parameter(ParameterSetName='Release')][string]$SignedDependencies
)
$ErrorActionPreference = 'Stop'
if ($PSCmdlet.ParameterSetName -eq 'Release') {
    if (-not $Release -or -not $Thumbprint -or -not $TimestampUrl.IsAbsoluteUri -or
            $TimestampUrl.Scheme -ne 'https' -or -not $SignedDependencies) {
        throw 'Release requires an explicit certificate thumbprint, HTTPS timestamp URL and signed dependency directory.'
    }
    $SignedDependencies = (Resolve-Path -LiteralPath $SignedDependencies).Path
    $certificate = Get-ChildItem Cert:\CurrentUser\My -CodeSigningCert |
        Where-Object { $_.Thumbprint -eq $Thumbprint -and $_.HasPrivateKey }
    if (-not $certificate -or -not $certificate.Verify()) { throw 'A valid trusted code signing certificate with a private key is required.' }
    $signTool = (Get-Command signtool.exe -CommandType Application -ErrorAction Stop).Source
}

function Set-AtlasSignature([string]$Path) {
    & $signTool sign /sha1 $Thumbprint /fd SHA256 /tr $TimestampUrl.AbsoluteUri /td SHA256 $Path
    if ($LASTEXITCODE -ne 0) { throw "Signing failed for $Path" }
    $signature = Get-AuthenticodeSignature -LiteralPath $Path
    if ($signature.Status -ne 'Valid' -or $signature.SignerCertificate.Thumbprint -ne $Thumbprint -or
            -not $signature.TimeStamperCertificate) { throw "Signature or timestamp verification failed for $Path" }
}

Set-Location (Join-Path $PSScriptRoot '..')
if (-not (Get-Command jpackage -ErrorAction SilentlyContinue)) { throw 'Install JDK 25 and set JAVA_HOME.' }
if (-not $ImageOnly) {
    if (-not (Get-Command candle.exe -ErrorAction SilentlyContinue)) {
        $portableWix = Join-Path $env:LOCALAPPDATA 'UiCmd-tools/wix3141'
        if (Test-Path (Join-Path $portableWix 'candle.exe')) { $env:Path = "$portableWix;$env:Path" }
        $wixBin = Get-ChildItem 'C:/Program Files (x86)' -Directory -Filter 'WiX Toolset v3*' -ErrorAction SilentlyContinue |
            Sort-Object Name -Descending | ForEach-Object { Join-Path $_.FullName 'bin' } |
            Where-Object { Test-Path (Join-Path $_ 'candle.exe') } | Select-Object -First 1
        if ($wixBin) { $env:Path = "$wixBin;$env:Path" }
    }
    if (-not (Get-Command candle.exe -ErrorAction SilentlyContinue) -or -not (Get-Command light.exe -ErrorAction SilentlyContinue)) {
        throw 'WiX Toolset 3 (candle.exe and light.exe) must be on PATH to build the MSI.'
    }
}
& mvn -B clean verify
if ($LASTEXITCODE -ne 0) { throw 'Maven build failed.' }
$jar = Get-ChildItem target -Filter 'command-atlas-*.jar' | Select-Object -First 1
if (-not $jar) { throw 'Application JAR missing.' }
$version = $jar.BaseName.Substring('command-atlas-'.Length)
Copy-Item $jar.FullName 'target/package-input/'
if ($Release) {
    # Only replace staged dependencies. Never re-sign third-party code or change Maven's cache.
    foreach ($pattern in 'javafx-graphics-*-win.jar','jna-[0-9]*.jar') {
        $dependency = @(Get-ChildItem target/package-input -File | Where-Object Name -like $pattern)
        if ($dependency.Count -ne 1) { throw "Expected one dependency matching $pattern" }
        $replacement = Join-Path $SignedDependencies $dependency[0].Name
        Copy-Item -LiteralPath $replacement -Destination $dependency[0].FullName -Force
    }
}
& java packaging/PackageNotices.java target/package-input
if ($LASTEXITCODE -ne 0) { throw 'Dependency notice staging failed.' }
& java packaging/GenerateIcons.java target/icons
if ($LASTEXITCODE -ne 0) { throw 'Icon generation failed.' }
New-Item -ItemType Directory -Force 'target/images','target/installers' | Out-Null
& jpackage --type app-image --name 'Command Atlas' --app-version $version --vendor 'Command Atlas' `
    --description 'Cross-platform desktop command manager' --input 'target/package-input' `
    --main-jar $jar.Name --main-class uicmd.ui.Launcher --dest 'target/images' `
    --icon 'target/icons/command-atlas.ico' `
    --add-modules 'java.se,jdk.unsupported,jdk.crypto.ec,jdk.charsets,jdk.localedata' `
    --jlink-options '--strip-debug --no-man-pages --no-header-files' `
    --java-options '--enable-native-access=ALL-UNNAMED'
if ($LASTEXITCODE -ne 0) { throw 'App image build failed.' }
$image = (Resolve-Path 'target/images/Command Atlas').Path
# Windows 10 and newer provide UCRT in System32. Bundling this file can
# cause Windows Installer error 1310 when copying the runtime DLL.
$systemUcrt = Join-Path $env:WINDIR 'System32/ucrtbase.dll'
if (-not (Test-Path -LiteralPath $systemUcrt)) { throw 'Windows Universal CRT is required.' }
$bundledUcrt = Join-Path $image 'runtime/bin/ucrtbase.dll'
if (Test-Path -LiteralPath $bundledUcrt) { Remove-Item -LiteralPath $bundledUcrt }
if ($Release) {
    Set-AtlasSignature (Join-Path $image 'Command Atlas.exe')
    & "$PSScriptRoot/audit-windows.ps1" -Image $image -Strict
}
$report = Join-Path (Resolve-Path target).Path 'image-self-test.txt'
$process = Start-Process -FilePath (Join-Path $image 'Command Atlas.exe') `
    -ArgumentList @('--self-test', ('"' + $report + '"')) -WindowStyle Hidden -Wait -PassThru
if ($process.ExitCode -ne 0 -or -not (Test-Path $report)) { throw 'Packaged image self-test failed.' }
Get-Content $report
if (-not $ImageOnly) {
    & jpackage --type msi --name 'Command Atlas' --app-version $version --vendor 'Command Atlas' `
        --app-image $image --dest 'target/installers' --win-per-user-install `
        --install-dir 'CommandAtlas' --win-menu --win-menu-group 'Command Atlas' --win-shortcut `
        --win-upgrade-uuid '717181ad-5479-3154-a62d-7bfac88405c5'
    if ($LASTEXITCODE -ne 0) { throw 'MSI build failed.' }
    $msi = (Get-Item -LiteralPath "target/installers/Command Atlas-$version.msi").FullName
    if ($Release) { Set-AtlasSignature $msi }
    & "$PSScriptRoot/audit-windows.ps1" -Image $image -Installer $msi -Strict:$Release
    $hash = (Get-FileHash -LiteralPath $msi -Algorithm SHA256).Hash
    "$hash  $([IO.Path]::GetFileName($msi))" | Set-Content -LiteralPath 'target/installer.sha256' -Encoding ascii
    if (-not $Release) { Write-Warning 'Unsigned test build. Do not submit to the Microsoft Store.' }
}
