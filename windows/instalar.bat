@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo === Umbral para Windows: instalacion ===
if not exist .venv (
    py -3 -m venv .venv 2>nul || python -m venv .venv
)
if not exist .venv\Scripts\python.exe (
    echo No encontre Python. Instala Python 3.11-3.13 desde python.org y vuelve a intentar.
    pause
    exit /b 1
)
.venv\Scripts\python -m pip install --upgrade pip
.venv\Scripts\python -m pip install -r requirements.txt
if errorlevel 1 (
    echo Fallo la instalacion de dependencias.
    pause
    exit /b 1
)
echo Creando acceso directo en el menu Inicio...
powershell -NoProfile -Command "$s=(New-Object -ComObject WScript.Shell).CreateShortcut([Environment]::GetFolderPath('Programs')+'\Umbral.lnk'); $s.TargetPath='%~dp0.venv\Scripts\pythonw.exe'; $s.Arguments='\"%~dp0Umbral.pyw\"'; $s.WorkingDirectory='%~dp0'; $s.Save()"
echo Activando el inicio con Windows (en la bandeja)...
reg add "HKCU\Software\Microsoft\Windows\CurrentVersion\Run" /v Umbral /t REG_SZ /d "\"%~dp0.venv\Scripts\pythonw.exe\" \"%~dp0Umbral.pyw\" --bandeja" /f >nul
echo.
echo Listo. Abre "Umbral" desde el menu Inicio o con Umbral.bat
start "" "%~dp0.venv\Scripts\pythonw.exe" "%~dp0Umbral.pyw"
pause
