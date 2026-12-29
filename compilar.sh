#!/bin/sh
set -e
cd "$(dirname "$0")"
mkdir -p build/classes build/app
find src -name '*.java' > build/fontes.txt
javac -nowarn -cp app/lib/jump3r-1.0.5.jar --add-exports java.desktop/com.sun.media.sound=ALL-UNNAMED -encoding UTF-8 -d build/classes @build/fontes.txt
cp res/*.ttf build/classes/
jar cfm build/app/Salvahelix.jar res/manifesto.txt -C build/classes .
cp -r app/. build/app/
echo "Pronto: build/app/Salvahelix.jar"
