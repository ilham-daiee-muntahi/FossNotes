# NOTICE

FossNotes incorporates a small number of components and assets derived from
Notein (`com.orion.notein.global`, v2.1.87.0), obtained by static analysis of
the shipped APK (decompilation with jadx 1.5.7 and apktool 3.0.3) for the
purpose of interoperability and feature parity.

## Rights and licensing

- Notein is a proprietary application. Original code and assets are
  Copyright Notein / Orion. The project maintainers of FossNotes have decided
  to redistribute the derived components listed below under this project's
  Apache License 2.0, with attribution retained here and in each file's
  KDoc header.
- Derived code is a port/adaptation of decompiled output: obfuscated
  identifiers were restored to their real names, Kotlin metadata and jadx
  artifacts were removed, and the code was reorganized into FossNotes module
  structure. It is not a byte-for-byte copy of the original source.
- Before commercial redistribution, verify that your use of Notein's
  decompiled output is permitted by Notein's terms and applicable law
  (decompilation for interoperability/study is commonly permitted; the
  original EULA governs).

## Derived components (code)

| FossNotes file | Notein origin (decompiled) |
| --- | --- |
| `engine/ink/.../notein/NoteinBrushFamilyIds.kt` | `com.orion.ni_render_engine.impl.ink.BrushFamilyProvider.InkBrushFamilyId` |
| `engine/ink/.../notein/NoteinInkStrokeRouting.kt` | `com.orion.penkit.models.InkStrokeRoute` + `InkStrokeRouting.decide` |
| `engine/ink/.../notein/NoteinBrushAssetCodec.kt` | `BrushFamilyProvider` XOR `FilterInputStream` (MAGIC_NUMBER = 93 / 0x5d) |
| `engine/ink/.../notein/NoteinBrushFamilyLoader.kt` | `BrushFamilyProvider.getCustomBrushFamily` |
| `engine/ink/.../notein/NoteinBrushes.kt` | Brush creation path in `BrushFamilyProvider` |

## Derived components (assets)

| FossNotes asset | Notein origin |
| --- | --- |
| `app/src/main/assets/notein-brushes/notein-pencil-v1.noteinbrush` | APK `assets/ink/notein-pencil-v1.noteinbrush` |
| `app/src/main/assets/notein-brushes/notein-pencil-v2.noteinbrush` | APK `assets/ink/notein-pencil-v2.noteinbrush` |
| `app/src/main/assets/notein-brushes/notein-rainbow-v1.noteinbrush` | APK `assets/ink/notein-rainbow-v1.noteinbrush` |
| `app/src/main/assets/notein-brushes/notein-rainbow-v2.noteinbrush` | APK `assets/ink/notein-rainbow-v2.noteinbrush` |
| `app/src/main/assets/notein-brushes/pencil-unstable.brushfamily` | APK `assets/ink/pencil-unstable.brushfamily` |

These brush assets are XOR-encoded (byte 93) in the original APK and are
decoded by `NoteinBrushAssetCodec` / `NoteinBrushFamilyLoader`.

## Open-licensed assets (not Notein-derived)

Fonts in `app/src/main/assets/fonts/` are from Google Fonts under the SIL Open
Font License 1.1 (license texts in `app/src/main/assets/font-licenses/`).
