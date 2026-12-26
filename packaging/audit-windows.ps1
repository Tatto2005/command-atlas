param(
    [string]$Image = (Join-Path $PSScriptRoot '../target/images/Command Atlas'),
    [string]$Installer,
    [string]$Report = (Join-Path $PSScriptRoot '../target/windows-signatures.csv'),
    [switch]$Strict
)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$root = (Resolve-Path -LiteralPath $Image).Path
if (-not (Test-Path -LiteralPath (Join-Path $root 'Command Atlas.exe') -PathType Leaf)) {
    throw 'Missing Command Atlas launcher.'
}

function Get-AtlasSignatureRecord([string]$Path, [string]$Name) {
    $signature = Get-AuthenticodeSignature -LiteralPath $Path
    [pscustomobject]@{
        File = $Name
        Status = [string]$signature.Status
        Type = [string]$signature.SignatureType
        Publisher = $signature.SignerCertificate.Subject
        Timestamped = $null -ne $signature.TimeStamperCertificate
    }
}

# Use random local names, never paths supplied by a ZIP entry.
$records = @(
    foreach ($file in Get-ChildItem -LiteralPath $root -File -Recurse -Force) {
        $relative = $file.FullName.Substring($root.Length + 1)
        if ($file.Extension -in '.dll','.exe') {
            Get-AtlasSignatureRecord $file.FullName $relative
        } elseif ($file.Extension -eq '.jar') {
            $archive = [IO.Compression.ZipFile]::OpenRead($file.FullName)
            try {
                foreach ($entry in $archive.Entries) {
                    if ($entry.FullName -notmatch '\.(dll|exe)$') { continue }
                    $temp = Join-Path ([IO.Path]::GetTempPath()) ([guid]::NewGuid().ToString() + [IO.Path]::GetExtension($entry.Name))
                    try {
                        [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $temp)
                        Get-AtlasSignatureRecord $temp "$relative!$($entry.FullName)"
                    } finally {
                        if (Test-Path -LiteralPath $temp) { Remove-Item -LiteralPath $temp }
                    }
                }
            } finally { $archive.Dispose() }
        }
    }
    if ($Installer) { Get-AtlasSignatureRecord $Installer ([IO.Path]::GetFileName($Installer)) }
)
$csvOptions = @{}
if ($PSVersionTable.PSVersion.Major -lt 6) { $csvOptions.NoTypeInformation = $true }
$records | Export-Csv -LiteralPath $Report -Encoding UTF8 @csvOptions
$issues = @($records | Where-Object { $_.Status -ne 'Valid' -or $_.Type -ne 'Authenticode' })
Write-Host "Checked $($records.Count) files. $($issues.Count) lack a valid embedded signature. Report at $Report"
if ($Strict -and $issues.Count) { throw 'Signature check failed. Review the CSV before distribution.' }
