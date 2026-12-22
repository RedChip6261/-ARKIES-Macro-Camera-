# Project 200X

Preserve Camera2 and original captures. 200X is an ambition, not a measured claim.

1. Sensor: enumerate supported stream combinations, fix preview, preserve native capture, RAW only when supported.
2. Reconstruction: bounded tiled processing, motion-aware burst alignment, HDR, focus stacking and subpixel reconstruction. Never advertise interpolated pixels as recovered detail. Gate optional 50/100/200 MP exports on memory and quality.
3. Depth: offline segmentation and depth model with verified license, confidence gating, edge-aware refinement, adjustable aperture and intensity, natural/cinematic/studio/vintage/anamorphic/creamy styles. Preserve original and depth metadata. No blur when confidence is low.
4. Color: adaptive tone mapping, calibrated color, noise-aware texture recovery, no excessive sharpening.
5. QA: native dimensions, clipping, halos, noise, detail, memory and latency checks; fallback to original.

UI: edge-to-edge preview, animated mode selector, zoom wheel, focus indicator, shutter feedback, post-capture depth editor, accessible controls. Target smooth 60 Hz where supported.

Release gates: compile, lint, unit tests, APK verification, persistent signing, physical OnePlus 12R preview/capture tests, matched original/enhanced crop comparisons, depth boundary tests and memory stress tests. No device or flagship claims without evidence.

Order: stability, resolution, reconstruction, depth, editor, UI, color, release. All processing offline; no paid APIs.
