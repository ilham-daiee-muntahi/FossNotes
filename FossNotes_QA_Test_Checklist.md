# FossNotes Vigorous QA Test Checklist (v0.4.0-beta.3)

Use this checklist to systematically test every feature, sub-menu, gesture, stylus behavior, persistence path, and edge case in **FossNotes**.

---

## 1. Library, Bookshelf & Document Organization

### Navigation & Filtering
- [ ] Open the left navigation drawer (hamburger icon) and switch between **All Notes / Home**, **Favorites**, **Trash**, **Labels**, **Dashboard**, and **Settings**.
- [ ] Switch top category filter tabs: **All**, **PDF**, **Note**, **Folder** — verify each filters accurately.
- [ ] Tap the **Search** icon and search by note title, PDF title, and partial keywords; clear search and confirm full grid restores.
- [ ] Toggle grid/list view options and sort orders (modified date, title, etc.).
- [ ] Verify cover thumbnails render cleanly on dark/light cards with title, date (`YY/MM/DD`), and accurate page count (`1P`, `87P`, etc.).

### Favorites, Folders, Labels & Trash
- [ ] Toggle the **Favorite (heart)** icon on a note card; verify it appears under Favorites and persists after restarting the app.
- [ ] Create a **New Folder** (e.g., `Physiology`), open it, create a note inside it, navigate back up using breadcrumbs/back arrow, and rename the folder.
- [ ] Move a note into a folder and back out to **Home (Root)**.
- [ ] Create a custom **Label**, attach it to multiple notes, filter by that label, detach it, and delete the label.
- [ ] Delete a note to **Trash**, verify it appears in Trash, **Restore** it, and confirm all pages/strokes are intact.
- [ ] Delete a note to Trash and **Delete Forever**; test **Empty Trash** confirmation dialog.

### Batch Multi-Select & Biometric Lock
- [ ] Tap the **Multi-Select** checkmark icon, select multiple notes/folders, and test batch **Move**, **Favorite**, **Label**, and **Delete**.
- [ ] Lock a note with device biometric/PIN screen lock; verify thumbnail/access is protected and prompts biometric auth before opening.
- [ ] Confirm locked notes cannot be opened from open-note tabs or merged without unlocking first.
- [ ] Unlock the note and verify normal access resumes.

### Quick FABs & Creation Menu
- [ ] Tap the small **Quick Note** pen FAB above `+` — verify an instant A4 ruled note opens immediately.
- [ ] Tap the primary blue **`+`** FAB and verify all options appear:
  - [ ] **Quick Note**
  - [ ] **Standard Note** (Paper Config Dialog: test every `PaperSpec` — A4, B5, Letter, Tablet, Screen, Slide, Infinite 2D, Vertical Scroll; Portrait/Landscape; every `PaperStyle` — Blank, Ruled, Grid, Dot Grid, Cornell, 2-Column, Music, Planner; every `PaperTheme` — White, Cream, Warm, Slate, Midnight)
  - [ ] **Infinite Canvas (2D)**
  - [ ] **Vertical Scroll**
  - [ ] **New Folder**
  - [ ] **Import Document** (import a multi-page PDF like a 50–100+ page manual AND import a `.fossnote` archive)
  - [ ] **Import Image** (starts a note from an image file)
  - [ ] **Import Photo** (picks from gallery)
  - [ ] **Scan Document** (captures with camera and creates a note)

---

## 2. Infinite Notes (2D Infinite Canvas & Vertical Scroll)

