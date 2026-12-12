# Approved Museum guide poses

The owner approved this six-pose set on 2026-12-12. The assets required by [issue #188](https://github.com/EriArk/JavaEmulator/issues/188) are now available here. They supersede the pending-mascot-input wording in [the cover production specification](../tour-cover-redesign-spec.md).

All six are 512 × 512 WebP images with real alpha transparency, consistent character styling, preserved proportions and a common bottom-center anchor. They were isolated from a single generated pose sheet based on the existing `museum_reader_guide.webp` character. Very low-alpha background residue was removed and the sprite edges retain antialiasing. These are project mascot illustrations, not archival imagery. Keep the original guide asset as a fallback.

| Pose | Asset | Intended use |
|---|---|---|
| welcome | [museum_guide_welcome.webp](museum_guide_welcome.webp) | Welcoming, open palm toward the viewer's right; best at left of the subject. |
| point_left | [museum_guide_point_left.webp](museum_guide_point_left.webp) | Pointing toward the viewer's left; place on right side of a cover. |
| point_right | [museum_guide_point_right.webp](museum_guide_point_right.webp) | Pointing toward the viewer's right; place on left side of a cover. |
| read | [museum_guide_read.webp](museum_guide_read.webp) | Reading an open book; history, guided narration, cultural or chronology subjects. |
| think | [museum_guide_think.webp](museum_guide_think.webp) | Curious, thinking; engineering, unusual controls and alternative futures. |
| delighted | [museum_guide_delighted.webp](museum_guide_delighted.webp) | Excited, eyes closed, fists raised; playful discoveries and surprising devices. |

## Integration

- Use these exact approved assets; do not regenerate or redesign the mascot. Copy the six WebP resources into the appropriate runtime asset/drawable location when implementing #188; keep this source set and manifest.
- Cover backgrounds remain free of the mascot and text. Select an appropriate pose and a safe overlay position per tour using its real subject and the composition metadata. The two pointing sprites are distinct; choose direction rather than mirroring (headphones, hair and bow are asymmetric).
- For a pose at the left edge use a rightward gesture; at the right edge use a leftward gesture. Reserve clear space; do not cover device screens, controls, titles, progress or focus targets. Reading, thinking and delighted poses can be chosen to match the tour. A cover may intentionally have no mascot.
- Render the character as an optional independent alpha-composited layer, with bottom anchoring, aspect-ratio-preserving scale, theme-aware text contrast and stable crop behavior. Do not paint it into cover files or use it as an interactive focus target. Preserve the existing guide enable/disable preference and existing standalone reader guide behavior.
- Verify with the new 36-cover collection, all supported screen ratios, portrait/landscape and controller focus. Existing guide art is a fallback if any pose cannot load. Include overlay-on and overlay-off screenshots and record per-cover pose assignments. All six approved poses suffice for this redesign; additional poses are not required.

The [manifest](manifest.json) records exact file sizes and hashes for validation. This commit stages artwork only; it does not yet change the app's UI.
