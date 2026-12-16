[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [string]$Path,

    [Parameter(Mandatory)]
    [string]$Branch,

    [string]$BaseRef = 'HEAD'
)

$ErrorActionPreference = 'Stop'

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$targetPath = [System.IO.Path]::GetFullPath($Path)

Push-Location $repoRoot
try {
    $branchExists = $false
    git show-ref --verify --quiet "refs/heads/$Branch"
    if ($LASTEXITCODE -eq 0) {
        $branchExists = $true
    }

    if ($branchExists) {
        git -c core.longpaths=true worktree add $targetPath $Branch
    } else {
        git -c core.longpaths=true worktree add -b $Branch $targetPath $BaseRef
    }
    if ($LASTEXITCODE -ne 0) {
        throw "Could not create git worktree at $targetPath."
    }

    $localProperties = Join-Path $repoRoot 'local.properties'
    $targetLocalProperties = Join-Path $targetPath 'local.properties'
    if ((Test-Path -LiteralPath $localProperties -PathType Leaf) -and -not (Test-Path -LiteralPath $targetLocalProperties -PathType Leaf)) {
        Copy-Item -LiteralPath $localProperties -Destination $targetLocalProperties
    }

    Write-Host "Worktree ready: $targetPath ($Branch)"
} finally {
    Pop-Location
}
