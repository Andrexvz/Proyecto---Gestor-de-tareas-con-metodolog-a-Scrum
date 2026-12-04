#requires -Version 5.1
<#
Run in your own terminal, never with a key as a command-line argument.
Only use -FreeTierConfirmed after checking that this key's project is Free Tier.
No environment files, key files, transcripts or raw responses are written.
Candidates have Standard Free Tier pricing in the official pricing page on 2026-12-04:
https://aistudio.google.com/docs/pricing
ListModels alone cannot establish billing status or usable quota.
#>
[CmdletBinding()]
param([switch]$FreeTierConfirmed)

$ErrorActionPreference = 'Stop'
$VerbosePreference = 'SilentlyContinue'
$DebugPreference = 'SilentlyContinue'
if (-not $FreeTierConfirmed) {
    throw 'Check that the API key project is Free Tier (no paid tier), then run with -FreeTierConfirmed. Do not enable billing.'
}
Add-Type -AssemblyName System.Net.Http
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$reportDirectory = Join-Path $PSScriptRoot '../.p0-verification/gemini-live'
$null = New-Item -ItemType Directory -Force -Path $reportDirectory
$reportPath = Join-Path $reportDirectory 'report.json'
$runId = [DateTime]::UtcNow.ToString('yyyyMMddTHHmmssfffZ') + '-' + [Guid]::NewGuid().ToString('N')
$runReportPath = Join-Path $reportDirectory ('report-' + $runId + '.json')
# Preserve previous evidence before replacing the latest-report pointer.
if (Test-Path -LiteralPath $reportPath) {
    Copy-Item -LiteralPath $reportPath -Destination (Join-Path $reportDirectory ('report-before-' + $runId + '.json'))
}
$report = [ordered]@{
    runId = $runId
    timestampUtc = [DateTime]::UtcNow.ToString('o')
    updatedAtUtc = [DateTime]::UtcNow.ToString('o')
    completedAtUtc = $null
    scope = 'Direct Gemini API; NOT production acceptance'
    freeTierConfirmedByOperator = $true
    catalogComplete = $false
    catalog = @()
    checks = @()
    verifiedModels = @()
    status = 'INCOMPLETE'
    pendingOperation = $null
    failure = $null
}
$handler = New-Object System.Net.Http.HttpClientHandler
$handler.AllowAutoRedirect = $false
$client = New-Object System.Net.Http.HttpClient($handler)
$client.Timeout = [TimeSpan]::FromSeconds(90)
$secureKey = $null
$plainKey = $null
$pointer = [IntPtr]::Zero

function Save-GeminiEvidence {
    $report.updatedAtUtc = [DateTime]::UtcNow.ToString('o')
    $report.verifiedModels = @(@('gemini-3.5-flash-lite', 'gemini-3.8-flash') | Where-Object {
        $candidateModel = $_
        $passed = @($report.checks | Where-Object {
            $_.model -eq $candidateModel -and $_.httpStatus -eq 200 -and $_.markerMatched -eq $true
        })
        @($passed | Where-Object { $_.operation -eq 'generateContent' }).Count -gt 0 -and
            @($passed | Where-Object { $_.operation -eq 'streamGenerateContent' }).Count -gt 0
    })
    $json = $report | ConvertTo-Json -Depth 8
    # Native same-directory moves; no partial JSON is exposed to readers.
    foreach ($destination in @($runReportPath, $reportPath)) {
        $temporary = $destination + '.tmp'
        [IO.File]::WriteAllText($temporary, $json, (New-Object Text.UTF8Encoding($false)))
        Move-Item -LiteralPath $temporary -Destination $destination -Force
    }
}

