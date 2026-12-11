# InkNote: lädt den Code hoch und veröffentlicht die aktuelle APK als GitHub-Release.
# Version und Text kommen aus app/build.gradle.kts und docs/release-notes.md.
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$tools  = $PSScriptRoot
$proj   = Split-Path -Parent $tools
$status = Join-Path $tools 'release-status.txt'
Set-Content -Path $status -Value "RUNNING $(Get-Date -Format s)" -Encoding ASCII

$git = 'C:\Program Files\Git\cmd\git.exe'
if (-not (Test-Path $git)) { $git = 'git' }

try {
    # 1. Code hochladen
    $ErrorActionPreference = 'Continue'
    & (Join-Path $tools 'github-push.ps1')
    $ErrorActionPreference = 'Stop'
    $pushState = Get-Content (Join-Path $tools 'github-status.txt') -Raw
    if ($pushState -notmatch 'OK ') { throw 'Code-Upload fehlgeschlagen (siehe github-log.txt)' }

    # 2. Version + APK
    $gradle = Get-Content (Join-Path $proj 'app\build.gradle.kts') -Raw
    if ($gradle -notmatch 'versionName\s*=\s*"([^"]+)"') { throw 'versionName nicht gefunden' }
    $ver = $Matches[1]
    $tag = "v$ver"
    $apk = Join-Path $proj 'InkNote.apk'
    if (-not (Test-Path $apk)) { throw 'InkNote.apk fehlt - zuerst bauen' }
    $assetName = "InkNote-$ver.apk"

    # 3. Anmeldung (gespeichert vom Git Credential Manager)
    $ErrorActionPreference = 'Continue'
    $credOut = "protocol=https`nhost=github.com`n`n" | & $git credential fill 2>&1
    $ErrorActionPreference = 'Stop'
    $tok = ($credOut | Where-Object { "$_" -like 'password=*' } | Select-Object -First 1)
    if (-not $tok) { throw 'Keine GitHub-Anmeldung' }
    $tok = "$tok".Substring(9)
    $h = @{ Authorization = "token $tok"; 'User-Agent' = 'InkNote'; Accept = 'application/vnd.github+json' }
    $login = (Invoke-RestMethod -Uri 'https://api.github.com/user' -Headers $h).login
    $api = "https://api.github.com/repos/$login/InkNote"

    # 4. Release anlegen oder aktualisieren
    $notesFile = Join-Path $proj 'docs\release-notes.md'
    $notes = if (Test-Path $notesFile) { [IO.File]::ReadAllText($notesFile, [Text.Encoding]::UTF8) } else { "InkNote $ver" }
    $rel = $null
    try { $rel = Invoke-RestMethod -Uri "$api/releases/tags/$tag" -Headers $h } catch { $rel = $null }
    $body = @{ tag_name = $tag; target_commitish = 'main'; name = "InkNote $ver"; body = $notes; draft = $false; prerelease = $false } | ConvertTo-Json
    $bytes = [Text.Encoding]::UTF8.GetBytes($body)
    if ($rel) {
        $rel = Invoke-RestMethod -Method Patch -Uri "$api/releases/$($rel.id)" -Headers $h -Body $bytes -ContentType 'application/json; charset=utf-8'
        Write-Host "Release $tag aktualisiert"
    } else {
        $rel = Invoke-RestMethod -Method Post -Uri "$api/releases" -Headers $h -Body $bytes -ContentType 'application/json; charset=utf-8'
        Write-Host "Release $tag angelegt" -ForegroundColor Green
    }
    Add-Content $status "RELEASE $tag"

    # 5. APK hochladen (alte gleichnamige Datei vorher entfernen)
    foreach ($a in $rel.assets) {
        if ($a.name -eq $assetName) { Invoke-RestMethod -Method Delete -Uri "$api/releases/assets/$($a.id)" -Headers $h | Out-Null }
    }
    $mb = [math]::Round((Get-Item $apk).Length / 1MB, 1)
    Write-Host "Lade $assetName hoch ($mb MB) ..." -ForegroundColor Cyan
    $up = "https://uploads.github.com/repos/$login/InkNote/releases/$($rel.id)/assets?name=$assetName"
    $asset = Invoke-RestMethod -Method Post -Uri $up -Headers $h -InFile $apk -ContentType 'application/vnd.android.package-archive' -TimeoutSec 1800
    Add-Content $status "ASSET $($asset.name) $($asset.size)"
    Add-Content $status "OK $($rel.html_url)"
    Write-Host "Fertig: $($rel.html_url)" -ForegroundColor Green
} catch {
    Add-Content $status "FAIL $($_.Exception.Message)"
    if ($_.ErrorDetails -and $_.ErrorDetails.Message) { Add-Content $status "DETAIL $($_.ErrorDetails.Message)" }
    Add-Content $status "AT $($_.InvocationInfo.ScriptLineNumber): $($_.InvocationInfo.Line.Trim())"
    Write-Host "FEHLER: $($_.Exception.Message)" -ForegroundColor Red
}