### 2D Infinite Canvas (`∞ × ∞`)
- [ ] Create an **Infinite Canvas (2D)** note and verify seamless tiled paper background fills the whole viewport (no clipped 1920×1920 box edge).
- [ ] Verify the subtle origin crosshair landmark renders near the initial center.
- [ ] Pan far **left (negative X)** and **up (negative Y)** and draw strokes — lift pen and verify strokes stay **permanently visible** (do NOT disappear on commit!).
- [ ] Pan far **right (> 3000px)** and **down (> 3000px)** and draw strokes, add a Text Box, Image, and Shape — lift pen and verify everything persists cleanly.
- [ ] Long-press in negative coordinates `(x < 0, y < 0)` and paste copied text/strokes — verify it pastes at the exact negative coordinates instead of clamping to `+20`.
- [ ] Zoom all the way out (down to `0.1x`) and verify grid/dots scale gracefully without lag or blackout.
- [ ] Verify the **Mini Map** renders at bottom-right (properly density-scaled), shows stroke & rich element footprints, clamps the blue viewport box inside the map, and tapping/dragging on the Mini Map pans the camera smoothly.
- [ ] Pan far away from your drawings and verify the floating **Fit Content** recenter pill appears above the Mini Map; tap it and confirm the camera smoothly frames all your content.
- [ ] Change paper template style (Blank → Ruled → Grid → Dot Grid → Cornell → Music) on the 2D Infinite canvas and confirm seamless world-aligned tiling while panning.
- [ ] Close the note, reopen it, and verify every negative and positive coordinate stroke & rich element reloads identically.
- [ ] Export the 2D Infinite note to **Standard Vector PDF**, **Flattened PDF**, and **PNG** — verify the exported file auto-fits all drawn content bounds without cropping anything off.

### Vertical Scroll (`A4 × ∞`)
- [ ] Create a **Vertical Scroll** note from `+` menu (and also via Standard Note → Paper Size → Vertical Scroll).
- [ ] Verify it opens fitted to screen width with clean left/right/top page borders and seamless ruled/grid tiling.
- [ ] Try scrolling above the top edge (`y < 0`) — confirm top edge stops cleanly.
- [ ] Scroll far downward (`5+` screens down) with zero page breaks and draw strokes deep down the page — confirm strokes commit and stay visible.
- [ ] Confirm horizontal panning stays locked to page width (centered when zoomed out, clamped cleanly when zoomed in).
- [ ] Scroll far down and verify the floating **Back to Top** pill appears; tap it and confirm it returns to the top cleanly.
- [ ] Export the Vertical Scroll note to **PDF** and **PNG** — verify the exported height automatically expands to include all content down to the lowest stroke.

---

## 3. Editor Workspace, Orientation & Layout

### Portrait Mode Layout
- [ ] Verify Portrait keeps the 2-row layout: top header bar (Back, Page Overview, Stylus/Hand mode | Add `+`, Share/Export, More `⋯`) + floating rounded-pill core toolbar underneath (Undo, Redo, scrollable tool icons, More Tools).
- [ ] Verify **Reading Mode** hides drawing controls cleanly and shows the floating **Exit Reading** pill.
- [ ] Verify **Focus Mode** hides bars cleanly and shows the exit pill.
- [ ] Toggle **Tabs Bar** (`⋯ → Tabs Bar`) and switch between multiple open notes smoothly.
- [ ] Toggle **Split Screen** (`⋯ → Split Screen`), open a second note in the right/bottom pane, switch pages in the secondary pane, and exit split screen.
- [ ] Verify **Dark Canvas Inversion** inverts light paper and dark ink hues naturally while preserving color hue, both during wet drawing and after commit.
- [ ] Verify floating **Page Number Badge** updates while scrolling and respects Settings position (`Normal Bottom Right`, `Reversed Bottom Left`, `Hidden`).

### Horizontal (Landscape) Unified Bar
- [ ] Rotate device to **Landscape** and verify the top bar and toolbar unify into a **single compact top row** in this exact left-to-right order:
  1. [ ] **Back** button
  2. [ ] **Page Overview** button
  3. [ ] **Pen Mode** (Stylus-Only / Hand toggle)
  4. [ ] **Undo** & **Redo** buttons
  5. [ ] **Scrollable toolbar buttons** + More Tools button
  6. [ ] **Add (`+`)**, **Share/Export**, and **More (`⋯`)** buttons
- [ ] Verify the second floating pill toolbar row disappears in Landscape, giving maximum vertical canvas height.
- [ ] Enable **Tabs Bar** and/or pin **Quick Pen Favorites** and verify they sit compactly below the unified top bar only when active.
- [ ] Rotate back and forth between Portrait and Landscape mid-session — verify no strokes are lost, zoom/position stays stable, and UI adapts immediately.

---

## 4. Movable 4-Edge Pen Toolbox & Quick Favorites

