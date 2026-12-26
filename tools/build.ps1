param(
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$GradleArgs
)

$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$env:GRADLE_USER_HOME = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { 'D:\AndroidCaches\gradle' }

if (-not $env:JAVA_HOME) {
    $jdk = 'C:\Users\26775\.jdks\openjdk-24.0.1'
    if (Test-Path $jdk) { $env:JAVA_HOME = $jdk }
}

if ($GradleArgs.Count -eq 0) { $GradleArgs = @('verify', 'lint') }

$logDir = Join-Path $root 'tmp\logs'
New-Item -ItemType Directory -Force -Path $logDir | Out-Null
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$log = Join-Path $logDir ("gradle-$stamp.log")

Write-Host "GRADLE_USER_HOME=$env:GRADLE_USER_HOME"
Write-Host "JAVA_HOME=$env:JAVA_HOME"
Write-Host "Log: $log"

Push-Location $root
try {
    & (Join-Path $root 'gradlew.bat') @GradleArgs 2>&1 | Tee-Object -FilePath $log
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
