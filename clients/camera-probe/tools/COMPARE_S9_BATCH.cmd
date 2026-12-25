@echo off
setlocal
cd /d "%~dp0"
where py >nul 2>&1
if %errorlevel%==0 (
  py -3 compare_batch.py
) else (
  python compare_batch.py
)
echo Exit code: %errorlevel%
pause
