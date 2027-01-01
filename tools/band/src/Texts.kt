package org.wysko.midis2jam2.util

/** Reads the voices, the stands and the camera positions, which are in band.jar. midis2jam2 2.2.0 has no bassoon, so an oboe plays in its place. */
fun resourceToString(file: String): String {
    val text = Utils::class.java.getResourceAsStream(file)?.bufferedReader()?.use { it.readText() } ?: return ""
    return if (file.startsWith("/voices/") && !salvahelix.Installed.has("Assets/Models/Reed/Bassoon/Body.j3o")) text.replace("look: Bassoon", "look: Oboe") else text
}
