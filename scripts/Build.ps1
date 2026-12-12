param([switch]$Integration, [switch]$Ui)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'Environment.ps1')
if ($Integration) {
    $env:PERSONNEL_TEST_URL = 'jdbc:postgresql://localhost:5438/personnel'
    $env:PERSONNEL_TEST_USER = 'coursework'
    $env:PERSONNEL_TEST_PASSWORD = 'coursework-local'
}
if ($Ui) { $env:PERSONNEL_UI_SMOKE = 'true' }
& $script:MavenCommand '-B' '-ntp' 'clean' 'verify'
if ($LASTEXITCODE -ne 0) { throw 'Build or tests failed. See output above.' }
