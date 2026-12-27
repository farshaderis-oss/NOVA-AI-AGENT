# Pure ASCII helper to push NOVA AI Agent v0.8.0-Pro to GitHub
$ErrorActionPreference = 'Stop'
git init
git add .
git commit -m 'Release NOVA AI Agent v0.8.0-Pro'
git branch -M main
git remote remove origin 2>$null
git remote add origin https://github.com/farshaderis-oss/NOVA-AI-AGENT.git
git push -u origin main --force
