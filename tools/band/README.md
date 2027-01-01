# 3D band

The 3D band of the Visualizer is a part of midis2jam2, by Jacob Wysko (GPL version 3): the stage, the instruments and the automatic cameras, with no menus and no sound. `app/lib/band.jar` has the code.

Salvahelix does not include the models and the textures, because some of them are Copyright 2007 Scott Haag. The band reads them from the midis2jam2 program (2.2.0 or later) that the person installs. `src/salvahelix/Jam.java` finds it, and `band-files.txt` in `band.jar` lists the files that it must have.

`src/Band.kt` connects the band to Salvahelix. It reads the time of the song that plays, and it gives each frame as pixels to `Visual.java`. `extract.py` copies the necessary midis2jam2 files and removes the links to the menus.

## Build

You do not need this to compile Salvahelix. `band.jar` is in the repository.

1. Get midis2jam2 at commit `bb54ccfc3008275fac2600ef49f6fc7a9318424a`: https://github.com/wyskoj/midis2jam2
2. Get the Kotlin compiler 2.3.10: https://github.com/JetBrains/kotlin/releases
3. Put these files from Maven Central in one folder:
   - jme3-core, jme3-desktop, jme3-lwjgl3, jme3-effects, jme3-plugins, jme3-plugins-json and jme3-plugins-json-gson 3.9.0-stable
   - kotlin-stdlib 2.3.10 and kotlin-reflect 2.3.0
   - kotlinx-serialization-core-jvm and kotlinx-serialization-json-jvm 1.10.0
   - kotlinx-coroutines-core-jvm 1.10.2
   - kmidi-jvm 0.2.6, kaml-jvm 0.98.0, snakeyaml-engine-kmp-jvm 3.2.1, okio-jvm 3.16.0, urlencoder-lib-jvm 1.6.0 and gson 2.9.1
4. Run `tools/band/build.sh MIDIS2JAM2 KOTLINC LIBS WORK`. WORK is an empty folder for the results.

The build takes about 6 minutes. jme3-plugins, jme3-plugins-json, jme3-plugins-json-gson and gson only convert the models for the list of files, so `app/lib` does not have them.
