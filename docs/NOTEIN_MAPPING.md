# Notein Subsystem -> FossNotes Mapping

Derived from the static reverse-engineering notes in
`Code/re/notein/ARCHITECTURE.md` and `SUBSYSTEMS_DEEP_DIVE.md`. FossNotes reuses
architectural ideas (layering, dual-engine ink concepts, Room split, portable
archive, render routing), OFL-licensed fonts found in the APK assets, and — per
the maintainers' decision to open-source those pieces — a small set of Notein
components and brush assets ported from decompiled output under Apache-2.0
(see `NOTICE.md`).

| # | Notein subsystem (observed statically) | FossNotes open implementation |
| --- | --- | --- |
| 1 | Ink/brush/canvas: Jetpack Ink C++ `libink.so` + legacy `DrawRecord` JSON engine, `InkStrokeRouting` (SCREEN / SOFTWARE / PDFIUM / PDF_CANVAS), `ForegroundView` RenderNode cache, non-destructive pixel masks, `InkStrokeProto` blob, layers/render flags, handwriting beautification, brush assets XOR-encoded (`0x5d`) | `engine:ink` uses Jetpack Ink (`androidx.ink` 1.0.0) with a Kotlin brush registry, protobuf-like stroke codec (`InkStrokeProtoCodec`), `LassoHitTester`, `StrokeMaskEngine`. `engine:canvas` implements viewport/gesture routing, `RenderNodePageCache`, paper themes/templates, rich element composition, undo/redo, ruler and minimap. Notein's stroke routing, brush family IDs, XOR brush codec/loader and the `.noteinbrush` assets were ported into `engine:ink/.../notein/` and `app/src/main/assets/notein-brushes/` (see `NOTICE.md`); stock procedural brushes remain the default. |
| 2 | Low-latency stylus prediction & OEM SDKs (Oplus `libforecast.so`, Vivo `libtrack_prediction.so` + `optparam*.cfg`, Xiaomi `libestimate_interface.so`, Lenovo/Huawei/Samsung hooks) | `androidx.input:input-motionprediction` for standard MotionEvent prediction; stylus-only mode, pen button/eraser preferences and palm rejection heuristics. No OEM proprietary `.so` or SDK is bundled. |
| 3 | PDF/Go/Aspose/PDFBox/rich text/math: PDFium vector authoring, Go `pdfcpu_mobile` optimize/merge, Aspose Office conversion, PDFBox Android, JLatexMath, custom rich text, tables, ML Kit Document Scanner + OpenCV | `engine:pdf` uses Android `PdfRenderer` for import and PDFBox-Android for PDF/JPEG export plus `.fossnote` ZIP export/import. `engine:canvas` `RichElementPainter` renders text boxes, tables, shapes, images, tapes, quotes and dual links; rich text dialog includes formatting, fonts and OCR handwriting pad. Aspose/PDFium/Go/OpenCV are not bundled. |
| 4 | Offline audio-synced notes & Sherpa-ONNX ASR (downloadable Whisper/SenseVoice models, timed segments bound to strokes) | Audio recording/playback with note-linked timestamps implemented in the editor feature; no proprietary/ONNX native runtime is required. |
| 5 | OCR, handwriting search index & offline translation (ML Kit DigitalInk/OCR/Translate, spatial grid `PageTextCacheUpdateWorker`, Room caches) | On-device text recognition pad and note search; room-backed caches. |
| 6 | Cloud AI study workbench (Firebase AI Logic / Vertex, Gemini, summaries/flashcards/Q&A/grading) | BYOK AI assistant in `EditorDialogs`/`EditorViewModel` using a user-configured OpenAI-compatible HTTP endpoint (OkHttp), plus local dashboard/AI study panels. No Firebase/telemetry. |
| 7 | Five-database Room split (`Note*`, `NoteContent*`, `NoteCache*`, `NoteAi*`, `CloudSync*`), `.in` portable package with `dbVersion` guard, bidirectional links/quotes, sync state machine | `core:database` splits into `LibraryDatabase` (folders, notes, labels, pen presets) and `ContentDatabase` (notes/pages/layers/strokes/rich elements) via Room, plus DataStore for editor preferences. `.fossnote` archive carries `formatVersion` and rejects newer versions. Dual links/quotes/export/backup implemented. Cloud providers are configuration stubs, not vendor SDK integrations. |
| 8 | Productivity/windowing/system integrations (lockscreen note role, multi-instance Activity, MediaProjection capture, Pomodoro timer, biometric lock, floating overlays, ruler) | Multi-window/resizeable manifest support, biometric note lock, screen capture insertion, timer and ruler/alignment guides in editor; no floating overlay service or lockscreen role trampoline. |

## Resources reused from the APK workspace

- Ten OFL 1.1 fonts from `apktool/assets/fonts/` with their license texts
  (`Caveat`, `Caveat Brush`, `Dancing Script`, `Edu AU VIC WA NT Hand`,
  `Great Vibes`, `Kalam`, `Pacifico`, `Patrick Hand`, `Playwrite US Modern`,
  `Playwrite US Trad`). Other bundled fonts lacked license files in the
  workspace and were intentionally not copied.
- Architectural patterns only: layered modules, brush registry, protobuf stroke
  serialization shape, render-node caching, Room database separation,
  `.in`-style portable archive concept, rich page element model, evidence-based
  feature organization.
