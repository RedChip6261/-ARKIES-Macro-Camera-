# ARKIES V4 Premium Camera
Preserve existing Camera2, presets, ACIE and updater. No paid APIs. No claims of 200x measured improvement without evidence.

## Ordered implementation gates
1. Resolution: remove silent downsampling. Preserve original JPEG and EXIF. Process full native dimensions with bounded row/tile buffers; if memory is insufficient, preserve original and report fallback. Compare dimensions, crop detail, noise, MTF and JPEG artifacts.
2. Reconstruction: capture motion-aware bursts; register frames, reject motion/ghosting, fuse exposures and subpixel samples. Upscaling alone is not super-resolution. Compare against single-frame baseline.
3. Depth: integrate licensed offline segmentation/depth model suitable for arbitrary macro subjects, refine alpha edges with guided filtering; preserve uncertain fine structures. Use confidence-based bypass. Adjustable blur 0–100, focus point, simulated aperture and styles Natural, Creamy, Circular, Cinematic, Swirl. No claim of measured physical depth from a heuristic.
4. Color: calibrated neutral rendering, adaptive tone mapping, highlight protection, chroma-aware denoising and restrained sharpening. Preserve source metadata where possible.
5. UI: iPhone-inspired original design, full viewfinder, shutter, lens pills, mode strip, tap focus, pinch zoom, exposure slider, depth editor, gallery and before/after. Accessible controls, responsive animations, safe insets and lifecycle.
6. Release: stable private signing key, monotonic versions, verified APK, update checker and user-approved installation. No debug key continuity assumptions.
7. QA: CI compile/lint/signature, synthetic image tests, real macro crops at 100/200%, thin edges, low light, motion, color chart, latency and memory measurements on OnePlus 12R. No release quality claim without device evidence.

## Initial implementation status
Existing ACIE single-frame prototype. Segmentation, multi-frame super-resolution and new UI are pending. All thresholds are provisional until device testing.
