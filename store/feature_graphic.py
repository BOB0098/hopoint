#!/usr/bin/env python3
"""Draws the store assets from the same geometry as ic_launcher_foreground.xml."""
from PIL import Image, ImageDraw, ImageFont

SS = 2  # supersample, then shrink: vector-sharp edges
W, H = 1024, 500
GREEN = (61, 220, 151)
WHITE = (255, 255, 255)

FONT_DIR = "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc"
FONT_REG = "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"


def vertical_gradient(size, top, bottom):
    w, h = size
    img = Image.new("RGB", (1, h))
    px = img.load()
    for y in range(h):
        t = y / (h - 1)
        px[0, y] = tuple(round(top[i] + (bottom[i] - top[i]) * t) for i in range(3))
    return img.resize((w, h), Image.BILINEAR)


def draw_mark(img, cx, cy, size, color=GREEN, ink=WHITE, plate=(19, 42, 35)):
    """The launcher mark: rising line through three nodes (hollow, small, solid white)."""
    d = ImageDraw.Draw(img)
    s = size / 108.0
    ox, oy = cx - size / 2, cy - size / 2

    def X(v):
        return ox + v * s

    def Y(v):
        return oy + v * s

    # The line, drawn under the nodes.
    d.line([(X(38.6), Y(69.4)), (X(69.4), Y(38.6))], fill=color, width=max(1, round(4.5 * s)))

    def rounded(x, y, w, h, r, fill=None, outline=None, stroke=0):
        d.rounded_rectangle(
            [X(x), Y(y), X(x + w), Y(y + h)],
            radius=r * s,
            fill=fill,
            outline=outline,
            width=max(1, round(stroke * s)) if stroke else 0,
        )

    # Filled with the plate colour first: the line runs under it and would
    # otherwise show through the hollow node.
    rounded(31.1, 61.9, 15, 15, 4.2, fill=plate, outline=color, stroke=3.8)  # candidate
    rounded(49.0, 49.0, 10, 10, 3.0, fill=color)                 # in transit
    rounded(61.9, 31.1, 15, 15, 4.2, fill=ink)                   # arrived


def feature_graphic(path):
    w, h = W * SS, H * SS
    bg = vertical_gradient((w, h), (8, 20, 17), (15, 38, 30))
    img = bg.copy()
    d = ImageDraw.Draw(img, "RGBA")

    # Faint diagonal hairlines: the mark's slope, carried across the canvas.
    for i in range(-h, w, 46 * SS):
        d.line([(i, h), (i + h, 0)], fill=(61, 220, 151, 9), width=1 * SS)

    # A soft glow behind the icon.
    glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    for r in range(300, 40, -12):
        a = int(10 * (1 - r / 300))
        gd.ellipse([240 * SS - r * SS, h // 2 - r * SS, 240 * SS + r * SS, h // 2 + r * SS], fill=(61, 220, 151, a))
    img = Image.alpha_composite(img.convert("RGBA"), glow).convert("RGB")
    d = ImageDraw.Draw(img, "RGBA")

    # Icon plate.
    plate = 236 * SS
    px0, py0 = 122 * SS, h // 2 - plate // 2
    d.rounded_rectangle([px0, py0, px0 + plate, py0 + plate], radius=58 * SS, fill=(19, 42, 35, 255))
    d.rounded_rectangle([px0, py0, px0 + plate, py0 + plate], radius=58 * SS, outline=(61, 220, 151, 70), width=2 * SS)
    # The geometry inside the 108 canvas only spans 31..77, so the size passed
    # here is the canvas, not the visible mark: 1.25x leaves the mark at ~53% of the plate.
    draw_mark(img, px0 + plate // 2, py0 + plate // 2, int(plate * 1.25))

    title_font = ImageFont.truetype(FONT_DIR, 88 * SS, index=2)
    latin_font = ImageFont.truetype(FONT_DIR, 54 * SS, index=2)
    sub_font = ImageFont.truetype(FONT_REG, 26 * SS, index=2)

    tx = 412 * SS
    d.text((tx, 150 * SS), "落点", font=title_font, fill=WHITE)
    d.text((tx + 4 * SS, 252 * SS), "Hopoint", font=latin_font, fill=GREEN)
    d.text((tx + 6 * SS, 330 * SS), "轻量、直接的网络出口", font=sub_font, fill=(186, 205, 197))
    d.text((tx + 6 * SS, 368 * SS), "Xray 内核  ·  节点自备  ·  数据不离开手机", font=sub_font, fill=(140, 165, 155))

    # Bottom rule.
    d.rectangle([0, h - 3 * SS, w, h], fill=(61, 220, 151, 255))

    img.resize((W, H), Image.LANCZOS).save(path, "PNG", optimize=True)
    print("wrote", path)


if __name__ == "__main__":
    feature_graphic("/workspace/nodepick-stage5/feature-graphic-1024x500.png")
