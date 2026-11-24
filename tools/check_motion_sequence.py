#!/usr/bin/env python3
"""Measure temporal motion of the backdrop across a sequence of screenshots.

Reports, per region, how much each pixel changed over time (std across frames).
A static backdrop gives ~0; drifting blooms give a clear non-zero value.

Usage: check_motion_sequence.py f1.png f2.png f3.png ...
"""
import sys

import numpy as np
from PIL import Image


def region_stats(stack, x0, x1, y0, y1, label):
    crop = stack[:, y0:y1, x0:x1, :]
    std = crop.std(axis=0).mean(axis=2)
    mean_std = std.mean()
    moving = (std > 0.5).mean() * 100
    print(f"  {label:18s} mean temporal std {mean_std:6.2f}  moving px {moving:5.1f}%"
          f"  (max {std.max():.1f})")
    return mean_std


def main():
    imgs = [np.array(Image.open(p).convert("RGB")).astype(float) for p in sys.argv[1:]]
    stack = np.stack(imgs)
    h, w, _ = stack.shape[1:]
    print(f"{len(imgs)} frames, {w}x{h}")

    values = []
    values.append(region_stats(stack, 1400, 1900, 850, 1050, "bottom-right"))
    values.append(region_stats(stack, 1750, 1919, 200, 850, "right edge"))
    values.append(region_stats(stack, 0, 1900, 0, 140, "top strip"))
    values.append(region_stats(stack, 600, 1300, 300, 700, "card area"))

    backdrop_moves = max(values[0], values[1]) > 0.8
    print(f"\nvдict backdrop animating: {'YES' if backdrop_moves else 'NO (static)'}".replace("vдict ", "verdict "))


if __name__ == "__main__":
    main()