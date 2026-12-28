@echo off
cd /d "%~dp0"
start "" javaw --add-exports=java.desktop/com.sun.media.sound=ALL-UNNAMED -jar build\app\Salvahelix.jar
