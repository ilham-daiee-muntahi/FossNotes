package com.fossnotes.engine.ink.notein

/**
 * Stroke render routing ported from Notein
 * (`com.orion.penkit.models.InkStrokeRoute` + `InkStrokeRouting.decide`,
 * v2.1.87.0, decompiled). The original delegates family predicates to
 * `BrushFamilyProvider.InkBrushFamilyId`; here they come from
 * [NoteinBrushFamilyIds].
 */
enum class NoteinInkStrokeRoute {
    PDFIUM_ENGINE,
    PDF_CANVAS_VECTOR,
    PDF_CANVAS_BITMAP,
    SCREEN_FORCE_SOFTWARE,
    SCREEN,
}

object NoteinInkStrokeRouting {
    fun decide(
        isPdfiumEngine: Boolean,
        isPdfCanvas: Boolean,
        canPdfVectorRender: Boolean,
        brushFamilyId: String,
    ): NoteinInkStrokeRoute {
        if (isPdfiumEngine) {
            return NoteinInkStrokeRoute.PDFIUM_ENGINE
        }
        if (isPdfCanvas) {
            return if (canPdfVectorRender) {
                NoteinInkStrokeRoute.PDF_CANVAS_VECTOR
            } else {
                NoteinInkStrokeRoute.PDF_CANVAS_BITMAP
            }
        }
        return if (NoteinBrushFamilyIds.isFountain(brushFamilyId) ||
            NoteinBrushFamilyIds.isBallPoint(brushFamilyId) ||
            NoteinBrushFamilyIds.isArtPen(brushFamilyId)
        ) {
            NoteinInkStrokeRoute.SCREEN_FORCE_SOFTWARE
        } else {
            NoteinInkStrokeRoute.SCREEN
        }
    }
}
