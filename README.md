# ARKIES Macro Camera

Offline Android Camera2 camera for close-up and macro photography. No paid APIs, no cloud calls.

## What the app does

- Full-screen Camera2 viewfinder with corner frame, tap-to-focus reticle, pinch zoom and a
  dedicated shutter with a capture progress ring.
- Icon top bar: `GRID` cycles off / 3×3 / golden / cross, `PEAK` toggles focus peaking, `FLASH`
  cycles off / auto / torch, `TIMER` cycles off / 3 s / 10 s, `HIST` shows a live luma histogram
  with a focus score. The gear opens a rounded bottom sheet for quality, stack frames, lens,
  presets and updates.
- Four modes: **PHOTO**, **MACRO**, **STACK** and **PRO**, each with its own icon.
- Suggested caption icons live in `app/src/main/res/drawable/ic_*.xml`; a contact sheet is in
  [docs/ui-icons.png](docs/ui-icons.png).
- **MACRO**: manual focus driven to the closest supported distance, live subject distance in
  centimetres and a computed reproduction ratio (for example `0.34×`). The ratio comes from the
  lens focal length and the focus dioptre, so it reports real hardware numbers, not a marketing
  multiplier.
- **STACK**: captures 3 to 6 frames across the focus range, aligns them, and fuses the sharpest
  region of each frame into one image. The originals are always kept.
- **PRO**: manual focus slider, exposure compensation, live ISO, shutter and focus score readouts.
- **Focus peaking** overlay for manual macro focus. Peaking and the histogram share one YUV
  analysis stream and one worker thread, so neither stalls preview.
- **Auto frame**: the `FRAME` button next to the shutter cycles off / guide / guide + crop. The
  guide draws a suggested box around the sharpest part of the scene and follows it as you move.
  In `FRAME + CROP` the saved photo is cropped to that box with a small margin. The original JPEG
  is still saved untouched, and the found box uses the same analysis stream as peaking.
- Preset import/export, gallery thumbnail and an update checker for the public releases.

## Imaging pipeline (`com.arkies.macro.imaging`)

All stages run at native capture resolution in padded strips, so a large file never needs a second
full-frame buffer. The original JPEG is saved before any processing. Denoise runs before local
contrast, so the contrast stage cannot amplify noise or JPEG block edges into visible squares, and
the pad covers the widest blur so no strip seams appear.

1. `SceneAnalysis` reads tone anchors, an adaptive noise estimate and colour load.
2. `WhiteBalance` blends grey-world and white-patch gain estimates, preserving green and overall
   luminance.
3. `ToneMapper` works in linear light with a filmic shoulder, anchored on the median and the 95th
   percentile so highlights roll off instead of clipping. Vibrance lifts muted colour more than
   saturated colour, and a shadow curve opens dark areas without greying them.
4. `Denoiser` uses a self-guided filter on Gaussian means for luma and YCoCg chroma smoothing,
   which removes colour noise while keeping edge contrast. Luma smoothing is capped at 0.8 so fine
   fibre and shell detail stays.
5. `LocalContrast` applies contrast-limited adaptive histogram equalisation on luma only, with a
   bilinear tile transfer, so colour ratios stay intact.
6. `DetailEnhancer` recovers fine, mid and coarse detail against Gaussian blurs (sigma 0.9, 2.5 and
   6), so it adds no square or stair-step marks. Each gain is gated by local variance, so flat
   noise is not sharpened into grain, and limited by local structure amplitude, so hard edges do
   not grow halos.
7. A clipping guard compares clipped pixels before and after; a worse result is reported, not saved
   as the enhanced image.

`FocusStacker` matches per-frame exposure to the reference frame, aligns frames with a
quarter-scale SAD search, builds tile energy maps from a noise-robust modified Laplacian at two
scales, smooths them twice, and blends frames from bilinearly sampled weights.

## Build

```
gradle :app:assembleDebug
```

CI (`.github/workflows/android.yml`) compiles, verifies the APK signature and manifest, uploads the
artifact and runs lint.

## Status

Code builds and lint passes in CI. Device tests still pending: preview, capture, macro focus
distances, focus stacking on real subjects, peaking accuracy, auto frame accuracy, latency and peak
memory. All thresholds are provisional until measured on a device. The repository never stores
signing secrets.
