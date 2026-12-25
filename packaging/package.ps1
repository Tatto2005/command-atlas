param([switch]$ImageOnly)
$ErrorActionPreference = 'Stop'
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
$report = Join-Path (Resolve-Path target).Path 'image-self-test.txt'
$process = Start-Process -FilePath (Join-Path $image 'Command Atlas.exe') `
    -ArgumentList @('--self-test', ('"' + $report + '"')) -WindowStyle Hidden -Wait -PassThru
if ($process.ExitCode -ne 0 -or -not (Test-Path $report)) { throw 'Packaged image self-test failed.' }
Get-Content $report
if (-not $ImageOnly) {
    & jpackage --type msi --name 'Command Atlas' --app-version $version --vendor 'Command Atlas' `
        --app-image $image --dest 'target/installers' --win-per-user-install `
        --install-dir 'CommandAtlas' --win-menu --win-shortcut
    if ($LASTEXITCODE -ne 0) { throw 'MSI build failed.' }
}
