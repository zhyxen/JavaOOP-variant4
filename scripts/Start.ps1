param([switch]$NoDatabase)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'Environment.ps1')
if (-not $NoDatabase) {
    if (-not (Get-Command docker -ErrorAction SilentlyContinue)) { throw 'Docker Desktop is required for the bundled database. Start it, or use scripts\Start.ps1 -NoDatabase with your own PostgreSQL.' }
    & docker compose up -d --wait --wait-timeout 90
    if ($LASTEXITCODE -ne 0) { throw 'Database failed to start. Open Docker Desktop and try again.' }
}
& $script:MavenCommand '-B' '-ntp' '-DskipTests' 'package'
if ($LASTEXITCODE -ne 0) { throw 'Application build failed.' }
& (Join-Path $env:JAVA_HOME 'bin\java.exe') '-Dfile.encoding=UTF-8' '-jar' (Join-Path $script:ProjectRoot 'target\personnel-variant4-1.0.0.jar')
if ($LASTEXITCODE -ne 0) { throw 'Application stopped with an error.' }