function Invoke-GeminiRequest {
    param([string]$Path, [string]$Body)
    # All paths are generated internally; credentials never enter URLs.
    $method = if ($Body) { [Net.Http.HttpMethod]::Post } else { [Net.Http.HttpMethod]::Get }
    $request = New-Object System.Net.Http.HttpRequestMessage($method, ('https://generativelanguage.googleapis.com/v1beta/' + $Path))
    $response = $null
    try {
        if ($Body) {
            $request.Content = New-Object System.Net.Http.StringContent($Body, [Text.Encoding]::UTF8, 'application/json')
        }
        $response = $client.SendAsync($request).GetAwaiter().GetResult()
        $raw = $response.Content.ReadAsStringAsync().GetAwaiter().GetResult()
        return @{ status = [int]$response.StatusCode; body = $raw }
    } finally {
        if ($null -ne $response) { $response.Dispose() }
        $request.Dispose()
    }
}

try {
    $secureKey = Read-Host 'GEMINI_API_KEY (hidden; memory only)' -AsSecureString
    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secureKey)
    $plainKey = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    if ([string]::IsNullOrWhiteSpace($plainKey)) { throw 'Empty key' }
    $client.DefaultRequestHeaders.Add('x-goog-api-key', $plainKey.Trim())
    $plainKey = $null
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
    $pointer = [IntPtr]::Zero

    Save-GeminiEvidence

    $pageToken = ''
    for ($page = 0; $page -lt 10; $page++) {
        $path = 'models?pageSize=100'
        if ($pageToken) { $path += '&pageToken=' + [Uri]::EscapeDataString($pageToken) }
        $report.pendingOperation = @{ operation = 'ListModels'; page = $page }
        Save-GeminiEvidence
        $response = Invoke-GeminiRequest -Path $path
        $report.checks += @{ operation = 'ListModels'; httpStatus = $response.status }
        $report.pendingOperation = $null
        Save-GeminiEvidence
        if ($response.status -ne 200) { throw 'Catalog unavailable' }
        $catalogPage = $response.body | ConvertFrom-Json
        foreach ($model in $catalogPage.models) {
            # Only identifiers and method names, never arbitrary response text.
            if ($model.name -cmatch '^models/[a-zA-Z0-9._-]+$') {
                $report.catalog += @{
                    name = $model.name
                    generateContent = @($model.supportedGenerationMethods) -contains 'generateContent'
                }
            }
        }
        $pageToken = $catalogPage.nextPageToken
        if (-not $pageToken) { $report.catalogComplete = $true; break }
    }
    if (-not $report.catalogComplete) { throw 'Catalog pagination limit' }
    # Metadata lookup only: diagnose the deployed default without generating
    # against a legacy alias that might redirect to a differently priced model.
    $report.pendingOperation = @{ operation = 'GetModel'; model = 'gemini-2.5-flash' }
    Save-GeminiEvidence
    $legacy = Invoke-GeminiRequest -Path 'models/gemini-2.5-flash'
    $report.checks += @{ model = 'gemini-2.5-flash'; operation = 'GetModel'; httpStatus = $legacy.status }
    $report.pendingOperation = $null
    Save-GeminiEvidence
    $legacy = $null
    $payload = @{
        contents = @(@{ role = 'user'; parts = @(@{ text = 'Reply with exactly AGILE_VELOCITY_OK and nothing else.' }) })
        generationConfig = @{ temperature = 0.4; maxOutputTokens = 750 }
    } | ConvertTo-Json -Depth 8 -Compress
    $stopRequests = $false
    foreach ($candidate in @('gemini-3.5-flash-lite', 'gemini-3.8-flash')) {
        if ($stopRequests) { break }
        $listed = @($report.catalog | Where-Object { $_.name -eq ('models/' + $candidate) -and $_.generateContent }).Count -gt 0
        if (-not $listed) {
            $report.checks += @{ model = $candidate; operation = 'eligibility'; result = 'NOT_LISTED_FOR_GENERATION' }
            Save-GeminiEvidence
            continue
        }
        foreach ($operation in @('generateContent', 'streamGenerateContent')) {
            $path = 'models/' + $candidate + ':' + $operation
            if ($operation -eq 'streamGenerateContent') { $path += '?alt=sse' }
            $report.pendingOperation = @{ operation = $operation; model = $candidate }
            Save-GeminiEvidence
            $timer = [Diagnostics.Stopwatch]::StartNew()
            $response = Invoke-GeminiRequest -Path $path -Body $payload
            $timer.Stop()
            $check = [ordered]@{ model = $candidate; operation = $operation; httpStatus = $response.status; elapsedMs = $timer.ElapsedMilliseconds; textReceived = $false; markerMatched = $false; sseEvents = 0; finishReason = 'UNKNOWN' }
            if ($response.status -eq 200) {
                $chunks = @()
                if ($operation -eq 'streamGenerateContent') {
                    foreach ($line in ($response.body -split "`n")) {
                        if ($line.StartsWith('data:')) {
                            $data = $line.Substring(5).Trim()
                            if ($data -and $data -ne '[DONE]') { $chunks += ($data | ConvertFrom-Json) }
                        }
                    }
                    $check.sseEvents = $chunks.Count
                } else { $chunks = @(($response.body | ConvertFrom-Json)) }
                $answer = ''
                foreach ($chunk in $chunks) {
                    if (-not $chunk.candidates -or @($chunk.candidates).Count -eq 0) { continue }
                    foreach ($part in $chunk.candidates[0].content.parts) {
                        if (-not $part.thought -and $part.text) { $answer += $part.text }
                    }
                    $finish = $chunk.candidates[0].finishReason
                    if ($finish -in @('STOP', 'MAX_TOKENS', 'SAFETY', 'RECITATION', 'OTHER', 'BLOCKLIST', 'PROHIBITED_CONTENT')) { $check.finishReason = $finish }
                }
                $check.textReceived = -not [string]::IsNullOrWhiteSpace($answer)
                $check.markerMatched = $answer.Trim() -ceq 'AGILE_VELOCITY_OK'
                $answer = $null
            }
            $report.checks += $check
            $report.pendingOperation = $null
            Save-GeminiEvidence
            Write-Host ($candidate + ' ' + $operation + ': HTTP ' + $check.httpStatus + '; marker=' + $check.markerMatched)
            if ($response.status -in @(401, 403, 429)) { $stopRequests = $true; break }
            if ($response.status -ne 200) { break }
        }
    }
    $report.status = 'PROBES_FINISHED_NOT_PRODUCTION_GO'
} catch {
    # Do not emit exception objects: HTTP libraries may retain request details.
    $report.status = 'FAILED_OR_INCOMPLETE'
    $exception = $_.Exception
    while ($null -ne $exception.InnerException) { $exception = $exception.InnerException }
    $category = if ($exception -is [OperationCanceledException]) { 'TIMEOUT_OR_CANCELLED' }
        elseif ($exception -is [Net.Http.HttpRequestException]) { 'TRANSPORT_ERROR' }
        else { 'PROBE_OR_EVIDENCE_ERROR' }
    $report.failure = @{ category = $category; operation = $report.pendingOperation }
    $exception = $null
    Write-Host 'Probe incomplete. Only sanitized evidence will be written; no automatic retry.'
} finally {
    if ($pointer -ne [IntPtr]::Zero) { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer) }
    $plainKey = $null
    if ($null -ne $secureKey) { $secureKey.Dispose() }
    $client.DefaultRequestHeaders.Clear()
    $client.Dispose()
    $handler.Dispose()
    $response = $null
    $chunks = $null
    $report.completedAtUtc = [DateTime]::UtcNow.ToString('o')
    try { Save-GeminiEvidence } catch {
        Write-Host 'Evidence could not be saved. Previous checkpoints may remain; do not treat this run as complete.'
        exit 1
    }
    Write-Host ('Sanitized evidence: ' + [IO.Path]::GetFullPath($reportPath))
}
if ($report.status -eq 'FAILED_OR_INCOMPLETE') { exit 1 }
