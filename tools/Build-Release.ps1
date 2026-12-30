# Builds, signs, verifies, and optionally publishes a release APK for vena.
# Signing files and passwords stay outside this repository and are never printed.
[CmdletBinding()]
param(
    [string] $KeystorePath = (Join-Path $HOME '.cuelens-signing\vena-release.jks'),
    [string] $KeyAlias = 'vena',
    [switch] $PublishGitHubRelease
)

$ErrorActionPreference = 'Stop'

function ConvertFrom-SecureValue([Security.SecureString] $Secure) {
    $ptr = [Runtime.InteropServices.Marshal]::SecureStringToGlobalAllocUnicode($Secure)
    try {
        return [Runtime.InteropServices.Marshal]::PtrToStringUni($ptr)
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeGlobalAllocUnicode($ptr)
    }
}

$repoRoot = Resolve-Path (Join-Path $PSScriptRoot '..')
$resolvedKeystore = [IO.Path]::GetFullPath($KeystorePath)
$repoPrefix = $repoRoot.Path.TrimEnd('\') + '\'
if ($resolvedKeystore.StartsWith($repoPrefix, [StringComparison]::OrdinalIgnoreCase)) {
    throw "Refusing to use a keystore inside the repository: $resolvedKeystore"
}

$javaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { Join-Path $env:ProgramFiles 'Android\Android Studio\jbr' }
$androidHome = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $HOME 'AppData\Local\Android\Sdk' }
$keytool = Join-Path $javaHome 'bin\keytool.exe'
$apksigner = Join-Path $androidHome 'build-tools\36.0.0\apksigner.bat'

if (-not (Test-Path $keytool)) { throw "keytool not found at $keytool. Install Android Studio or set JAVA_HOME." }
if (-not (Test-Path $apksigner)) { throw "apksigner not found at $apksigner. Install Build-Tools 36.0.0 or set ANDROID_HOME." }

$gradleFile = Join-Path $repoRoot 'app\build.gradle.kts'
$gradleText = Get-Content -Raw -Path $gradleFile
$versionNameMatch = [regex]::Match($gradleText, 'versionName\s*=\s*"([^"]+)"')
$versionCodeMatch = [regex]::Match($gradleText, 'versionCode\s*=\s*(\d+)')
if (-not $versionNameMatch.Success -or -not $versionCodeMatch.Success) {
    throw "Could not read versionName/versionCode from $gradleFile"
}
$versionName = $versionNameMatch.Groups[1].Value
$versionCode = $versionCodeMatch.Groups[1].Value
$tag = "v$versionName"

$env:JAVA_HOME = $javaHome
$env:ANDROID_HOME = $androidHome

$storePassPlain = $null
$keyPassPlain = $null

$prevKeystore = $env:CUELENS_KEYSTORE
$prevAlias = $env:CUELENS_KEY_ALIAS
$prevStorePass = $env:CUELENS_STORE_PASSWORD
$prevKeyPass = $env:CUELENS_KEY_PASSWORD

