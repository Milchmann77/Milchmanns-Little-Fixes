<#
    git-sync.ps1 - Milchmanns Little Fixes mit GitHub abgleichen

    Vor dem Arbeiten starten, am einfachsten per Doppelklick auf git-sync.cmd:
      1. Was vom letzten Mal noch offen ist, wird gespeichert.
      2. Der Stand von GitHub wird geholt.
    Dann ganz normal arbeiten und das Fenster offen lassen. Wenn du fertig
    bist, im Fenster kurz schreiben, was du geändert hast, und Enter drücken:
      3. Alle Änderungen werden gespeichert (Commit) und hochgeladen (Push).

    Fenster versehentlich zugemacht? Nicht schlimm - dann geht alles beim
    nächsten Start mit hoch.

    Beim allerersten Start richtet das Skript das Repository ein: Es fragt
    nach der Adresse des leeren GitHub-Repos, zeigt, welche Dateien hochgehen,
    und lädt erst nach einem "j" hoch. Was nicht hochgehen soll, steht in
    .gitignore. Kommt dort etwas dazu, das schon auf GitHub liegt, nimmt das
    Skript es beim nächsten Speichern von GitHub - auf der Festplatte bleibt es.
#>

$ErrorActionPreference = 'Continue'
Set-Location -LiteralPath $PSScriptRoot
try { [Console]::OutputEncoding = New-Object System.Text.UTF8Encoding $false } catch { }

# ---------------------------------------------------------------------------
# Git finden - im Pfad oder an den üblichen Orten
# ---------------------------------------------------------------------------
function Find-Git {
    $command = Get-Command git -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($command) { return $command.Path }
    $candidates = @('D:\Git\cmd\git.exe', 'D:\Git\bin\git.exe')
    foreach ($root in @($env:ProgramFiles, ${env:ProgramFiles(x86)}, $env:ProgramW6432)) {
        if ($root) { $candidates += (Join-Path $root 'Git\cmd\git.exe') }
    }
    if ($env:LOCALAPPDATA) { $candidates += (Join-Path $env:LOCALAPPDATA 'Programs\Git\cmd\git.exe') }
    foreach ($candidate in $candidates) {
        if (Test-Path -LiteralPath $candidate) { return $candidate }
    }
    return $null
}

$Git = Find-Git
if (-not $Git) {
    Write-Host 'Git wurde nicht gefunden. Installiere "Git for Windows" (https://git-scm.com) und starte das Skript neu.' -ForegroundColor Red
    exit 1
}

# Führt git still aus und sagt nur, ob es geklappt hat.
function Test-Git {
    & $Git @args 2>$null | Out-Null
    return ($LASTEXITCODE -eq 0)
}

function Get-ModVersion {
    $file = Join-Path $PSScriptRoot 'src/main/java/net/milchmann77/milifi/Milchmann77Constants.java'
    if (Test-Path -LiteralPath $file) {
        $hit = Select-String -LiteralPath $file -Pattern 'VERSION\s*=\s*"([^"]+)"' | Select-Object -First 1
        if ($hit) { return $hit.Matches[0].Groups[1].Value }
    }
    return 'milifi'
}

function Get-Stamp {
    return (Get-Date -Format 'dd.MM.yyyy HH:mm')
}

function Test-Upstream {
    return (Test-Git rev-parse --abbrev-ref --symbolic-full-name '@{u}')
}

# ---------------------------------------------------------------------------
# Speichern, Holen, Hochladen
# ---------------------------------------------------------------------------

# Was schon im Repository ist, inzwischen aber in .gitignore steht (etwa der
# Musikordner), kommt beim nächsten Speichern von GitHub weg. Auf der
# Festplatte bleibt es.
function Remove-Ignored {
    $files = @(& $Git -c core.quotepath=false ls-files --cached --ignored --exclude-standard)
    if ($files.Count -eq 0) { return }
    Write-Host ''
    Write-Host "Steht jetzt in .gitignore und kommt von GitHub weg ($($files.Count) Dateien, auf der Festplatte bleiben sie):" -ForegroundColor Cyan
    foreach ($file in ($files | Select-Object -First 10)) {
        Write-Host "         $file"
    }
    if ($files.Count -gt 10) {
        Write-Host "         ... und $($files.Count - 10) weitere"
    }
    for ($i = 0; $i -lt $files.Count; $i += 100) {
        $last = [Math]::Min($i + 99, $files.Count - 1)
        $batch = $files[$i..$last]
        & $Git --literal-pathspecs rm -q --cached --ignore-unmatch '--' $batch | Out-Null
    }
}

