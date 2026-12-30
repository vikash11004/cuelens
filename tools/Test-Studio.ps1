# Runs only against two explicit disposable emulators with CueLens debug and test APKs installed.
[CmdletBinding()]
param(
    [Parameter(Mandatory)][ValidatePattern('^emulator-[0-9]+$')][string]$Camera,
    [Parameter(Mandatory)][ValidatePattern('^emulator-[0-9]+$')][string]$Reader,
    [switch]$SyntheticRecording
)
$ErrorActionPreference = 'Stop'
if ($Camera -eq $Reader) { throw 'Choose two different emulators.' }
$adb = (Get-Command adb.exe -CommandType Application).Source
$logs = Join-Path (Split-Path $PSScriptRoot) 'build'
New-Item -ItemType Directory -Path $logs -Force | Out-Null
$run = [Guid]::NewGuid().ToString('N')

function Start-StudioCheck([string]$Serial, [string]$Side) {
    $path = Join-Path $logs "$run-$Side.log"
    $test = if ($SyntheticRecording) { "RemoteCaptureTest -e synthetic yes -e allowTestRecording yes" } else { "StudioDeviceTest#twoInstallations" }
    $arguments = "-s $Serial shell am instrument -w -e class app.cuelens.$test -e side $Side app.cuelens.test/androidx.test.runner.AndroidJUnitRunner"
    Start-Process -FilePath $adb -ArgumentList $arguments -WindowStyle Hidden -PassThru -RedirectStandardOutput $path -RedirectStandardError "$path.err"
}

foreach ($serial in @($Camera, $Reader)) {
    if ((& $adb -s $serial get-state) -ne 'device') { throw "Unavailable emulator $serial" }
    if ((& $adb -s $serial shell pm path app.cuelens.test) -notlike 'package:*') { throw "Missing test APK on $serial" }
}

$cameraTest = Start-StudioCheck $Camera 'camera'
$readerTest = Start-StudioCheck $Reader 'reader'
$deadline = (Get-Date).AddSeconds(65)
try {
    # The private, disposable test-only files model an out-of-band QR and identity comparison.
    # Never print the values or pass them as command-line arguments.
    do {
        Start-Sleep -Seconds 2
        $offer = & $adb -s $Camera exec-out run-as app.cuelens cat cache/test-offer
        $key = & $adb -s $Reader exec-out run-as app.cuelens cat cache/test-offer
        $ready = $offer -cmatch '^CL1\|[0-9.:]+\|[A-F0-9]{32}\|[0-9]{10}$' -and $key -cmatch '^[A-F0-9]{32}$'
    } until ($ready -or (Get-Date) -gt $deadline -or $cameraTest.HasExited -or $readerTest.HasExited)
    if (!$ready) {
        foreach ($process in @($cameraTest, $readerTest)) {
            if ($process.HasExited) { Write-Warning "ADB instrumentation exited with code $($process.ExitCode)." }
        }
        throw "No invitation. Inspect build/$run-*.log and *.log.err for this run."
    }
    $key | & $adb -s $Camera shell run-as app.cuelens tee cache/test-peer | Out-Null
    $offer | & $adb -s $Reader shell run-as app.cuelens tee cache/test-peer | Out-Null
} finally {
    $offer = $null
    $key = $null
}
foreach ($process in @($cameraTest, $readerTest)) {
    if (!$process.WaitForExit(180000)) { throw "Instrumentation timeout. Inspect logs for run $run" }
    $process.WaitForExit() # Flush asynchronous stdout and stderr before reading the results.
}
# Let Android finish stopping the instrumentation process before the next role swap.
Start-Sleep -Seconds 3
foreach ($side in @('camera','reader')) {
    $result = Get-Content -Raw (Join-Path $logs "$run-$side.log")
    Write-Output $result
    if ($result -notmatch 'OK \(1 test\)') { throw "The $side test failed." }
    if ($SyntheticRecording -and $result -notmatch 'studio capture passed') { throw "Test did not complete. Inspect logs for run $run" }
    if (!$SyntheticRecording -and $side -eq 'reader' -and $result -notmatch 'mDNS endpoint match = true') {
        Write-Warning 'Automatic discovery did not match within eight seconds. Check the network multicast policy.'
    }
}
