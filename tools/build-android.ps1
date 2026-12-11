param(
    [Parameter(Mandatory)]
    [string] $AndroidJar,

    [Parameter(Mandatory)]
    [string] $BuildTools,

    [string] $OutputPath
)

$ErrorActionPreference = 'Stop'
$project = Resolve-Path (Join-Path $PSScriptRoot '../android')
if (-not $OutputPath) {
    $OutputPath = Join-Path $project 'dist/Island-Android.apk'
}
$androidApi = (Resolve-Path -LiteralPath $AndroidJar).Path
$tools = (Resolve-Path -LiteralPath $BuildTools).Path
$output = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputPath)
$build = Join-Path ([System.IO.Path]::GetTempPath()) "island-android-$([guid]::NewGuid())"
$keys = Join-Path $env:LOCALAPPDATA 'IslandAndroid/signing'
$keyStore = Join-Path $keys 'island-android.p12'
$passwordStore = Join-Path $keys 'password.dpapi'

function Invoke-BuildCommand {
    param([string] $Command, [string[]] $Arguments)
    & $Command @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "$Command failed with exit code $LASTEXITCODE"
    }
}

New-Item -ItemType Directory -Path $build | Out-Null
try {
    New-Item -ItemType Directory -Force -Path $keys, (Split-Path -Parent $output) | Out-Null
    if ((Test-Path -LiteralPath $keyStore) -and -not (Test-Path -LiteralPath $passwordStore)) {
        throw "Signing key exists without its password file at $passwordStore"
    }
    if (-not (Test-Path -LiteralPath $passwordStore)) {
        $random = New-Object byte[] 32
        $generator = [System.Security.Cryptography.RandomNumberGenerator]::Create()
        try {
            $generator.GetBytes($random)
        } finally {
            $generator.Dispose()
        }
        [Convert]::ToBase64String($random) |
            ConvertTo-SecureString -AsPlainText -Force |
            ConvertFrom-SecureString |
            Set-Content -LiteralPath $passwordStore
    }
    $secure = Get-Content -LiteralPath $passwordStore | ConvertTo-SecureString
    $password = [System.Net.NetworkCredential]::new('', $secure).Password
    $env:ISLAND_APK_SIGNING_PASSWORD = $password
    if (-not (Test-Path -LiteralPath $keyStore)) {
        Invoke-BuildCommand keytool @(
            '-genkeypair', '-alias', 'island-android', '-keyalg', 'RSA', '-keysize', '3072',
            '-validity', '10000', '-dname', 'CN=Rafa Stuff Rooms Island', '-storetype', 'PKCS12',
            '-keystore', $keyStore, '-storepass:env', 'ISLAND_APK_SIGNING_PASSWORD'
        )
    }

    $classes = Join-Path $build 'classes'
    $resources = Join-Path $build 'resources.zip'
    $classJar = Join-Path $build 'classes.jar'
    $unsigned = Join-Path $build 'unsigned.apk'
    $aligned = Join-Path $build 'aligned.apk'
    $signed = Join-Path $build 'signed.apk'
    New-Item -ItemType Directory -Path $classes | Out-Null
    $sources = @(Get-ChildItem -LiteralPath (Join-Path $project 'src') -Recurse -File -Filter '*.java' |
        Select-Object -ExpandProperty FullName)

    $aapt = Join-Path $tools 'aapt2.exe'
    Invoke-BuildCommand $aapt @('compile', '--dir', (Join-Path $project 'res'), '-o', $resources)
    Invoke-BuildCommand $aapt @(
        'link', '-I', $androidApi, '--manifest', (Join-Path $project 'AndroidManifest.xml'),
        '-o', $unsigned, $resources
    )
    Invoke-BuildCommand javac (@('-encoding', 'UTF-8', '--release', '8',
        '-classpath', $androidApi, '-d', $classes) + $sources)
    Invoke-BuildCommand jar @('--create', '--file', $classJar, '-C', $classes, '.')
    Invoke-BuildCommand (Join-Path $tools 'd8.bat') @('--lib', $androidApi, '--min-api', '29',
        '--output', $build, $classJar)
    Invoke-BuildCommand jar @('--update', '--file', $unsigned, '-C', $build, 'classes.dex')
    Invoke-BuildCommand (Join-Path $tools 'zipalign.exe') @('-f', '4', $unsigned, $aligned)
    $signer = Join-Path $tools 'apksigner.bat'
    Invoke-BuildCommand $signer @(
        'sign', '--ks', $keyStore, '--ks-key-alias', 'island-android',
        '--ks-pass', 'env:ISLAND_APK_SIGNING_PASSWORD', '--out', $signed, $aligned
    )
    Invoke-BuildCommand $signer @('verify', '--min-sdk-version', '29', '--verbose', $signed)
    Copy-Item -LiteralPath $signed -Destination $output -Force
    Write-Output $output
} finally {
    Remove-Item Env:ISLAND_APK_SIGNING_PASSWORD -ErrorAction SilentlyContinue
    # The path was created here, under the system temporary directory.
    $resolvedBuild = (Resolve-Path -LiteralPath $build).Path
    $temp = [System.IO.Path]::GetFullPath([System.IO.Path]::GetTempPath())
    if ($resolvedBuild.StartsWith($temp, [System.StringComparison]::OrdinalIgnoreCase) -and
        (Split-Path -Leaf $resolvedBuild) -match '^island-android-[0-9a-f-]{36}$') {
        Remove-Item -LiteralPath $resolvedBuild -Recurse -Force
    }
}
