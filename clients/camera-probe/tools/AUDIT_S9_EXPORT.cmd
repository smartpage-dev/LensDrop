@echo off
cd /d "%~dp0"
where py >nul 2>&1
if errorlevel 1 (python audit_export.py) else (py -3 audit_export.py)
echo.
pause
