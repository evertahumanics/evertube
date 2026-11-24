#!/usr/bin/env python3
"""Objective check that the Liquid Glass layers are actually visible on screen.

Reads a uiautomator dump plus a screenshot and reports:
  - ambient backdrop tone (flat areas) and whether a blue/violet tint is present
  - the focused element's caption region brightness vs the backdrop
  - presence of accent-ring pixels near the focused card

Usage: check_glass.py <dump.xml> <screenshot.png>
"""
import re
import sys

import numpy as np
from PIL import Image

ACCENT = np.array([117, 169, 255])  # #75A9FF


def load_nodes(path):
    raw = open(path, errors="replace").read()
    out = []
    for tag in re.findall(r"<node[^>]*>", raw):
        def attr(name):
            m = re.search(name + r'="([^"]*)"', tag)
            return m.group(1) if m else ""

        m = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", attr("bounds"))
        if not m:
            continue
        x0, y0, x1, y1 = (int(v) for v in m.groups())
        out.append({
            "x": x0, "y": y0, "w": x1 - x0, "h": y1 - y0,
            "focused": attr("focused") == "true",
            "text": (attr("text") or attr("content-desc")).strip(),
        })
    return out


def main():
    xml = sys.argv[1]
    png = sys.argv[2]
    img = np.array(Image.open(png).convert("RGB")).astype(int)
    h, w, _ = img.shape

    # Backdrop: low-gradient pixels only, so thumbnails do not skew the average.
    luma = img.mean(axis=2)
    gx = np.abs(np.diff(luma, axis=1, prepend=luma[:, :1]))
    gy = np.abs(np.diff(luma, axis=0, prepend=luma[:1]))
    flat = (gx < 2) & (gy < 2)
    bg = img[flat].mean(axis=0)
    tint = bg[2] - bg[0]
    print(f"screen {w}x{h}")
    print(f"backdrop mean RGB: {bg.round(1)}  luma {bg.mean():.1f}  blue-red tint {tint:+.1f}")
    print(f"backdrop verdict: {'visible ambient (tinted)' if tint > 8 and bg.mean() > 18 else 'flat / too dark'}")

    nodes = load_nodes(xml)
    focused = [n for n in nodes if n["focused"]]
    print(f"focused nodes: {len(focused)}")
    for n in focused[:3]:
        pad = 18
        x0 = max(0, n["x"] - pad)
        y0 = max(0, n["y"] - pad)
        x1 = min(w, n["x"] + n["w"] + pad)
        y1 = min(h, n["y"] + n["h"] + pad)
        region = img[y0:y1, x0:x1]
        mean = region.mean(axis=(0, 1))
        print(f"  focused text {n['text'][:26]!r} box=({n['x']},{n['y']},{n['w']}x{n['h']})")
        print(f"    caption region mean RGB {mean.round(1)} luma {mean.mean():.1f}"
              f" (vs backdrop {bg.mean():.1f})")

    # Accent ring: pixels close to the accent hue anywhere on screen.
    dist = np.abs(img - ACCENT).sum(axis=2)
    ring = dist < 90
    print(f"accent-ish pixels: {ring.sum()} ({ring.mean() * 100:.2f}% of screen)")
    if ring.sum():
        ys, xs = np.where(ring)
        print(f"  accent bbox x:[{xs.min()},{xs.max()}] y:[{ys.min()},{ys.max()}]")


if __name__ == "__main__":
    main()