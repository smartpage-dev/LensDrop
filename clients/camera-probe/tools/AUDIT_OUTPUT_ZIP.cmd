@echo off
setlocal
where py >nul 2>nul
if not errorlevel 1 (
  py -3 "%~dp0audit_output.py" %*
) else (
  python "%~dp0audit_output.py" %*
)
set "RC=%ERRORLEVEL%"
echo Exit code: %RC%
if "%~1"=="" pause
exit /b %RC%
