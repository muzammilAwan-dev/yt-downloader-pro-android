@echo off
rem Builds the offline toolchain zip parts for the Claude web sandbox. Extra args go to the .ps1 (e.g. -Clean, -SkipLint).
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0prefetch-toolchain.ps1" %*
echo.
echo Finished with exit code %ERRORLEVEL%.
pause
