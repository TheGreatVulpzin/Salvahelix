@echo off
cd /d "%~dp0"
if not exist build\classes mkdir build\classes
if not exist build\app mkdir build\app
powershell -NoProfile -Command "[IO.File]::WriteAllLines('build\fontes.txt', (Get-ChildItem src -Recurse -Filter *.java | ForEach-Object { [string][char]34 + (Resolve-Path -Relative $_.FullName).Replace('\','/') + [char]34 }))"
javac -nowarn -cp app\lib\jump3r-1.0.5.jar --add-exports java.desktop/com.sun.media.sound=ALL-UNNAMED -encoding UTF-8 -d build\classes @build\fontes.txt || exit /b 1
copy /y res\*.ttf build\classes >nul
jar cfm build\app\Salvahelix.jar res\manifesto.txt -C build\classes . || exit /b 1
xcopy /e /i /y /q app build\app >nul
echo Pronto: build\app\Salvahelix.jar