- [ ] Expand the **Pen Toolbox** from the floating circular pen button and verify all 9 tools appear (Fountain, Calligraphy, Ballpoint, Pencil, Highlighter, Eraser, Lasso, Shapes, Laser) + thickness readout + checkered color/opacity dot + collapse button.
- [ ] Grab the **drag handle** (6-dot grip icon) on the expanded toolbox and drag it to each of the 4 screen edges:
  - [ ] **Left Edge** → snaps into a vertical rail; opening any tool settings popover anchors to the **right** of the rail.
  - [ ] **Right Edge** → snaps into a vertical rail (pen tips flip inward); tool popovers anchor to the **left** of the rail.
  - [ ] **Top Edge** → transforms into a **horizontal bar**; tool popovers anchor **below** the bar.
  - [ ] **Bottom Edge** → transforms into a **horizontal bar**; tool popovers anchor **above** the bar.
- [ ] Drag the toolbox to an intermediate vertical/horizontal offset along an edge (e.g., upper-left or center-bottom), close and reopen the note (and restart app) — verify the **edge, offset, and expanded state persist**.
- [ ] Collapse the toolbox into the circular pen pill — verify the collapsed pill stays docked to the **same edge**; drag the collapsed pill directly to another edge and tap to expand.
- [ ] Tap anywhere on the canvas outside an open tool settings popover — verify the popover dismisses cleanly.
- [ ] Tap the **Star** icon on any pen popover to pin a **Quick Pen Favorite** preset (brush + color + opacity + thickness); verify 1-tap switches to it and long-press unpins it.

---

## 5. Stylus Brush Dynamics (Xiaomi Focus Pen & All Pens)

### Live Stylus Test Strip (Inside Every Pen Popover)
- [ ] Open **Fountain Pen**, **Calligraphy Pen**, **Ballpoint Pen**, and **Pencil** popovers and verify the **Live Stylus Test Strip** appears at the top.
- [ ] Before drawing, adjust sliders (Thickness, Pressure Sensitivity, Ink Flow, Nib Angle, Nib Width, Line Style) and verify the synthetic wave preview updates live.
- [ ] Draw directly inside the test strip with your **Xiaomi Focus Pen**:
  - [ ] Confirm the live `P: XX%` pressure badge updates smoothly as you press lighter and harder.
  - [ ] Confirm the clear (`↻`) button wipes the test strip cleanly.

### Pressure Sensitivity (Fountain, Calligraphy, Ballpoint, Pencil)
- [ ] Set **Pressure Sensitivity = 0%**, write with light-to-heavy Xiaomi Focus Pen force — verify stroke width stays **100% uniform**.
- [ ] Set **Pressure Sensitivity = 100%**, write a continuous stroke transitioning light → heavy → light — verify dramatic, smooth **thin-to-thick-to-thin** variation on:
  - [ ] **Fountain Pen**
  - [ ] **Calligraphy Pen**
  - [ ] **Ballpoint Pen**
  - [ ] **Pencil**
- [ ] Lift the pen and verify the committed dry stroke looks **pixel-identical** to the wet stroke (no thickness jump, no pressure loss!).
- [ ] Close and reopen the note — verify saved strokes keep their exact pressure widths.

### Ink Flow (Fountain & Calligraphy)
- [ ] Set **Ink Flow = 10%**, draw a stroke — verify visibly drier/lighter opacity and finer ink weight.
- [ ] Set **Ink Flow = 100%**, draw beside it — verify rich, saturated, fuller wet ink weight.
- [ ] Confirm Ink Flow persists on reload.

### Stability (Real-Time Smoothing — All 4 Pens)
- [ ] Set **Stability = 0%** and write quickly/jitterily — verify raw instant 1:1 nib tracking.
- [ ] Set **Stability = 100%** and draw slow curved letters with deliberate hand tremor — verify **live real-time stabilization while drawing** removes micro-jitter and lands cleanly at lift without cutting short.

### Calligraphy Nib Angle & Nib Width
- [ ] Set **Nib Angle = 0°**, **Nib Width = 15%** — draw a vertical stroke (broad) and a horizontal stroke (razor-thin hairline).
- [ ] Set **Nib Angle = -45°** and **+45°** — draw diagonal strokes and confirm broad/thin axes rotate accurately with the nib angle.
- [ ] Set **Nib Width = 100%** — verify uniform round-like stroke regardless of direction.

