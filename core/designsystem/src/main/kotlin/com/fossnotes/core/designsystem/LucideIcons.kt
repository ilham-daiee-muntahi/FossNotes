package com.fossnotes.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Minimalist 2px-stroke open-source Lucide Icons (https://lucide.dev, ISC License)
 * compiled into native Jetpack Compose [ImageVector]s for crisp UI rendering at any DPI.
 */
object LucideIcons {

    private fun buildIcon(name: String, vararg paths: String): ImageVector {
        val builder = ImageVector.Builder(
            name = "Lucide.$name",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        )
        for (d in paths) {
            val nodes = PathParser().parsePathString(d).toNodes()
            builder.addPath(
                pathData = nodes,
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return builder.build()
    }

    val Folder: ImageVector by lazy {
        buildIcon(
            "Folder",
            "M20 20a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 7.93 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2Z",
        )
    }

    val FolderPlus: ImageVector by lazy {
        buildIcon(
            "FolderPlus",
            "M12 10v6",
            "M9 13h6",
            "M20 20a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 7.93 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2Z",
        )
    }

    val LayoutGrid: ImageVector by lazy {
        buildIcon(
            "LayoutGrid",
            "M 4.000 3.000 H 9.000 A 1.000 1.000 0 0 1 10.000 4.000 V 9.000 A 1.000 1.000 0 0 1 9.000 10.000 H 4.000 A 1.000 1.000 0 0 1 3.000 9.000 V 4.000 A 1.000 1.000 0 0 1 4.000 3.000 Z",
            "M 15.000 3.000 H 20.000 A 1.000 1.000 0 0 1 21.000 4.000 V 9.000 A 1.000 1.000 0 0 1 20.000 10.000 H 15.000 A 1.000 1.000 0 0 1 14.000 9.000 V 4.000 A 1.000 1.000 0 0 1 15.000 3.000 Z",
            "M 15.000 14.000 H 20.000 A 1.000 1.000 0 0 1 21.000 15.000 V 20.000 A 1.000 1.000 0 0 1 20.000 21.000 H 15.000 A 1.000 1.000 0 0 1 14.000 20.000 V 15.000 A 1.000 1.000 0 0 1 15.000 14.000 Z",
            "M 4.000 14.000 H 9.000 A 1.000 1.000 0 0 1 10.000 15.000 V 20.000 A 1.000 1.000 0 0 1 9.000 21.000 H 4.000 A 1.000 1.000 0 0 1 3.000 20.000 V 15.000 A 1.000 1.000 0 0 1 4.000 14.000 Z",
        )
    }

    val List: ImageVector by lazy {
        buildIcon(
            "List",
            "M3 5h.01",
            "M3 12h.01",
            "M3 19h.01",
            "M8 5h13",
            "M8 12h13",
            "M8 19h13",
        )
    }

    val Search: ImageVector by lazy {
        buildIcon(
            "Search",
            "m21 21-4.34-4.34",
            "M 3.000 11.000 a 8.000 8.000 0 1 0 16.000 0 a 8.000 8.000 0 1 0 -16.000 0",
        )
    }

    val Settings: ImageVector by lazy {
        buildIcon(
            "Settings",
            "M9.671 4.136a2.34 2.34 0 0 1 4.659 0 2.34 2.34 0 0 0 3.319 1.915 2.34 2.34 0 0 1 2.33 4.033 2.34 2.34 0 0 0 0 3.831 2.34 2.34 0 0 1-2.33 4.033 2.34 2.34 0 0 0-3.319 1.915 2.34 2.34 0 0 1-4.659 0 2.34 2.34 0 0 0-3.32-1.915 2.34 2.34 0 0 1-2.33-4.033 2.34 2.34 0 0 0 0-3.831A2.34 2.34 0 0 1 6.35 6.051a2.34 2.34 0 0 0 3.319-1.915",
            "M 9.000 12.000 a 3.000 3.000 0 1 0 6.000 0 a 3.000 3.000 0 1 0 -6.000 0",
        )
    }

    val Cloud: ImageVector by lazy {
        buildIcon(
            "Cloud",
            "M17.5 19H9a7 7 0 1 1 6.71-9h1.79a4.5 4.5 0 1 1 0 9",
        )
    }

    val CircleCheck: ImageVector by lazy {
        buildIcon(
            "CircleCheck",
            "M 2.000 12.000 a 10.000 10.000 0 1 0 20.000 0 a 10.000 10.000 0 1 0 -20.000 0",
            "m16 9-5.5 5.5L8 12",
        )
    }

    val Ellipsis: ImageVector by lazy {
        buildIcon(
            "Ellipsis",
            "M 11.000 12.000 a 1.000 1.000 0 1 0 2.000 0 a 1.000 1.000 0 1 0 -2.000 0",
            "M 18.000 12.000 a 1.000 1.000 0 1 0 2.000 0 a 1.000 1.000 0 1 0 -2.000 0",
            "M 4.000 12.000 a 1.000 1.000 0 1 0 2.000 0 a 1.000 1.000 0 1 0 -2.000 0",
        )
    }

    val Menu: ImageVector by lazy {
        buildIcon(
            "Menu",
            "M4 5h16",
            "M4 12h16",
            "M4 19h16",
        )
    }

    val Plus: ImageVector by lazy {
        buildIcon(
            "Plus",
            "M5 12h14",
            "M12 5v14",
        )
    }

    val FileText: ImageVector by lazy {
        buildIcon(
            "FileText",
            "M6 22a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h8a2.4 2.4 0 0 1 1.704.706l3.588 3.588A2.4 2.4 0 0 1 20 8v12a2 2 0 0 1-2 2z",
            "M14 2v5a1 1 0 0 0 1 1h5",
            "M10 9H8",
            "M16 13H8",
            "M16 17H8",
        )
    }

    val Heart: ImageVector by lazy {
        buildIcon(
            "Heart",
            "M2 9.5a5.5 5.5 0 0 1 9.591-3.676.56.56 0 0 0 .818 0A5.49 5.49 0 0 1 22 9.5c0 2.29-1.5 4-3 5.5l-5.492 5.313a2 2 0 0 1-3 .019L5 15c-1.5-1.5-3-3.2-3-5.5",
        )
    }

    val Star: ImageVector by lazy {
        buildIcon(
            "Star",
            "M11.525 2.295a.53.53 0 0 1 .95 0l2.31 4.679a2.12 2.12 0 0 0 1.595 1.16l5.166.756a.53.53 0 0 1 .294.904l-3.736 3.638a2.12 2.12 0 0 0-.611 1.878l.882 5.14a.53.53 0 0 1-.771.56l-4.618-2.428a2.12 2.12 0 0 0-1.973 0L6.396 21.01a.53.53 0 0 1-.77-.56l.881-5.139a2.12 2.12 0 0 0-.611-1.879L2.16 9.795a.53.53 0 0 1 .294-.906l5.165-.755a2.12 2.12 0 0 0 1.597-1.16z",
        )
    }

    val ArrowLeft: ImageVector by lazy {
        buildIcon(
            "ArrowLeft",
            "m12 19-7-7 7-7",
            "M19 12H5",
        )
    }

    val Lock: ImageVector by lazy {
        buildIcon(
            "Lock",
            "M 5.000 11.000 H 19.000 A 2.000 2.000 0 0 1 21.000 13.000 V 20.000 A 2.000 2.000 0 0 1 19.000 22.000 H 5.000 A 2.000 2.000 0 0 1 3.000 20.000 V 13.000 A 2.000 2.000 0 0 1 5.000 11.000 Z",
            "M7 11V7a5 5 0 0 1 10 0v4",
        )
    }

    val EllipsisVertical: ImageVector by lazy {
        buildIcon(
            "EllipsisVertical",
            "M 11.000 12.000 a 1.000 1.000 0 1 0 2.000 0 a 1.000 1.000 0 1 0 -2.000 0",
            "M 11.000 5.000 a 1.000 1.000 0 1 0 2.000 0 a 1.000 1.000 0 1 0 -2.000 0",
            "M 11.000 19.000 a 1.000 1.000 0 1 0 2.000 0 a 1.000 1.000 0 1 0 -2.000 0",
        )
    }

    val X: ImageVector by lazy {
        buildIcon(
            "X",
            "M18 6 6 18",
            "m6 6 12 12",
        )
    }

    val ChevronDown: ImageVector by lazy {
        buildIcon(
            "ChevronDown",
            "m6 9 6 6 6-6",
        )
    }

    val ChevronRight: ImageVector by lazy {
        buildIcon(
            "ChevronRight",
            "m9 18 6-6-6-6",
        )
    }

    val PenTool: ImageVector by lazy {
        buildIcon(
            "PenTool",
            "m18 13-.654-4.736a4 4 0 0 0-2.756-3.266l-9.163-2.9a2 2 0 0 0-2.017.493l-.82.819a2 2 0 0 0-.492 2.017l2.9 9.163a4 4 0 0 0 3.266 2.756L13 18",
            "M18.648 12.352a1.205 1.205 0 0 1 1.704 0l1.296 1.296a1.205 1.205 0 0 1 0 1.704l-6.296 6.296a1.205 1.205 0 0 1-1.704 0l-1.296-1.296a1.205 1.205 0 0 1 0-1.704z",
            "m3 3 6.586 6.586",
            "M 9.000 11.000 a 2.000 2.000 0 1 0 4.000 0 a 2.000 2.000 0 1 0 -4.000 0",
        )
    }

    val Feather: ImageVector by lazy {
        buildIcon(
            "Feather",
            "M14.086 18.412A2 2 0 0 1 12.67 19H5v-7.672a2 2 0 0 1 .586-1.414L11.75 3.75a6 6 0 1 1 8.49 8.49z",
            "M16 8 2 22",
            "M17.488 15H9",
        )
    }

    val PenLine: ImageVector by lazy {
        buildIcon(
            "PenLine",
            "M13 21h8",
            "M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z",
        )
    }

    val Pencil: ImageVector by lazy {
        buildIcon(
            "Pencil",
            "M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z",
            "m15 5 4 4",
        )
    }

    val Highlighter: ImageVector by lazy {
        buildIcon(
            "Highlighter",
            "m9 11-6 6v3h9l3-3",
            "m22 12-4.6 4.6a2 2 0 0 1-2.8 0l-5.2-5.2a2 2 0 0 1 0-2.8L14 4",
        )
    }

    val Eraser: ImageVector by lazy {
        buildIcon(
            "Eraser",
            "M21 21H8a2 2 0 0 1-1.42-.587l-3.994-3.999a2 2 0 0 1 0-2.828l10-10a2 2 0 0 1 2.829 0l5.999 6a2 2 0 0 1 0 2.828L12.834 21",
            "m5.082 11.09 8.828 8.828",
        )
    }

    val Lasso: ImageVector by lazy {
        buildIcon(
            "Lasso",
            "M3.704 14.467a10 8 0 1 1 3.115 2.375",
            "M7 22a5 5 0 0 1-2-3.994",
            "M 3.000 16.000 a 2.000 2.000 0 1 0 4.000 0 a 2.000 2.000 0 1 0 -4.000 0",
        )
    }

    val Shapes: ImageVector by lazy {
        buildIcon(
            "Shapes",
            "M8.3 10a.7.7 0 0 1-.626-1.079L11.4 3a.7.7 0 0 1 1.198-.043L16.3 8.9a.7.7 0 0 1-.572 1.1Z",
            "M 4.000 14.000 H 9.000 A 1.000 1.000 0 0 1 10.000 15.000 V 20.000 A 1.000 1.000 0 0 1 9.000 21.000 H 4.000 A 1.000 1.000 0 0 1 3.000 20.000 V 15.000 A 1.000 1.000 0 0 1 4.000 14.000 Z",
            "M 14.000 17.500 a 3.500 3.500 0 1 0 7.000 0 a 3.500 3.500 0 1 0 -7.000 0",
        )
    }

    val Sparkles: ImageVector by lazy {
        buildIcon(
            "Sparkles",
            "M11.017 2.814a1 1 0 0 1 1.966 0l1.051 5.558a2 2 0 0 0 1.594 1.594l5.558 1.051a1 1 0 0 1 0 1.966l-5.558 1.051a2 2 0 0 0-1.594 1.594l-1.051 5.558a1 1 0 0 1-1.966 0l-1.051-5.558a2 2 0 0 0-1.594-1.594l-5.558-1.051a1 1 0 0 1 0-1.966l5.558-1.051a2 2 0 0 0 1.594-1.594z",
            "M20 2v4",
            "M22 4h-4",
            "M 2.000 20.000 a 2.000 2.000 0 1 0 4.000 0 a 2.000 2.000 0 1 0 -4.000 0",
        )
    }

    val Crosshair: ImageVector by lazy {
        buildIcon(
            "Crosshair",
            "M 2.000 12.000 a 10.000 10.000 0 1 0 20.000 0 a 10.000 10.000 0 1 0 -20.000 0",
            "M 22 12 L 18 12",
            "M 6 12 L 2 12",
            "M 12 6 L 12 2",
            "M 12 22 L 12 18",
        )
    }

    val Undo2: ImageVector by lazy {
        buildIcon(
            "Undo2",
            "M9 14 4 9l5-5",
            "M4 9h10.5a5.5 5.5 0 0 1 5.5 5.5 5.5 5.5 0 0 1-5.5 5.5H11",
        )
    }

    val Redo2: ImageVector by lazy {
        buildIcon(
            "Redo2",
            "m15 14 5-5-5-5",
            "M20 9H9.5A5.5 5.5 0 0 0 4 14.5 5.5 5.5 0 0 0 9.5 20H13",
        )
    }

    val Type: ImageVector by lazy {
        buildIcon(
            "Type",
            "M12 4v16",
            "M4 7V5a1 1 0 0 1 1-1h14a1 1 0 0 1 1 1v2",
            "M9 20h6",
        )
    }

    val Image: ImageVector by lazy {
        buildIcon(
            "Image",
            "M 5.000 3.000 H 19.000 A 2.000 2.000 0 0 1 21.000 5.000 V 19.000 A 2.000 2.000 0 0 1 19.000 21.000 H 5.000 A 2.000 2.000 0 0 1 3.000 19.000 V 5.000 A 2.000 2.000 0 0 1 5.000 3.000 Z",
            "M 7.000 9.000 a 2.000 2.000 0 1 0 4.000 0 a 2.000 2.000 0 1 0 -4.000 0",
            "m21 15-3.086-3.086a2 2 0 0 0-2.828 0L6 21",
        )
    }

    val Paperclip: ImageVector by lazy {
        buildIcon(
            "Paperclip",
            "m16 6-8.414 8.586a2 2 0 0 0 2.829 2.829l8.414-8.586a4 4 0 1 0-5.657-5.657l-8.379 8.551a6 6 0 1 0 8.485 8.485l8.379-8.551",
        )
    }

    val Sticker: ImageVector by lazy {
        buildIcon(
            "Sticker",
            "M21 9a2.4 2.4 0 0 0-.706-1.706l-3.588-3.588A2.4 2.4 0 0 0 15 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2z",
            "M15 3v5a1 1 0 0 0 1 1h5",
            "M8 13h.01",
            "M16 13h.01",
            "M10 16s.8 1 2 1c1.3 0 2-1 2-1",
        )
    }

    val Table2: ImageVector by lazy {
        buildIcon(
            "Table2",
            "M3 9h18",
            "M9 3v18",
            "M 5.000 3.000 H 19.000 A 2.000 2.000 0 0 1 21.000 5.000 V 19.000 A 2.000 2.000 0 0 1 19.000 21.000 H 5.000 A 2.000 2.000 0 0 1 3.000 19.000 V 5.000 A 2.000 2.000 0 0 1 5.000 3.000 Z",
        )
    }

    val ScanText: ImageVector by lazy {
        buildIcon(
            "ScanText",
            "M3 7V5a2 2 0 0 1 2-2h2",
            "M17 3h2a2 2 0 0 1 2 2v2",
            "M21 17v2a2 2 0 0 1-2 2h-2",
            "M7 21H5a2 2 0 0 1-2-2v-2",
            "M7 8h8",
            "M7 12h10",
            "M7 16h6",
        )
    }

    val Crop: ImageVector by lazy {
        buildIcon(
            "Crop",
            "M6 2v14a2 2 0 0 0 2 2h14",
            "M18 22V8a2 2 0 0 0-2-2H2",
        )
    }

    val Ruler: ImageVector by lazy {
        buildIcon(
            "Ruler",
            "M21.3 15.3a2.4 2.4 0 0 1 0 3.4l-2.6 2.6a2.4 2.4 0 0 1-3.4 0L2.7 8.7a2.41 2.41 0 0 1 0-3.4l2.6-2.6a2.41 2.41 0 0 1 3.4 0Z",
            "m14.5 12.5 2-2",
            "m11.5 9.5 2-2",
            "m8.5 6.5 2-2",
            "m17.5 15.5 2-2",
        )
    }

    val Mic: ImageVector by lazy {
        buildIcon(
            "Mic",
            "M12 19v3",
            "M19 10v2a7 7 0 0 1-14 0v-2",
            "M 12.000 2.000 H 12.000 A 3.000 3.000 0 0 1 15.000 5.000 V 12.000 A 3.000 3.000 0 0 1 12.000 15.000 H 12.000 A 3.000 3.000 0 0 1 9.000 12.000 V 5.000 A 3.000 3.000 0 0 1 12.000 2.000 Z",
        )
    }

    val Volume2: ImageVector by lazy {
        buildIcon(
            "Volume2",
            "M11 4.702a.705.705 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.705.705 0 0 0 11 19.298z",
            "M16 9a5 5 0 0 1 0 6",
            "M19.364 18.364a9 9 0 0 0 0-12.728",
        )
    }

    val Share2: ImageVector by lazy {
        buildIcon(
            "Share2",
            "M 15.000 5.000 a 3.000 3.000 0 1 0 6.000 0 a 3.000 3.000 0 1 0 -6.000 0",
            "M 3.000 12.000 a 3.000 3.000 0 1 0 6.000 0 a 3.000 3.000 0 1 0 -6.000 0",
            "M 15.000 19.000 a 3.000 3.000 0 1 0 6.000 0 a 3.000 3.000 0 1 0 -6.000 0",
            "M 8.59 13.51 L 15.42 17.49",
            "M 15.41 6.51 L 8.59 10.49",
        )
    }

    val Hand: ImageVector by lazy {
        buildIcon(
            "Hand",
            "M18 11V6a2 2 0 0 0-2-2 2 2 0 0 0-2 2",
            "M14 10V4a2 2 0 0 0-2-2 2 2 0 0 0-2 2v2",
            "M10 10.5V6a2 2 0 0 0-2-2 2 2 0 0 0-2 2v8",
            "M18 8a2 2 0 1 1 4 0v6a8 8 0 0 1-8 8h-2c-2.8 0-4.5-.86-5.99-2.34l-3.6-3.6a2 2 0 0 1 2.83-2.82L7 15",
        )
    }

    val Bookmark: ImageVector by lazy {
        buildIcon(
            "Bookmark",
            "M17 3a2 2 0 0 1 2 2v15a1 1 0 0 1-1.496.868l-4.512-2.578a2 2 0 0 0-1.984 0l-4.512 2.578A1 1 0 0 1 5 20V5a2 2 0 0 1 2-2z",
        )
    }

    val Copy: ImageVector by lazy {
        buildIcon(
            "Copy",
            "M 10.000 8.000 H 20.000 A 2.000 2.000 0 0 1 22.000 10.000 V 20.000 A 2.000 2.000 0 0 1 20.000 22.000 H 10.000 A 2.000 2.000 0 0 1 8.000 20.000 V 10.000 A 2.000 2.000 0 0 1 10.000 8.000 Z",
            "M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2",
        )
    }

    val Scissors: ImageVector by lazy {
        buildIcon(
            "Scissors",
            "M 3.000 6.000 a 3.000 3.000 0 1 0 6.000 0 a 3.000 3.000 0 1 0 -6.000 0",
            "M8.12 8.12 12 12",
            "M20 4 8.12 15.88",
            "M 3.000 18.000 a 3.000 3.000 0 1 0 6.000 0 a 3.000 3.000 0 1 0 -6.000 0",
            "M14.8 14.8 20 20",
        )
    }

    val RotateCcw: ImageVector by lazy {
        buildIcon(
            "RotateCcw",
            "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8",
            "M3 3v5h5",
        )
    }

    val Send: ImageVector by lazy {
        buildIcon(
            "Send",
            "M10.03 15.76a3 3 0 0 0-1.8-1.8l-5.71-2.08a1 1 0 0 1 .1-1.8l17-7a1 1 0 0 1 1.3 1.3l-7 17a1 1 0 0 1-1.86-.04z",
            "M20.7 3.3 9.34 14.66",
        )
    }

    val Bot: ImageVector by lazy {
        buildIcon(
            "Bot",
            "M12 8V4H8",
            "M 6.000 8.000 H 18.000 A 2.000 2.000 0 0 1 20.000 10.000 V 18.000 A 2.000 2.000 0 0 1 18.000 20.000 H 6.000 A 2.000 2.000 0 0 1 4.000 18.000 V 10.000 A 2.000 2.000 0 0 1 6.000 8.000 Z",
            "M2 14h2",
            "M20 14h2",
            "M15 13v2",
            "M9 13v2",
        )
    }

    val Maximize2: ImageVector by lazy {
        buildIcon(
            "Maximize2",
            "M15 3h6v6",
            "m21 3-7 7",
            "m3 21 7-7",
            "M9 21H3v-6",
        )
    }

    val FilePlus: ImageVector by lazy {
        buildIcon(
            "FilePlus",
            "M6 22a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h8a2.4 2.4 0 0 1 1.704.706l3.588 3.588A2.4 2.4 0 0 1 20 8v12a2 2 0 0 1-2 2z",
            "M14 2v5a1 1 0 0 0 1 1h5",
            "M9 15h6",
            "M12 18v-6",
        )
    }

    val NotebookPen: ImageVector by lazy {
        buildIcon(
            "NotebookPen",
            "M13.4 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-7.4",
            "M2 6h4",
            "M2 10h4",
            "M2 14h4",
            "M2 18h4",
            "M21.378 5.626a1 1 0 1 0-3.004-3.004l-5.01 5.012a2 2 0 0 0-.506.854l-.837 2.87a.5.5 0 0 0 .62.62l2.87-.837a2 2 0 0 0 .854-.506z",
        )
    }

    val PanelLeft: ImageVector by lazy {
        buildIcon(
            "PanelLeft",
            "M 5.000 3.000 H 19.000 A 2.000 2.000 0 0 1 21.000 5.000 V 19.000 A 2.000 2.000 0 0 1 19.000 21.000 H 5.000 A 2.000 2.000 0 0 1 3.000 19.000 V 5.000 A 2.000 2.000 0 0 1 5.000 3.000 Z",
            "M9 3v18",
        )
    }

    val LayoutDashboard: ImageVector by lazy {
        buildIcon(
            "LayoutDashboard",
            "M 4.000 3.000 H 9.000 A 1.000 1.000 0 0 1 10.000 4.000 V 11.000 A 1.000 1.000 0 0 1 9.000 12.000 H 4.000 A 1.000 1.000 0 0 1 3.000 11.000 V 4.000 A 1.000 1.000 0 0 1 4.000 3.000 Z",
            "M 15.000 3.000 H 20.000 A 1.000 1.000 0 0 1 21.000 4.000 V 7.000 A 1.000 1.000 0 0 1 20.000 8.000 H 15.000 A 1.000 1.000 0 0 1 14.000 7.000 V 4.000 A 1.000 1.000 0 0 1 15.000 3.000 Z",
            "M 15.000 12.000 H 20.000 A 1.000 1.000 0 0 1 21.000 13.000 V 20.000 A 1.000 1.000 0 0 1 20.000 21.000 H 15.000 A 1.000 1.000 0 0 1 14.000 20.000 V 13.000 A 1.000 1.000 0 0 1 15.000 12.000 Z",
            "M 4.000 16.000 H 9.000 A 1.000 1.000 0 0 1 10.000 17.000 V 20.000 A 1.000 1.000 0 0 1 9.000 21.000 H 4.000 A 1.000 1.000 0 0 1 3.000 20.000 V 17.000 A 1.000 1.000 0 0 1 4.000 16.000 Z",
        )
    }

    val WandSparkles: ImageVector by lazy {
        buildIcon(
            "WandSparkles",
            "m21.64 3.64-1.28-1.28a1.21 1.21 0 0 0-1.72 0L2.36 18.64a1.21 1.21 0 0 0 0 1.72l1.28 1.28a1.2 1.2 0 0 0 1.72 0L21.64 5.36a1.2 1.2 0 0 0 0-1.72",
            "m14 7 3 3",
            "M5 6v4",
            "M19 14v4",
            "M10 2v2",
            "M7 8H3",
            "M21 16h-4",
            "M11 3H9",
        )
    }

    val Eye: ImageVector by lazy {
        buildIcon(
            "Eye",
            "M2.062 12.348a1 1 0 0 1 0-.696 10.75 10.75 0 0 1 19.876 0 1 1 0 0 1 0 .696 10.75 10.75 0 0 1-19.876 0",
            "M 9.000 12.000 a 3.000 3.000 0 1 0 6.000 0 a 3.000 3.000 0 1 0 -6.000 0",
        )
    }

    val Layers: ImageVector by lazy {
        buildIcon(
            "Layers",
            "M12.83 2.18a2 2 0 0 0-1.66 0L2.6 6.08a1 1 0 0 0 0 1.83l8.58 3.91a2 2 0 0 0 1.66 0l8.58-3.9a1 1 0 0 0 0-1.83z",
            "M2 12a1 1 0 0 0 .58.91l8.6 3.91a2 2 0 0 0 1.65 0l8.58-3.9A1 1 0 0 0 22 12",
            "M2 17a1 1 0 0 0 .58.91l8.6 3.91a2 2 0 0 0 1.65 0l8.58-3.9A1 1 0 0 0 22 17",
        )
    }

    val Italic: ImageVector by lazy {
        buildIcon(
            "Italic",
            "M 19 4 L 10 4",
            "M 14 20 L 5 20",
            "M 15 4 L 9 20",
        )
    }

    val Underline: ImageVector by lazy {
        buildIcon(
            "Underline",
            "M6 4v6a6 6 0 0 0 12 0V4",
            "M 4 20 L 20 20",
        )
    }

    val Palette: ImageVector by lazy {
        buildIcon(
            "Palette",
            "M12 22a1 1 0 0 1 0-20 10 9 0 0 1 10 9 5 5 0 0 1-5 5h-2.25a1.75 1.75 0 0 0-1.4 2.8l.3.4a1.75 1.75 0 0 1-1.4 2.8z",
            "M 13.000 6.500 a 0.500 0.500 0 1 0 1.000 0 a 0.500 0.500 0 1 0 -1.000 0",
            "M 17.000 10.500 a 0.500 0.500 0 1 0 1.000 0 a 0.500 0.500 0 1 0 -1.000 0",
            "M 6.000 12.500 a 0.500 0.500 0 1 0 1.000 0 a 0.500 0.500 0 1 0 -1.000 0",
            "M 8.000 7.500 a 0.500 0.500 0 1 0 1.000 0 a 0.500 0.500 0 1 0 -1.000 0",
        )
    }

    val Check: ImageVector by lazy {
        buildIcon(
            "Check",
            "M20 6 9 17l-5-5",
        )
    }

    val RefreshCw: ImageVector by lazy {
        buildIcon(
            "RefreshCw",
            "M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8",
            "M21 3v5h-5",
            "M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16",
            "M8 16H3v5",
        )
    }

    val Columns2: ImageVector by lazy {
        buildIcon(
            "Columns2",
            "M 5.000 3.000 H 19.000 A 2.000 2.000 0 0 1 21.000 5.000 V 19.000 A 2.000 2.000 0 0 1 19.000 21.000 H 5.000 A 2.000 2.000 0 0 1 3.000 19.000 V 5.000 A 2.000 2.000 0 0 1 5.000 3.000 Z",
            "M12 3v18",
        )
    }

    val Rows2: ImageVector by lazy {
        buildIcon(
            "Rows2",
            "M 5.000 3.000 H 19.000 A 2.000 2.000 0 0 1 21.000 5.000 V 19.000 A 2.000 2.000 0 0 1 19.000 21.000 H 5.000 A 2.000 2.000 0 0 1 3.000 19.000 V 5.000 A 2.000 2.000 0 0 1 5.000 3.000 Z",
            "M3 12h18",
        )
    }

    val SquareDashed: ImageVector by lazy {
        buildIcon(
            "SquareDashed",
            "M5 3a2 2 0 0 0-2 2",
            "M19 3a2 2 0 0 1 2 2",
            "M21 19a2 2 0 0 1-2 2",
            "M5 21a2 2 0 0 1-2-2",
            "M9 3h1",
            "M9 21h1",
            "M14 3h1",
            "M14 21h1",
            "M3 9v1",
            "M21 9v1",
            "M3 14v1",
            "M21 14v1",
        )
    }

    val Trash2: ImageVector by lazy {
        buildIcon(
            "Trash2",
            "M10 11v6",
            "M14 11v6",
            "M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6",
            "M3 6h18",
            "M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2",
        )
    }

    val Unlock: ImageVector by lazy {
        buildIcon(
            "Unlock",
            "M 5.000 11.000 H 19.000 A 2.000 2.000 0 0 1 21.000 13.000 V 20.000 A 2.000 2.000 0 0 1 19.000 22.000 H 5.000 A 2.000 2.000 0 0 1 3.000 20.000 V 13.000 A 2.000 2.000 0 0 1 5.000 11.000 Z",
            "M7 11V7a5 5 0 0 1 9.9-1",
        )
    }

    val AlignLeft: ImageVector by lazy {
        buildIcon(
            "AlignLeft",
            "M21 5H3",
            "M15 12H3",
            "M17 19H3",
        )
    }

    val AlignCenter: ImageVector by lazy {
        buildIcon(
            "AlignCenter",
            "M21 5H3",
            "M17 12H7",
            "M19 19H5",
        )
    }

    val AlignRight: ImageVector by lazy {
        buildIcon(
            "AlignRight",
            "M21 5H3",
            "M21 12H9",
            "M21 19H7",
        )
    }

    val GripVertical: ImageVector by lazy {
        buildIcon(
            "GripVertical",
            "M 8.000 12.000 a 1.000 1.000 0 1 0 2.000 0 a 1.000 1.000 0 1 0 -2.000 0",
            "M 8.000 5.000 a 1.000 1.000 0 1 0 2.000 0 a 1.000 1.000 0 1 0 -2.000 0",
            "M 8.000 19.000 a 1.000 1.000 0 1 0 2.000 0 a 1.000 1.000 0 1 0 -2.000 0",
            "M 14.000 12.000 a 1.000 1.000 0 1 0 2.000 0 a 1.000 1.000 0 1 0 -2.000 0",
            "M 14.000 5.000 a 1.000 1.000 0 1 0 2.000 0 a 1.000 1.000 0 1 0 -2.000 0",
            "M 14.000 19.000 a 1.000 1.000 0 1 0 2.000 0 a 1.000 1.000 0 1 0 -2.000 0",
        )
    }

    val GripHorizontal: ImageVector by lazy {
        buildIcon(
            "GripHorizontal",
            "M 11.000 9.000 a 1.000 1.000 0 1 0 2.000 0 a 1.000 1.000 0 1 0 -2.000 0",
            "M 18.000 9.000 a 1.000 1.000 0 1 0 2.000 0 a 1.000 1.000 0 1 0 -2.000 0",
            "M 4.000 9.000 a 1.000 1.000 0 1 0 2.000 0 a 1.000 1.000 0 1 0 -2.000 0",
            "M 11.000 15.000 a 1.000 1.000 0 1 0 2.000 0 a 1.000 1.000 0 1 0 -2.000 0",
            "M 18.000 15.000 a 1.000 1.000 0 1 0 2.000 0 a 1.000 1.000 0 1 0 -2.000 0",
            "M 4.000 15.000 a 1.000 1.000 0 1 0 2.000 0 a 1.000 1.000 0 1 0 -2.000 0",
        )
    }

    val ChevronLeft: ImageVector by lazy {
        buildIcon(
            "ChevronLeft",
            "m15 18-6-6 6-6",
        )
    }

    val ChevronUp: ImageVector by lazy {
        buildIcon(
            "ChevronUp",
            "m18 15-6-6-6 6",
        )
    }

    val Maximize: ImageVector by lazy {
        buildIcon(
            "Maximize",
            "M15 3h6v6",
            "m21 3-7 7",
            "m3 21 7-7",
            "M9 21H3v-6",
        )
    }

    val TableProperties: ImageVector by lazy {
        buildIcon(
            "TableProperties",
            "M12 3v18",
            "M 5.000 3.000 H 19.000 A 2.000 2.000 0 0 1 21.000 5.000 V 19.000 A 2.000 2.000 0 0 1 19.000 21.000 H 5.000 A 2.000 2.000 0 0 1 3.000 19.000 V 5.000 A 2.000 2.000 0 0 1 5.000 3.000 Z",
            "M3 9h18",
            "M3 15h18",
        )
    }

    val ArrowUpDown: ImageVector by lazy {
        buildIcon(
            "ArrowUpDown",
            "m21 16-4 4-4-4",
            "M17 20V4",
            "m3 8 4-4 4 4",
            "M7 4v16",
        )
    }

    val ArrowLeftRight: ImageVector by lazy {
        buildIcon(
            "ArrowLeftRight",
            "M8 3 4 7l4 4",
            "M4 7h16",
            "m16 21 4-4-4-4",
            "M20 17H4",
        )
    }

    val Languages: ImageVector by lazy {
        buildIcon(
            "Languages",
            "m5 8 6 6",
            "m4 14 6-6 2-3",
            "M2 5h12",
            "M7 2h1",
            "m22 22-5-10-5 10",
            "M14 18h6",
        )
    }

    val BookOpen: ImageVector by lazy {
        buildIcon(
            "BookOpen",
            "M12 7v14",
            "M3 18a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h5a4 4 0 0 1 4 4 4 4 0 0 1 4-4h5a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1h-6a3 3 0 0 0-3 3 3 3 0 0 0-3-3z",
        )
    }

    val CornerUpLeft: ImageVector by lazy {
        buildIcon(
            "CornerUpLeft",
            "M9 14 4 9l5-5",
            "M20 20v-7a4 4 0 0 0-4-4H4",
        )
    }

    val StudyTape: ImageVector by lazy {
        buildIcon(
            "StudyTape",
            "M4 7h16a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2z",
            "M9 7l-4 10",
            "M14 7l-4 10",
            "M19 7l-4 10",
        )
    }

}
