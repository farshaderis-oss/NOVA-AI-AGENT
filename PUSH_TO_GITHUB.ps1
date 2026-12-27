param(
    [Parameter(Mandatory=$true)]
    [string]$RepoUrl,
    [string]$Branch = "main",
    [string]$Message = "feat(final): NOVA AI Agent Android (Root-flat, Verified)"
)

$ErrorActionPreference = "Stop"

if (-not (Test-Path ".git")) {
    git init
}

git branch -M $Branch
if (git remote | Select-String -Quiet "^origin$") {
    git remote set-url origin $RepoUrl
} else {
    git remote add origin $RepoUrl
}

git add .
git commit -m $Message
git push -u origin $Branch
Write-Host "Successfully pushed NOVA AI Agent Final to $RepoUrl ($Branch)."
