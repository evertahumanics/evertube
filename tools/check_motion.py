#!/usr/bin/env python3
"""Verify the ambient backdrop is actually animating.

Compares two screenshots taken a few seconds apart and reports how much the
background strip (away from cards) changed, plus whether UI text stayed put.

Usage: check_motion.py before.png after.png
"""
import sys

import numpy as np
from PIL import Image


def main():
    a = np.array(Image.open(sys.argv[1]).convert("RGB")).astype(int)
    b = np.array(Image.open(sys.argv[2]).convert("RGB")).astype(int)
    if a.shape != b.shape:
        print("size mismatch", a.shape, b.shape)
        return

    diff = np.abs(a - b).mean(axis=2)
    print(f"overall mean |diff|: {diff.mean():.2f}")
    print(f"pixels changed >2: {(diff > 2).mean() * 100:.1f}%")

    h, w = diff.shape
    # Right-hand strip is usually backdrop only (cards scroll from the left).
    strip = diff[:, int(w * 0.82):]
    print(f"backdrop strip mean |diff|: {strip.mean():.2f}"
          f"  changed {(strip > 2).mean() * 100:.1f}%")

    # Cards region: if the same cards are shown, this should barely change.
    mid = diff[int(h * 0.35):int(h * 0.75), int(w * 0.12):int(w * 0.70)]
    print(f"card region mean |diff|: {mid.mean():.2f}")

    # A slow drift on a dark backdrop moves few pixels a little, so judge on
    # the share of changed pixels rather than a raw mean threshold.
    changed = (diff > 2).mean() * 100
    verdict = "ANIMATING" if changed > 5 else "STATIC"
    print(f"changed pixels: {changed:.1f}%")
    print(f"verdict: {verdict}")


if __name__ == "__main__":
    main()