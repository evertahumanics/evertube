#!/usr/bin/env python3
"""Generate kuTube brand assets (logo concept #8).

Concept: a rounded-square tile with a red -> violet diagonal gradient, a white
play symbol, and a north-pointing compass needle cut out of the play so the
gradient shows through it. Reads correctly down to launcher-icon size.

Run with a Python that has Pillow:
    python3 tools/gen_brand_assets.py
"""
import os
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "smarttubetv/src/main/res/mipmap-nodpi")

RED = (255, 31, 61)
VIOLET = (124, 58, 237)
DEEP_VIOLET = (79, 32, 160)
WHITE = (245, 247, 255)

FONT_CANDIDATES = [
    "/System/Library/Fonts/SFNS.ttf",
    "/System/Library/Fonts/Supplemental/Arial Bold.ttf",
]


def load_font(size, weight=None):
    for path in FONT_CANDIDATES:
        if os.path.exists(path):
            try:
                font = ImageFont.truetype(path, size)
                if weight:
                    try:
                        font.set_variation_by_name(weight)
                    except Exception:
                        pass
                return font
            except OSError:
                continue
    return ImageFont.load_default()


def diagonal_gradient(size, start, mid, end):
    """Top-left red rolling into bottom-right violet."""
    w, h = size
    n = w + h
    line = Image.new("RGB", (1, n))
    px = line.load()
    for i in range(n):
        t = i / max(n - 1, 1)
        if t < 0.5:
            k, a, b = t / 0.5, start, mid
        else:
            k, a, b = (t - 0.5) / 0.5, mid, end
        px[0, i] = tuple(int(a[j] + (b[j] - a[j]) * k) for j in range(3))

    grad = Image.new("RGB", (w, h))
    gpx = grad.load()
    for y in range(h):
        for x in range(w):
            gpx[x, y] = px[0, x + y]
    return grad


def rounded_mask(size, radius):
    mask = Image.new("L", size, 0)
    ImageDraw.Draw(mask).rounded_rectangle(
        [0, 0, size[0] - 1, size[1] - 1], radius=radius, fill=255)
    return mask


def rounded_triangle_mask(size, box, radius):
    """Play triangle with softened corners (blur + threshold)."""
    w, h = size
    x0, y0, x1, y1 = box
    cy = (y0 + y1) / 2
    tri = Image.new("L", size, 0)
    ImageDraw.Draw(tri).polygon(
        [(x0, y0), (x1, cy), (x0, y1)], fill=255)
    tri = tri.filter(ImageFilter.GaussianBlur(radius))
    return tri.point(lambda v: 255 if v > 128 else 0)


