param(
    [switch]$KeepBuilds
)

$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$env:GRADLE_USER_HOME = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { 'D:\AndroidCaches\gradle' }

# Root build logs are always disposable.
$logs = @(Get-ChildItem -LiteralPath $root -File -Filter '*.log' -Force -ErrorAction SilentlyContinue)
$logs | Remove-Item -Force -ErrorAction SilentlyContinue

# tmp/ is machine-local scratch; keep only its tracked README.
$tmp = Join-Path $root 'tmp'
New-Item -ItemType Directory -Force -Path $tmp | Out-Null
Get-ChildItem -LiteralPath $tmp -Force -ErrorAction SilentlyContinue |
    Where-Object { $_.Name -ne 'README.md' } |
    Remove-Item -Recurse -Force -ErrorAction SilentlyContinue

# Never remove artifacts/ — that is the deliberate local release archive.
if (-not $KeepBuilds) {
    $jdk = 'C:\Users\26775\.jdks\openjdk-24.0.1'
    if (Test-Path $jdk) { $env:JAVA_HOME = $jdk }
    Push-Location $root
    try {
        & (Join-Path $root 'gradlew.bat') clean --console=plain
    } finally {
        Pop-Location
    }
    $rootBuild = Join-Path $root 'build'
    if (Test-Path $rootBuild) { Remove-Item -LiteralPath $rootBuild -Recurse -Force }
}

Write-Host "Clean done. Root logs removed: $($logs.Count). tmp/ reset. Build outputs: $(if ($KeepBuilds) { 'kept' } else { 'cleaned' })."
