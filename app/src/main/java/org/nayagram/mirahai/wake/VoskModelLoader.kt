package org.nayagram.mirahai.wake

import android.content.Context
import android.content.res.AssetManager
import org.vosk.Model
import java.io.File
import java.io.IOException

/**
 * Unpacks the bundled Vosk small-en-us model from assets into filesDir once and loads it.
 */
object VoskModelLoader {

    private const val ASSET_MODEL_DIR = "model-en-us"
    private const val DEST_MODEL_DIR = "vosk-model-en-us"
    private const val MARKER_FILE = ".unpacked_v1"

    @Volatile
    private var cachedModel: Model? = null

    fun loadOrGet(context: Context): Model {
        cachedModel?.let { return it }
        synchronized(this) {
            cachedModel?.let { return it }
            val appContext = context.applicationContext
            val destDir = File(appContext.filesDir, DEST_MODEL_DIR)
            val marker = File(destDir, MARKER_FILE)

            if (!isModelDirValid(destDir, marker)) {
                if (destDir.exists()) {
                    destDir.deleteRecursively()
                }
                copyAssetDir(appContext.assets, ASSET_MODEL_DIR, destDir)
                marker.createNewFile()
            }

            val model = try {
                Model(destDir.absolutePath)
            } catch (_: Throwable) {
                destDir.deleteRecursively()
                copyAssetDir(appContext.assets, ASSET_MODEL_DIR, destDir)
                marker.createNewFile()
                Model(destDir.absolutePath)
            }
            cachedModel = model
            return model
        }
    }

    private fun isModelDirValid(destDir: File, marker: File): Boolean {
        if (!marker.exists()) return false
        val finalMdl = File(destDir, "am/final.mdl")
        val grFst = File(destDir, "graph/Gr.fst")
        return finalMdl.isFile && finalMdl.length() > 0L && grFst.isFile && grFst.length() > 0L
    }

    @Throws(IOException::class)
    private fun copyAssetDir(assets: AssetManager, assetPath: String, destDir: File) {
        val entries = assets.list(assetPath) ?: return
        if (entries.isEmpty()) {
            destDir.parentFile?.mkdirs()
            assets.open(assetPath).use { input ->
                destDir.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            return
        }

        if (!destDir.exists()) {
            destDir.mkdirs()
        }
        for (name in entries) {
            val childAsset = "$assetPath/$name"
            val childDest = File(destDir, name)
            copyAssetDir(assets, childAsset, childDest)
        }
    }
}