# Nimmt alle Änderungen in einen Commit. $true, wenn es etwas zu speichern gab.
function Save-Commit([string]$Message) {
    Remove-Ignored
    & $Git add -A
    $pending = & $Git status --porcelain
    if (-not $pending) { return $false }
    # Die Nachricht über eine Datei, damit Umlaute sicher ankommen.
    $file = Join-Path ([IO.Path]::GetTempPath()) ('git-sync-' + [guid]::NewGuid().ToString('N') + '.txt')
    [IO.File]::WriteAllText($file, $Message + "`n", (New-Object System.Text.UTF8Encoding $false))
    & $Git commit -q -F $file
    $ok = ($LASTEXITCODE -eq 0)
    Remove-Item -LiteralPath $file -ErrorAction SilentlyContinue
    if (-not $ok) {
        Write-Host 'Der Commit hat nicht geklappt (siehe oben).' -ForegroundColor Red
        return $false
    }
    Write-Host ''
    & $Git -c core.quotepath=false --no-pager show --stat --stat-count=30 --format='Gespeichert: %h %s' HEAD | Out-Host
    return $true
}

# Holt, was auf GitHub neuer ist, und setzt die eigenen Commits obendrauf.
function Get-Latest {
    if (-not (Test-Upstream)) { return }
    Write-Host 'Hole den Stand von GitHub ...'
    & $Git pull -q --rebase
    if ($LASTEXITCODE -ne 0) {
        Test-Git rebase --abort | Out-Null
        Write-Host 'Der Abgleich mit GitHub hat nicht geklappt (kein Internet?). Arbeiten kannst du trotzdem.' -ForegroundColor Yellow
    }
}

# Lädt hoch, was GitHub noch nicht hat.
function Push-Changes([switch]$Quiet) {
    if (Test-Upstream) {
        $ahead = & $Git rev-list --count '@{u}..HEAD'
        if ([int]"$ahead" -eq 0) {
            if (-not $Quiet) { Write-Host 'GitHub ist auf dem neuesten Stand.' -ForegroundColor Green }
            return
        }
        Write-Host 'Lade hoch ...'
        & $Git push -q
    } else {
        Write-Host 'Lade hoch ...'
        & $Git push -q -u origin HEAD
    }
    if ($LASTEXITCODE -eq 0) {
        Write-Host 'Hochgeladen.' -ForegroundColor Green
    } else {
        Write-Host 'Hochladen hat nicht geklappt (kein Internet? Anmeldung abgebrochen?).' -ForegroundColor Yellow
        Write-Host 'Gespeichert ist trotzdem alles - beim nächsten Start geht es mit hoch.' -ForegroundColor Yellow
    }
}

# ---------------------------------------------------------------------------
# Einmalige Einrichtung
# ---------------------------------------------------------------------------
function Initialize-Repository {
    Write-Host ''
    Write-Host 'Hier gibt es noch kein Git-Repository - einmalige Einrichtung.' -ForegroundColor Cyan
    Write-Host 'Dafür brauchst du ein neues, LEERES Repository auf github.com (ohne README, .gitignore und Lizenz).'
    $url = "$(Read-Host 'Adresse des Repos (z.B. https://github.com/Milchmann77/milchmanns-little-fixes.git)')".Trim()
    if (-not $url) {
        Write-Host 'Ohne Adresse geht es nicht - abgebrochen.' -ForegroundColor Red
        exit 1
    }
    & $Git init -q
    & $Git symbolic-ref HEAD refs/heads/main
    & $Git remote add origin $url
}

