# ARKIES V4 Project Precision
Status: proposed engineering plan; no quality multiplier claimed.
## Gate 0: baseline
Preserve current build, original JPEGs and preset schema. Record camera IDs, supported JPEG sizes, RAW capability, focus distance, focal lengths, memory class and preview configuration on OnePlus 12R. Verify install, preview, capture and stable signing before release.
## L1: capture intelligence
Use supported sensor sizes, optical-first lens selection, tap metering, AE/AWB/AF convergence, motion checks and capture metadata. Never advertise unavailable lenses or RAW.
## L2: native-resolution reconstruction
Remove silent resolution loss using bounded-memory tiled decoding/processing and streaming encoding with overlap halos. Preserve EXIF orientation and color profile. Until native-resolution processing is verified, retain original and label reduced derivatives. Implement aligned burst fusion with motion rejection, focus stacking and optional super-resolution; distinguish interpolated pixels from recovered detail.
## L3: depth
Evaluate licensed offline segmentation models on flowers, insects, hair and transparent edges. Use confidence masks, edge-aware refinement and optional manual focus point. Preserve subject pixels; blur background using depth-dependent radius and occlusion-aware compositing. Expose strength 0–100 and Natural, Cinematic, Hexagonal, Dreamy styles. Store edits non-destructively; bypass unreliable masks.
## L4: color/detail
Linear-light processing where feasible, highlight rolloff, white balance, selective saturation, noise-aware sharpening, calibrated color profiles. Avoid halos and clipping. Preserve original.
## L5: QA
Check dimensions, clipping, edge artifacts, noise, latency, peak memory and thermal behavior. Compare matched crops against original and stock camera. Report measured metrics, not unsupported 200x claims. Fallback to original on failed processing.
## UI
Camera-first full-screen preview with safe insets, swipeable Photo/Macro/Depth/Pro modes, supported lens chips, shutter, gallery, focus reticle, pinch zoom, exposure control, haptics, smooth 150–250 ms transitions, reduced-motion support. Depth editor with before/after and non-destructive adjustment. Preserve preset import/export.
## Release
Build and lint, unit and instrumentation tests, signature and manifest verification, stable private signing key via repository secrets, increasing version codes, verified APK release, update checker and user-approved installation. No private signing keys in repository.
## Order
1 baseline and resolution preservation; 2 camera UI and interaction; 3 depth and bokeh; 4 reconstruction and color; 5 device QA and release. Each gate requires evidence before marking complete.
