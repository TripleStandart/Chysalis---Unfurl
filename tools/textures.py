"""Generates Unfurl's 16x16 textures (Joinery Bench faces, item icons). Run: python3 tools/textures.py"""
from PIL import Image
import os, random

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "unfurl", "textures")
random.seed(7)

def save(img, path):
    full = os.path.join(ROOT, path)
    os.makedirs(os.path.dirname(full), exist_ok=True)
    img.save(full)

OAK = [(162, 130, 78), (180, 144, 90), (150, 120, 72), (192, 155, 98)]
DARK = (96, 72, 40)
EDGE = (120, 92, 52)

def planks(horizontal=True):
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            c = OAK[(x * 7 + y * 3 + random.randint(0, 2)) % 4] if horizontal else OAK[(y * 7 + x * 3 + random.randint(0, 2)) % 4]
            img.putpixel((x, y), c + (255,))
    for i in range(16):
        for line in (3, 7, 11, 15):
            img.putpixel((i, line) if horizontal else (line, i), EDGE + (255,))
    return img

# bench top: planks with a pencilled frame square and a small set square
top = planks(True)
for i in range(2, 14):
    for (x, y) in ((i, 2), (i, 13), (2, i), (13, i)):
        top.putpixel((x, y), (70, 60, 50, 255))
for i in range(4, 9):
    top.putpixel((4, i), (200, 200, 210, 255))
    top.putpixel((i, 11), (200, 200, 210, 255))
save(top, "block/joinery_bench_top.png")

# side: planks with a dark rim and a vise screw
side = planks(True)
for i in range(16):
    for (x, y) in ((i, 0), (i, 15), (0, i), (15, i)):
        side.putpixel((x, y), DARK + (255,))
for (x, y) in ((7, 5), (8, 5), (7, 6), (8, 6)):
    side.putpixel((x, y), (60, 60, 66, 255))
for x in range(3, 13):
    side.putpixel((x, 9), (90, 90, 96, 255))
save(side, "block/joinery_bench_side.png")

# front: rim, a chisel and a mallet crossed
front = side.copy()
for x in range(3, 13):
    for y in range(4, 12):
        front.putpixel((x, y), OAK[(x + y) % 4] + (255,))
for i in range(5):
    front.putpixel((4 + i, 10 - i), (210, 210, 220, 255))  # chisel blade
for i in range(3):
    front.putpixel((9 + i, 5 - i if 5 - i >= 3 else 3), (120, 80, 40, 255))  # chisel handle
for x in range(8, 12):
    for y in range(8, 10):
        front.putpixel((x, y), (110, 70, 35, 255))  # mallet head
for i in range(3):
    front.putpixel((7 - i, 10 + i if 10 + i < 12 else 11), (140, 100, 55, 255))
save(front, "block/joinery_bench_front.png")
save(planks(True), "block/joinery_bench_bottom.png")

CHISEL = (205, 205, 215, 255)

def outline(img, col=(40, 30, 20, 255)):
    px = img.load()
    out = img.copy()
    for y in range(16):
        for x in range(16):
            if px[x, y][3] == 0:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < 16 and 0 <= ny < 16 and px[nx, ny][3] > 0 and px[nx, ny] != col:
                        out.putpixel((x, y), col)
                        break
    return out

# door icon: two-block-high door, chiselled notches (bit steps) on the right edge, a window
door = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
for y in range(1, 15):
    for x in range(4, 12):
        door.putpixel((x, y), OAK[(x + y * 2) % 4] + (255,))
for y in range(3, 7):
    for x in range(6, 10):
        door.putpixel((x, y), (170, 210, 230, 255))
for (x, y) in ((11, 4), (11, 5), (10, 5), (11, 10), (11, 11), (10, 11)):
    door.putpixel((x, y), (0, 0, 0, 0))
door.putpixel((9, 9), (60, 60, 66, 255))
door = outline(door)
save(door, "item/chiseled_door.png")

# trapdoor icon: square with a cross and stepped corner
trap = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
for y in range(3, 13):
    for x in range(2, 14):
        trap.putpixel((x, y), (120, 88, 56, 255) if (x in (7, 8) or y in (7, 8)) else OAK[(x + y) % 4] + (255,))
for (x, y) in ((13, 3), (12, 3), (13, 4)):
    trap.putpixel((x, y), (0, 0, 0, 0))
trap = outline(trap)
save(trap, "item/chiseled_trapdoor.png")

# bed icon (side view): frame, red blanket, pillow, headboard
bed = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
for x in range(1, 15):
    for y in range(9, 11):
        bed.putpixel((x, y), OAK[x % 4] + (255,))
for x in range(3, 15):
    for y in range(7, 9):
        bed.putpixel((x, y), (180, 40, 40, 255))
for x in range(3, 6):
    bed.putpixel((x, 6), (235, 235, 235, 255))
for y in range(3, 13):
    bed.putpixel((1, y), OAK[y % 4] + (255,))
    bed.putpixel((2, y), OAK[(y + 1) % 4] + (255,))
for (x, y) in ((3, 11), (3, 12), (13, 11), (13, 12)):
    bed.putpixel((x, y), DARK + (255,))
bed.putpixel((14, 7), (0, 0, 0, 0))
bed = outline(bed)
save(bed, "item/chiseled_bed.png")
print("ok")
