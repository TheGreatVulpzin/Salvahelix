// Smooth noise from 0 to 1, in place of the noise library (only the telephone and the helicopter use it).
package org.spongepowered.noise

import kotlin.math.floor

enum class NoiseQuality { FAST, STANDARD, BEST }

object Noise {
    private fun hash(x: Int, y: Int, z: Int, seed: Int): Double {
        var h = x * 374761393 + y * 668265263 + z * 1274126177 + seed * 1911520717
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFFFF) / 65535.0
    }
    private fun mix(a: Double, b: Double, t: Double) = a + (b - a) * t * t * (3 - 2 * t)

    @JvmStatic
    fun gradientCoherentNoise3D(x: Double, y: Double, z: Double, seed: Int, quality: NoiseQuality): Double {
        val i = floor(x).toInt(); val j = floor(y).toInt(); val k = floor(z).toInt()
        fun row(b: Int, c: Int) = mix(hash(i, b, c, seed), hash(i + 1, b, c, seed), x - i)
        fun side(c: Int) = mix(row(j, c), row(j + 1, c), y - j)
        return mix(side(k), side(k + 1), z - k)
    }
}
