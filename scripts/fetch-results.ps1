# T-105: collect JUnit XML + HTML reports from the last Gradle test run into artifacts/test-results
# and print a pass/fail summary (no test may be skipped).
#
#   .\scripts\fetch-results.ps1                 # unit + instrumented results that exist locally
#   .\scripts\fetch-results.ps1 -Suite unit
#   .\scripts\fetch-results.ps1 -Run unit       # run :app:testDebugUnitTest first
#   .\scripts\fetch-results.ps1 -Suite instrumented -Run
#
# Instrumented XML lives in app\build\outputs\androidTest-results\connected\debug; unit XML lives in
# app\build\test-results\testDebugUnitTest. No SDK path is needed here (pure Gradle output).

param(
    [ValidateSet('all', 'unit', 'instrumented')]
    [string]$Suite = 'all',
    [switch]$Run
)

. "$PSScriptRoot\common.ps1"

$root = Get-StempelRepoRoot
if ($Run -and $Suite -eq 'unit') { Invoke-StempelGradle ':app:testDebugUnitTest' '--console=plain' }
if ($Run -and $Suite -eq 'instrumented') { Invoke-StempelGradle ':app:connectedDebugAndroidTest' '--console=plain' }
if ($Run -and $Suite -eq 'all') {
    Invoke-StempelGradle ':app:testDebugUnitTest' '--console=plain'
    Invoke-StempelGradle ':app:connectedDebugAndroidTest' '--console=plain'
}

$outDir = Join-Path $root 'artifacts\test-results'
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

$sets = @()
if ($Suite -in 'all', 'unit') {
    $sets += [pscustomobject]@{
        Name = 'unit'
        Xml  = Join-Path $root 'app\build\test-results\testDebugUnitTest'
        Html = Join-Path $root 'app\build\reports\tests\testDebugUnitTest'
    }
}
if ($Suite -in 'all', 'instrumented') {
    $sets += [pscustomobject]@{
        Name = 'instrumented'
        Xml  = Join-Path $root 'app\build\outputs\androidTest-results\connected\debug'
        Html = Join-Path $root 'app\build\reports\androidTests\connected\debug'
    }
}

$grandTotal = 0; $grandBad = 0; $grandSkipped = 0
foreach ($set in $sets) {
    $dest = Join-Path $outDir $set.Name
    if (Test-Path $dest) { Remove-Item -Recurse -Force $dest }
    if (-not (Test-Path $set.Xml)) {
        Write-Host "[$($set.Name)] no results found at $($set.Xml)"
        continue
    }
    New-Item -ItemType Directory -Force -Path $dest | Out-Null
    $xmlFiles = @(Get-ChildItem -Path $set.Xml -Filter '*.xml' -File)
    $total = 0; $failed = 0; $errors = 0; $skipped = 0
    foreach ($xf in $xmlFiles) {
        Copy-Item $xf.FullName (Join-Path $dest $xf.Name) -Force
        $doc = [xml](Get-Content -LiteralPath $xf.FullName)
        foreach ($ts in @($doc.testsuites.testsuite | Where-Object { $_ })) {
            $total += [int]$ts.tests; $failed += [int]$ts.failures; $errors += [int]$ts.errors; $skipped += [int]$ts.skipped
        }
        if (-not $doc.testsuites) {
            $ts = $doc.testsuite
            $total += [int]$ts.tests; $failed += [int]$ts.failures; $errors += [int]$ts.errors; $skipped += [int]$ts.skipped
        }
        $doc.SelectNodes('//testcase[failure or error]') | ForEach-Object {
            $node = $_.SelectSingleNode('*[self::failure or self::error]')
            Write-Host "  FAIL $($_.GetAttribute('classname'))::$($_.GetAttribute('name')) :: $(($node.InnerText -split "`n")[0])"
        }
    }
    if (Test-Path $set.Html) { Copy-Item $set.Html (Join-Path $dest 'html') -Recurse -Force }
    Write-Host ("[{0}] tests={1} failures={2} errors={3} skipped={4}  (copied to {5})" -f $set.Name, $total, $failed, $errors, $skipped, $dest)
    $grandTotal += $total; $grandBad += $failed + $errors; $grandSkipped += $skipped
}

Write-Host ("TOTAL tests={0} failed={1} skipped={2}" -f $grandTotal, $grandBad, $grandSkipped)
if ($grandBad -gt 0) { exit 1 }
