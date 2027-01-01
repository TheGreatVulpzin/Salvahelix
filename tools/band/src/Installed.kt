package salvahelix

import com.jme3.asset.AssetInfo
import com.jme3.asset.AssetKey
import com.jme3.asset.AssetLocator
import com.jme3.asset.AssetManager
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile

/** The models and the textures come from the midis2jam2 program that the person installed. Salvahelix does not include them. */
class Installed : AssetLocator {
    override fun setRootPath(rootPath: String) = Unit
    override fun locate(manager: AssetManager, key: AssetKey<*>): AssetInfo? {
        val z = zip ?: return null; val e = z.getEntry(key.name) ?: return null
        return object : AssetInfo(manager, key) { override fun openStream(): InputStream = z.getInputStream(e) }
    }

    companion object {
        @Volatile private var zip: ZipFile? = null
        fun open(f: File) { close(); zip = ZipFile(f) }
        fun close() { zip?.close(); zip = null }
        fun has(name: String) = zip?.getEntry(name) != null

        /** True if this midis2jam2 file has all that the band uses. build.sh makes the list. */
        @JvmStatic
        fun fits(f: File): Boolean = try {
            ZipFile(f).use { z -> Installed::class.java.getResourceAsStream("/band-files.txt")!!.bufferedReader().readLines().all { z.getEntry(it) != null } }
        } catch (e: java.io.IOException) { false }
    }
}
