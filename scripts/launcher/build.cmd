@echo off
rem Builds "Start Horizon.exe" in the repo root from HorizonLauncher.cs, using the
rem C# compiler that ships with Windows (.NET Framework 4). Nothing to install.
rem The exe is a local build output: do not commit it.
setlocal
set CSC=%WINDIR%\Microsoft.NET\Framework64\v4.0.30319\csc.exe
if not exist "%CSC%" set CSC=%WINDIR%\Microsoft.NET\Framework\v4.0.30319\csc.exe
if not exist "%CSC%" (
  echo csc.exe not found. Use scripts\start-local.ps1 directly instead.
  exit /b 1
)
"%CSC%" /nologo /target:exe /optimize+ /out:"%~dp0..\..\Start Horizon.exe" "%~dp0HorizonLauncher.cs"
if errorlevel 1 exit /b 1
echo Built "Start Horizon.exe" in the repo root.
