@echo off
rem Checks that the same name still makes the same song. Run compilar.bat first.
setlocal
cd /d "%~dp0.."
set EXPORTS=java.desktop/com.sun.media.sound=ALL-UNNAMED
if not exist build\tests mkdir build\tests
javac -nowarn --add-exports %EXPORTS% -encoding UTF-8 -cp build\app\Salvahelix.jar -d build\tests tests\salvahelix\EngineTest.java || exit /b 1
java --add-exports %EXPORTS% -cp build\app\Salvahelix.jar;build\tests salvahelix.EngineTest
