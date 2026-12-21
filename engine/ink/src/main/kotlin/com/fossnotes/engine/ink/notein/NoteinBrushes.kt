package com.fossnotes.engine.ink.notein

import androidx.ink.brush.Brush

/**
 * Creates a [Brush] from a Notein brush family loaded through
 * [NoteinBrushFamilyLoader], mirroring how Notein creates brushes from
 * `.noteinbrush` assets (BrushFamilyProvider.getCustomBrushFamily, v2.1.87.0).
 */
object NoteinBrushes {
    fun createBrush(
        loader: NoteinBrushFamilyLoader,
        brushFamilyId: String,
        colorArgb: Int,
        size: Float,
        epsilon: Float = 0.1f,
    ): Brush = Brush.createWithColorIntArgb(
        family = loader.getBrushFamily(brushFamilyId),
        colorIntArgb = colorArgb,
        size = size.coerceAtLeast(0.5f),
        epsilon = epsilon.coerceAtLeast(0.01f),
    )
}
