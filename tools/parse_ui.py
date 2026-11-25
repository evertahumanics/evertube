#!/usr/bin/env python3
"""Parse a uiautomator dump and report layout geometry that matters for evertube.

Usage: parse_ui.py .preview/lay.xml
"""
import re
import sys

NAV_LABELS = {
    "Home", "Shorts", "Subscriptions", "Kids", "Sports", "LIVE", "Gaming",
    "News", "Music", "Channels", "History", "Library", "Settings", "Trending",
    "Playlists", "Subscriptions",
}


def nodes(path):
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
            "right": x1, "bottom": y1,
            "cls": attr("class").split(".")[-1],
            "text": (attr("text") or attr("content-desc")).strip(),
        })
    return out


def main():
    path = sys.argv[1] if len(sys.argv) > 1 else ".preview/lay.xml"
    ns = nodes(path)
    print(f"total nodes: {len(ns)}")

    nav = [n for n in ns if n["text"] in NAV_LABELS]
    print(f"\nNAV ITEMS: {len(nav)}")
    widths = set()
    for n in nav[:14]:
        widths.add(n["w"])
        print(f"  {n['text'][:18]:18s} x={n['x']:4d} y={n['y']:4d} "
              f"w={n['w']:4d} h={n['h']:3d} right={n['right']}")

    cards = [n for n in ns if "Card" in n["cls"]]
    print(f"\nCARD VIEWS: {len(cards)}")
    for n in cards[:8]:
        print(f"  {n['cls'][:22]:22s} x={n['x']:4d} y={n['y']:4d} "
              f"w={n['w']:4d} h={n['h']:3d} right={n['right']} bottom={n['bottom']}")

    overflow = [n for n in ns if n["right"] > 1920 or n["x"] < 0 or n["bottom"] > 1080]
    print(f"\nOVERFLOW/NEGATIVE: {len(overflow)}")
    for n in overflow[:6]:
        print(f"  {n['cls'][:20]:20s} x={n['x']} w={n['w']} right={n['right']} "
              f"y={n['y']} h={n['h']} bottom={n['bottom']}")

    zero = [n for n in ns if n["text"] and (n["w"] == 0 or n["h"] == 0)]
    print(f"\nZERO-SIZED LABELLED: {len(zero)}")
    for n in zero[:6]:
        print(f"  {n['text'][:24]!r} w={n['w']} h={n['h']}")


if __name__ == "__main__":
    main()