package com.fossnotes.app

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.fossnotes.core.model.CanvasInversionMode
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.PaperTheme
import com.fossnotes.core.model.PdfInversionMode
import com.fossnotes.engine.canvas.PaperStylePainter
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = FossNotesApp::class)
class InversionAndShareSheetTest {

    @Test
    fun invertColorPreservingHue_keepsWhiteAndNearWhiteNeutral_neverTurnsGreen() {
        val pureWhiteInv = PaperStylePainter.invertColorPreservingHue(0xFFFFFFFF.toInt())
        assertThat(abs(Color.red(pureWhiteInv) - Color.green(pureWhiteInv))).isAtMost(2)
        assertThat(abs(Color.green(pureWhiteInv) - Color.blue(pureWhiteInv))).isAtMost(2)
        assertThat(Color.red(pureWhiteInv)).isLessThan(60)

        // Near-white with slight green tint from color wheel tap (previously exploded into neon green!)
        val nearWhiteGreenTint = PaperStylePainter.invertColorPreservingHue(0xFFF7FFF7.toInt())
        assertThat(abs(Color.green(nearWhiteGreenTint) - Color.red(nearWhiteGreenTint))).isAtMost(4)
        assertThat(abs(Color.green(nearWhiteGreenTint) - Color.blue(nearWhiteGreenTint))).isAtMost(4)

        // Pure black inverts to crisp neutral light gray/white
        val pureBlackInv = PaperStylePainter.invertColorPreservingHue(0xFF000000.toInt())
        assertThat(abs(Color.red(pureBlackInv) - Color.green(pureBlackInv))).isAtMost(2)
        assertThat(Color.red(pureBlackInv)).isGreaterThan(210)
    }

    @Test
    fun resolvePageInversion_separatesBackgroundOnlyAndPdfModesCleanly() {
        val notebookPage = PageModel(
            id = "p_note",
            noteId = "n1",
            paperTheme = PaperTheme.WHITE,
            pdfPageIndex = -1,
        )
        val pdfPage = PageModel(
            id = "p_pdf",
            noteId = "n2",
            paperTheme = PaperTheme.WHITE,
            pdfPageIndex = 0,
        )

        // Canvas Background Only -> paper darkens, existing ink & rich content NOT inverted
        val bgOnly = PaperStylePainter.resolvePageInversion(
            notebookPage,
            CanvasInversionMode.BACKGROUND_ONLY,
            PdfInversionMode.FOLLOW_CANVAS,
        )
        assertThat(bgOnly.invertPaperBg).isTrue()
        assertThat(bgOnly.invertPdfBg).isFalse()
        assertThat(bgOnly.invertExistingInk).isFalse()
        assertThat(bgOnly.invertRichContent).isFalse()

        // Canvas Full Smart -> paper + existing ink + rich content inverted
        val full = PaperStylePainter.resolvePageInversion(
            notebookPage,
            CanvasInversionMode.FULL_SMART,
            PdfInversionMode.FOLLOW_CANVAS,
        )
        assertThat(full.invertPaperBg).isTrue()
        assertThat(full.invertExistingInk).isTrue()
        assertThat(full.invertRichContent).isTrue()

        // PDF following Canvas Background Only -> PDF background inverts!
        val pdfBgFollow = PaperStylePainter.resolvePageInversion(
            pdfPage,
            CanvasInversionMode.BACKGROUND_ONLY,
            PdfInversionMode.FOLLOW_CANVAS,
        )
        assertThat(pdfBgFollow.invertPdfBg).isTrue()
        assertThat(pdfBgFollow.invertExistingInk).isFalse()

        // PDF explicitly OFF overrides Canvas Full Smart
        val pdfExplicitOff = PaperStylePainter.resolvePageInversion(
            pdfPage,
            CanvasInversionMode.FULL_SMART,
            PdfInversionMode.OFF,
        )
        assertThat(pdfExplicitOff.invertPdfBg).isFalse()
        assertThat(pdfExplicitOff.invertExistingInk).isFalse()

        // PDF explicitly BACKGROUND_AND_ANNOTATIONS works even when Canvas is OFF
        val pdfFullOverride = PaperStylePainter.resolvePageInversion(
            pdfPage,
            CanvasInversionMode.OFF,
            PdfInversionMode.BACKGROUND_AND_ANNOTATIONS,
        )
        assertThat(pdfFullOverride.invertPdfBg).isTrue()
        assertThat(pdfFullOverride.invertExistingInk).isTrue()
    }

