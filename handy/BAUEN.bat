@echo off
cd /d "%~dp0"
call gradlew.bat build
if errorlevel 1 (echo. & echo FEHLER - mach ein Foto oder kopiere den Text und schick ihn mir.) else (echo. & echo FERTIG - die Mod liegt in build\libs\handy-1.0.0.jar)
pause
