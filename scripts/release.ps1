# Run under the same Windows account for subsequent releases.
param([string]$Tag = 'v1.0.3', [switch]$PackageOnly)
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath (Split-Path -Parent $PSScriptRoot)
$env:GITHUB_REF_NAME = $Tag
$version = node --input-type=module -e "import {version} from './scripts/version.mjs';console.log(JSON.stringify(version(process.env.GITHUB_REF_NAME)))" | ConvertFrom-Json
if (-not $version) { throw "Use vMAJOR.MINOR.PATCH" }
$env:PUREPLAY_VERSION = $version.versionName
$env:PUREPLAY_CODE = $version.versionCode
$env:SIGNING_ALIAS = 'pureplay'
$env:SIGNING_FILE = Join-Path (Get-Location) '.signing/family.p12'
$passFile = Join-Path (Get-Location) '.signing/password.dpapi'
if (-not (Test-Path -LiteralPath '.signing')) { New-Item -ItemType Directory '.signing' | Out-Null }
if (-not (Test-Path -LiteralPath $passFile)) {
    if (Test-Path -LiteralPath $env:SIGNING_FILE) { throw 'Existing keystore needs its original password.' }
    $bytes = [byte[]]::new(36)
    [Security.Cryptography.RandomNumberGenerator]::Fill($bytes)
    $secret = ConvertTo-SecureString ([Convert]::ToBase64String($bytes)) -AsPlainText -Force
    ConvertFrom-SecureString $secret | Set-Content -LiteralPath $passFile
} else {
    $secret = Get-Content -LiteralPath $passFile | ConvertTo-SecureString
    if (-not (Test-Path -LiteralPath $env:SIGNING_FILE)) { throw 'Restore the original signing keystore before continuing.' }
}
try {
    $env:SIGNING_PASSWORD = [Net.NetworkCredential]::new('', $secret).Password
    if (-not (Test-Path -LiteralPath $env:SIGNING_FILE)) {
        & keytool -genkeypair -storetype PKCS12 -keystore $env:SIGNING_FILE -storepass:env SIGNING_PASSWORD -alias pureplay -keyalg RSA -keysize 3072 -validity 12000 -dname 'CN=PurePlay Family'
        if ($LASTEXITCODE) { throw 'Keystore generation failed' }
    }
    if ($PackageOnly) {
        & .\gradlew.bat :app:packageRelease testReleaseUnitTest -x :app:lintVitalRelease --console plain
    } else {
        & .\gradlew.bat :app:assembleRelease testReleaseUnitTest --console plain
    }
    if ($LASTEXITCODE) { throw 'Release build failed' }
} finally { $env:SIGNING_PASSWORD = $null }
$sdk = $env:ANDROID_HOME
if (-not $sdk) { $sdk = ((Get-Content local.properties | Where-Object { $_ -like 'sdk.dir=*' }) -replace '^sdk.dir=','') }
$tool = Join-Path $sdk 'build-tools/35.0.0/apksigner.bat'
Get-ChildItem 'app/build/outputs/apk/release' -Filter '*.apk' | ForEach-Object {
    & $tool verify --verbose --print-certs $_.FullName
    if ($LASTEXITCODE) { throw 'Signature verification failed' }
}
node scripts/package.mjs
if ($LASTEXITCODE) { throw 'Packaging failed' }
