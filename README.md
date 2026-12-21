# FossNotes

A free and open-source (FOSS) handwriting note-taking app for Android, inspired by the
architecture and feature set recovered from static analysis of Notein
(`com.orion.notein.global`, v2.1.87.0). FossNotes is primarily an independent
clean-room implementation; a small set of components and brush assets was
additionally ported from Notein's decompiled output under this project's
Apache-2.0 license, with attribution in `NOTICE.md`. The maintainers have
decided to open-source those derived pieces; see `NOTICE.md` for the rights
note.

## Features

- **Library / Bookshelf** — notes and folders, favourites, trash, labels, search,
  grid/list views, sort options, lockable notes (biometric/device credential),
  PDF and `.fossnote` document import.
- **Handwriting canvas** — Jetpack Ink (`androidx.ink`) engine with front-buffer
  in-progress strokes, `androidx.input` stylus motion prediction, and a custom
  Compose/View viewport (`FossNotesCanvasView`).
- **Tools** — fountain/ballpoint/pencil pens, highlighter, dashed line, pixel and
  stroke eraser, lasso selection, pan, shape tool with snapping, study tape,
  text boxes, tables, images/stickers, snip-and-link dual links, ruler, minimap,
  undo/redo, page templates (paper size/orientation/theme/rotation/margins),
  infinite/unbounded notes, layers, page add/reorder/bookmark.
- **Rich text** — font family/size/style, underline, alignment, line spacing,
  colour, plus ten bundled open-source (SIL OFL 1.1) handwriting/display fonts
  and a handwriting-to-text input pad (on-device ML Kit text recognition).
- **PDF** — import PDFs as note backgrounds using Android `PdfRenderer` /
  PDFBox-Android, export standard vector PDF, flattened PDF, JPEG or native
  `.fossnote` archives, with optional watermark.
- **Native archive** — `.fossnote` is a self-contained ZIP (manifest +
  metadata + strokes/rich elements) with forward-compatible `formatVersion`.
- **Audio-synced notes, OCR, AI study tools, local backup/restore, cloud sync
  configuration, split-screen/multi-window support, screen capture, timers** —
  see `docs/ARCHITECTURE.md` and `docs/NOTEIN_MAPPING.md`.
- **Local-first & private** — no telemetry; AI assistant is BYOK (user-provided
  OpenAI-compatible endpoint); cloud sync/backup settings never leave the device
  unless configured by the user.

### Feature checklist (verified against the reference app)

File Management & Organization:
- Sidebar navigation: All, Recent, Favorites, Trash + dedicated Folders and Labels tabs.
- File type filters: All, PDF, Note, Folder.
- Library controls: star/favorite, per-item menus, custom folders.
- Create/import menu: Quick Note, Standard Note, Infinite Canvas, New Folder,
  Import Document, Import Image, Import Photo, Scan Document.

Note-Taking & Editing Tools:
- Customizable core toolbar: Pen Box, Text Box, Insert Image, Insert Sticker,
  Insert Audio, Table, Snip & Bidi-Link, Screenshot, Recognize Page, Annotation.
- Rich text controls (font, size, line spacing, bold, italic, underline,
  alignment, colour) + handwriting-to-text input pad.
- Interactive tables with visual row/column grid selector.
- Ruler & protractor with angle/degree indicator and snapping.
- Snip & Bidi-Link: drag to copy or drop across split-screen to link.
- Audio recording: attach audio files or record from the toolbar (Audio tab).

AI Assistant:
- Circle to Ask: box a passage/formula/figure to extract, explain or solve.
- Document Summary: overview, key points, highlights, key terms.

PDF Reading & Study Tools:
- Text markup: highlight, underline, annotations in multiple colours.
- Instant dictionary (toggleable) and built-in translation popup.
- Quick word actions popup on selected text.
- Page overview panel: thumbnails, add/select pages, in-document search,
  sections (Pages, Outlines, Audio, Bookmarks).

View Modes & Document Controls:
- Reading mode, Focus mode, Tabs Bar toggles.
- Page actions: Change Template, Adjust Margins, Rotate Page.
- Document actions: Settings, Cloud Sync, Lock Note.

