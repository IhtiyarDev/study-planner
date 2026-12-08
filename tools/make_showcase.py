#!/usr/bin/env python3
"""Wrap the Roborazzi screenshots in phone frames for the README.

Usage: python3 tools/make_showcase.py   (needs Pillow)

Reads  docs/screenshots/*.png
Writes docs/frames/<name>.png   one framed phone per screenshot
       docs/showcase.png        hero image with five phones
       docs/themes.png          light and dark themes side by side
       docs/exams.png           exams, exam entry and the topic prompt
       docs/tablet.png          tablet landscape and portrait
       docs/tablet_landscape.png  the four main screens on a landscape tablet
       docs/tablet_portrait.png   three screens on a portrait tablet
"""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
SHOTS = ROOT / "docs/screenshots"
FRAMES = ROOT / "docs/frames"


def rounded_mask(size, radius):
    m = Image.new("L", size, 0)
    ImageDraw.Draw(m).rounded_rectangle((0, 0, size[0] - 1, size[1] - 1), radius, fill=255)
    return m


def framed(name, width=520, tablet=False):
    shot = Image.open(SHOTS / f"{name}.png").convert("RGB")
    scale = width / shot.width
    screen = shot.resize((width, round(shot.height * scale)), Image.LANCZOS)
    # Tablets get a thin bezel and small corners so nothing on screen is clipped.
    bezel = round(width * (0.022 if tablet else 0.035))
    radius = round(width * (0.035 if tablet else 0.11))
    w, h = screen.width + 2 * bezel, screen.height + 2 * bezel
    pad = round(width * 0.08)
    canvas = Image.new("RGBA", (w + 2 * pad, h + 2 * pad), (0, 0, 0, 0))
    # soft drop shadow
    shadow = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle((pad, pad + pad // 3, pad + w, pad + h + pad // 3), radius, fill=(21, 23, 28, 90))
    canvas.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(pad // 2)))
    # body + screen
    body = Image.new("RGBA", (w, h), (21, 23, 28, 255))
    canvas.paste(body, (pad, pad), rounded_mask((w, h), radius))
    ImageDraw.Draw(canvas).rounded_rectangle((pad, pad, pad + w - 1, pad + h - 1), radius, outline=(58, 62, 72, 255), width=2)
    canvas.paste(screen, (pad + bezel, pad + bezel), rounded_mask(screen.size, radius - bezel))
    # camera punch-hole
    if tablet:  # camera sits in the bezel, not on the screen
        cx, cy, r = pad + w // 2, pad + bezel // 2, max(3, round(bezel * 0.22))
    else:
        cx, cy, r = pad + w // 2, pad + bezel + round(width * 0.03), max(4, round(width * 0.012))
    ImageDraw.Draw(canvas).ellipse((cx - r, cy - r, cx + r, cy + r), fill=(21, 23, 28, 255))
    return canvas


def background(size, top=(245, 244, 239), bottom=(233, 231, 224)):
    bg = Image.new("RGBA", size)
    d = ImageDraw.Draw(bg)
    for y in range(size[1]):
        t = y / max(1, size[1] - 1)
        d.line([(0, y), (size[0], y)], fill=tuple(round(a + (b - a) * t) for a, b in zip(top, bottom)) + (255,))
    return bg


def row(names, widths, out, size, dy=None, bg=None, tablet=False):
    canvas = bg or background(size)
    phones = [framed(n, w, tablet=tablet) for n, w in zip(names, widths)]
    gap = -round(size[0] * 0.012)
    total = sum(p.width for p in phones) + gap * (len(phones) - 1)
    x = (size[0] - total) // 2
    for i, p in enumerate(phones):
        y = (size[1] - p.height) // 2 + (dy[i] if dy else 0)
        canvas.alpha_composite(p, (x, y))
        x += p.width + gap
    canvas.convert("RGB").save(out, optimize=True)


def main():
    FRAMES.mkdir(parents=True, exist_ok=True)
    for f in sorted(SHOTS.glob("*.png")):
        framed(f.stem).save(FRAMES / f.name, optimize=True)
    row(["program", "topics", "today", "alarm", "progress"], [370, 400, 450, 400, 370],
        ROOT / "docs/showcase.png", (2560, 1240), dy=[60, 25, 0, 25, 60])
    row(["today", "today_dark", "program_dark"], [430, 430, 430], ROOT / "docs/themes.png", (1700, 1120),
        bg=background((1700, 1120), (245, 244, 239), (21, 23, 28)))
    row(["exams", "exam_entry", "topic_prompt"], [430, 430, 430], ROOT / "docs/exams.png", (1700, 1120))
    # Tablet: landscape (two panes + side rail) next to portrait (centred column)
    land, port = framed("tablet_today_land", 1560, tablet=True), framed("tablet_progress", 600, tablet=True)
    gap = -60  # frames carry their own shadow padding
    canvas = background((land.width + port.width + gap + 40, max(land.height, port.height) + 20))
    x = (canvas.width - land.width - port.width - gap) // 2
    canvas.alpha_composite(land, (x, (canvas.height - land.height) // 2))
    canvas.alpha_composite(port, (x + land.width + gap, (canvas.height - port.height) // 2))
    canvas.convert("RGB").save(ROOT / "docs/tablet.png", optimize=True)
    # Tablet gallery: the four main screens in landscape (2 × 2)
    tiles = [framed(n, 1150, tablet=True) for n in ["tablet_today_land", "tablet_program_land", "tablet_topics_land", "tablet_progress_land"]]
    tw, th = tiles[0].size
    gap = -40
    canvas = background((tw * 2 + gap + 40, th * 2 + gap + 40))
    for i, t in enumerate(tiles):
        canvas.alpha_composite(t, (20 + (i % 2) * (tw + gap), 20 + (i // 2) * (th + gap)))
    canvas.convert("RGB").save(ROOT / "docs/tablet_landscape.png", optimize=True)
    # Tablet in portrait: Today, Program, Progress side by side
    row(["tablet_today", "tablet_program", "tablet_progress"], [560, 560, 560], ROOT / "docs/tablet_portrait.png", (2000, 1220), tablet=True)
    print("frames + showcase written")


if __name__ == "__main__":
    main()