### Line Styles, Pencil Rainbow, Color/Opacity & Auto Shape
- [ ] Test **Solid**, **Dashed**, and **Dotted** wave line styles across Fountain, Calligraphy, Ballpoint, and Pencil (both wet preview and dry committed stroke).
- [ ] Switch **Pencil** to **Rainbow** mode and draw multicolor strokes.
- [ ] Open the **Color & Opacity Picker**: test preset swatches, custom color wheel / hex input, **Opacity slider (0–100%)**, saving custom swatches, and removing custom swatches.
- [ ] Enable **Auto Shape Recognition**, draw a rough circle, triangle, rectangle, and straight line — confirm they snap into clean vector shapes on lift.

### Highlighter & Live Straight Line
- [ ] Test **Flat-tip** vs **Round-tip** Highlighter modes (freehand) and verify translucent highlighting over PDF text and strokes.
- [ ] Toggle **Draw Straight Lines = ON** for Highlighter:
  - [ ] Drag across text horizontally, vertically, and at **arbitrary diagonal angles** (e.g., 20°, 37°, 65°) — verify the stroke stays **continuously straight while dragging** in real time (NOT freehand-then-snapping after lift) and follows your exact angle (no forced 0°/90° snap).
  - [ ] Verify Flat-tip (`BUTT` cap) and Round-tip (`ROUND` cap) match between live preview and committed stroke.

---

## 6. Eraser & Smart Erase Gestures

- [ ] **Stroke Eraser**: swipe over a stroke — confirm entire stroke erases immediately; undo brings it back.
- [ ] **Pixel Eraser**: adjust size slider and erase just the middle of a stroke — confirm the stroke cleanly splits into two visible sub-segments (works on dynamic Fountain/Calligraphy/Ballpoint/Pencil strokes AND Jetpack Ink Highlighter/Rainbow strokes!).
- [ ] **Selection Eraser**: drag a marquee box over multiple strokes — confirm everything inside erases cleanly.
- [ ] **Erase Highlighter Only**: swipe across overlapping pen ink and highlighter — confirm **only** the highlighter erases while pen ink stays untouched.
- [ ] **Erase Tape Only**: swipe across Study Tape + ink — confirm **only** Study Tape erases.
- [ ] **Hold to Erase**: enable toggle, adjust Sensitivity slider, hold pen still on canvas for a moment — confirm it switches to erasing until lift, then returns to drawing.
- [ ] **Scribble to Erase**: enable toggle, scribble back-and-forth over an existing stroke with any pen — confirm both the scribble and the underlying stroke vanish cleanly.
- [ ] **Clear Current Page**: tap red button at bottom of Eraser popover — confirm all strokes and rich elements on the active page clear (and Undo restores strokes).
- [ ] Test Xiaomi Focus Pen side button / tail eraser (if configured as Android `TOOL_TYPE_ERASER`) — confirm automatic erasing without switching tools.

---

## 7. Lasso Selection, Move, Resize & Batch Actions

- [ ] **Freehand Lasso**: draw a loop around several strokes (including strokes crossing the loop boundary) — verify all enclosed/crossed strokes select.
- [ ] **Single-Tap Selection**: in Lasso mode, tap directly on a single stroke — verify it selects cleanly.
- [ ] **Rect Lasso**: drag a rectangular marquee to select strokes.
- [ ] **Move Strokes**: drag inside the selection box OR drag the top-left `✥` move grip — verify strokes move smoothly in real time and stay moved after lift and reload.
- [ ] **Resize Strokes (8 Handles)**:
  - [ ] Drag all **4 corner handles** (TL, TR, BR, BL) — confirm proportional scaling with live scale percentage pill.
  - [ ] Drag all **4 edge handles** (Top, Bottom, Left, Right) — confirm horizontal/vertical stretching.
  - [ ] Verify small/single strokes have a comfortable minimum bounding box so handles never overlap.
  - [ ] Verify Undo/Redo restores pre-move and pre-resize positions accurately.
  - [ ] Verify exported PDF renders resized/moved strokes at their exact transformed position & scale.
- [ ] **Object Inclusion Filters**: toggle **Include Shapes**, **Include Text Boxes**, and **Include Images** ON/OFF — confirm Lasso respects each filter during move, resize, copy, and delete.
- [ ] **Lasso Context Actions**: test **Recolor Selection**, **Cut** + long-press Paste, **Copy** + long-press Paste, **Duplicate**, **Save as Sticker**, **Delete**.
- [ ] **Snip Mode**: switch Lasso to **Snip** — verify object filter toggles disable and dragging captures a region crop.

