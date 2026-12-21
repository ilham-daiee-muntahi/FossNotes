package com.fossnotes.engine.ink.notein

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NoteinInkStrokeRoutingTest {
    @Test
    fun pdfiumEngineWins() {
        assertThat(
            NoteinInkStrokeRouting.decide(
                isPdfiumEngine = true,
                isPdfCanvas = false,
                canPdfVectorRender = true,
                brushFamilyId = NoteinBrushFamilyIds.INK_PENCIL_BRUSH_FAMILY_ID_V3,
            ),
        ).isEqualTo(NoteinInkStrokeRoute.PDFIUM_ENGINE)
    }

    @Test
    fun pdfCanvasVectorWhenRenderable() {
        assertThat(
            NoteinInkStrokeRouting.decide(
                isPdfiumEngine = false,
                isPdfCanvas = true,
                canPdfVectorRender = true,
                brushFamilyId = NoteinBrushFamilyIds.INK_PENCIL_BRUSH_FAMILY_ID_V3,
            ),
        ).isEqualTo(NoteinInkStrokeRoute.PDF_CANVAS_VECTOR)
        assertThat(
            NoteinInkStrokeRouting.decide(
                isPdfiumEngine = false,
                isPdfCanvas = true,
                canPdfVectorRender = false,
                brushFamilyId = NoteinBrushFamilyIds.INK_PENCIL_BRUSH_FAMILY_ID_V3,
            ),
        ).isEqualTo(NoteinInkStrokeRoute.PDF_CANVAS_BITMAP)
    }

    @Test
    fun softwareForcesForFountainBallpointArtpen() {
        listOf(
            NoteinBrushFamilyIds.INK_FOUNTAIN_BRUSH_FAMILY_ID_V1,
            NoteinBrushFamilyIds.INK_FOUNTAIN_BRUSH_FAMILY_ID_V2,
            NoteinBrushFamilyIds.INK_BALLPOINT_BRUSH_FAMILY_ID_V1,
            NoteinBrushFamilyIds.INK_ARTPEN_BRUSH_FAMILY_ID_V1,
        ).forEach { id ->
            assertThat(
                NoteinInkStrokeRouting.decide(
                    isPdfiumEngine = false,
                    isPdfCanvas = false,
                    canPdfVectorRender = false,
                    brushFamilyId = id,
                ),
            ).isEqualTo(NoteinInkStrokeRoute.SCREEN_FORCE_SOFTWARE)
        }
    }

    @Test
    fun screenForPencilRainbowHighlighter() {
        listOf(
            NoteinBrushFamilyIds.INK_PENCIL_BRUSH_FAMILY_ID_V1,
            NoteinBrushFamilyIds.INK_RAINBOW_BRUSH_FAMILY_ID_V1,
            NoteinBrushFamilyIds.INK_HIGHLIGHTER_BRUSH_FAMILY_ID_V1,
        ).forEach { id ->
            assertThat(
                NoteinInkStrokeRouting.decide(
                    isPdfiumEngine = false,
                    isPdfCanvas = false,
                    canPdfVectorRender = false,
                    brushFamilyId = id,
                ),
            ).isEqualTo(NoteinInkStrokeRoute.SCREEN)
        }
    }
}
