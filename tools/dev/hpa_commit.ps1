param([string]$msg)
Set-Location C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant
git add -A
git commit -q -m $msg -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`nClaude-Session: https://claude.ai/code/session_01SVLCLxRrhNsW7KewPvGmKY"
git log --oneline -5
"uncommitted: " + (git status --short | Measure-Object).Count
