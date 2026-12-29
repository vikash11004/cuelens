# Run only on a dedicated test device. Each sample force-stops CueLens.
[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [ValidatePattern('^[a-zA-Z0-9_.:-]+$')]
    [string] $Serial,
    [ValidateRange(1, 30)]
    [int] $Samples = 5
)

$ErrorActionPreference = 'Stop'
$device = & adb -s $Serial get-state
if ($LASTEXITCODE -ne 0 -or $device -ne 'device') { throw 'Select an authorized test device.' }
$results = foreach ($sample in 1..$Samples) {
    & adb -s $Serial shell am force-stop app.cuelens
    if ($LASTEXITCODE -ne 0) { throw 'Could not stop the previous test process.' }
    Start-Sleep -Milliseconds 500
    $output = & adb -s $Serial shell am start -W -n app.cuelens/.MainActivity
    $status = [regex]::Match(($output -join "`n"), '(?m)^Status:\s*(\S+)').Groups[1].Value
    $elapsed = [regex]::Match(($output -join "`n"), '(?m)^TotalTime:\s*(\d+)')
    $passed = $LASTEXITCODE -eq 0 -and $status -eq 'ok' -and $elapsed.Success
    [pscustomobject]@{
        Sample = $sample
        Status = if ($status) { $status } else { 'unknown' }
        InitialDisplayMs = if ($passed) { [int] $elapsed.Groups[1].Value } else { $null }
    }
    Start-Sleep -Seconds 2
}
$results
if ($results | Where-Object { $null -eq $_.InitialDisplayMs }) {
    throw 'At least one launch did not return a display time. Retain failures in the report.'
}
