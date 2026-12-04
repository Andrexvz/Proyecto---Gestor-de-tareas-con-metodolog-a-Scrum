# Offline persistence regression. Does not load keys or call any network service.
#requires -Version 5.1
$ErrorActionPreference = 'Stop'
$tokens = $null
$parseErrors = $null
$source = Join-Path $PSScriptRoot 'Test-GeminiLive.ps1'
$ast = [Management.Automation.Language.Parser]::ParseFile($source, [ref]$tokens, [ref]$parseErrors)
if ($parseErrors.Count) { throw 'Live probe syntax failed' }
$function = $ast.Find({ param($node)
    $node -is [Management.Automation.Language.FunctionDefinitionAst] -and $node.Name -eq 'Save-GeminiEvidence'
}, $true)
if ($null -eq $function) { throw 'Evidence writer missing' }
# Load only the writer, never the live script body or its HTTP/key functions.
. ([scriptblock]::Create($function.Extent.Text))
$directory = Join-Path $PSScriptRoot ('../.p0-verification/gemini-evidence-tests/' + [Guid]::NewGuid().ToString('N'))
$null = New-Item -ItemType Directory -Path $directory -Force
$reportPath = Join-Path $directory 'report.json'
$runReportPath = Join-Path $directory 'report-test-run.json'
$report = [ordered]@{ updatedAtUtc = ''; verifiedModels = @(); checks = @(); pendingOperation = $null; status = 'INCOMPLETE' }
Save-GeminiEvidence
$first = Get-Content -Raw -LiteralPath $reportPath | ConvertFrom-Json
if (@($first.verifiedModels).Count -ne 0) { throw 'Empty run marked verified' }
foreach ($operation in @('generateContent', 'streamGenerateContent')) {
    $report.checks += @{ model = 'gemini-3.5-flash-lite'; operation = $operation; httpStatus = 200; markerMatched = $true }
}
Save-GeminiEvidence
$checkpoint = Get-Content -Raw -LiteralPath $reportPath | ConvertFrom-Json
if (@($checkpoint.verifiedModels).Count -ne 1 -or $checkpoint.verifiedModels[0] -ne 'gemini-3.5-flash-lite') { throw 'Successful pair not preserved' }
$report.pendingOperation = @{ model = 'gemini-3.8-flash'; operation = 'streamGenerateContent' }
$report.status = 'FAILED_OR_INCOMPLETE'
Save-GeminiEvidence
$latest = Get-Content -Raw -LiteralPath $reportPath | ConvertFrom-Json
$perRun = Get-Content -Raw -LiteralPath $runReportPath | ConvertFrom-Json
if ($latest.verifiedModels[0] -ne 'gemini-3.5-flash-lite' -or $latest.pendingOperation.operation -ne 'streamGenerateContent') { throw 'Later failure discarded prior success' }
if ((Get-FileHash $reportPath).Hash -ne (Get-FileHash $runReportPath).Hash) { throw 'Latest and per-run evidence diverged' }
if (@(Get-ChildItem -LiteralPath $directory -Filter '*.tmp').Count -ne 0) { throw 'Temporary write file left behind' }
'PASS: syntax, empty run, successful pair checkpoint, later failure retention, identical valid JSON snapshots, temporary-file cleanup. OFFLINE ONLY.'