---

## 8. Physical Resizable Ruler & Protractor

- [ ] Toggle **Ruler** ON from toolbar — verify ruler appears cleanly density-scaled with readable cm/mm graduations, drag grip dots (`⋮⋮`), center angle badge (`0°`), **Rotate button (`↻`)**, and **Resize button (`↔`)** right next to it.
- [ ] **Move Ruler**: drag the middle body of the ruler with finger or stylus — confirm it moves smoothly and **never draws ink underneath**.
- [ ] **Rotate Ruler**: drag the **`↻`** button — confirm smooth rotation, live degree readout, and soft snapping at `0°`, `45°`, `90°`, `135°`, `180°`, `225°`, `270°`, `315°`.
- [ ] **Resize Ruler**: drag the **`↔`** button next to Rotate — confirm continuous stretching/shrinking of ruler length with ticks updating proportionally.
- [ ] **Two-Finger Gesture**: place two fingers on the ruler body to simultaneously move and rotate it.
- [ ] **Straightedge Snapping (Both Sides)**:
  - [ ] Place pen within ~20dp of the **top edge** and draw along the ruler — verify a crisp straight line locks onto the top edge and does **not** jump to the bottom edge even if your stylus wanders across the centerline or past the ends.
  - [ ] Repeat along the **bottom edge** with Fountain, Calligraphy, Ballpoint, Pencil, Highlighter (Flat & Round), and Dashed/Dotted styles — verify live preview matches the committed stroke.
- [ ] **Body Blocking & Physical Edge Sliding**:
  - [ ] Try starting a stroke directly on the middle of the ruler body — confirm **no ink draws underneath**.
  - [ ] Start a freehand stroke *outside* the ruler and drag right into/across the ruler body — confirm the line **slides smoothly along the ruler edge** like a physical plastic ruler and **never crosses underneath**!
- [ ] Toggle Ruler OFF — confirm freehand drawing resumes normally across the area.

---

## 9. Smooth Laser Pointer

- [ ] Select **Laser Pointer** from the Pen Toolbox or core toolbar.
- [ ] In **Trail** mode, draw fast loops, circles, and figures of 8:
  - [ ] Confirm a bright glowing leading dot + smooth curved tapered neon trail (no jagged segments).
  - [ ] Lift pen and immediately start a second stroke on the opposite side of the page — confirm **no connecting bridge line** draws between the old and new trails.
  - [ ] Confirm trail fades out smoothly behind the pen (~1.5s default) and disappears completely after lift without leaving any ink on the page.
- [ ] Switch to **Spotlight** mode — confirm glowing concentric spotlight dot tracks smoothly and fades on lift.
- [ ] Change **Fade Duration** slider (0.5s → 4.5s) and **Beam Color** swatches — confirm immediate effect.

---

## 10. Lines, 2D/3D Shapes & Study Tape

- [ ] Open the **Shapes** popover / picker and place at least one primitive from each category:
  - [ ] **Lines & Arrows**: Straight Line, Single Arrow, Double Arrow, Curved Line.
  - [ ] **2D Shapes**: Circle, Plus, Triangle, Rectangle, Diamond, Pentagon, Trapezoid/Cloud, Star, Heart.
  - [ ] **3D Solids** (with dashed hidden lines): Cube, Cylinder, Cone, Upper Dome Hemisphere, Lower Bowl Hemisphere.
- [ ] Toggle **Fill Shape With Color** ON/OFF, adjust **Stroke Width**, and switch **Solid / Dashed / Dotted**.
- [ ] Select a placed shape, drag to move/resize, and delete it.
- [ ] Select **Study Tape**, drag strips over text/formulas to mask them, switch to Hand/Study Tape and tap strips to **reveal / re-hide** them.

---

## 11. Text Boxes, Interactive Tables, Images, Files & Stickers

