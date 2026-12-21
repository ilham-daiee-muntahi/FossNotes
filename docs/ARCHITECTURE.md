# FossNotes Architecture

FossNotes mirrors the clean, layered organization observed in Notein, rebuilt
with open AndroidX/Compose/Hilt/Room stacks.

```
app (Hilt Application, MainActivity, Compose NavHost)
 ├─ feature:library (Bookshelf, Dashboard, Settings + LibraryViewModel)
 ├─ feature:editor  (EditorScreen, dialogs, EditorViewModel + services)
 ├─ engine:pdf      (PdfRenderer, PDFBox exporter, JPEG, FossNotes archive)
 ├─ engine:canvas   (FossNotesCanvasView, viewport, gesture router,
 │                   RenderNodePageCache, paper/rich painters, ruler,
 │                   undo/redo, bundled OFL font registry)
 ├─ engine:ink      (Jetpack Ink adapters, brush registry, stroke codec,
 │                   lasso hit testing, stroke masks)
 ├─ core:database   (Room LibraryDatabase + ContentDatabase, DataStore prefs,
 │                   NoteRepository)
 ├─ core:model      (Serializable models: Note, Page, Layer, Stroke, shapes,
 │                   paper/grid/rich/export models, display transforms)
 ├─ core:designsystem (Material 3 theme, ink palettes, shared components)
 └─ core:proto      (protobuf stroke serialization)
```

## Data & control flow

1. `MainActivity` hosts Compose navigation (`library`, `dashboard`, `settings`,
   `editor/{noteId}`) inside `FossNotesTheme` driven by DataStore preferences.
2. `LibraryViewModel` feeds `BookshelfScreen` from `LibraryDatabase`; creating or
   importing a note (PDF or `.fossnote`) seeds pages/layers in `ContentDatabase`.
3. `EditorScreen` binds `FossNotesCanvasView` to `EditorViewModel`. Pointer
   input goes through `GestureRouter` -> tool pipeline -> wet strokes on the
   Jetpack Ink front buffer -> `InkStrokeAdapter` -> persisted `StrokeEntity`
   (stroke blob + bounding box + layer). Rich elements are persisted separately
   and rendered by `RichElementPainter`.
4. `ViewportController` handles pan/zoom/page navigation. `RenderNodePageCache`
   records each page into a `RenderNode` so pan/zoom replays cached display
   lists instead of re-rasterizing strokes.
5. Export flows through `NoteExporter` to standard PDF, flattened PDF, JPEG or
   `.fossnote` (ZIP with `manifest.json`, metadata and stroke/rich payloads).
   Import reverses the archive codec or wraps a PDF with `PdfRenderer` pages.
6. Background/optional features (audio sync, OCR input pad, BYOK AI, backup)
   run through ViewModel coroutines/services and never require vendor cloud SDKs.

## Storage

- `fossnotes_library.db` (Room): folders, notes metadata, labels, pen presets.
- `fossnotes_content.db` (Room): note content, pages, layers, strokes, rich
  element tables (text boxes, shapes, images, tables, quotes, dual links).
- DataStore `fossnotes_editor_prefs`: tool defaults, stylus/eraser settings,
  page/display/language options, toolbar order, BYOK AI endpoint and backup
  settings.
- App files: `.fossnote` staging, PDFs, images, thumbnails, backup archives.

## Epistemic note

The original app was analyzed statically; no runtime behavior was observed.
FossNotes implements equivalent user-facing capabilities with independent,
open-source components, plus a small set of Notein-derived components and brush
assets ported from decompiled output under Apache-2.0 with attribution
(`NOTICE.md`, `engine/ink/.../notein/`). Some Notein behaviors (OEM stylus
predictors, Aspose Office conversion, PDFium vector authoring, Go pdfcpu
optimization, Sherpa-ONNX ASR, Firebase AI) are intentionally replaced by
simpler open implementations or deferred; see `docs/NOTEIN_MAPPING.md`.
