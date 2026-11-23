#!/usr/bin/env python3
"""Generate kuTube brand assets (logo, launcher icon, TV banner).

Run with a Python that has Pillow:
    python3 tools/gen_brand_assets.py

The look mirrors the in-app Liquid Glass theme: a dark, softly lit glass tile,
a hairline specular border, and a single red accent.
Outputs into smarttubetv/src/main/res/mipmap-nodpi/.
"""
import os
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "smarttubetv/src/main/res/mipmap-nodpi")

ACCENT = (255, 45, 72)
ACCENT_DEEP = (198, 22, 48)
WHITE = (245, 245, 247)

FONT_CANDIDATES = [
    "/System/Library/Fonts/SFNS.ttf",
    "/System/Library/Fonts/Supplemental/Arial Bold.ttf",
    "/Library/Fonts/Arial Bold.ttf",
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


def vertical_gradient(size, top, bottom):
    w, h = size
    grad = Image.new("RGB", (1, h))
    px = grad.load()
    for y in range(h):
        t = y / max(h - 1, 1)
        px[0, y] = tuple(int(top[i] + (bottom[i] - top[i]) * t) for i in range(3))
    return grad.resize((w, h), Image.BILINEAR)


def rounded_mask(size, radius):
    mask = Image.new("L", size, 0)
    d = ImageDraw.Draw(mask)
    d.rounded_rectangle([0, 0, size[0] - 1, size[1] - 1], radius=radius, fill=255)
    return mask


def glass_tile(size, radius, glow=ACCENT):
    """Dark glass tile with a light bloom and a top specular sheen."""
    w, h = size
    base = vertical_gradient(size, (28, 28, 34), (7, 7, 9))

    # Soft coloured bloom, bottom-right.
    bloom = Image.new("RGBA", size, (0, 0, 0, 0))
    bd = ImageDraw.Draw(bloom)
    bd.ellipse([int(w * 0.34), int(h * 0.42), int(w * 1.22), int(h * 1.24)],
               fill=glow + (110,))
    bloom = bloom.filter(ImageFilter.GaussianBlur(radius=max(w, h) // 6))
    base = Image.alpha_composite(base.convert("RGBA"), bloom)

    # Glass fill + hairline border.
    tile = Image.new("RGBA", size, (0, 0, 0, 0))
    tile.paste(base, (0, 0), rounded_mask(size, radius))

    d = ImageDraw.Draw(tile)
    d.rounded_rectangle([0.5, 0.5, w - 1.5, h - 1.5], radius=radius,
                        outline=(255, 255, 255, 46), width=2)

    # Top specular sheen: bright fading band over the upper third.
    sheen = Image.new("RGBA", size, (0, 0, 0, 0))
    sd = ImageDraw.Draw(sheen)
    for i in range(int(h * 0.42)):
        alpha = int(46 * (1 - i / (h * 0.42)) ** 2)
        sd.line([(0, i), (w, i)], fill=(255, 255, 255, alpha))
    tile = Image.alpha_composite(tile, Image.composite(
        sheen, Image.new("RGBA", size, (0, 0, 0, 0)), rounded_mask(size, radius)))

    # Inner bottom rim light, the way glass catches light at the far edge.
    rim = Image.new("RGBA", size, (0, 0, 0, 0))
    rd = ImageDraw.Draw(rim)
    rd.rounded_rectangle([3, 3, w - 4, h - 4], radius=radius - 2,
                         outline=(255, 255, 255, 26), width=3)
    tile = Image.alpha_composite(tile, rim)
    return tile


def play_glyph(size, color=ACCENT, deep=ACCENT_DEEP):
    """Rounded play triangle with a subtle vertical gradient."""
    w, h = size
    glyph = Image.new("RGBA", size, (0, 0, 0, 0))
    tri = Image.new("RGBA", size, (0, 0, 0, 0))
    td = ImageDraw.Draw(tri)
    td.polygon([(0.22 * w, 0.10 * h), (0.86 * w, 0.50 * h), (0.22 * w, 0.90 * h)],
               fill=color + (255,))
    grad = vertical_gradient(size, color, deep).convert("RGBA")
    grad.putalpha(tri.split()[3])
    glyph = Image.alpha_composite(glyph, grad)

    # Round the triangle's corners by masking with a blurred-then-thresholded copy.
    mask = tri.filter(ImageFilter.GaussianBlur(radius=max(w, h) // 22))
    mask = mask.point(lambda v: 255 if v > 110 else 0)
    glyph.putalpha(Image.composite(glyph.split()[3], Image.new("L", size, 0), mask))
    return glyph


def drop_shadow(shape, offset=(0, 6), blur=10, alpha=120):
    w, h = shape.size
    pad = blur * 3
    canvas = Image.new("RGBA", (w + pad * 2, h + pad * 2), (0, 0, 0, 0))

    alpha_mask = Image.new("L", canvas.size, 0)
    alpha_mask.paste(shape.split()[3], (pad + offset[0], pad + offset[1]))
    alpha_mask = alpha_mask.filter(ImageFilter.GaussianBlur(blur))
    alpha_mask = alpha_mask.point(lambda v: int(v * alpha / 255))

    shadow = Image.new("RGBA", canvas.size, (0, 0, 0, 255))
    shadow.putalpha(alpha_mask)
    canvas = Image.alpha_composite(canvas, shadow)
    canvas.alpha_composite(shape, (pad, pad))
    return canvas, pad


def make_icon(size=320):
    radius = int(size * 0.235)
    tile = glass_tile((size, size), radius)

    glyph = play_glyph((int(size * 0.46), int(size * 0.46)))
    shadowed, pad = drop_shadow(glyph, offset=(0, int(size * 0.012)),
                                blur=max(3, size // 40), alpha=150)
    tile.alpha_composite(shadowed, ((size - shadowed.size[0]) // 2, (size - shadowed.size[1]) // 2))
    return tile


def make_wordmark(width=320, height=180, tile_size=None, font_size=None):
    tile_size = tile_size or int(height * 0.30)
    font_size = font_size or int(height * 0.30)
    canvas = Image.new("RGBA", (width, height), (0, 0, 0, 0))

    icon = make_icon(tile_size)
    icon_y = (height - tile_size) // 2
    canvas.alpha_composite(icon, (0, icon_y))

    d = ImageDraw.Draw(canvas)
    while font_size > 8:
        font = load_font(font_size, "Bold")
        sub_font = load_font(int(font_size * 0.80), "Light")
        x = tile_size + int(font_size * 0.30)
        ku_w = d.textlength("ku", font=font)
        tube_w = d.textlength("Tube", font=sub_font)
        total = x + ku_w + font_size * 0.06 + tube_w
        if total <= width - 4:
            break
        font_size -= 2
    text_y = (height - font_size) // 2 - int(font_size * 0.16)
    # "ku" heavy, "Tube" light: the pivot of the wordmark.
    d.text((x, text_y), "ku", font=font, fill=WHITE + (255,))
    d.text((x + ku_w + font_size * 0.06, text_y + font_size * 0.16), "Tube",
           font=sub_font, fill=(190, 190, 200, 255))
    return canvas


def make_banner(size=(320, 180)):
    bg = glass_tile(size, int(min(size) * 0.10), glow=ACCENT)
    bg = bg.resize(size, Image.LANCZOS)
    mark = make_wordmark(width=int(size[0] * 0.78), height=int(size[1] * 0.5),
                         tile_size=int(size[1] * 0.30),
                         font_size=int(size[1] * 0.26))
    bg.alpha_composite(mark, ((size[0] - mark.size[0]) // 2,
                              (size[1] - mark.size[1]) // 2))
    return bg


def trim(img, margin=2):
    """Crop fully transparent padding so the mark fills its bounds when scaled."""
    bbox = img.split()[3].point(lambda v: 255 if v > 8 else 0).getbbox()
    if not bbox:
        return img
    left, top, right, bottom = bbox
    left = max(0, left - margin)
    top = max(0, top - margin)
    right = min(img.size[0], right + margin)
    bottom = min(img.size[1], bottom + margin)
    return img.crop((left, top, right, bottom))


def main():
    os.makedirs(OUT, exist_ok=True)
    assets = {
        "app_logo_kutube.png": trim(make_wordmark()),
        "app_icon.png": make_icon(320),
        "app_banner.png": make_banner(),
    }
    for name, img in assets.items():
        path = os.path.join(OUT, name)
        img.save(path)
        print("wrote", path, img.size)

    # Keep the adaptive/legacy aliases pointing at the same mark.
    make_icon(320).save(os.path.join(OUT, "app_icon_alt.png"))


if __name__ == "__main__":
    main()