# Name und E-Mail stehen in jedem Commit und sind auf GitHub öffentlich.
function Confirm-Identity {
    $name = "$(& $Git config user.name)".Trim()
    $mail = "$(& $Git config user.email)".Trim()
    Write-Host ''
    if ($name -and $mail) {
        Write-Host "Deine Commits tragen: $name <$mail>"
        Write-Host 'Name und E-Mail sind auf GitHub für alle sichtbar.'
        $answer = Read-Host 'Passt das? (j = ja, n = für dieses Repo andere Angaben)'
        if ($answer -notmatch '^\s*n') { return }
    }
    Write-Host 'Tipp: Nimm die anonyme Adresse von GitHub (Settings > Emails > "Keep my email address private"),'
    Write-Host '      etwa 12345678+Milchmann77@users.noreply.github.com - dann bleibt deine echte Adresse privat.'
    do { $name = "$(Read-Host 'Name')".Trim() } while (-not $name)
    do { $mail = "$(Read-Host 'E-Mail')".Trim() } while (-not $mail)
    & $Git config user.name $name
    & $Git config user.email $mail
}

# Zeigt, was hochginge, und lädt nach einem "j" die erste Version hoch.
function Publish-First {
    & $Git add -A
    $files = @(& $Git -c core.quotepath=false diff --cached --name-only)
    if ($files.Count -eq 0) {
        Write-Host 'Keine Dateien zum Hochladen gefunden.' -ForegroundColor Red
        exit 1
    }
    Write-Host ''
    Write-Host "Diese $($files.Count) Dateien würden hochgeladen:" -ForegroundColor Cyan
    foreach ($file in ($files | Where-Object { $_ -notmatch '/' })) {
        Write-Host "         $file"
    }
    $folders = $files | Where-Object { $_ -match '/' } |
        Group-Object { $_.Substring(0, $_.LastIndexOf('/')) } | Sort-Object Name
    foreach ($folder in $folders) {
        Write-Host ('  {0,5}  {1}/' -f $folder.Count, $folder.Name)
    }
    Write-Host ''
    $answer = Read-Host 'Hochladen? (j/n)'
    if ($answer -notmatch '^\s*j') {
        & $Git reset -q
        Write-Host 'Nichts hochgeladen. Passe .gitignore an und starte das Skript neu.'
        exit 0
    }
    Save-Commit "$(Get-ModVersion) - erste Version auf GitHub" | Out-Null
    Push-Changes
}

# ---------------------------------------------------------------------------
# Ablauf
# ---------------------------------------------------------------------------
Write-Host "Milchmanns Little Fixes $(Get-ModVersion) - Abgleich mit GitHub" -ForegroundColor Cyan

if (-not (Test-Path -LiteralPath (Join-Path $PSScriptRoot '.git'))) {
    Initialize-Repository
}
if (-not (Test-Git rev-parse --verify -q HEAD)) {
    # Noch kein einziger Commit: Angaben prüfen, erste Version hochladen.
    Confirm-Identity
    Publish-First
} else {
    if (Save-Commit "$(Get-ModVersion) - Nachtrag vom $(Get-Stamp)") {
        Write-Host 'Vom letzten Mal war noch etwas offen - ist jetzt gespeichert.'
    }
    Get-Latest
    Push-Changes -Quiet
}

Write-Host ''
Write-Host 'Du kannst jetzt arbeiten. Lass dieses Fenster offen.' -ForegroundColor Green
Write-Host 'Wenn du fertig bist: hier kurz schreiben, was du geändert hast, und Enter drücken.'
Write-Host '(Nur Enter nimmt einen Standardtext mit Version und Datum.)'
Write-Host ''

$description = $null
try {
    $description = Read-Host 'Fertig - was hast du geändert?'
} finally {
    # Läuft auch bei Strg+C.
    $message = "$description".Trim()
    if (-not $message) { $message = "$(Get-ModVersion) - Änderungen vom $(Get-Stamp)" }
    if (-not (Save-Commit $message)) {
        Write-Host 'Es gab nichts Neues zu speichern.'
    }
    Push-Changes
}
