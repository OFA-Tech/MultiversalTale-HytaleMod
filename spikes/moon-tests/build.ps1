# Compiles the throwaway test mod into build/MoonTests.jar. It does not start or install anything.
$ErrorActionPreference = 'Stop'
$server = Get-ChildItem "$env:USERPROFILE\.gradle\caches\modules-2\files-2.1\com.hypixel.hytale\Server\0.8.3" -Recurse -Filter Server-0.8.3.jar |
    Select-Object -First 1
if (-not $server) { throw 'Server-0.8.3.jar is not in the Gradle cache. Build MultiversalTale once first.' }
$out = "$PSScriptRoot\build"
if (Test-Path $out) { Remove-Item $out -Recurse }
New-Item "$out\classes" -ItemType Directory | Out-Null
$sources = Get-ChildItem "$PSScriptRoot\src" -Recurse -Filter *.java | ForEach-Object FullName
javac --release 25 -encoding UTF-8 -Xlint:all,-processing,-classfile,-this-escape -proc:none -cp $server.FullName -d "$out\classes" $sources
if ($LASTEXITCODE) { throw 'javac failed' }
jar --create --file "$out\MoonTests.jar" -C "$out\classes" . -C "$PSScriptRoot\resources" .
if ($LASTEXITCODE) { throw 'jar failed' }
jar --list --file "$out\MoonTests.jar"
