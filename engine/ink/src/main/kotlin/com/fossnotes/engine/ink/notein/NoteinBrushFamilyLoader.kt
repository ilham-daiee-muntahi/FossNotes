package com.fossnotes.engine.ink.notein

import android.content.Context
import android.graphics.Bitmap
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.storage.AndroidBrushFamilySerialization
import androidx.ink.storage.BrushFamilyDecodeCallback
import java.util.concurrent.ConcurrentHashMap

/**
 * Loads Notein `.noteinbrush` brush families from assets, ported from
 * `BrushFamilyProvider.getCustomBrushFamily` (Notein v2.1.87.0, decompiled).
 *
 * The original reads `ink/<brushFamilyId>.noteinbrush` and decodes it through
 * [AndroidBrushFamilySerialization.decode] over an XOR stream; FossNotes keeps
 * the same assets under `notein-brushes/` (see NOTICE.md).
 */
@OptIn(ExperimentalInkCustomBrushApi::class)
class NoteinBrushFamilyLoader(
    private val context: Context,
    private val assetDirectory: String = "notein-brushes",
) {
    private val cache = ConcurrentHashMap<String, BrushFamily>()

    private fun assetPathFor(brushFamilyId: String): String {
        val ext = if (brushFamilyId == NoteinBrushFamilyIds.INK_PENCIL_BRUSH_FAMILY_ID_LEGACY) {
            "brushfamily"
        } else {
            "noteinbrush"
        }
        return "$assetDirectory/$brushFamilyId.$ext"
    }

    fun getBrushFamily(brushFamilyId: String): BrushFamily {
        cache[brushFamilyId]?.let { return it }
        synchronized(this) {
            cache[brushFamilyId]?.let { return it }
            val decoded = context.assets.open(assetPathFor(brushFamilyId)).use { asset ->
                AndroidBrushFamilySerialization.decode(
                    NoteinBrushAssetCodec.xorDecodingStream(asset),
                    object : BrushFamilyDecodeCallback {
                        override fun onDecodeTexture(clientTextureId: String?, bitmap: Bitmap?): String {
                            val key = "$brushFamilyId:${clientTextureId.orEmpty()}"
                            if (bitmap != null) {
                                textureBitmaps[key] = bitmap
                            }
                            return key
                        }
                    },
                )
            }
            cache[brushFamilyId] = decoded
            return decoded
        }
    }

    private val textureBitmaps = ConcurrentHashMap<String, Bitmap>()

    fun texture(clientTextureId: String, brushFamilyId: String): Bitmap? =
        textureBitmaps["$brushFamilyId:$clientTextureId"]
}