try {
    if (-not (Test-Path $resolvedKeystore)) {
        Write-Host "Creating new release keystore at: $resolvedKeystore"
        Write-Host "Back up this file and password safely! You MUST reuse the same key for all future updates." -ForegroundColor Yellow
        $keyDir = Split-Path -Parent $resolvedKeystore
        if (-not (Test-Path $keyDir)) { New-Item -ItemType Directory -Path $keyDir | Out-Null }

        & $keytool -genkeypair -v `
            -keystore $resolvedKeystore `
            -alias $KeyAlias `
            -keyalg RSA `
            -keysize 2048 `
            -validity 10000
        if ($LASTEXITCODE -ne 0) { throw 'Keystore creation failed.' }
    } else {
        Write-Host "Using existing release keystore: $resolvedKeystore (alias: $KeyAlias)"
    }

    $storeSecure = Read-Host 'Enter keystore password' -AsSecureString
    $storePassPlain = ConvertFrom-SecureValue $storeSecure
    if ([string]::IsNullOrEmpty($storePassPlain)) { throw 'Keystore password cannot be empty.' }

    $keySecure = Read-Host 'Enter key password (press Enter if same as keystore password)' -AsSecureString
    $keyPassPlain = ConvertFrom-SecureValue $keySecure
    if ([string]::IsNullOrEmpty($keyPassPlain)) { $keyPassPlain = $storePassPlain }

    $env:CUELENS_KEYSTORE = $resolvedKeystore
    $env:CUELENS_KEY_ALIAS = $KeyAlias
    $env:CUELENS_STORE_PASSWORD = $storePassPlain
    $env:CUELENS_KEY_PASSWORD = $keyPassPlain

    Write-Host "Building signed release APK for vena $versionName (versionCode $versionCode)..."
    Push-Location $repoRoot
    try {
        & .\gradlew.bat :app:assembleRelease
        if ($LASTEXITCODE -ne 0) { throw 'Gradle :app:assembleRelease failed.' }
    } finally {
        Pop-Location
    }

    $releaseDir = Join-Path $repoRoot 'app\build\outputs\apk\release'
    $signedApk = Join-Path $releaseDir 'app-release.apk'
    if (-not (Test-Path $signedApk)) { throw "Expected signed APK not found at $signedApk" }

    $namedApk = Join-Path $releaseDir "vena-$versionName.apk"
    Copy-Item -Path $signedApk -Destination $namedApk -Force

    Write-Host 'Verifying APK signature...'
    & $apksigner verify --verbose $namedApk
    if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed.' }

    $hash = (Get-FileHash -Path $namedApk -Algorithm SHA256).Hash
    $sizeMb = [math]::Round((Get-Item $namedApk).Length / 1MB, 2)

    $notes = @"
**vena $versionName** (``versionCode $versionCode``, Android 10+ / API 29+)

- **APK:** ``vena-$versionName.apk`` ($sizeMb MB)
- **SHA-256:** ``$hash``

### Upgrading
- If you already installed a previous **release** build signed with the same key, install this APK over it to keep your scripts and settings.
- If you previously installed a **debug** build, export important scripts via **Tools -> Export TXT** first, uninstall the debug app once, then install this release APK (recordings in ``Movies/CueLens`` remain in your gallery).
"@

    Write-Host ''
    Write-Host "Signed release ready: $namedApk ($sizeMb MB)" -ForegroundColor Green
    Write-Host "SHA-256: $hash"
    Write-Host ''

    if ($PublishGitHubRelease) {
        $gh = Get-Command gh -ErrorAction SilentlyContinue
        if (-not $gh) {
            throw 'GitHub CLI (gh) is not installed. Run: winget install --id GitHub.cli, then gh auth login.'
        }

        Push-Location $repoRoot
        try {
            $status = & git status --porcelain
            if ($status) {
                throw 'Working tree has uncommitted changes. Commit and push them before publishing a release.'
            }
            $existingTag = & git tag -l $tag
            if (-not $existingTag) {
                & git tag -a $tag -m "vena $versionName"
                if ($LASTEXITCODE -ne 0) { throw "Failed to create tag $tag" }
                & git push origin $tag
                if ($LASTEXITCODE -ne 0) { throw "Failed to push tag $tag" }
            }
            $notesFile = Join-Path $env:TEMP "vena-release-$versionName.md"
            Set-Content -Path $notesFile -Value $notes -Encoding UTF8
            try {
                & gh release create $tag $namedApk --title "vena $versionName" --notes-file $notesFile
                if ($LASTEXITCODE -ne 0) { throw 'gh release create failed.' }
            } finally {
                Remove-Item -Path $notesFile -Force -ErrorAction SilentlyContinue
            }
        } finally {
            Pop-Location
        }
    } else {
        Write-Host 'To publish on GitHub Releases:'
        Write-Host "  1. Open https://github.com/vikash11004/cuelens/releases/new"
        Write-Host "  2. Tag: $tag  |  Title: vena $versionName"
        Write-Host "  3. Upload: $namedApk"
        Write-Host '  4. Paste these release notes:'
        Write-Host ''
        Write-Host $notes
    }
} finally {
    $env:CUELENS_KEYSTORE = $prevKeystore
    $env:CUELENS_KEY_ALIAS = $prevAlias
    $env:CUELENS_STORE_PASSWORD = $prevStorePass
    $env:CUELENS_KEY_PASSWORD = $prevKeyPass
    $storePassPlain = $null
    $keyPassPlain = $null
}
