# ARKIES V4

Preserve existing Camera2, preset compatibility and originals. No claims of flagship parity without device tests.

## Ordered gates
1. Baseline: verify build, installation, preview, native JPEG dimensions and signing continuity. Record sensor capabilities.
2. Resolution: remove silent downsampling using memory-budgeted tiled/scanline processing; preserve EXIF orientation and originals. Compare decoded output dimensions and detail against original at 100% and 200% crops. Multi-frame SR requires aligned bursts; label interpolation as upscale.
3. Depth: offline subject segmentation and confidence map; edge-aware alpha matting, optional depth estimation; reject uncertain masks. Adjustable blur 0–100, focus point, styles Natural, Creamy, Cinematic, Studio, Macro. Preserve original and editable depth settings. No fake radial mask advertised as segmentation.
4. Color: adaptive tone, white balance, gamut protection, edge-aware denoise, texture recovery; compare against original and reference chart. No invented detail.
5. UI: full-screen aspect-correct viewfinder, safe insets, shutter, thumbnail, mode carousel, pinch zoom, tap focus, exposure, depth slider, accessible controls, reduced-motion option, preset import/export and updates. Target smooth 60Hz interactions; measure on OnePlus 12R.
6. Release: stable private signing key, increasing versions, signature verification, lint, tests, verified direct APK release and user-approved update installation.

## Acceptance
No silent resolution reduction; original retained; bounded memory and capture queue; segmentation test set includes hair, insect antennae, petals and transparent edges; blur off is identity; no visible edge halos; no UI freezes; test rotation and lifecycle; benchmark capture-to-save latency and peak memory; compare real device photographs at matched exposure. Report failures and hardware limitations. Do not release as premium until device QA passes.