### Text Boxes
- [ ] Select **Text Box**, tap page to insert, type multi-line text, resize/move with handles.
- [ ] Open floating Text Box bar:
  - [ ] Change **Fill Color & Opacity** (transparent, preset pastels, custom color wheel).
  - [ ] Open **Text Style (`Aa`)**: change Font, Font Size (`-`/`+`), Line Spacing (`-`/`+`), **Bold / Italic / Underline**, **Left / Center / Right** alignment.
  - [ ] Test **Cut** (verify toast + long-press Paste), **Copy/Duplicate**, **Lock/Unlock** (confirm locked box cannot move/edit), **Delete**.
- [ ] Copy text in another Android app, long-press the FossNotes page, and tap **Paste Text**.

### Interactive Tables
- [ ] Tap **Table** tool, drag/tap on the visual grid (e.g., `6 × 7`) to insert a table.
- [ ] Tap inside cells to type content; drag corner/edge handles to stretch/resize; drag top-left handle to move.
- [ ] Open floating Table toolbar: test **Color Swatches**, **Text Style (`Aa`)**, **Rows & Columns (`-`/`+`)** to add/remove rows and columns dynamically, **Cut / Copy / Duplicate / Delete**, and **More (`⋯`) → Resize to Fit Content** & **Lock**.

### Images, Cropping & Stickers
- [ ] Tap **Insert Image**: verify storage permission rationale/flow, **Recent Images** 3-column grid, **Photo Library**, and **Take Photo (Camera)**.
- [ ] Select an inserted image:
  - [ ] Drag all 8 resize handles and the bottom **Rotate (`↻`)** handle (verify live degree badge).
  - [ ] Open **Crop** → test **Rectangular Crop** AND **Freehand (Lasso) Crop** → Confirm / Cancel.
  - [ ] Test **Duplicate**, **Cut**, **Copy**, **Lock**, **Delete**.
  - [ ] Open **More (`⋯`)**: test **Reset Aspect Ratio**, **Flip Horizontal**, **Flip Vertical**, **Save as Sticker**, **Save to Album** (verify image appears in Android Gallery).
- [ ] Open **Sticker Library**: insert Emoji stickers and custom saved stickers; long-press a custom sticker to **Rename** or **Delete** it.

### File Insertion & PDF-into-Note Import
- [ ] Tap **Insert File**, cancel picker without selecting — verify `"File not selected"` toast.
- [ ] Pick a non-PDF file → insert as **Clickable File Card** → tap card to open with external Android viewer.
- [ ] Pick a PDF → test **Insert as Clickable File Card**, **Import PDF Pages into This Note** (with custom page range like `1, 3-5`), and **Open as a New Note**.

---

## 12. OCR, Screen Capture, Snip Bidi-Links & AI / Study Tools

- [ ] **Recognize Page (OCR)**: tap `[T]` on a PDF page and on a handwritten page — verify Recognize Page modal extracts text and test **Copy**, **Share**, and **Insert as Text Box**.
- [ ] **Screen Capture / Region Snip**: tap Screen Capture icon → draw rectangular and freehand lasso capture → test **Insert onto Page**, **Copy to Clipboard**, **Save as Sticker**, **Save to Album**, and **Capture over other apps** overlay permission flow.
- [ ] **Snip & Bidi-Link**: in Split Screen mode, snip a region from the left note and drop it into the right note as a bi-directional link; tap the link in the right note to jump straight back to the source page.
- [ ] **Circle to Ask & Document Summary (BYOK AI)**: configure an OpenAI-compatible API endpoint/key/model in Settings (optional), run **Explain / Solve / Key Points / Extract Text / Document Summary**, and **Insert Answer as Text Box**.
- [ ] **Instant Dictionary & Translate**: open Word Lookup & Translate, define a word, and translate a passage.

---

## 13. Audio Recording, Ink-Sync Replay & Audio Bar

- [ ] Tap **Insert Audio** (grant mic permission) and **write several strokes while recording** — verify live recording indicator (`Recording · Syncing Ink`) and stop recording.
- [ ] Play back the recorded audio from the floating **Audio Player Bar**:
  - [ ] Verify **Audio-Synced Ink Replay** dims strokes written *after* the current playhead and illuminates them in real time as audio plays!
  - [ ] Tap a synced stroke in Hand/Reading mode — confirm audio seeks directly to the exact moment you wrote it.
  - [ ] Test **Play/Pause**, **Scrubber seek**, **Skip -15s / +15s**, **Playback Speed (`0.5x`–`2.5x`)**, **Rename Clip**, **Share/Export Audio**, and **Delete Recording**.