Export & Sharing:
- Page scope: Single Page, Selected Pages, All Pages.
- Formats: Standard, Flattened, JPEG, Native (.fossnote).
- Toggles: with background, with outline, with strokes/images/text box,
  include extended margins, watermark.

Settings, Sync & Account:
- Page settings: Add Page Mode, Page Number Position, text selection mode,
  Free-Moving Page + drag resistance, Adaptive Stroke Width, Mini Map.
- Sync & backup: Cloud Sync, Cloud Backup, Local Backup.
- Preferences: tool settings, guides & shapes, display (dark mode), language,
  gestures.
- Account dashboard: usage stats (Days used, Notes, Storage), Account
  Settings, What's New, Help, Feedback, About, Log Out.

## Project layout

```
app/                 Application entry (Hilt), Compose navigation host
core/model/          Serializable domain models, geometry, paper/rich models
core/database/       Room databases (library + content), DataStore preferences
core/designsystem/   Material 3 theme, ink palettes, shared components
engine/ink/          Jetpack Ink adapters, brush registry, stroke proto codec,
                     lasso hit testing, pixel/stroke mask engine, and the
                     `notein` package (ported Notein brush IDs, stroke routing,
                     XOR brush asset codec/loader, Notein brush creation)
engine/canvas/       Canvas view, viewport/gesture routing, RenderNode page cache,
                     paper painter, rich element painter, ruler, undo/redo,
                     bundled font registry
engine/pdf/          PdfRenderer/PDFBox engine, PDF/JPEG/`.fossnote` exporters,
                     `.fossnote` archive codec
feature/library/     Bookshelf, dashboard, settings screens + ViewModel
feature/editor/      Editor screen, toolbar/dialogs, editor ViewModel/services
```

## Build

Requirements: JDK 17, Android SDK 35, Gradle 8.11.1 (provided by CI).

```bash
gradle testDebugUnitTest        # JVM unit tests
gradle assembleDebug            # debug APK
gradle assembleRelease          # release APK (signing env vars optional)
```

CI (`.github/workflows/android-ci.yml`) runs unit tests and builds debug/release
APKs on GitHub Actions (`ubuntu-latest`). Optional release signing secrets:
`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.

## License & assets

- Application code: Apache License 2.0 (`LICENSE`).
- Notein-derived components and brush assets are redistributed under
  Apache-2.0 with attribution in `NOTICE.md`; each derived file carries a
  KDoc header naming its Notein origin.
- Bundled fonts in `app/src/main/assets/fonts/` are from Google Fonts under the
  SIL Open Font License 1.1; license texts and source metadata are in
  `app/src/main/assets/font-licenses/`.
- Third-party libraries are used under their respective open-source licenses
  (AndroidX, Jetpack Ink, Hilt, Room, Compose, PDFBox-Android, OkHttp,
  kotlinx.serialization, Timber). ML Kit text recognition is an optional
  on-device component.

## Notein-derived components

Ported from Notein v2.1.87.0 decompiled output (see `NOTICE.md`):

- `NoteinBrushFamilyIds` — brush family ID constants and predicates.
- `NoteinInkStrokeRouting` / `NoteinInkStrokeRoute` — Notein's 5-way stroke
  render routing (PDFIUM_ENGINE, PDF_CANVAS_VECTOR, PDF_CANVAS_BITMAP,
  SCREEN_FORCE_SOFTWARE, SCREEN).
- `NoteinBrushAssetCodec` — XOR (byte 93) decoder for `.noteinbrush` assets.
- `NoteinBrushFamilyLoader` / `NoteinBrushes` — loads and decodes the bundled
  Notein brush families via `androidx.ink.storage.AndroidBrushFamilySerialization`.
- Assets: `notein-pencil-v1/v2`, `notein-rainbow-v1/v2`,
  `pencil-unstable` under `app/src/main/assets/notein-brushes/`.

## Documentation

- `docs/ARCHITECTURE.md` — modules, data flow and subsystem design.
- `docs/NOTEIN_MAPPING.md` — how each Notein subsystem from the static analysis
  was mapped to an open implementation.
- `docs/ROADMAP.md` — possible next steps.
