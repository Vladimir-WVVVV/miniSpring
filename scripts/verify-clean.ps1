param(
    [string]$OutputRoot = [System.IO.Path]::GetTempPath()
)

$ErrorActionPreference = 'Stop'
$projectRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$outputBase = [System.IO.Path]::GetFullPath($OutputRoot)
if ($outputBase -eq $projectRoot -or $outputBase.StartsWith($projectRoot + [System.IO.Path]::DirectorySeparatorChar, [System.StringComparison]::OrdinalIgnoreCase)) {
    throw 'OutputRoot must be outside the project to avoid recursively copying verification output.'
}
$runName = 'minispring-stage0-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '-' + [guid]::NewGuid().ToString('N').Substring(0, 8)
$runRoot = Join-Path $outputBase $runName
$cleanRoot = Join-Path $runRoot 'source'
New-Item -ItemType Directory -Path $cleanRoot -Force | Out-Null

# Include uncommitted stage-zero sources, but never copy Git state or build products.
foreach ($file in Get-ChildItem -LiteralPath $projectRoot -Recurse -File -Force) {
    $relative = [System.IO.Path]::GetRelativePath($projectRoot, $file.FullName)
    if ($relative -match '(^|[\\/])(\.git|target|\.verification|\.idea|\.vscode)([\\/]|$)') {
        continue
    }
    $destination = Join-Path $cleanRoot $relative
    New-Item -ItemType Directory -Path (Split-Path -Parent $destination) -Force | Out-Null
    Copy-Item -LiteralPath $file.FullName -Destination $destination
}

$originalHashes = Get-ChildItem -LiteralPath $cleanRoot -Recurse -File | ForEach-Object {
    [pscustomobject]@{
        Path = [System.IO.Path]::GetRelativePath($cleanRoot, $_.FullName)
        SHA256 = (Get-FileHash -LiteralPath $_.FullName -Algorithm SHA256).Hash
    }
}
$originalHashes | Export-Csv -LiteralPath (Join-Path $runRoot 'source-manifest.csv') -Encoding utf8

Push-Location -LiteralPath $cleanRoot
try {
    & java -version 2>&1 | Tee-Object -FilePath (Join-Path $runRoot 'java-version.log')
    & mvn -version 2>&1 | Tee-Object -FilePath (Join-Path $runRoot 'maven-version.log')
    & mvn -B -ntp clean verify 2>&1 | Tee-Object -FilePath (Join-Path $runRoot 'clean-verify.log')
    $verifyExit = $LASTEXITCODE
    if ($verifyExit -ne 0) {
        throw "mvn clean verify failed (exit $verifyExit). Evidence: $runRoot"
    }
    & mvn -B -ntp dependency:tree '-DoutputFile=target/dependency-tree.txt' '-DoutputType=text' 2>&1 |
        Tee-Object -FilePath (Join-Path $runRoot 'dependency-tree.log')
    $dependencyExit = $LASTEXITCODE
    if ($dependencyExit -ne 0) {
        throw "dependency:tree failed (exit $dependencyExit). Evidence: $runRoot"
    }
}
finally {
    Pop-Location
    Write-Output "Evidence directory: $runRoot"
}

$reports = @(Get-ChildItem -LiteralPath $cleanRoot -Recurse -File -Filter 'TEST-*.xml' |
    Where-Object { $_.Directory.Name -eq 'surefire-reports' })
if (-not $reports) {
    throw 'No JUnit XML reports found; build success alone is insufficient.'
}
$summary = @(foreach ($report in $reports) {
    [xml]$xml = Get-Content -LiteralPath $report.FullName -Raw
    [pscustomobject]@{
        Suite = $xml.testsuite.name
        Tests = [int]$xml.testsuite.tests
        Failures = [int]$xml.testsuite.failures
        Errors = [int]$xml.testsuite.errors
        Skipped = [int]$xml.testsuite.skipped
    }
})
$summary | ConvertTo-Json -Depth 3 | Set-Content -LiteralPath (Join-Path $runRoot 'test-summary.json') -Encoding utf8
$summary | Format-Table -AutoSize
$totalTests = ($summary | Measure-Object -Property Tests -Sum).Sum
$totalFailures = ($summary | Measure-Object -Property Failures -Sum).Sum
$totalErrors = ($summary | Measure-Object -Property Errors -Sum).Sum
$totalSkipped = ($summary | Measure-Object -Property Skipped -Sum).Sum
Write-Output "Observed test results: Tests=$totalTests, Failures=$totalFailures, Errors=$totalErrors, Skipped=$totalSkipped."
Write-Output 'These counts describe the reports from this run; requirement coverage must be checked against the executed cases.'
