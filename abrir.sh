#!/bin/sh
cd "$(dirname "$0")" && exec java --add-exports java.desktop/com.sun.media.sound=ALL-UNNAMED -jar build/app/Salvahelix.jar
