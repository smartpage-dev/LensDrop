@echo off
setlocal
if "%~1"=="" (
  echo Drag your local LensDrop GitHub repository folder onto this BAT file.
  echo Example: PREVIEW_FIX_WINDOWS.cmd "C:\Projects\LensDrop"
  pause
  exit /b 2
)
cd /d "%~dp0"
py -3 tools\h51231\fix_first_folder.py --repo "%~1" --mode preview
set ERR=%errorlevel%
echo.
if %ERR% NEQ 0 echo Guard refused this source. Do NOT force-edit. Supply the current H5.12.3 full source ZIP.
if %ERR% EQU 0 echo Read-only preview passed. The source was NOT changed.
pause
exit /b %ERR%
