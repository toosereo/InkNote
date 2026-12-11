# Führt die adb-Befehle aus adb-commands.txt aus (eine Zeile = ein Befehl, "sleep N" = warten,
# "shot NAME" = Bildschirmfoto nach tools\shots\NAME.png). Ergebnis in adb-out.txt.
$ErrorActionPreference = 'Continue'
$tools = $PSScriptRoot
$adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
$out = Join-Path $tools 'adb-out.txt'
$shots = Join-Path $tools 'shots'
New-Item -ItemType Directory -Force $shots | Out-Null
Set-Content $out "START $(Get-Date -Format s)" -Encoding UTF8
foreach ($line in Get-Content (Join-Path $tools 'adb-commands.txt')) {
    $l = $line.Trim()
    if ($l -eq '' -or $l.StartsWith('#')) { continue }
    if ($l.StartsWith('sleep ')) { Start-Sleep -Milliseconds ([int]([double]$l.Substring(6) * 1000)); continue }
    if ($l.StartsWith('shot ')) {
        $name = $l.Substring(5).Trim()
        cmd /c "`"$adb`" exec-out screencap -p > `"$shots\$name.png`""
        Add-Content $out "SHOT $name"
        continue
    }
    Add-Content $out "> $l"
    $res = cmd /c "`"$adb`" $l 2>&1"
    if ($res) { Add-Content $out ($res | Out-String) }
}
Add-Content $out "DONE $(Get-Date -Format s)"
