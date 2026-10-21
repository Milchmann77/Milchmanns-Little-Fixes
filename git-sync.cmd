@echo off
rem Milchmanns Little Fixes mit GitHub abgleichen - einfach doppelklicken.
rem Vor dem Arbeiten starten, Fenster offen lassen, am Ende Enter druecken.
rem Die eigentliche Arbeit macht git-sync.ps1 im selben Ordner.
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0git-sync.ps1"
pause
