@echo off
rem Builds build\launcher\Salvahelix.exe (x64) with MSVC.
setlocal
set VSLANG=1033
where cl >nul 2>nul && goto have_cl
if not defined VCVARS set VCVARS=C:\Program Files (x86)\Microsoft Visual Studio\18\BuildTools\VC\Auxiliary\Build\vcvars64.bat
call "%VCVARS%" >nul 2>nul || (echo ERROR: vcvars64.bat not found & exit /b 1)
:have_cl
cd /d "%~dp0.."
if not exist build\launcher mkdir build\launcher
rc /nologo /fo build\launcher\salva.res launcher\salva.rc || exit /b 1
cl /nologo /utf-8 /O2 /MT /W3 /Fobuild\launcher\ /Febuild\launcher\Salvahelix.exe launcher\salva.c build\launcher\salva.res ^
    /link /subsystem:windows user32.lib || exit /b 1