- [ ] Open **Page Overview → Audio tab** and attach an existing external audio file via **Add Audio**.

---

## 14. Page Overview, Multi-Select, Page Management & Layers

- [ ] Tap **Page Overview** (4-squares icon) and verify all 5 tabs: **Pages**, **Outline**, **Annotations**, **Audio**, **Bookmarks**.
- [ ] Rename the note inline using the pencil rename icon at the top of Page Overview.
- [ ] Use the bottom **Search document…** bar to search text boxes, outlines, and annotations and jump to matches.
- [ ] **Add Page (`+` tile)**: test Paper Template page, Photo Library page, Camera page, Add Page from PDF (range), and Add Entire PDF.
- [ ] **Drag-to-Reorder**: drag the `≡` handle on page thumbnails to reorder pages; confirm canvas reflects the new order.
- [ ] **Per-Page `⋮` Menu**: test **Add to Outline**, **Add Annotation**, **Duplicate**, **Export | Share** (single page), **Rotate 90°**, and **Move to Trash**; open Page Trash and **Restore** a deleted page.
- [ ] **Multi-Select Pages**: tap **Select**, hold-and-slide across thumbnails to bulk select, test **Select All**, **Copy**, **Paste** (even into a different note!), **Duplicate**, **Bookmark**, **Split into New Note**, **Merge Notes**, and **Delete**.
- [ ] **Outline Tab**: add manual outline heading, tap **Smart / AI Outline**, tap any outline item to jump directly to its page.
- [ ] **Bookmarks Tab**: toggle bookmark icon on page cards and verify jump-to-page from Bookmarks tab.
- [ ] **Layers Sheet**: add a second layer (`+ Add Layer`), draw on Layer 2, toggle Layer 1 / Layer 2 visibility OFF/ON, reorder layers, rename, and delete a layer.
- [ ] **Page Template Studio & Extended Margins**: customize line spacing, paper tint, line color, and extended top/bottom/left/right margins on a page.

---

## 15. Export & Share

- [ ] Open **Export & Share** and test every format:
  - [ ] **Standard Vector PDF** (verify crisp vector ink zoom, opacity, dashed/dotted strokes, rotated PDF backgrounds, images, text boxes, tables, shapes, outlines, and watermark)
  - [ ] **Flattened PDF** (verify high-DPI rasterized output + outlines + watermark)
  - [ ] **PNG** (single page PNG & multi-page ZIP)
  - [ ] **JPEG** (single page JPG & multi-page ZIP)
  - [ ] **Native `.fossnote`** (re-import it into Library and confirm 100% lossless restoration of strokes, layers, rich elements, and media!)
- [ ] Test all Page Scopes: **Single Page**, **Selected Pages**, **All Pages**.
- [ ] Test Export toggles: **With Background**, **With Elements**, **Include Extended Margins**, **With Outline**, and **Watermark** (single & tiled, custom opacity & rotation).

---

## 16. Google Drive Sync & Periodic Local Backup

### Periodic Local Backup (Default ON, Every 3 Days)
- [ ] On a fresh install, open **Settings → Local Backup** and verify **Automatic Local Backup** is **ON by default** with interval set to **Every 3 days**.
- [ ] Tap **Back Up Now** — verify `fossnotes_auto_backup.zip` is created with note count and file size shown.
- [ ] Modify a note and tap **Back Up Now** again — verify it **overwrites the previous backup** (only 1 rolling backup file kept on disk to save space!).
- [ ] Optionally select a custom SAF mirror folder, trigger backup, and confirm `fossnotes_auto_backup.zip` mirrors there; test **Use Default Only**.
- [ ] Test **Restore Auto-Backup** and **Manual Export Backup `.zip` / Restore From File** (verify restored notes preserve strokes, transforms, and rich elements).

### Google Drive Sync & Sync Folder
- [ ] In **Settings → Google Drive & Cloud Sync**:
  - [ ] Test **Sync Folder (Zero-Key)** mode: pick a local/cloud-synced folder (e.g., Syncthing/Nextcloud/DriveSync folder), tap **Sync Now**, edit a note, tap **Sync Now** again, and verify bidirectional `.fossnote` sync by `modifiedAt`.
  - [ ] Test **Google Drive API** mode: enter a Google OAuth Client ID (Desktop type recommended) + secret (or Paste Token), sign in via browser redirect, tap **Sync Now**, verify `FossNotes/` folder populates on Google Drive, toggle **Background Cloud Sync** and **Cloud Backup Snapshot** (`fossnotes_cloud_backup.zip`), and test **Sign Out / Disconnect**.
