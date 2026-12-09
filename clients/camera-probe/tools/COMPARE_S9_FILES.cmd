@echo off
setlocal
where py >nul 2>nul
if not errorlevel 1 (
  py -3 "%~dp0compare_reference.py"
) else (
  python "%~dp0compare_reference.py"
)
echo.
pause
