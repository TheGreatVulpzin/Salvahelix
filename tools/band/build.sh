#!/bin/bash
# Makes app/lib/band.jar. Read README.md first.
# Use: build.sh MIDIS2JAM2 KOTLINC LIBS WORK
set -e
here=$(cd "$(dirname "$0")" && pwd); app=$here/../../app/lib
m2j=$1; kotlin=$2/lib; libs=$3; work=$4; mkdir -p "$work"
sep=:; case "$(uname)" in MINGW*|MSYS*) sep=';'; for v in here app m2j kotlin libs work; do printf -v $v %s "$(cygpath -ma "${!v}")"; done ;; esac
cp=$(ls "$libs"/*.jar "$app"/lwjgl*.jar "$kotlin/annotations-13.0.jar" | paste -sd"$sep")
compile() { # OUT SOURCES...
    local out=$1; shift
    java -Xmx1400m -cp "$(ls "$kotlin"/{kotlin-compiler,kotlin-stdlib,kotlin-script-runtime,kotlin-reflect,kotlinx-coroutines-core-jvm,kotlin-daemon-client,annotations-13.0,trove4j}.jar 2>/dev/null | paste -sd"$sep")" \
        org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -nowarn -Xcontext-receivers -Xexpect-actual-classes -jvm-target 17 \
        -Xplugin="$kotlin/kotlin-serialization-compiler-plugin.jar" -cp "$cp" -d "$out" "$@"
}
tool() { java -cp "$work/tools.jar$sep$cp" org.wysko.midis2jam2.assettools.MainKt "$@"; }

python -I "$here/extract.py" "$m2j" "$work/source"
compile "$work/tools.jar" "$m2j/asset-tools/src/main/kotlin"
rm -rf "$work/catalog" "$work/assets"; mkdir -p "$work/assets"
tool catalog "$m2j/sharedAssets" "$work/catalog"
tool convert "$m2j/sharedAssets" "$work/assets"
cp -r "$m2j/sharedAssets/Assets" "$work/assets/"
# the files that the installed midis2jam2 must have: no fonts (Band.kt shows no text), and no bassoon (2.2.0 does not have it)
mkdir -p "$work/data"; cp -r "$m2j/sharedAssets"/{actions.yaml,camera_angles.yaml,stands.yaml,voices,instrument} "$work/data/"
(cd "$work/assets"; find Assets -type f | grep -v 'Assets/Fonts/\|Bassoon' | LC_ALL=C sort) > "$work/data/band-files.txt"
compile "$work/band.jar" "$work/source" "$work/catalog" "$here/src"
jar uf "$work/band.jar" -C "$work/data" .
cp "$work/band.jar" "$app/"
