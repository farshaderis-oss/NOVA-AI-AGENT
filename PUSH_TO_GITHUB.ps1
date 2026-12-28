# Safe helper to publish NOVA AI Agent v0.8.0-Pro.
# This script intentionally never force-pushes or rewrites remote history.
$ErrorActionPreference = 'Stop'
$repositoryUrl = 'https://github.com/farshaderis-oss/NOVA-AI-AGENT.git'

if (-not (Test-Path '.git')) {
    git init
    if ($LASTEXITCODE -ne 0) { throw 'git init failed.' }
}

$existingRemote = git remote get-url origin 2>$null
if ($LASTEXITCODE -ne 0) {
    git remote add origin $repositoryUrl
    if ($LASTEXITCODE -ne 0) { throw 'Could not add the origin remote.' }
}
elseif ($existingRemote -ne $repositoryUrl) {
    throw "The existing origin remote is '$existingRemote'. Verify it manually before pushing."
}

git add -A
if ($LASTEXITCODE -ne 0) { throw 'git add failed.' }

git diff --cached --quiet
if ($LASTEXITCODE -eq 0) {
    Write-Host 'No staged changes to commit.'
}
else {
    git commit -m 'Update NOVA AI Agent v0.8.0-Pro'
    if ($LASTEXITCODE -ne 0) { throw 'git commit failed.' }
}

git branch -M main
if ($LASTEXITCODE -ne 0) { throw 'Could not select the main branch.' }

git push -u origin main
if ($LASTEXITCODE -ne 0) {
    throw 'Push failed. Remote history was not force-overwritten; reconcile the remote changes and retry.'
}
