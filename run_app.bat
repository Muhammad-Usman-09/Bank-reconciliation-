@echo off
setlocal
title PTV CPF Bank Reconciliation System
color 0B

echo ============================================================
echo   PTV Employees Contributory Pension Fund
echo   Bank Reconciliation System - Starting...
echo ============================================================
echo.

cd /d "%~dp0"

REM --- Check Python is installed -------------------------------------------
where python >nul 2>nul
if errorlevel 1 (
    echo [ERROR] Python was not found on PATH.
    echo Please install Python 3.10+ from https://www.python.org/downloads/
    echo and make sure to tick "Add python.exe to PATH" during setup.
    echo.
    pause
    exit /b 1
)

REM --- Install/update dependencies (safe to run every time) ----------------
echo Checking dependencies... (first run may take a minute)
python -m pip install -r requirements.txt --quiet --disable-pip-version-check
if errorlevel 1 (
    echo.
    echo [ERROR] Failed to install Python dependencies. See the message above.
    pause
    exit /b 1
)

REM --- Check Tesseract OCR is installed -------------------------------------
where tesseract >nul 2>nul
if errorlevel 1 (
    if not exist "C:\Program Files\Tesseract-OCR\tesseract.exe" (
        echo.
        echo [WARNING] Tesseract OCR was not found.
        echo The app needs it to read scanned PDFs. Install it from:
        echo   https://github.com/UB-Mannheim/tesseract/wiki
        echo ^(use the default install location so the app can auto-detect it^)
        echo.
        echo Continuing anyway - you can also set the path inside the app's
        echo sidebar under "Settings" once it opens.
        echo.
        pause
    )
)

echo.
echo Starting the app - your browser will open automatically.
echo Keep this window open while you use the app. Press Ctrl+C to stop.
echo.

python -m streamlit run app.py

pause
