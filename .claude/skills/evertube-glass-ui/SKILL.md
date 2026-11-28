---
name: evertube-glass-ui
description: Create and tune evertube's Premium 3D Reflective Liquid Glass surfaces (video cards, settings tiles, channel cards, tag chips, guided actions). Use when styling a new glass surface, adjusting glass intensity, or diagnosing why a card doesn't read as glass.
---

# evertube Liquid Glass design system

Premium 3D reflective glassmorphism for an Android TV **View**-based app
(no Compose, minSdk 21, weak 32-bit TV GPU). The whole language is built from
**static layer-list drawables**: the framework rasterizes each sheet once and
compositing costs nothing per frame. Never reach for runtime blur
(`RenderEffect`, RenderScript), elevation shadows, or animated shaders — they
were measured unusable on the target TV (animated backdrop = 150ms median
frames, 100% janky).

## The three laws (user-confirmed)

1. **Rest is clean; hover carries the sheet.** Interactive cards show no
   background at rest (glass lives only on the thumbnail). On hover the card
   becomes one border-less glass sheet wrapping thumbnail + caption.
2. **No borders, no shadows.** Uniform strokes read as seams across the image;
   elevation shadows smear between thumbnail and caption. Depth comes from
   tonal layering inside the drawable only.
3. **One shared sheet.** Every hover surface uses the same drawable so the
   language stays identical across menus.

## The recipe: `glass_card_hover.xml` (the shared hover sheet)

Layer-list, bottom-up — each layer a static shape with the card corner radius
(`evertube_card_corner_radius`, 22dp):

| # | Layer | Values | What it sells |
|---|-------|--------|---------------|
| 1 | Slab ramp | `angle=270`: `#4DFFFFFF` → `#1AFFFFFF` → `#660B0918` | Thickness: strong top-light to dark-base |
| 2 | Directional cast | `angle=315`: `#14FFFFFF` → `#00FFFFFF` | Light sweeping the surface |
| 3a | Violet ambient, radial | center `0.22/0.16`, r 280dp: `#4D8B5CF6` → `#00` | Brand color pooling upper-left |
| 3b | Blue ambient, radial | center `0.78/0.82`, r 240dp: `#2B60A5FA` → `#00` | Counter-reflection lower-right |
| 4 | Top edge highlight | gravity=top, h 2dp, inset 14dp, horizontal gradient center `#B3FFFFFF` | Polished edge catching light — fades **before** the corners (never uniform) |
| 5 | Corner glints | gravity top-start/top-end, 36x12dp, radial `#80FFFFFF` / `#5CD8B4FE` | Light pooling where the edge curves |
| 6a | Base refraction | gravity=bottom, h 2dp, bottom 1dp, center `#66FFFFFF` | Light through the glass base — the key 3D cue |
| 6b | Dark seam | gravity=bottom, h 1dp, center `#730B0918` | Separates slab from background |

Scaled-down siblings of the same recipe:
- **Loading blur** (`GlassThumbnailBackdrop`, player): the video thumbnail
  decoded ≤720px, downscaled to 144px, **stack blur** (gaussian approximation,
  alpha-preserving, ~10px radius) on the fetch thread, upscaled with filtering
  at draw time. Do NOT upscale a tiny (40px) buffer without blurring it first
  — bilinear magnification reads as pixelation. Spinner: `GlassSpinnerDrawable`
  (time-based comet — Choreographer ticks, immune to animator_duration_scale
  = 0; ValueAnimator froze on devices with animations off).
- `glass_thumbnail_film.xml` — rest-state film over the thumbnail (wash +
  violet hint + edge lines + glints, no full rim). Applied as the
  `ComplexImageView` foreground at rest, lifted on hover so the image pops
  free at full brightness.
- `glass_orb.xml` / `glass_orb_focused.xml` — title-bar buttons (search,
  account/profile, language, exit-pip) as glass droplets. **Circle geometry
  rule: never use gravity-positioned rectangles (edge lines, corner glints)
  on circles** — the bounding-square corners fall outside the curvature and
  render as floating white debris. Ovals carry only oval gradient layers:
  slab ramp + top white bloom + violet/blue corner ambients. Installed via
  `SearchOrbView.setGlassOrbDrawable()` (leanback mod) in
  `NavigateTitleView.applyGlassOrbs()` — glass mode also pins the orb Z to 0
  so leanback's focus elevation shadow never appears.
- Header/rail dimming: leanback renders unselected headers at **50% alpha**
  (`lb_browse_header_unselect_alpha`, via `onSelectLevelChanged`). Glass
  drawables drawn through that alpha become a murky smudge that reads as a
  broken shadow — `IconHeaderItemPresenter` pins glass headers to full alpha
  and lets the pill states carry the hierarchy instead.

## Where things live

- `smarttubetv/src/main/res/drawable/glass_card_hover.xml` — shared hover sheet
- `smarttubetv/src/main/res/drawable/glass_thumbnail_film.xml` — rest-state thumbnail film
- `smarttubetv/src/main/res/drawable/glass_pill.xml`, `glass_header_*.xml` — static pills (search bar, nav rail), border-less
- `ComplexImageCardView` — video card states: `mHovered` flag switches container
  sheet (via `setBackground` overrides so no leanback route can leak a panel),
  thumbnail outline (uniform rest / top-rounded fused hover, `invalidateOutline()`),
  thumbnail film, hover preview
- Hover users of the sheet: `VideoCardPresenter` (fuses via ComplexImageCardView),
  `SettingsCardPresenter`, `ChannelCardPresenter`, `TagPresenter`,
  `GlassGuidedActionItemContainer` + `guidedActionsSelectorDrawable` (styles.xml),
  `LoadingCardView`
- `evertube_window_bg.xml` — the window environment (aurora bitmap); glass
  surfaces are designed to read against it

## Tuning guide

All intensity lives in the alpha channel of `glass_card_hover.xml`:

- "kurang 3D" → raise slab ramp contrast (layer 1) and base refraction (6a)
- "terlalu terang" → lower slab top (`#4D…`) and edge highlight center (`#B3…`)
- "warnanya kurang keluar" → raise radial starts (3a/3b)
- "border kelihatan" → you added a stroke or a uniform line; edge lines must
  fade to `#00…` before the corners

## Adding a new glass surface

1. Interactive card/tile/chip → rest `null` background, hover
   `glass_card_hover` (set on the focus listener or selector), light text
   (`evertube_text_primary`/`secondary`), no per-state text color jumps beyond
   alpha.
2. Static surface (bar, panel) → border-less pill/panel drawable.
3. Never: stroke, elevation, runtime blur, per-frame invalidation.
