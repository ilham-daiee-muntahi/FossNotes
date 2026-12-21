# FossNotes Roadmap

- Replace remaining Google ML Kit OCR/text recognition with a fully FOSS
  on-device engine (e.g. Tesseract or a bundled ONNX model) behind a pluggable
  `TextRecognizer` interface.
- Add open PDF vector authoring (e.g. PDFBox content streams) to replace the
  PDFium-vector export route observed in Notein.
- Add open on-device ASR (e.g. whisper.cpp/vosk) and timed audio sync.
- Implement a real open WebDAV/S3 sync provider behind the existing sync state
  model instead of configuration-only cloud settings.
- Add handwriting beautification with OFL glyph fonts and style presets.
- Improve stylus prediction for OEM devices via public Android APIs only.
- Expand test coverage for stroke masks, archive codec, viewport and export.