- [ ] Tap the **Cloud Sync** icon in the Bookshelf top bar — verify spinner feedback during active sync or routing to Settings when unconfigured.

---

## 17. Settings, Gestures, Dashboard & Bangla Translation (বাংলা)

### Bangla Translation (`বাংলা`)
- [ ] Open **Settings → Language** and verify ONLY real supported choices appear: **System Default**, **English**, and **বাংলা (Bangla)**.
- [ ] Tap **বাংলা (Bangla)** — verify the UI switches **instantly without restarting the app** across:
  - [ ] **Settings** (all headers, toggles, descriptions, Sync & Backup cards)
  - [ ] **Bookshelf & Drawer** (tabs, Create & Import sheet, dialogs, snackbar messages)
  - [ ] **Dashboard**
  - [ ] **Editor** (menus, tool popovers, sliders, live test strip `চাপ: XX%`, page overview tabs, export dialog, image/table/text bars, Recenter pill `কনটেন্টে ফিরুন` / `উপরে ফিরুন`)
- [ ] Verify technical terms (`PDF`, `OCR`, `Google Drive`, `AI`, `.zip`) remain clear and readable in Bangla mode.
- [ ] Restart the app — verify **বাংলা (Bangla)** persists cleanly.
- [ ] Switch back to **English** and **System Default** — verify instant switch back.

### Gestures, Toolbar Customization & Dashboard
- [ ] Test **Stylus-Only Drawing** ON: verify finger always pans/scrolls while Xiaomi Focus Pen draws ink.
- [ ] Test **Multi-Finger Tap Undo / Redo**: 2-finger tap → Undo; 3-finger tap → Redo.
- [ ] Test **Swipe Up to Add Page** (on standard paginated notes) vs **Button Only**.
- [ ] Test **Adaptive Stroke Width** ON/OFF at `0.5x` vs `3.0x` zoom.
- [ ] Test **Free-Moving Page** + Drag Resistance slider.
- [ ] Open **Tool Settings (Customize Core Toolbar)** in Settings — toggle tools ON/OFF and confirm both Portrait pill toolbar and Landscape unified bar update immediately.
- [ ] Open **Dashboard & Stats** — verify days used, note/page counts, and storage breakdown render accurately.

---

## 18. Vigorous Stress & Regression Edge Cases

- [ ] **Zoom-out Blackout Regression**: open an 87+ page PDF, zoom all the way out so 16+ pages are visible simultaneously, pan rapidly up and down — verify **zero black pages** or crashes.
- [ ] **High-Density Ink Stress**: write 200+ pressure-varied Fountain/Calligraphy strokes on a single page (and on a 2D Infinite canvas), then pan/zoom rapidly, erase half with Pixel Eraser, Lasso-move and resize 50 strokes at once, Undo 20 times, Redo 20 times — verify smooth 60/120fps and zero data loss.
- [ ] **Mid-Stroke Interruption**: rotate screen, pull down notification shade, or lock screen *while* actively drawing a stroke, dragging the ruler, or resizing a Lasso selection — verify clean cancellation with no stuck overlay or phantom strokes.
- [ ] **Process Death Persistence**: draw strokes, move the Pen Toolbox to Right edge, switch to Bangla, force-stop the app from Android Recents/Settings, and relaunch — verify every stroke, setting, language, and toolbox position survived.
- [ ] **Xiaomi Focus Pen Hardware Edge Cases**: test very light feather touches (`pressure < 0.05`), heavy presses (`pressure = 1.0`), rapid flicks/dots (single-tap periods/punctuation!), palm resting on screen while writing (palm rejection in Stylus-Only mode), and pen hover proximity.
- [ ] **Ruler + Infinite Canvas + Zoom**: open Ruler on a 2D Infinite canvas at `0.5x` and `2.5x` zoom, resize ruler, rotate to `37°`, draw along both edges, and bump into ruler from outside — verify pixel-accurate alignment at all zoom levels.
