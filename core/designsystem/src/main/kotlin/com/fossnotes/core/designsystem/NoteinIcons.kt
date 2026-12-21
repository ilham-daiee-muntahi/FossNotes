package com.fossnotes.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Thin-stroke (1.5-1.65px on a 24x24 grid) vector icons crafted to match the
 * Notein dark-mode visual language across the bookshelf, drawer, editor chrome,
 * floating pill toolbar, and overflow popover menu.
 */
object NoteinIcons {

    private val strokeColor = SolidColor(Color.White)

    private inline fun strokeIcon(
        name: String,
        strokeWidth: Float = 1.55f,
        block: ImageVector.Builder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(block).build()

    private inline fun ImageVector.Builder.line(
        strokeWidth: Float = 1.55f,
        cap: StrokeCap = StrokeCap.Round,
        join: StrokeJoin = StrokeJoin.Round,
        block: PathBuilder.() -> Unit,
    ) {
        path(
            fill = null,
            stroke = strokeColor,
            strokeLineWidth = strokeWidth,
            strokeLineCap = cap,
            strokeLineJoin = join,
            pathBuilder = block,
        )
    }

    private inline fun ImageVector.Builder.solid(
        fillType: PathFillType = PathFillType.NonZero,
        block: PathBuilder.() -> Unit,
    ) {
        path(
            fill = strokeColor,
            stroke = null,
            pathFillType = fillType,
            pathBuilder = block,
        )
    }

    private fun PathBuilder.roundedRect(l: Float, t: Float, r: Float, b: Float, rad: Float) {
        moveTo(l + rad, t)
        lineTo(r - rad, t)
        quadTo(r, t, r, t + rad)
        lineTo(r, b - rad)
        quadTo(r, b, r - rad, b)
        lineTo(l + rad, b)
        quadTo(l, b, l, b - rad)
        lineTo(l, t + rad)
        quadTo(l, t, l + rad, t)
        close()
    }

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx + r, cy)
        arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, cx - r, cy)
        arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, cx + r, cy)
        close()
    }

    // ------------------------------------------------------------------
    // Bookshelf Top Bar
    // ------------------------------------------------------------------

    val MenuLines: ImageVector by lazy {
        strokeIcon("Notein.MenuLines") {
            line(1.55f) {
                moveTo(4f, 7f); lineTo(20f, 7f)
                moveTo(4f, 12f); lineTo(20f, 12f)
                moveTo(4f, 17f); lineTo(20f, 17f)
            }
        }
    }

    val CloudCheck: ImageVector by lazy {
        strokeIcon("Notein.CloudCheck") {
            line(1.5f) {
                moveTo(7.2f, 18.2f)
                horizontalLineTo(17.3f)
                curveTo(19.6f, 18.2f, 21.3f, 16.5f, 21.3f, 14.3f)
                curveTo(21.3f, 12.3f, 19.9f, 10.7f, 18.0f, 10.4f)
                curveTo(17.5f, 7.6f, 15.1f, 5.6f, 12.2f, 5.6f)
                curveTo(9.0f, 5.6f, 6.5f, 8.0f, 6.3f, 11.1f)
                curveTo(4.3f, 11.4f, 2.7f, 13.0f, 2.7f, 15.0f)
                curveTo(2.7f, 16.8f, 4.7f, 18.2f, 7.2f, 18.2f)
                close()
            }
            line(1.5f) {
                moveTo(9.2f, 13.1f)
                lineTo(11.3f, 15.2f)
                lineTo(15.2f, 11.2f)
            }
        }
    }

    val Search: ImageVector by lazy {
        strokeIcon("Notein.Search") {
            line(1.55f) {
                circle(10.8f, 10.8f, 6.4f)
                moveTo(15.6f, 15.6f); lineTo(20.2f, 20.2f)
            }
        }
    }

    val SettingsGear: ImageVector by lazy {
        strokeIcon("Notein.SettingsGear") {
            line(1.45f) {
                circle(12f, 12f, 3.0f)
            }
            line(1.4f) {
                moveTo(12f, 3.0f)
                lineTo(13.6f, 3.0f); lineTo(14.1f, 5.2f)
                lineTo(15.8f, 5.9f); lineTo(17.7f, 4.6f)
                lineTo(19.4f, 6.3f); lineTo(18.1f, 8.2f)
                lineTo(18.8f, 9.9f); lineTo(21.0f, 10.4f)
                lineTo(21.0f, 13.6f); lineTo(18.8f, 14.1f)
                lineTo(18.1f, 15.8f); lineTo(19.4f, 17.7f)
                lineTo(17.7f, 19.4f); lineTo(15.8f, 18.1f)
                lineTo(14.1f, 18.8f); lineTo(13.6f, 21.0f)
                lineTo(10.4f, 21.0f); lineTo(9.9f, 18.8f)
                lineTo(8.2f, 18.1f); lineTo(6.3f, 19.4f)
                lineTo(4.6f, 17.7f); lineTo(5.9f, 15.8f)
                lineTo(5.2f, 14.1f); lineTo(3.0f, 13.6f)
                lineTo(3.0f, 10.4f); lineTo(5.2f, 9.9f)
                lineTo(5.9f, 8.2f); lineTo(4.6f, 6.3f)
                lineTo(6.3f, 4.6f); lineTo(8.2f, 5.9f)
                lineTo(9.9f, 5.2f); lineTo(10.4f, 3.0f)
                close()
            }
        }
    }

    val CheckCircle: ImageVector by lazy {
        strokeIcon("Notein.CheckCircle") {
            line(1.5f) {
                circle(12f, 12f, 8.7f)
                moveTo(8.3f, 12.2f)
                lineTo(10.9f, 14.8f)
                lineTo(15.9f, 9.6f)
            }
        }
    }

    val MoreCircle: ImageVector by lazy {
        strokeIcon("Notein.MoreCircle") {
            line(1.45f) {
                circle(12f, 12f, 8.7f)
            }
            solid {
                circle(8.2f, 12f, 1.0f)
                circle(12f, 12f, 1.0f)
                circle(15.8f, 12f, 1.0f)
            }
        }
    }

    // ------------------------------------------------------------------
    // Navigation Drawer
    // ------------------------------------------------------------------

    val ArchiveBox: ImageVector by lazy {
        strokeIcon("Notein.ArchiveBox") {
            line(1.5f) {
                roundedRect(3.2f, 4.2f, 20.8f, 8.4f, 1.3f)
                moveTo(4.8f, 8.4f); lineTo(4.8f, 18.4f)
                quadTo(4.8f, 19.8f, 6.2f, 19.8f)
                lineTo(17.8f, 19.8f)
                quadTo(19.2f, 19.8f, 19.2f, 18.4f)
                lineTo(19.2f, 8.4f)
                moveTo(9.8f, 12.4f); lineTo(14.2f, 12.4f)
            }
        }
    }

    val HistoryClock: ImageVector by lazy {
        strokeIcon("Notein.HistoryClock") {
            line(1.5f) {
                // Counter-clockwise arc from ~9 o'clock around bottom/right/top back to ~10:30
                moveTo(3.8f, 12.0f)
                arcTo(8.2f, 8.2f, 0f, isMoreThanHalf = true, isPositiveArc = false, 6.1f, 6.3f)
                lineTo(4.0f, 8.4f)
                moveTo(4.0f, 4.6f); lineTo(4.0f, 8.4f); lineTo(7.8f, 8.4f)
                moveTo(12f, 7.6f); lineTo(12f, 12.2f); lineTo(15.2f, 14.0f)
            }
        }
    }

    val HeartOutline: ImageVector by lazy {
        strokeIcon("Notein.HeartOutline") {
            line(1.5f) {
                moveTo(12f, 19.8f)
                curveTo(12f, 19.8f, 4.0f, 14.8f, 4.0f, 9.2f)
                curveTo(4.0f, 6.6f, 6.0f, 4.7f, 8.4f, 4.7f)
                curveTo(9.9f, 4.7f, 11.2f, 5.4f, 12.0f, 6.6f)
                curveTo(12.8f, 5.4f, 14.1f, 4.7f, 15.6f, 4.7f)
                curveTo(18.0f, 4.7f, 20.0f, 6.6f, 20.0f, 9.2f)
                curveTo(20.0f, 14.8f, 12.0f, 19.8f, 12.0f, 19.8f)
                close()
            }
        }
    }

    val HeartFilled: ImageVector by lazy {
        strokeIcon("Notein.HeartFilled") {
            solid {
                moveTo(12f, 19.8f)
                curveTo(12f, 19.8f, 4.0f, 14.8f, 4.0f, 9.2f)
                curveTo(4.0f, 6.6f, 6.0f, 4.7f, 8.4f, 4.7f)
                curveTo(9.9f, 4.7f, 11.2f, 5.4f, 12.0f, 6.6f)
                curveTo(12.8f, 5.4f, 14.1f, 4.7f, 15.6f, 4.7f)
                curveTo(18.0f, 4.7f, 20.0f, 6.6f, 20.0f, 9.2f)
                curveTo(20.0f, 14.8f, 12.0f, 19.8f, 12.0f, 19.8f)
                close()
            }
        }
    }

    val Trash: ImageVector by lazy {
        strokeIcon("Notein.Trash") {
            line(1.5f) {
                moveTo(4.2f, 6.8f); lineTo(19.8f, 6.8f)
                moveTo(9.2f, 6.8f); lineTo(9.2f, 4.6f)
                quadTo(9.2f, 3.8f, 10.0f, 3.8f); lineTo(14.0f, 3.8f)
                quadTo(14.8f, 3.8f, 14.8f, 4.6f); lineTo(14.8f, 6.8f)
                moveTo(6.2f, 6.8f); lineTo(7.1f, 18.8f)
                quadTo(7.2f, 20.0f, 8.4f, 20.0f); lineTo(15.6f, 20.0f)
                quadTo(16.8f, 20.0f, 16.9f, 18.8f); lineTo(17.8f, 6.8f)
                moveTo(10.2f, 10.6f); lineTo(10.4f, 16.4f)
                moveTo(13.8f, 10.6f); lineTo(13.6f, 16.4f)
            }
        }
    }

    val DiamondBadge: ImageVector by lazy {
        strokeIcon("Notein.DiamondBadge") {
            line(1.35f) {
                moveTo(6.6f, 5.2f)
                lineTo(17.4f, 5.2f)
                lineTo(20.6f, 10.0f)
                lineTo(12.0f, 19.2f)
                lineTo(3.4f, 10.0f)
                close()
                moveTo(3.4f, 10.0f); lineTo(20.6f, 10.0f)
                moveTo(9.1f, 5.2f); lineTo(8.1f, 10.0f); lineTo(12.0f, 19.2f)
                moveTo(14.9f, 5.2f); lineTo(15.9f, 10.0f); lineTo(12.0f, 19.2f)
            }
        }
    }

    // ------------------------------------------------------------------
    // Bookshelf FABs
    // ------------------------------------------------------------------

    val EditPencil: ImageVector by lazy {
        strokeIcon("Notein.EditPencil") {
            line(1.65f) {
                moveTo(4.6f, 19.4f)
                lineTo(5.6f, 15.2f)
                lineTo(16.2f, 4.6f)
                quadTo(17.1f, 3.7f, 18.0f, 4.6f)
                lineTo(19.4f, 6.0f)
                quadTo(20.3f, 6.9f, 19.4f, 7.8f)
                lineTo(8.8f, 18.4f)
                close()
                moveTo(14.5f, 6.3f); lineTo(17.7f, 9.5f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        strokeIcon("Notein.Plus") {
            line(1.85f) {
                moveTo(12f, 5f); lineTo(12f, 19f)
                moveTo(5f, 12f); lineTo(19f, 12f)
            }
        }
    }

    // ------------------------------------------------------------------
    // Editor Top Bar
    // ------------------------------------------------------------------

    val BackArrow: ImageVector by lazy {
        strokeIcon("Notein.BackArrow") {
            line(1.65f) {
                moveTo(19.5f, 12f); lineTo(4.8f, 12f)
                moveTo(10.6f, 6.2f); lineTo(4.8f, 12f); lineTo(10.6f, 17.8f)
            }
        }
    }

    val PageGrid: ImageVector by lazy {
        strokeIcon("Notein.PageGrid") {
            line(1.45f) {
                roundedRect(4.0f, 4.0f, 10.2f, 10.2f, 1.5f)
                roundedRect(13.8f, 4.0f, 20.0f, 10.2f, 1.5f)
                roundedRect(4.0f, 13.8f, 10.2f, 20.0f, 1.5f)
                roundedRect(13.8f, 13.8f, 20.0f, 20.0f, 1.5f)
            }
        }
    }

    val StylusSquiggle: ImageVector by lazy {
        strokeIcon("Notein.StylusSquiggle") {
            line(1.5f) {
                // Smooth S-curve stroke on the left
                moveTo(3.2f, 8.6f)
                curveTo(3.4f, 6.4f, 6.4f, 6.2f, 6.4f, 8.8f)
                curveTo(6.4f, 11.4f, 3.5f, 14.0f, 3.5f, 16.5f)
                curveTo(3.5f, 18.8f, 6.4f, 19.0f, 7.8f, 16.6f)
                // Diagonal stylus on the right
                moveTo(11.4f, 17.4f)
                lineTo(12.2f, 14.8f)
                lineTo(19.2f, 7.8f)
                quadTo(20.1f, 6.9f, 20.8f, 7.6f)
                quadTo(21.5f, 8.3f, 20.6f, 9.2f)
                lineTo(13.6f, 16.2f)
                close()
            }
        }
    }

    val ShareExport: ImageVector by lazy {
        strokeIcon("Notein.ShareExport") {
            line(1.55f) {
                moveTo(12f, 14.2f); lineTo(12f, 4.2f)
                moveTo(8.5f, 7.7f); lineTo(12f, 4.2f); lineTo(15.5f, 7.7f)
                moveTo(7.4f, 10.2f); lineTo(5.8f, 10.2f)
                quadTo(4.2f, 10.2f, 4.2f, 11.8f); lineTo(4.2f, 18.2f)
                quadTo(4.2f, 19.8f, 5.8f, 19.8f); lineTo(18.2f, 19.8f)
                quadTo(19.8f, 19.8f, 19.8f, 18.2f); lineTo(19.8f, 11.8f)
                quadTo(19.8f, 10.2f, 18.2f, 10.2f); lineTo(16.6f, 10.2f)
            }
        }
    }

    val MoreHorizontal: ImageVector by lazy {
        strokeIcon("Notein.MoreHorizontal") {
            solid {
                circle(6.2f, 12f, 1.35f)
                circle(12f, 12f, 1.35f)
                circle(17.8f, 12f, 1.35f)
            }
        }
    }

    // ------------------------------------------------------------------
    // Editor Floating Pill Toolbar
    // ------------------------------------------------------------------

    val Undo: ImageVector by lazy {
        strokeIcon("Notein.Undo") {
            line(1.55f) {
                moveTo(8.2f, 6.2f); lineTo(4.5f, 9.8f); lineTo(8.2f, 13.4f)
                moveTo(4.8f, 9.8f); lineTo(13.8f, 9.8f)
                curveTo(17.0f, 9.8f, 19.4f, 12.1f, 19.4f, 14.9f)
                curveTo(19.4f, 17.5f, 17.2f, 19.3f, 14.4f, 19.3f)
                lineTo(12.2f, 19.3f)
            }
        }
    }

    val Redo: ImageVector by lazy {
        strokeIcon("Notein.Redo") {
            line(1.55f) {
                moveTo(15.8f, 6.2f); lineTo(19.5f, 9.8f); lineTo(15.8f, 13.4f)
                moveTo(19.2f, 9.8f); lineTo(10.2f, 9.8f)
                curveTo(7.0f, 9.8f, 4.6f, 12.1f, 4.6f, 14.9f)
                curveTo(4.6f, 17.5f, 6.8f, 19.3f, 9.6f, 19.3f)
                lineTo(11.8f, 19.3f)
            }
        }
    }

    val CalligraphyPen: ImageVector by lazy {
        strokeIcon("Notein.CalligraphyPen") {
            line(1.55f) {
                moveTo(4.2f, 19.8f)
                curveTo(5.0f, 16.4f, 7.6f, 14.5f, 9.4f, 12.7f)
                lineTo(17.0f, 5.1f)
                quadTo(18.0f, 4.1f, 19.0f, 5.1f)
                quadTo(20.0f, 6.1f, 19.0f, 7.1f)
                lineTo(11.4f, 14.7f)
                curveTo(9.6f, 16.5f, 7.6f, 19.0f, 4.2f, 19.8f)
                close()
                moveTo(13.8f, 8.3f); lineTo(15.8f, 10.3f)
                moveTo(4.2f, 19.8f); lineTo(9.0f, 15.0f)
            }
        }
    }

    val TextBoxA: ImageVector by lazy {
        strokeIcon("Notein.TextBoxA") {
            line(1.5f) {
                // Rounded rectangle frame with subtle dashed/corner feel
                moveTo(4.0f, 7.4f); lineTo(4.0f, 6.2f)
                quadTo(4.0f, 4.6f, 5.6f, 4.6f); lineTo(10.0f, 4.6f)
                moveTo(14.0f, 4.6f); lineTo(18.4f, 4.6f)
                quadTo(20.0f, 4.6f, 20.0f, 6.2f); lineTo(20.0f, 7.4f)
                moveTo(20.0f, 16.6f); lineTo(20.0f, 17.8f)
                quadTo(20.0f, 19.4f, 18.4f, 19.4f); lineTo(14.0f, 19.4f)
                moveTo(10.0f, 19.4f); lineTo(5.6f, 19.4f)
                quadTo(4.0f, 19.4f, 4.0f, 17.8f); lineTo(4.0f, 16.6f)
                moveTo(4.0f, 10.5f); lineTo(4.0f, 13.5f)
                moveTo(20.0f, 10.5f); lineTo(20.0f, 13.5f)
                // Letter A
                moveTo(9.0f, 16.0f); lineTo(12.0f, 8.2f); lineTo(15.0f, 16.0f)
                moveTo(9.9f, 13.6f); lineTo(14.1f, 13.6f)
            }
        }
    }

    val ImageFrame: ImageVector by lazy {
        strokeIcon("Notein.ImageFrame") {
            line(1.5f) {
                roundedRect(3.6f, 4.8f, 20.4f, 19.2f, 2.2f)
                circle(8.4f, 9.2f, 1.4f)
                moveTo(4.2f, 17.4f)
                lineTo(8.8f, 12.8f)
                lineTo(12.6f, 16.4f)
                lineTo(15.6f, 13.4f)
                lineTo(19.8f, 17.4f)
            }
        }
    }

    val StickerCard: ImageVector by lazy {
        strokeIcon("Notein.StickerCard") {
            line(1.5f) {
                roundedRect(5.2f, 3.8f, 18.8f, 20.2f, 2.2f)
                moveTo(9.4f, 3.8f); lineTo(9.4f, 5.8f); lineTo(14.6f, 5.8f); lineTo(14.6f, 3.8f)
                // Inner note / sticker mark
                moveTo(13.2f, 10.0f); lineTo(13.2f, 15.2f)
                circle(11.3f, 15.4f, 1.9f)
                moveTo(13.2f, 10.0f); lineTo(15.8f, 11.1f)
            }
        }
    }

    val TableGrid: ImageVector by lazy {
        strokeIcon("Notein.TableGrid") {
            line(1.5f) {
                roundedRect(3.6f, 5.0f, 20.4f, 19.0f, 2.0f)
                moveTo(3.6f, 10.2f); lineTo(20.4f, 10.2f)
                moveTo(3.6f, 14.8f); lineTo(20.4f, 14.8f)
                moveTo(10.0f, 10.2f); lineTo(10.0f, 19.0f)
                moveTo(15.2f, 10.2f); lineTo(15.2f, 19.0f)
            }
        }
    }

    val ScanPage: ImageVector by lazy {
        strokeIcon("Notein.ScanPage") {
            line(1.5f) {
                // Four corner brackets
                moveTo(4.0f, 8.2f); lineTo(4.0f, 5.8f)
                quadTo(4.0f, 4.2f, 5.6f, 4.2f); lineTo(8.0f, 4.2f)
                moveTo(16.0f, 4.2f); lineTo(18.4f, 4.2f)
                quadTo(20.0f, 4.2f, 20.0f, 5.8f); lineTo(20.0f, 8.2f)
                moveTo(20.0f, 15.8f); lineTo(20.0f, 18.2f)
                quadTo(20.0f, 19.8f, 18.4f, 19.8f); lineTo(16.0f, 19.8f)
                moveTo(8.0f, 19.8f); lineTo(5.6f, 19.8f)
                quadTo(4.0f, 19.8f, 4.0f, 18.2f); lineTo(4.0f, 15.8f)
                // Inner small document outline
                moveTo(8.8f, 7.6f); lineTo(13.2f, 7.6f); lineTo(15.6f, 10.0f)
                lineTo(15.6f, 16.4f); lineTo(8.8f, 16.4f); close()
                moveTo(13.0f, 7.6f); lineTo(13.0f, 10.2f); lineTo(15.6f, 10.2f)
            }
        }
    }

    val CropSnip: ImageVector by lazy {
        strokeIcon("Notein.CropSnip") {
            line(1.55f) {
                moveTo(7.4f, 3.8f); lineTo(7.4f, 15.4f)
                quadTo(7.4f, 16.6f, 8.6f, 16.6f); lineTo(20.2f, 16.6f)
                moveTo(3.8f, 7.4f); lineTo(15.4f, 7.4f)
                quadTo(16.6f, 7.4f, 16.6f, 8.6f); lineTo(16.6f, 20.2f)
            }
        }
    }

    val Ruler: ImageVector by lazy {
        strokeIcon("Notein.Ruler") {
            line(1.5f) {
                roundedRect(2.8f, 8.2f, 21.2f, 15.8f, 1.8f)
                moveTo(6.6f, 8.2f); lineTo(6.6f, 11.4f)
                moveTo(9.8f, 8.2f); lineTo(9.8f, 10.6f)
                moveTo(12.8f, 8.2f); lineTo(12.8f, 11.4f)
                moveTo(15.8f, 8.2f); lineTo(15.8f, 10.6f)
                moveTo(18.6f, 8.2f); lineTo(18.6f, 11.4f)
            }
        }
    }

    val Mic: ImageVector by lazy {
        strokeIcon("Notein.Mic") {
            line(1.5f) {
                roundedRect(9.2f, 3.8f, 14.8f, 13.0f, 2.8f)
                moveTo(6.6f, 11.0f)
                curveTo(6.6f, 14.1f, 9.0f, 16.4f, 12.0f, 16.4f)
                curveTo(15.0f, 16.4f, 17.4f, 14.1f, 17.4f, 11.0f)
                moveTo(12.0f, 16.4f); lineTo(12.0f, 20.0f)
                moveTo(8.8f, 20.0f); lineTo(15.2f, 20.0f)
            }
        }
    }

    val PlayCircle: ImageVector by lazy {
        strokeIcon("Notein.PlayCircle") {
            line(1.5f) {
                circle(12f, 12f, 8.6f)
                moveTo(10.2f, 8.6f)
                lineTo(15.8f, 12.0f)
                lineTo(10.2f, 15.4f)
                close()
            }
        }
    }

    val AiSparkles: ImageVector by lazy {
        strokeIcon("Notein.AiSparkles") {
            solid {
                // Large 4-point star
                moveTo(13.2f, 3.5f)
                quadTo(13.7f, 10.6f, 20.5f, 11.1f)
                quadTo(13.7f, 11.6f, 13.2f, 18.7f)
                quadTo(12.7f, 11.6f, 5.9f, 11.1f)
                quadTo(12.7f, 10.6f, 13.2f, 3.5f)
                close()
                // Small 4-point star at bottom-left
                moveTo(6.5f, 14.2f)
                quadTo(6.75f, 17.0f, 9.3f, 17.2f)
                quadTo(6.75f, 17.4f, 6.5f, 20.2f)
                quadTo(6.25f, 17.4f, 3.7f, 17.2f)
                quadTo(6.25f, 17.0f, 6.5f, 14.2f)
                close()
            }
        }
    }

    // ------------------------------------------------------------------
    // Editor Overflow Popover Menu
    // ------------------------------------------------------------------

    val BookOpen: ImageVector by lazy {
        strokeIcon("Notein.BookOpen") {
            line(1.5f) {
                moveTo(12f, 6.6f)
                curveTo(10.2f, 5.3f, 7.2f, 4.9f, 3.6f, 5.4f)
                lineTo(3.6f, 18.2f)
                curveTo(7.2f, 17.7f, 10.2f, 18.1f, 12f, 19.4f)
                curveTo(13.8f, 18.1f, 16.8f, 17.7f, 20.4f, 18.2f)
                lineTo(20.4f, 5.4f)
                curveTo(16.8f, 4.9f, 13.8f, 5.3f, 12f, 6.6f)
                close()
                moveTo(12f, 6.6f); lineTo(12f, 19.4f)
            }
        }
    }

    val FocusExpand: ImageVector by lazy {
        strokeIcon("Notein.FocusExpand") {
            line(1.55f) {
                moveTo(5.6f, 18.4f); lineTo(18.4f, 5.6f)
                moveTo(13.6f, 5.6f); lineTo(18.4f, 5.6f); lineTo(18.4f, 10.4f)
                moveTo(10.4f, 18.4f); lineTo(5.6f, 18.4f); lineTo(5.6f, 13.6f)
            }
        }
    }

    val TabsBar: ImageVector by lazy {
        strokeIcon("Notein.TabsBar") {
            line(1.5f) {
                roundedRect(3.2f, 5.2f, 20.8f, 18.8f, 2.0f)
                moveTo(3.2f, 10.0f); lineTo(20.8f, 10.0f)
                moveTo(12.2f, 5.2f); lineTo(12.2f, 10.0f)
            }
        }
    }

    val ChangeTemplate: ImageVector by lazy {
        strokeIcon("Notein.ChangeTemplate") {
            line(1.45f) {
                roundedRect(4.0f, 7.6f, 20.0f, 19.6f, 2.0f)
                moveTo(6.6f, 7.6f); lineTo(6.6f, 5.2f); lineTo(17.4f, 5.2f); lineTo(17.4f, 7.6f)
                // Small sparkle / plus inside
                moveTo(12.0f, 10.8f); lineTo(12.0f, 16.4f)
                moveTo(9.2f, 13.6f); lineTo(14.8f, 13.6f)
            }
        }
    }

    val AdjustMargins: ImageVector by lazy {
        strokeIcon("Notein.AdjustMargins") {
            line(1.4f) {
                // Dashed outer frame ticks
                moveTo(4.0f, 4.4f); lineTo(6.2f, 4.4f)
                moveTo(8.8f, 4.4f); lineTo(11.0f, 4.4f)
                moveTo(13.6f, 4.4f); lineTo(15.8f, 4.4f)
                moveTo(18.0f, 4.4f); lineTo(20.0f, 4.4f); lineTo(20.0f, 6.4f)
                moveTo(20.0f, 9.0f); lineTo(20.0f, 11.4f)
                moveTo(20.0f, 14.0f); lineTo(20.0f, 16.4f)
                moveTo(20.0f, 18.6f); lineTo(20.0f, 20.0f); lineTo(17.8f, 20.0f)
                moveTo(15.2f, 20.0f); lineTo(12.8f, 20.0f)
                moveTo(4.0f, 7.0f); lineTo(4.0f, 9.4f)
                // Inner corner box bottom-left + outward diagonal arrow
                roundedRect(4.0f, 11.8f, 11.8f, 19.8f, 1.2f)
                moveTo(12.6f, 11.4f); lineTo(17.2f, 6.8f)
                moveTo(13.8f, 6.8f); lineTo(17.2f, 6.8f); lineTo(17.2f, 10.2f)
            }
        }
    }

    val RotatePage: ImageVector by lazy {
        strokeIcon("Notein.RotatePage") {
            line(1.5f) {
                roundedRect(4.2f, 8.8f, 15.6f, 19.8f, 1.6f)
                moveTo(14.8f, 4.4f)
                curveTo(18.2f, 4.4f, 20.2f, 6.8f, 20.2f, 10.0f)
                moveTo(17.8f, 7.8f); lineTo(20.2f, 10.2f); lineTo(22.0f, 7.6f)
            }
        }
    }

    val CloudOutline: ImageVector by lazy {
        strokeIcon("Notein.CloudOutline") {
            line(1.5f) {
                moveTo(7.2f, 18.2f)
                horizontalLineTo(17.3f)
                curveTo(19.6f, 18.2f, 21.3f, 16.5f, 21.3f, 14.3f)
                curveTo(21.3f, 12.3f, 19.9f, 10.7f, 18.0f, 10.4f)
                curveTo(17.5f, 7.6f, 15.1f, 5.6f, 12.2f, 5.6f)
                curveTo(9.0f, 5.6f, 6.5f, 8.0f, 6.3f, 11.1f)
                curveTo(4.3f, 11.4f, 2.7f, 13.0f, 2.7f, 15.0f)
                curveTo(2.7f, 16.8f, 4.7f, 18.2f, 7.2f, 18.2f)
                close()
            }
        }
    }

    val LockOutline: ImageVector by lazy {
        strokeIcon("Notein.LockOutline") {
            line(1.5f) {
                roundedRect(5.6f, 10.6f, 18.4f, 20.0f, 2.0f)
                moveTo(8.4f, 10.6f); lineTo(8.4f, 7.8f)
                arcTo(3.6f, 3.6f, 0f, isMoreThanHalf = false, isPositiveArc = true, 15.6f, 7.8f)
                lineTo(15.6f, 10.6f)
                moveTo(12.0f, 14.4f); lineTo(12.0f, 16.6f)
            }
        }
    }

    // ------------------------------------------------------------------
    // Pen Box Left Cap
    // ------------------------------------------------------------------

    val PenStyleAdd: ImageVector by lazy {
        strokeIcon("Notein.PenStyleAdd") {
            line(1.45f) {
                // Main circle arc leaving room for + badge at bottom-right
                moveTo(19.0f, 11.4f)
                arcTo(7.4f, 7.4f, 0f, isMoreThanHalf = true, isPositiveArc = false, 12.2f, 19.2f)
                // Letter A inside
                moveTo(8.6f, 14.9f); lineTo(11.4f, 7.8f); lineTo(14.2f, 14.9f)
                moveTo(9.5f, 12.7f); lineTo(13.3f, 12.7f)
                // Outlined + badge at bottom-right (tint-safe)
                circle(17.7f, 17.5f, 3.9f)
                moveTo(17.7f, 15.6f); lineTo(17.7f, 19.4f)
                moveTo(15.8f, 17.5f); lineTo(19.6f, 17.5f)
            }
        }
    }
}
