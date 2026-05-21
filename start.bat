@echo off
setlocal

set "ROOT=%~dp0"
cd /d "%ROOT%"

set "PYTHON_EXE=%ROOT%venv\Scripts\python.exe"

if not exist "%PYTHON_EXE%" (
    echo [ERROR] Python was not found in the project virtual environment.
    echo %PYTHON_EXE%
    echo.
    echo Please create the virtual environment and install dependencies first.
    pause
    exit /b 1
)

"%PYTHON_EXE%" start_local.py

if errorlevel 1 (
    echo.
    echo [ERROR] Startup failed. Please check the error output above.
    pause
    exit /b 1
)