def build_tile(size, radius_ratio=0.235, border_alpha=70):
    radius = int(size * radius_ratio)
    grad = diagonal_gradient((size, size), RED, (203, 43, 128), VIOLET).convert("RGBA")
    tile = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    tile.paste(grad, (0, 0), rounded_mask((size, size), radius))

    # Specular sheen across the upper area.
    sheen = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    sd = ImageDraw.Draw(sheen)
    band = int(size * 0.46)
    for i in range(band):
        alpha = int(52 * (1 - i / band) ** 2)
        sd.line([(0, i), (size, i)], fill=(255, 255, 255, alpha))
    tile = Image.alpha_composite(tile, Image.composite(
        sheen, Image.new("RGBA", (size, size), (0, 0, 0, 0)),
        rounded_mask((size, size), radius)))

    # Hairline edge so the tile reads as a surface, not a flat fill.
    edge = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    ImageDraw.Draw(edge).rounded_rectangle(
        [0.5, 0.5, size - 1.5, size - 1.5], radius=radius,
        outline=(255, 255, 255, border_alpha), width=max(1, size // 106))
    return Image.alpha_composite(tile, edge)


def add_play_with_needle(tile, size, scale=0.44):
    """White play symbol with an upward compass needle cut out of it."""
    w = int(size * scale)
    h = int(w * 1.12)
    cx, cy = size // 2, size // 2
    x0, x1 = cx - w // 2 + int(w * 0.06), cx + w // 2
    y0, y1 = cy - h // 2, cy + h // 2

    play = rounded_triangle_mask((size, size), (x0, y0, x1, y1), max(2, size // 90))

    # Needle: narrow triangle pointing up, centred in the play body.
    nw = int(w * 0.22)
    ncx = x0 + int(w * 0.34)
    needle = Image.new("L", (size, size), 0)
    ImageDraw.Draw(needle).polygon(
        [(ncx, y0 + int(h * 0.16)),
         (ncx - nw // 2, y1 - int(h * 0.16)),
         (ncx + nw // 2, y1 - int(h * 0.16))], fill=255)
    needle = needle.filter(ImageFilter.GaussianBlur(max(1, size // 220)))
    needle = needle.point(lambda v: 255 if v > 90 else 0)

    play_masked = Image.composite(play, Image.new("L", (size, size), 0),
                                  Image.eval(needle, lambda v: 255 - v))

    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    layer.paste(Image.new("RGBA", (size, size), WHITE + (255,)), (0, 0), play_masked)
    return Image.alpha_composite(tile, layer)


def make_icon(size=320):
    return add_play_with_needle(build_tile(size), size)


def make_adaptive_foreground(size=432):
    """Adaptive-icon foreground: same mark, inside the 66% safe zone."""
    inner = int(size * 0.66)
    mark = add_play_with_needle(build_tile(inner), inner)
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    canvas.alpha_composite(mark, ((size - inner) // 2, (size - inner) // 2))
    return canvas


def trim(img, margin=2):
    bbox = img.split()[3].point(lambda v: 255 if v > 8 else 0).getbbox()
    if not bbox:
        return img
    l, t, r, b = bbox
    return img.crop((max(0, l - margin), max(0, t - margin),
                     min(img.size[0], r + margin), min(img.size[1], b + margin)))


def make_wordmark(height=64):
    """Icon + 'ku' heavy / 'Tube' light, tight horizontal lockup."""
    icon = make_icon(height)
    font_big = load_font(int(height * 0.72), "Bold")
    font_small = load_font(int(height * 0.58), "Light")

    probe = ImageDraw.Draw(Image.new("RGBA", (10, 10)))
    ku_w = probe.textlength("ku", font=font_big)
    tube_w = probe.textlength("Tube", font=font_small)
    gap = int(height * 0.22)
    width = int(height + gap + ku_w + int(height * 0.10) + tube_w + 4)

    canvas = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    canvas.alpha_composite(icon, (0, 0))
    d = ImageDraw.Draw(canvas)
    x = height + gap
    d.text((x, height * 0.10), "ku", font=font_big, fill=WHITE + (255,))
    d.text((x + ku_w + height * 0.10, height * 0.26), "Tube", font=font_small,
           fill=(196, 200, 214, 255))
    return trim(canvas)


def make_banner(size=(320, 180)):
    bg = build_tile(max(size), radius_ratio=0.10)
    bg = bg.resize((size[0] * 2, size[1] * 2), Image.LANCZOS).crop(
        (0, 0, size[0], size[1]))
    mark = make_wordmark(int(size[1] * 0.34))
    bg.alpha_composite(mark, ((size[0] - mark.size[0]) // 2,
                              (size[1] - mark.size[1]) // 2))
    return bg


def main():
    os.makedirs(OUT, exist_ok=True)
    assets = {
        "app_icon.png": make_icon(320),
        "app_icon_alt.png": make_icon(320),
        "app_icon_foreground.png": make_adaptive_foreground(432),
        "app_logo_kutube.png": make_wordmark(72),
        "app_banner.png": make_banner(),
    }
    for name, img in assets.items():
        img.save(os.path.join(OUT, name))
        print("wrote", name, img.size)


if __name__ == "__main__":
    main()