@echo off
setlocal
if "%~1"=="" (
  echo Drag your local LensDrop GitHub repository folder onto this BAT file.
  echo Make a clean review branch first; the main branch is deliberately blocked.
  pause
  exit /b 2
)
cd /d "%~dp0"
py -3 tools\h51231\fix_first_folder.py --repo "%~1" --mode apply
set ERR=%errorlevel%
echo.
if %ERR% NEQ 0 echo No safe change was applied. Do NOT bypass the guard.
if %ERR% EQU 0 echo Review exactly two changed files in GitHub Desktop; compile and TEST before upgrading any live phone.
pause
exit /b %ERR%
