package com.fossnotes.engine.ink.notein

/**
 * Brush family identifiers and predicates ported from Notein
 * (`com.orion.ni_render_engine.impl.ink.BrushFamilyProvider.InkBrushFamilyId`,
 * v2.1.87.0, decompiled). Kept under this project's Apache-2.0 license with
 * attribution in NOTICE.md.
 */
object NoteinBrushFamilyIds {
    const val INK_ARTPEN_BRUSH_FAMILY_ID_V1 = "notein-artpen-v1"
    const val INK_BALLPOINT_BRUSH_FAMILY_ID_V1 = "notein-ballpoint-v1"
    const val INK_FOUNTAIN_BRUSH_FAMILY_ID_V1 = "notein-fountain-v1"
    const val INK_FOUNTAIN_BRUSH_FAMILY_ID_V2 = "notein-fountain-v2"
    const val INK_HIGHLIGHTER_BRUSH_FAMILY_ID_V1 = "notein-highlighter-v1"
    const val INK_PENCIL_BRUSH_FAMILY_ID_LEGACY = "pencil-unstable"
    const val INK_PENCIL_BRUSH_FAMILY_ID_V1 = "notein-pencil-v1"
    const val INK_PENCIL_BRUSH_FAMILY_ID_V2 = "notein-pencil-v2"
    const val INK_PENCIL_BRUSH_FAMILY_ID_V3 = "notein-pencil-v3"
    const val INK_RAINBOW_BRUSH_FAMILY_ID_V1 = "notein-rainbow-v1"
    const val INK_RAINBOW_BRUSH_FAMILY_ID_V2 = "notein-rainbow-v2"
    const val INK_RAINBOW_BRUSH_FAMILY_ID_V3 = "notein-rainbow-v3"

    const val LATEST_INK_ARTPEN_BRUSH_FAMILY_ID = INK_ARTPEN_BRUSH_FAMILY_ID_V1
    const val LATEST_INK_BALLPOINT_BRUSH_FAMILY_ID = INK_BALLPOINT_BRUSH_FAMILY_ID_V1
    const val LATEST_INK_FOUNTAIN_BRUSH_FAMILY_ID = INK_FOUNTAIN_BRUSH_FAMILY_ID_V2
    const val LATEST_INK_HIGHLIGHTER_BRUSH_FAMILY_ID = INK_HIGHLIGHTER_BRUSH_FAMILY_ID_V1
    const val LATEST_INK_PENCIL_BRUSH_FAMILY_ID = INK_PENCIL_BRUSH_FAMILY_ID_V3
    const val LATEST_INK_RAINBOW_BRUSH_FAMILY_ID = INK_RAINBOW_BRUSH_FAMILY_ID_V3

    private val CODE_BUILT_IDS = setOf(
        INK_RAINBOW_BRUSH_FAMILY_ID_V3,
        INK_ARTPEN_BRUSH_FAMILY_ID_V1,
        INK_PENCIL_BRUSH_FAMILY_ID_V3,
        INK_FOUNTAIN_BRUSH_FAMILY_ID_V1,
        INK_FOUNTAIN_BRUSH_FAMILY_ID_V2,
        INK_BALLPOINT_BRUSH_FAMILY_ID_V1,
    )

    fun isFountain(brushFamilyId: String): Boolean =
        brushFamilyId == INK_FOUNTAIN_BRUSH_FAMILY_ID_V1 ||
            brushFamilyId == INK_FOUNTAIN_BRUSH_FAMILY_ID_V2

    fun isBallPoint(brushFamilyId: String): Boolean =
        brushFamilyId == INK_BALLPOINT_BRUSH_FAMILY_ID_V1

    fun isArtPen(brushFamilyId: String): Boolean =
        brushFamilyId == INK_ARTPEN_BRUSH_FAMILY_ID_V1

    fun isCodeBuilt(brushFamilyId: String): Boolean = brushFamilyId in CODE_BUILT_IDS
}
