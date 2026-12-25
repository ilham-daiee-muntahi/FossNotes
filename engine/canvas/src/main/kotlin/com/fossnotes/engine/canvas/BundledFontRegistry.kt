package com.fossnotes.engine.canvas

import android.content.Context
import android.graphics.Typeface
import java.util.concurrent.ConcurrentHashMap

/**
 * Resolves text-box font families to either platform Typefaces or bundled OFL fonts
 * under assets/fonts (catalog in assets/fonts/catalog.json).
 */
object BundledFontRegistry {
    private val assetPathByFamily = mapOf(
        "caveat" to "fonts/Caveat.ttf",
        "caveat-brush" to "fonts/Caveat Brush.ttf",
        "dancing-script" to "fonts/Dancing Script.ttf",
        "edu-au-hand" to "fonts/Edu AU VIC WA NT Hand.ttf",
        "great-vibes" to "fonts/Great Vibes.ttf",
        "kalam" to "fonts/Kalam.ttf",
        "pacifico" to "fonts/Pacifico.ttf",
        "patrick-hand" to "fonts/Patrick Hand.ttf",
        "playwrite-us-modern" to "fonts/Playwrite US Modern.ttf",
        "playwrite-us-trad" to "fonts/Playwrite US Trad.ttf",
    )

    val systemFamilies: List<Pair<String, String>> = listOf(
        "sans-serif" to "Default Sans",
        "serif" to "Serif",
        "monospace" to "Monospace",
        "sans-serif-condensed" to "Condensed",
        "sans-serif-light" to "Light",
    )

    val bundledFamilies: List<Pair<String, String>> = listOf(
        "caveat" to "Caveat",
        "caveat-brush" to "Caveat Brush",
        "dancing-script" to "Dancing Script",
        "edu-au-hand" to "Edu AU Hand",
        "great-vibes" to "Great Vibes",
        "kalam" to "Kalam",
        "pacifico" to "Pacifico",
        "patrick-hand" to "Patrick Hand",
        "playwrite-us-modern" to "Playwrite Modern",
        "playwrite-us-trad" to "Playwrite Trad",
    )

    val allFamilies: List<Pair<String, String>> = systemFamilies + bundledFamilies

    fun displayName(family: String): String {
        val key = family.lowercase()
        return allFamilies.firstOrNull { it.first == key }?.second ?: "Default Sans"
    }

    @Volatile
    private var appContext: Context? = null
    private val cache = ConcurrentHashMap<String, Typeface>()

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun resolve(family: String, style: Int): Typeface {
        val key = family.lowercase()
        val base = when (key) {
            "serif" -> Typeface.SERIF
            "monospace" -> Typeface.MONOSPACE
            "sans-serif-condensed" -> Typeface.create("sans-serif-condensed", Typeface.NORMAL)
            "sans-serif-light" -> Typeface.create("sans-serif-light", Typeface.NORMAL)
            "sans-serif", "" -> Typeface.SANS_SERIF
            else -> {
                val path = assetPathByFamily[key]
                if (path == null) {
                    Typeface.SANS_SERIF
                } else {
                    cache[key] ?: run {
                        val ctx = appContext ?: return@run Typeface.SANS_SERIF
                        runCatching { Typeface.createFromAsset(ctx.assets, path) }
                            .getOrNull()
                            ?.also { cache[key] = it }
                            ?: Typeface.SANS_SERIF
                    }
                }
            }
        }
        return Typeface.create(base, style)
    }
}