    @Test
    fun androidManifest_exposesFossNotesNameAndIconInShareSheetAndOpenWith() {
        val ctx = ApplicationProvider.getApplicationContext<FossNotesApp>()
        val pm = ctx.packageManager

        val sendPdf = Intent(Intent.ACTION_SEND).apply { type = "application/pdf" }
        val sendPdfMatches = pm.queryIntentActivities(sendPdf, 0)
        assertThat(sendPdfMatches.any { it.activityInfo.name == MainActivity::class.java.name }).isTrue()
        val match = sendPdfMatches.first { it.activityInfo.name == MainActivity::class.java.name }
        assertThat(match.loadLabel(pm).toString()).isEqualTo("FossNotes")
        assertThat(match.iconResource).isNotEqualTo(0)

        val sendImg = Intent(Intent.ACTION_SEND).apply { type = "image/png" }
        assertThat(pm.queryIntentActivities(sendImg, 0).any { it.activityInfo.name == MainActivity::class.java.name }).isTrue()

        val sendText = Intent(Intent.ACTION_SEND).apply { type = "text/plain" }
        assertThat(pm.queryIntentActivities(sendText, 0).any { it.activityInfo.name == MainActivity::class.java.name }).isTrue()

        val sendMulti = Intent(Intent.ACTION_SEND_MULTIPLE).apply { type = "image/*" }
        assertThat(pm.queryIntentActivities(sendMulti, 0).any { it.activityInfo.name == MainActivity::class.java.name }).isTrue()

        val viewPdf = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse("content://com.example.provider/sample.pdf"), "application/pdf")
        }
        assertThat(pm.queryIntentActivities(viewPdf, 0).any { it.activityInfo.name == MainActivity::class.java.name }).isTrue()
    }

    @Test
    fun symmetricInversion_darkAuthoredInkStaysLiteralOnDarkAndInvertsOnLight() {
        val notebookPage = PageModel(id = "p1", noteId = "n1", paperTheme = PaperTheme.WHITE, pdfPageIndex = -1)
        val darkPolicy = PaperStylePainter.resolvePageInversion(
            notebookPage,
            CanvasInversionMode.FULL_SMART,
            PdfInversionMode.FOLLOW_CANVAS,
        )
        val lightPolicy = PaperStylePainter.resolvePageInversion(
            notebookPage,
            CanvasInversionMode.OFF,
            PdfInversionMode.FOLLOW_CANVAS,
        )

        // Light-authored black ink -> inverts to light on dark canvas, stays black on light canvas
        assertThat(PaperStylePainter.shouldInvertElementColor(drawnOnDark = false, policy = darkPolicy)).isTrue()
        assertThat(PaperStylePainter.shouldInvertElementColor(drawnOnDark = false, policy = lightPolicy)).isFalse()

        // Dark-authored white ink -> stays literal white on dark canvas, auto-inverts to dark on light canvas!
        assertThat(PaperStylePainter.shouldInvertElementColor(drawnOnDark = true, policy = darkPolicy)).isFalse()
        assertThat(PaperStylePainter.shouldInvertElementColor(drawnOnDark = true, policy = lightPolicy)).isTrue()

        val resolvedWhiteOnDark = PaperStylePainter.resolveElementColor(0xFFF2F4F8.toInt(), drawnOnDark = true, policy = darkPolicy)
        assertThat(resolvedWhiteOnDark).isEqualTo(0xFFF2F4F8.toInt())

        val resolvedWhiteOnLight = PaperStylePainter.resolveElementColor(0xFFF2F4F8.toInt(), drawnOnDark = true, policy = lightPolicy)
        assertThat(Color.red(resolvedWhiteOnLight)).isLessThan(70)
    }

    @Test
    fun darkPaperTheme_invertsCleanlyInSmartAndBackgroundModes() {
        val darkSlatePage = PageModel(id = "p_dark", noteId = "n1", paperTheme = PaperTheme.DARK_SLATE, pdfPageIndex = -1)
        val smart = PaperStylePainter.resolvePageInversion(
            darkSlatePage,
            CanvasInversionMode.FULL_SMART,
            PdfInversionMode.FOLLOW_CANVAS,
        )
        assertThat(smart.invertPaperBg).isTrue()
        assertThat(smart.effectiveDarkCanvas).isFalse()

        val (bgArgb, _, _) = PaperStylePainter.resolvePaperPalette(PaperTheme.DARK_SLATE, invertPaperBg = true)
        assertThat(PaperStylePainter.isLightColor(bgArgb)).isTrue()
    }

    @Test
    fun highlighterInversion_preservesVividChromaticYellow() {
        val yellowHighlighter = 0x66FFEB3B.toInt()
        val preserved = PaperStylePainter.invertColorPreservingHue(yellowHighlighter, isHighlighter = true)
        assertThat(Color.alpha(preserved)).isEqualTo(0x66)
        assertThat(Color.red(preserved)).isGreaterThan(220)
        assertThat(Color.green(preserved)).isGreaterThan(200)
        assertThat(Color.blue(preserved)).isLessThan(100)
    }
}

