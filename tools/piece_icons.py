"""Flat item icons (no design yet) for the small pieces. Run: python3 tools/piece_icons.py"""
from PIL import Image
import os

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "unfurl", "textures", "item")
OAK = [(162, 130, 78), (180, 144, 90), (150, 120, 72), (192, 155, 98)]
OUT = (40, 30, 20)
IRON = (200, 200, 210)
RED = (190, 50, 40)


def canvas():
    return Image.new("RGBA", (16, 16), (0, 0, 0, 0))


def box(img, x0, y0, x1, y1, outline=True):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            edge = outline and (x in (x0, x1) or y in (y0, y1))
            img.putpixel((x, y), (OUT if edge else OAK[(x * 3 + y * 5) % 4]) + (255,))


def gate():
    img = canvas()
    for x0 in (1, 13):
        box(img, x0, 3, x0 + 1, 13)
    for y0 in (5, 9):
        box(img, 3, y0, 12, y0 + 1)
    box(img, 7, 5, 8, 10)
    return img


def button():
    img = canvas()
    box(img, 4, 5, 11, 10)
    for x in range(5, 11):
        img.putpixel((x, 6), (210, 176, 112, 255))
    return img


def lever():
    img = canvas()
    box(img, 4, 10, 11, 14)
    for i in range(7):
        img.putpixel((7 + i // 2, 9 - i), (120, 92, 52, 255))
        img.putpixel((8 + i // 2, 9 - i), (150, 120, 72, 255))
    for (x, y) in ((10, 2), (11, 2), (10, 3), (11, 3)):
        img.putpixel((x, y), RED + (255,))
    return img


def plate():
    img = canvas()
    box(img, 1, 10, 14, 12)
    return img


def ladder():
    img = canvas()
    for x0 in (3, 11):
        box(img, x0, 0, x0 + 1, 15)
    for y in (2, 6, 10, 14):
        box(img, 5, y, 10, y, outline=False)
    return img


for name, f in (("gate", gate), ("button", button), ("lever", lever), ("pressure_plate", plate), ("ladder", ladder)):
    f().save(os.path.join(ROOT, f"chiseled_{'fence_gate' if name == 'gate' else name}.png"))
