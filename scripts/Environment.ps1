$ErrorActionPreference = 'Stop'
$script:ProjectRoot = Split-Path -Parent $PSScriptRoot
$toolsDirectory = Join-Path $script:ProjectRoot '.tools'
New-Item -ItemType Directory -Force -Path $toolsDirectory | Out-Null

function Get-VerifiedArchive {
    param([string]$Url, [string]$ChecksumUrl, [string]$Destination, [string]$Algorithm)
    $checksumText = (Invoke-WebRequest -UseBasicParsing -Uri $ChecksumUrl).Content
    if ($checksumText -is [byte[]]) { $checksumText = [Text.Encoding]::UTF8.GetString($checksumText) }
    $expected = [regex]::Match([string]$checksumText, $(if ($Algorithm -eq 'SHA512') { '[a-fA-F0-9]{128}' } else { '[a-fA-F0-9]{64}' })).Value
    if (-not $expected) { throw "The checksum response is invalid: $ChecksumUrl" }
    if ((Test-Path -LiteralPath $Destination) -and (Get-FileHash -LiteralPath $Destination -Algorithm $Algorithm).Hash -eq $expected) { return }
    Write-Host "Downloading $([System.IO.Path]::GetFileName($Destination))..."
    Invoke-WebRequest -UseBasicParsing -Uri $Url -OutFile $Destination
    if (-not $expected -or (Get-FileHash -LiteralPath $Destination -Algorithm $Algorithm).Hash -ne $expected) {
        throw "Checksum verification failed: $Destination"
    }
}

$localJdk = Get-ChildItem -LiteralPath $toolsDirectory -Directory | Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName 'bin\javac.exe') } | Select-Object -First 1
if (-not $localJdk) {
    $jdkZip = Join-Path $toolsDirectory 'jdk21.zip'
    $jdkUrl = 'https://aka.ms/download-jdk/microsoft-jdk-21.0.13.1-windows-x64.zip'
    Get-VerifiedArchive $jdkUrl ($jdkUrl + '.sha256sum.txt') $jdkZip 'SHA256'
    Expand-Archive -LiteralPath $jdkZip -DestinationPath $toolsDirectory -Force
    $localJdk = Get-ChildItem -LiteralPath $toolsDirectory -Directory | Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName 'bin\javac.exe') } | Select-Object -First 1
}
$env:JAVA_HOME = $localJdk.FullName
$env:PATH = (Join-Path $env:JAVA_HOME 'bin') + ';' + $env:PATH
$mavenVersion = '3.9.11'
$mavenDirectory = Join-Path $toolsDirectory "apache-maven-$mavenVersion"
if (-not (Test-Path -LiteralPath (Join-Path $mavenDirectory 'bin\mvn.cmd'))) {
    $mavenZip = Join-Path $toolsDirectory 'maven.zip'
    $mavenUrl = "https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/$mavenVersion/apache-maven-$mavenVersion-bin.zip"
    Get-VerifiedArchive $mavenUrl ($mavenUrl + '.sha512') $mavenZip 'SHA512'
    Expand-Archive -LiteralPath $mavenZip -DestinationPath $toolsDirectory -Force
}
$script:MavenCommand = Join-Path $mavenDirectory 'bin\mvn.cmd'
Set-Location -LiteralPath $script:ProjectRoot
