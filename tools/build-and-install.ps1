# InkNote: richtet bei Bedarf das Android SDK ein, baut die App und installiert sie aufs Tablet.
# Kann beliebig oft gestartet werden. Bereits Installiertes wird übersprungen.
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$tools  = $PSScriptRoot
$proj   = Split-Path -Parent $tools
$status = Join-Path $tools 'status.txt'
Start-Transcript -Path (Join-Path $tools 'setup-log.txt') -Force | Out-Null
Set-Content -Path $status -Value "RUNNING $(Get-Date -Format s)" -Encoding ASCII

function Step($name) { Write-Host ""; Write-Host "=== $name ===" -ForegroundColor Cyan; Add-Content $status "STEP $name" }
function Fail($msg)  { Add-Content $status "FAIL $msg"; Write-Host "FEHLER: $msg" -ForegroundColor Red; Stop-Transcript | Out-Null; exit 1 }

try {
    # ---------- Java 21 ----------
    Step 'Java'
    $jdkCandidates = @(
        (Join-Path $env:LOCALAPPDATA 'Programs\Eclipse Adoptium\jdk-21.0.12.8-hotspot'),
        (Join-Path $env:USERPROFILE 'java21\jdk-21.0.11+10')
    )
    $jdk = $jdkCandidates | Where-Object { Test-Path (Join-Path $_ 'bin\java.exe') } | Select-Object -First 1
    if (-not $jdk) { Fail 'Kein JDK 21 gefunden' }
    $env:JAVA_HOME = $jdk
    $env:Path = "$jdk\bin;$env:Path"
    Write-Host "JAVA_HOME = $jdk"

    # ---------- Android SDK ----------
    $sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
    $env:ANDROID_HOME = $sdk
    $env:ANDROID_SDK_ROOT = $sdk
    $sdkmanager = Join-Path $sdk 'cmdline-tools\latest\bin\sdkmanager.bat'

    if (-not (Test-Path $sdkmanager)) {
        Step 'Android Command-line Tools herunterladen'
        New-Item -ItemType Directory -Force $sdk | Out-Null
        $repo = 'https://dl.google.com/android/repository/'
        $url = $null; $sha1 = $null
        try {
            [xml]$xml = (Invoke-WebRequest ($repo + 'repository2-3.xml') -UseBasicParsing).Content
            $pkg = $xml.'sdk-repository'.remotePackage | Where-Object { $_.path -eq 'cmdline-tools;latest' } | Select-Object -First 1
            $arc = $pkg.archives.archive | Where-Object { $_.'host-os' -eq 'windows' } | Select-Object -First 1
            $url = $repo + $arc.complete.url
            $sha1 = $arc.complete.checksum.'#text'
            if (-not $sha1) { $sha1 = $arc.complete.checksum }
        } catch { Write-Host "Repository-Liste nicht lesbar, nehme bekannte Version: $_" }
        if (-not $url) { $url = $repo + 'commandlinetools-win-13114758_latest.zip' }
        Write-Host "Lade $url"
        $zip = Join-Path $env:TEMP 'inknote-cmdline-tools.zip'
        Invoke-WebRequest $url -OutFile $zip -UseBasicParsing
        if ($sha1) {
            $actual = (Get-FileHash $zip -Algorithm SHA1).Hash.ToLower()
            if ($actual -ne "$sha1".ToLower()) { Fail "Prüfsumme falsch ($actual statt $sha1)" }
            Write-Host 'Prüfsumme OK'
        }
        $tmp = Join-Path $env:TEMP 'inknote-cmdline-tools'
        if (Test-Path $tmp) { Remove-Item $tmp -Recurse -Force }
        Expand-Archive $zip -DestinationPath $tmp -Force
        New-Item -ItemType Directory -Force (Join-Path $sdk 'cmdline-tools') | Out-Null
        Move-Item (Join-Path $tmp 'cmdline-tools') (Join-Path $sdk 'cmdline-tools\latest')
        Remove-Item $zip -Force
    }

    if (-not (Test-Path (Join-Path $sdk 'platforms\android-35')) -or -not (Test-Path (Join-Path $sdk 'build-tools\35.0.0')) -or -not (Test-Path (Join-Path $sdk 'platform-tools\adb.exe'))) {
        Step 'SDK-Lizenzen akzeptieren'
        $yes = (1..40 | ForEach-Object { 'y' }) -join "`r`n"
        $yes | cmd /c "`"$sdkmanager`" --licenses > `"$tools\sdk-licenses-log.txt`" 2>&1"
        Step 'SDK-Pakete installieren (platform-tools, android-35, build-tools 35)'
        cmd /c "`"$sdkmanager`" `"platform-tools`" `"platforms;android-35`" `"build-tools;35.0.0`" > `"$tools\sdk-install-log.txt`" 2>&1"
        if ($LASTEXITCODE -ne 0) { Fail 'sdkmanager fehlgeschlagen, siehe sdk-install-log.txt' }
    }

    # ---------- local.properties ----------
    Set-Content -Path (Join-Path $proj 'local.properties') -Value ("sdk.dir=" + $sdk.Replace('\', '/')) -Encoding ASCII

    # ---------- Bauen ----------
    Step 'App bauen (assembleDebug)'
    Push-Location $proj
    cmd /c "gradlew.bat assembleDebug --no-daemon --console=plain > `"$tools\build-log.txt`" 2>&1"
    $buildExit = $LASTEXITCODE
    Pop-Location
    if ($buildExit -ne 0) { Fail 'Build fehlgeschlagen, siehe build-log.txt' }
    $apk = Join-Path $proj 'app\build\outputs\apk\debug\app-debug.apk'
    Copy-Item $apk (Join-Path $proj 'InkNote.apk') -Force
    Write-Host "APK: $proj\InkNote.apk" -ForegroundColor Green

    # ---------- Aufs Tablet ----------
    Step 'Tablet suchen'
    $adb = Join-Path $sdk 'platform-tools\adb.exe'
    $devices = & $adb devices | Select-Object -Skip 1 | Where-Object { $_ -match '\tdevice$' }
    if ($devices) {
        Step 'Installieren auf dem Tablet'
        cmd /c "`"$adb`" install -r `"$apk`" > `"$tools\install-log.txt`" 2>&1"
        if ($LASTEXITCODE -ne 0) {
            # Xiaomi blockiert "adb install" oft. Dann APK in den Download-Ordner des Tablets kopieren.
            Step 'Direkte Installation blockiert, kopiere APK nach Download/InkNote.apk'
            cmd /c "`"$adb`" push `"$apk`" /sdcard/Download/InkNote.apk >> `"$tools\install-log.txt`" 2>&1"
            if ($LASTEXITCODE -ne 0) { Fail 'Kopieren aufs Tablet fehlgeschlagen, siehe install-log.txt' }
            Add-Content $status 'PUSHED'
            Add-Content $status "OK $(Get-Date -Format s)"
            Write-Host 'APK liegt auf dem Tablet unter Download/InkNote.apk. Dort antippen und installieren.' -ForegroundColor Yellow
            Stop-Transcript | Out-Null
            exit 0
        }
        & $adb shell monkey -p de.inknote.app -c android.intent.category.LAUNCHER 1 | Out-Null
        Add-Content $status 'INSTALLED'
        Write-Host 'Auf dem Tablet installiert und gestartet.' -ForegroundColor Green
    } else {
        Add-Content $status 'NO_DEVICE'
        Write-Host 'Kein Tablet per USB-Debugging gefunden. APK liegt im Projektordner (InkNote.apk).' -ForegroundColor Yellow
    }
    Add-Content $status "OK $(Get-Date -Format s)"
} catch {
    Fail "$_"
}
Stop-Transcript | Out-Null
