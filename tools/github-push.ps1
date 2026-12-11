# InkNote: lädt den aktuellen Stand nach GitHub hoch (toosereo/InkNote).
# Beim ersten Mal öffnet Git ein GitHub-Anmeldefenster.
$ErrorActionPreference = 'Continue'
$tools  = $PSScriptRoot
$proj   = Split-Path -Parent $tools
$status = Join-Path $tools 'github-status.txt'
$log    = Join-Path $tools 'github-log.txt'
$repoName = 'InkNote'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$git = 'C:\Program Files\Git\cmd\git.exe'
if (-not (Test-Path $git)) { $git = 'git' }

Set-Content -Path $status -Value "RUNNING $(Get-Date -Format s)" -Encoding ASCII
Set-Content -Path $log -Value "" -Encoding UTF8

function G {
    $out = & $git @args 2>&1
    $code = $LASTEXITCODE
    Add-Content $log ("> git " + ($args -join ' '))
    if ($out) { $out | ForEach-Object { Add-Content $log "$_"; Write-Host "$_" } }
    return $code
}

Push-Location $proj
try {
    if (-not (Test-Path (Join-Path $proj '.git'))) {
        G init -b main | Out-Null
    }
    $name = & $git config user.name
    if (-not $name) { G config user.name 'toosereo' | Out-Null }
    $mail = & $git config user.email
    if (-not $mail) { G config user.email 'toosereo@users.noreply.github.com' | Out-Null }
    G config core.autocrlf true | Out-Null

    # Dateien, die früher schon versioniert wurden, aber jetzt ignoriert sind, aus dem Index nehmen
    G rm -r --cached --ignore-unmatch -q tools/shots InkNote.apk local.properties | Out-Null

    G add -A | Out-Null
    $msgFile = Join-Path $tools 'commit-msg.txt'
    $msg = if (Test-Path $msgFile) { (Get-Content $msgFile -Raw).Trim() } else { '' }
    if (-not $msg) { $msg = "Stand $(Get-Date -Format 'yyyy-MM-dd HH:mm')" }
    $changes = & $git status --porcelain
    if ($changes) { G commit -q -m $msg | Out-Null } else { Add-Content $log 'Keine Änderungen zum Committen.' }

    # GitHub-Anmeldung (Git Credential Manager öffnet beim ersten Mal ein Fenster)
    Write-Host "GitHub-Anmeldung ..." -ForegroundColor Cyan
    $credOut = "protocol=https`nhost=github.com`n`n" | & $git credential fill 2>&1
    $tok = ($credOut | Where-Object { "$_" -like 'password=*' } | Select-Object -First 1)
    if (-not $tok) { throw 'Keine GitHub-Anmeldung erhalten' }
    $tok = "$tok".Substring(9)
    $h = @{ Authorization = "token $tok"; 'User-Agent' = 'InkNote'; Accept = 'application/vnd.github+json' }
    $me = Invoke-RestMethod -Uri 'https://api.github.com/user' -Headers $h
    $login = $me.login
    Add-Content $log "Angemeldet als $login"
    Write-Host "Angemeldet als $login"
    $exists = $true
    try { Invoke-RestMethod -Uri "https://api.github.com/repos/$login/$repoName" -Headers $h | Out-Null } catch { $exists = $false }
    if (-not $exists) {
        $body = @{ name = $repoName; private = $true; description = 'Eigene Notiz-App für Android-Tablets mit Stift (GoodNotes-Alternative, offline)' } | ConvertTo-Json
        Invoke-RestMethod -Method Post -Uri 'https://api.github.com/user/repos' -Headers $h -Body ([Text.Encoding]::UTF8.GetBytes($body)) -ContentType 'application/json; charset=utf-8' | Out-Null
        Add-Content $log "Repository $login/$repoName (privat) angelegt"
        Write-Host "Repository $login/$repoName (privat) angelegt" -ForegroundColor Green
    }
    $remote = "https://github.com/$login/$repoName.git"

    # Sichtbarkeit: tools\visibility.txt mit "public" oder "private"
    $visFile = Join-Path $tools 'visibility.txt'
    if (Test-Path $visFile) {
        $vis = (Get-Content $visFile -Raw).Trim().ToLower()
        if ($vis -eq 'public' -or $vis -eq 'private') {
            $vbody = @{ private = ($vis -eq 'private') } | ConvertTo-Json
            $r = Invoke-RestMethod -Method Patch -Uri "https://api.github.com/repos/$login/$repoName" -Headers $h -Body $vbody -ContentType 'application/json'
            Add-Content $log "Sichtbarkeit: private=$($r.private)"
            Add-Content $status "VISIBILITY private=$($r.private)"
            Write-Host "Repository ist jetzt $(if ($r.private) {'privat'} else {'öffentlich'})" -ForegroundColor Green
        }
    }
    Add-Content $status "REPO $login/$repoName"

    $cur = & $git remote get-url origin 2>$null
    if (-not $cur) { G remote add origin $remote | Out-Null }
    elseif ($cur -ne $remote) { G remote set-url origin $remote | Out-Null }

    Write-Host ""
    Write-Host "Lade nach GitHub hoch ..." -ForegroundColor Cyan
    $code = G push -u origin main
    if ($code -eq 0) {
        Add-Content $status "OK $(& $git rev-parse --short HEAD)"
        "protocol=https`nhost=github.com`nusername=$login`npassword=$tok`n`n" | & $git credential approve 2>$null
        Write-Host "Fertig: https://github.com/$login/$repoName" -ForegroundColor Green
    } else {
        Add-Content $status "FAIL push ($code)"
        Write-Host "Hochladen fehlgeschlagen, siehe tools\github-log.txt" -ForegroundColor Red
    }
} catch {
    Add-Content $status "FAIL $_"
    Write-Host "FEHLER: $_" -ForegroundColor Red
} finally {
    Pop-Location
}
