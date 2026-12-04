# Dot-source this file in the terminal that will start Spring:
# . ./scripts/Import-LocalEnv.ps1
param([string]$Path = (Join-Path $PSScriptRoot '../.env.local'))
$ErrorActionPreference = 'Stop'
if (-not (Test-Path -LiteralPath $Path -PathType Leaf)) {
    throw 'Create .env.local from .env.example and configure it locally first.'
}
foreach ($line in [IO.File]::ReadAllLines((Resolve-Path -LiteralPath $Path))) {
    $trimmed = $line.Trim()
    if (-not $trimmed -or $trimmed.StartsWith('#')) { continue }
    if ($trimmed -notmatch '^([A-Z][A-Z0-9_]*)=(.*)$') {
        throw 'Invalid environment line. Expected KEY=value; values are never executed.'
    }
    $name = $Matches[1]
    $value = $Matches[2].Trim()
    if (($value.StartsWith('"') -and $value.EndsWith('"')) -or
        ($value.StartsWith("'") -and $value.EndsWith("'"))) {
        $value = $value.Substring(1, $value.Length - 2)
    }
    [Environment]::SetEnvironmentVariable($name, $value, 'Process')
}
Write-Host 'Local environment loaded into this terminal; no values displayed.'
