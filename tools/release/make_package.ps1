# Makes build\package\Salvahelix-<tag>.zip and its .sha256.
# Run compilar.bat and tools\build_launcher.bat first.
[CmdletBinding()]
param([Parameter(Mandatory = $true)][string]$Version)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$repo = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..'))
if ($Version -notmatch '^v(\d+\.\d+)\.(\d+)(?:-[0-9A-Za-z]+(?:[.-][0-9A-Za-z]+)*)?$') {
    throw 'Use a version tag such as v1.1.0 or v1.1.0-rc1.'
}
# The window shows "1.1" for v1.1.0 and "1.1.1" for v1.1.1.
$shown = $Matches[1]
if ($Matches[2] -ne '0') { $shown += '.' + $Matches[2] }
$lang = [IO.File]::ReadAllText((Join-Path $repo 'src\salvahelix\Lang.java'))
$rc = [IO.File]::ReadAllText((Join-Path $repo 'launcher\salva.rc'))
if (-not $lang.Contains("`"Version $shown`"") -or -not $rc.Contains("`"FileVersion`", `"$shown`"")) {
    throw "Lang.java and salva.rc must say version $shown."
}

$name = "Salvahelix-$Version"
$output = Join-Path $repo 'build\package'
$package = Join-Path $output $name
$zip = Join-Path $output "$name.zip"
$checksum = "$zip.sha256"
if (Test-Path -LiteralPath $package) { throw "Remove the old package first: $package" }

# Only files in git enter app\ and LICENSES\, plus the jar.
$files = [ordered]@{
    'Salvahelix.exe' = 'build\launcher\Salvahelix.exe'
    'LEIA-ME.txt' = 'tools\release\LEIA-ME.txt'
    'LICENSE' = 'LICENSE'
    'app/Salvahelix.jar' = 'build\app\Salvahelix.jar'
}
$tracked = @(& git -C $repo ls-files app LICENSES)
if ($LASTEXITCODE -ne 0 -or $tracked.Count -eq 0) { throw 'Cannot read the file list from git.' }
foreach ($file in $tracked) { $files[$file] = $file }
foreach ($entry in $files.GetEnumerator()) {
    $source = Join-Path $repo $entry.Value
    if (-not (Test-Path -LiteralPath $source -PathType Leaf)) { throw "Build or source file is missing: $($entry.Value)" }
    $target = Join-Path $package $entry.Key
    New-Item -ItemType Directory -Path ([IO.Path]::GetDirectoryName($target)) -Force | Out-Null
    Copy-Item -LiteralPath $source -Destination $target
}
$commit = & git -C $repo rev-parse --short=12 HEAD
if ($LASTEXITCODE -ne 0) { throw 'Cannot read the commit.' }
$date = [DateTime]::UtcNow.ToString('yyyy-MM-ddTHH:mm:ssZ')
[IO.File]::WriteAllText((Join-Path $package 'version.txt'), "$Version`ncommit $commit`nbuilt $date`n", [Text.UTF8Encoding]::new($false))

# A small Java with only what the program uses.
& jlink --add-modules java.base,java.desktop,java.logging,java.management,jdk.unsupported --strip-debug --no-header-files --no-man-pages --output (Join-Path $package 'java')
if ($LASTEXITCODE -ne 0) { throw 'jlink failed.' }
if (-not (Test-Path -LiteralPath (Join-Path $package 'java\bin\javaw.exe'))) { throw 'The Java folder has no javaw.exe.' }

Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
foreach ($path in $zip, $checksum) { if (Test-Path -LiteralPath $path) { Remove-Item -LiteralPath $path } }
$archive = [IO.Compression.ZipFile]::Open($zip, [IO.Compression.ZipArchiveMode]::Create)
try {
    foreach ($file in Get-ChildItem -LiteralPath $package -Recurse -File) {
        $relative = $file.FullName.Substring($package.Length + 1).Replace('\', '/')
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive, $file.FullName, "$name/$relative", [IO.Compression.CompressionLevel]::Optimal) | Out-Null
    }
} finally { $archive.Dispose() }
$hash = (Get-FileHash -LiteralPath $zip -Algorithm SHA256).Hash.ToLowerInvariant()
[IO.File]::WriteAllText($checksum, "$hash  $name.zip`n", [Text.Encoding]::ASCII)
Write-Host "Package: $package"
Write-Host "SHA256: $hash"
[pscustomobject]@{ Version = $Version; Package = $package; Zip = $zip; Checksum = $checksum }
