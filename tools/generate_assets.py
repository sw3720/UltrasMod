#!/usr/bin/env python3
"""Generate original deterministic supporter textures and sound effects."""
from pathlib import Path
import json, math, random, shutil, struct, subprocess, sys, wave
from PIL import Image, ImageDraw, ImageEnhance

OUT = Path(sys.argv[1])
CLOTH_FRAME_COUNT = 16
for folder in ("block", "item", "entity"):
    (OUT / folder).mkdir(parents=True, exist_ok=True)

FONT = {
    "U": ["10001","10001","10001","10001","10001","10001","01110"],
    "L": ["10000","10000","10000","10000","10000","10000","11111"],
    "T": ["11111","00100","00100","00100","00100","00100","00100"],
    "R": ["11110","10001","10001","11110","10100","10010","10001"],
    "A": ["01110","10001","10001","11111","10001","10001","10001"],
    "S": ["01111","10000","10000","01110","00001","00001","11110"],
    "N": ["10001","11001","11001","10101","10011","10011","10001"],
    "O": ["01110","10001","10001","10001","10001","10001","01110"],
    "F": ["11111","10000","10000","11110","10000","10000","10000"],
    "E": ["11111","10000","10000","11110","10000","10000","11111"],
    " ": ["00000"] * 7,
}

def bitmap_text(draw, text, center_x, y, fill, outline, scale=1):
    width = len(text) * 6 * scale - scale
    x0 = int(center_x - width / 2)
    for ci, char in enumerate(text):
        for yy, row in enumerate(FONT.get(char, FONT[" "])):
            for xx, bit in enumerate(row):
                if bit == "1":
                    x = x0 + ci * 6 * scale + xx * scale
                    py = y + yy * scale
                    draw.rectangle((x-1, py-1, x+scale, py+scale), fill=outline)
                    draw.rectangle((x, py, x+scale-1, py+scale-1), fill=fill)



def flutter_cloth_surface(source, kind, frame):
    """Warp the complete artwork as one fabric surface, with an anchored edge."""
    width, height = source.size
    source_pixels = source.load()
    output = Image.new("RGBA", source.size, (0, 0, 0, 0))
    output_pixels = output.load()
    time_phase = 2.0 * math.pi * frame / CLOTH_FRAME_COUNT

    for y in range(height):
        v = y / max(1, height - 1)
        for x in range(width):
            u = x / max(1, width - 1)
            if kind == "flag":
                free_edge = u ** 1.45
                phase = time_phase - u * 2.05 + v * 0.18
                shift_x = free_edge * width * 0.016 * math.cos(phase)
                shift_y = free_edge * height * 0.050 * math.sin(phase)
                fold_axis = u
            else:
                free_edge = v ** 1.45
                phase = time_phase - v * 1.8 + u * 0.45
                shift_x = free_edge * width * 0.010 * math.sin(phase)
                shift_y = free_edge * height * 0.035 * math.cos(phase)
                fold_axis = v

            source_x = max(0, min(width - 1, round(x + shift_x)))
            source_y = max(0, min(height - 1, round(y + shift_y)))
            red, green, blue, alpha = source_pixels[source_x, source_y]
            if alpha:
                fold = math.cos(phase * 1.25 + fold_axis * 4.5)
                brightness = 0.90 + 0.16 * (0.5 + 0.5 * fold)
                red = min(255, int(round(red * brightness)))
                green = min(255, int(round(green * brightness)))
                blue = min(255, int(round(blue * brightness)))
            output_pixels[x, y] = (red, green, blue, alpha)

    return output

def flag_frame(kind, frame):
    # Each frame is shaped like its installed multi-block canvas.
    w, h = (160, 160) if kind == "flag" else (256, 64)
    img = Image.new("RGBA", (w, h), (0, 0, 0, 255))
    px = img.load()
    phase = frame * (2.0 * math.pi / CLOTH_FRAME_COUNT)
    for y in range(h):
        for x in range(w):
            wave = math.sin(x / max(3.0, w / 10) + phase) * (h * .035)
            fold = math.sin(x / max(3.0, w / 9) + phase) * 3.5 + math.cos(x / max(3.0, w / 5) - phase) * 1.4
            grain = ((x * 23 + y * 17 + x * y * 3) % 7) - 3
            if kind == "flag":
                center = h * .52 + wave
                if y < 5 or y >= h - 5:
                    base = (9, 25, 16)
                elif center - 13 <= y <= center + 13:
                    base = (240, 241, 226)
                elif center - 18 <= y < center - 13 or center + 13 < y <= center + 18:
                    base = (10, 28, 17)
                else:
                    base = (19, 119, 62)
            else:
                if y < 5 or y >= h - 5:
                    base = (8, 17, 12)
                elif y < h * .28:
                    base = (21, 116, 61)
                elif y < h * .72:
                    base = (238, 239, 224)
                else:
                    base = (21, 116, 61)
            shade = fold + (h / 2 - y) * .025 + grain
            px[x, y] = tuple(max(0, min(255, int(c + shade))) for c in base) + (255,)

    d = ImageDraw.Draw(img)
    if kind == "flag":
        for y in range(8, h - 8, 7):
            d.point((2, y), fill=(205, 218, 200, 255))
            d.point((w - 3, y), fill=(7, 28, 16, 255))
        cx, cy = w // 2, 59
        shield = [(cx-21,cy-18),(cx+21,cy-18),(cx+19,cy+7),(cx,cy+27),(cx-19,cy+7)]
        d.polygon(shield, fill=(8,29,17,255), outline=(246,246,229,255), width=3)
        d.polygon([(cx-14,cy-12),(cx+14,cy-12),(cx+12,cy+5),(cx,cy+18),(cx-12,cy+5)], fill=(24,145,76,255))
        star = []
        for i in range(10):
            r = 11 if i % 2 == 0 else 5
            a = -math.pi/2 + i*math.pi/5
            star.append((cx+math.cos(a)*r, cy-1+math.sin(a)*r))
        d.polygon(star, fill=(255,255,238,255))
        bitmap_text(d, "ULTRAS", cx, 124, (248,249,235,255), (4,30,16,255), scale=2)
    else:
        cx, cy = 34, h // 2
        shield = [(cx-18,cy-20),(cx+18,cy-20),(cx+16,cy+7),(cx,cy+21),(cx-16,cy+7)]
        d.polygon(shield, fill=(8,29,17,255), outline=(246,246,229,255), width=3)
        d.polygon([(cx-11,cy-14),(cx+11,cy-14),(cx+10,cy+5),(cx,cy+13),(cx-10,cy+5)], fill=(24,145,76,255))
        bitmap_text(d, "NO FEAR", 157, 13, (14,33,20,255), (247,247,232,255), scale=4)

    sheen = Image.new("RGBA", (w, h), (0,0,0,0))
    sd = ImageDraw.Draw(sheen)
    for x in range(w):
        alpha = int(8 + 15 * (.5 + .5 * math.sin(x / max(3.0,w/10) + phase)))
        sd.line((x, 0, x + int(math.sin(x / max(3.0,w/8) + phase)), h), fill=(255,255,255,alpha))
    result = Image.alpha_composite(img, sheen)
    return flutter_cloth_surface(result, kind, frame)


for kind, (frame_width, frame_height) in {"flag": (160, 160), "banner": (256, 64)}.items():
    # Both flag and banner use the same looping animated cloth material.
    frame_count = CLOTH_FRAME_COUNT
    sheet = Image.new("RGBA", (frame_width, frame_height * frame_count))
    for frame in range(frame_count):
        sheet.paste(flag_frame(kind, frame), (0, frame * frame_height))
    texture_path = OUT / "block" / f"{kind}_cloth.png"
    sheet.save(texture_path, optimize=True)
    # A single-frame copy is used by the block-entity renderer, which animates a deforming mesh itself.
    static_path = OUT / "block" / f"{kind}_cloth_static.png"
    static_frame = sheet.crop((0, 0, frame_width, frame_height))
    # The block-entity flag renderer uses a high-resolution static surface.
    # Keep the animated compatibility sheet compact, but render the flag art at 480px.
    if kind == "flag":
        static_frame = static_frame.resize((480, 480), Image.Resampling.NEAREST)
    static_frame.save(static_path, optimize=True)
    metadata_path = texture_path.with_name(texture_path.name + ".mcmeta")
    if frame_count > 1:
        metadata_path.write_text(
            json.dumps({"animation": {
                "width": frame_width, "height": frame_height,
                "frametime": 2, "interpolate": True, "frames": list(range(frame_count))
            }}, indent=2) + "\n", encoding="utf-8"
        )
    else:
        metadata_path.unlink(missing_ok=True)

def icon():
    return Image.new("RGBA",(64,64),(0,0,0,0))
def save(name,img):
    img.save(OUT/"item"/f"{name}.png",optimize=True)

im=icon(); d=ImageDraw.Draw(im)
d.polygon([(6,22),(43,9),(59,15),(59,43),(43,50),(6,38)],fill=(224,234,226),outline=(23,38,29),width=3)
d.polygon([(10,24),(43,14),(54,18),(54,40),(43,45),(10,36)],fill=(25,141,75),outline=(249,248,229),width=2)
d.polygon([(6,22),(18,20),(18,40),(6,38)],fill=(20,30,23),outline=(235,238,221),width=2)
d.polygon([(27,43),(40,43),(36,61),(24,61)],fill=(48,54,48),outline=(13,20,15),width=2)
d.line((21,27,43,20),fill=(255,255,245),width=2); save("megaphone",im)

im=icon(); d=ImageDraw.Draw(im)
d.ellipse((8,8,56,30),fill=(26,32,27),outline=(12,17,13),width=3)
d.polygon([(8,19),(56,19),(53,47),(11,47)],fill=(25,119,62),outline=(12,20,14),width=3)
d.ellipse((8,36,56,57),fill=(225,231,217),outline=(14,23,16),width=3)
d.ellipse((14,40,50,53),fill=(247,247,234),outline=(90,104,89),width=1)
d.line((10,18,54,18),fill=(245,245,228),width=2)
for x in range(14,55,7): d.line((x,22,x-1,39),fill=(205,217,199),width=1)
d.line((52,8,59,55),fill=(36,39,34),width=4); save("supporter_drum",im)

im=icon(); d=ImageDraw.Draw(im)
d.rounded_rectangle((13,15,26,56),radius=5,fill=(22,137,72),outline=(11,29,17),width=2)
d.rounded_rectangle((37,10,51,51),radius=5,fill=(235,238,222),outline=(21,34,25),width=2)
for y in (25,33,41):
    d.line((17,y,23,y-1),fill=(255,255,239),width=2)
    d.line((41,y-3,47,y-4),fill=(24,137,72),width=2)
d.ellipse((14,9,26,21),fill=(38,159,85),outline=(10,28,17),width=2)
d.ellipse((38,4,51,17),fill=(245,246,228),outline=(18,32,23),width=2); save("clapper",im)

im=icon(); d=ImageDraw.Draw(im)
d.polygon([(4,19),(59,15),(60,43),(7,48)],fill=(18,123,63),outline=(8,28,16),width=3)
d.line((8,25,57,21),fill=(245,245,228),width=5)
d.line((8,34,58,30),fill=(245,245,228),width=4)
d.line((8,42,57,38),fill=(8,41,22),width=2)
for x in range(7,15,3):
    d.line((x,46,x-2,59),fill=(235,238,220),width=2)
for x in range(50,59,3):
    d.line((x,42,x+2,56),fill=(235,238,220),width=2)
d.text((26,20),"J",fill=(9,45,23)); save("supporter_scarf",im)

im=icon(); d=ImageDraw.Draw(im)
d.rounded_rectangle((6,7,58,58),radius=15,fill=(122,76,41),outline=(47,29,17),width=3)
d.ellipse((22,38,46,62),fill=(0,0,0,0))
for x,y,c in [(19,19,(24,143,73)),(32,14,(238,238,219)),(46,21,(34,105,173)),(19,34,(198,39,47)),(44,36,(239,186,43))]:
    d.ellipse((x-5,y-5,x+5,y+5),fill=c,outline=(51,37,25),width=1)
save("design_palette",im)

im=icon(); d=ImageDraw.Draw(im)
d.ellipse((8,28,36,59),fill=(158,20,35),outline=(77,11,19),width=2)
d.ellipse((20,12,48,51),fill=(218,37,49),outline=(90,15,24),width=2)
d.ellipse((36,23,61,54),fill=(179,27,43),outline=(81,14,24),width=2)
d.ellipse((23,26,49,55),fill=(235,68,57),outline=(106,18,25),width=1)
d.arc((18,12,55,56),190,315,fill=(255,193,99),width=3)
for x,y in ((6,16),(51,8),(58,20),(4,49)): d.ellipse((x,y,x+4,y+4),fill=(255,183,91))
save("red_supporter_smoke",im)

im=icon(); d=ImageDraw.Draw(im)
d.rounded_rectangle((11,5,16,60),radius=2,fill=(122,132,119),outline=(26,38,29),width=2)
d.ellipse((10,2,17,9),fill=(235,239,221),outline=(27,38,28),width=1)
d.polygon([(16,8),(60,10),(57,43),(16,40)],fill=(22,132,68),outline=(8,29,16),width=2)
d.line((19,13,53,15),fill=(248,249,229),width=2)
d.polygon([(20,23),(55,24),(53,29),(20,28)],fill=(240,242,226))
d.ellipse((31,26,44,38),fill=(9,44,23),outline=(246,247,232),width=1)
d.line((34,35,40,35),fill=(255,255,238),width=2); save("supporter_flag",im)
save("supporter_hand_flag",im.copy())

teams={"green":(22,138,69),"blue":(23,105,170),"red":(198,40,40),"yellow":(244,196,48),
       "black":(32,32,32),"white":(238,238,238),"purple":(123,63,161),"orange":(232,117,25)}
assets_root = OUT.parent
model_item_dir = assets_root / "models" / "item"
item_definition_dir = assets_root / "items"
model_item_dir.mkdir(parents=True, exist_ok=True)
item_definition_dir.mkdir(parents=True, exist_ok=True)

def draw_large_hand_flag(rgb):
    # Tall, large supporter pole flag with portrait cloth proportions.
    im = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    dark = (15, 20, 16, 255)
    pale = (244, 244, 228, 255)
    d.line((8, 2, 8, 62), fill=dark, width=6)
    d.line((8, 3, 8, 61), fill=(135, 104, 68, 255), width=3)
    colour = tuple(rgb) + (255,)
    d.polygon([(11, 5), (57, 7), (55, 58), (11, 55)], fill=colour, outline=dark)
    d.line((13, 9, 54, 11), fill=pale, width=2)
    d.line((12, 51, 53, 54), fill=pale, width=2)
    d.polygon([(15, 15), (23, 16), (43, 45), (35, 45)], fill=pale)
    d.polygon([(50, 15), (43, 16), (24, 45), (32, 45)], fill=(8, 28, 17, 255))
    d.ellipse((29, 25, 44, 40), fill=dark, outline=pale, width=2)
    d.polygon([(36, 27), (39, 32), (44, 33), (40, 37), (41, 42),
               (36, 39), (31, 42), (32, 37), (28, 33), (34, 32)], fill=pale)
    d.line((17, 12, 20, 50), fill=(255, 255, 255, 48), width=2)
    d.line((47, 12, 44, 50), fill=(0, 0, 0, 55), width=2)
    return im

for team, rgb in teams.items():
    flag_name = "supporter_hand_flag" if team == "green" else f"supporter_hand_flag_{team}"
    draw_large_hand_flag(rgb).save(OUT / "item" / f"{flag_name}.png", optimize=True)
    (model_item_dir / f"{flag_name}.json").write_text(json.dumps({
        "parent":"minecraft:item/generated",
        "textures":{"layer0":f"ultrasmod:item/{flag_name}"},
        "display":{
            "thirdperson_righthand":{"rotation":[0,-12,-18],"translation":[0,2,0],"scale":[3.0,3.0,3.0]},
            "thirdperson_lefthand":{"rotation":[0,12,18],"translation":[0,2,0],"scale":[3.0,3.0,3.0]},
            "firstperson_righthand":{"rotation":[0,-90,25],"translation":[1.0,3.0,1.0],"scale":[2.0,2.0,2.0]},
            "firstperson_lefthand":{"rotation":[0,90,-25],"translation":[1.0,3.0,1.0],"scale":[2.0,2.0,2.0]}
        }
    }, indent=2) + "\n", encoding="utf-8")
    (item_definition_dir / f"{flag_name}.json").write_text(json.dumps({
        "model":{"type":"minecraft:model","model":f"ultrasmod:item/{flag_name}"}
    }, indent=2) + "\n", encoding="utf-8")


def draw_medium_flag(rgb):
    im = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    dark = (15, 20, 16, 255)
    pale = (244, 244, 228, 255)
    colour = tuple(rgb) + (255,)
    d.line((9, 3, 9, 62), fill=dark, width=5)
    d.line((9, 4, 9, 61), fill=(145, 110, 72, 255), width=2)
    d.polygon([(13, 9), (56, 11), (54, 51), (13, 49)], fill=colour, outline=dark)
    d.line((16, 13, 53, 15), fill=pale, width=2)
    d.line((15, 45, 51, 47), fill=pale, width=2)
    d.polygon([(18, 17), (25, 18), (43, 42), (36, 42)], fill=pale)
    d.polygon([(50, 17), (43, 18), (25, 42), (32, 42)], fill=(8, 28, 17, 255))
    d.ellipse((29, 24, 43, 38), fill=dark, outline=pale, width=2)
    d.polygon([(36, 25), (39, 30), (44, 31), (40, 35), (41, 40),
               (36, 37), (31, 40), (32, 35), (28, 31), (34, 30)], fill=pale)
    return im


def draw_mini_flag(rgb):
    im = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    dark = (15, 20, 16, 255)
    pale = (244, 244, 228, 255)
    colour = tuple(rgb) + (255,)
    d.line((14, 17, 14, 58), fill=dark, width=4)
    d.line((14, 18, 14, 57), fill=(145, 110, 72, 255), width=2)
    d.polygon([(18, 20), (49, 21), (47, 45), (18, 44)], fill=colour, outline=dark)
    d.line((20, 23, 46, 24), fill=pale, width=2)
    d.line((20, 40, 45, 41), fill=pale, width=1)
    d.polygon([(23, 27), (28, 27), (40, 39), (35, 39)], fill=pale)
    d.polygon([(44, 27), (39, 27), (28, 39), (33, 39)], fill=(8, 28, 17, 255))
    d.ellipse((30, 28, 40, 38), fill=dark, outline=pale, width=1)
    d.polygon([(35, 29), (37, 32), (40, 33), (38, 35), (38, 38),
               (35, 36), (32, 38), (33, 35), (30, 33), (33, 32)], fill=pale)
    return im


def write_fluttering_flag_texture(flag_name, base_image, amplitude):
    """Write an animated item texture with a travelling ripple across the cloth."""
    # Medium flags use a deliberately simple 4-frame loop; mini flags keep 8.
    frame_count = 4 if "medium" in flag_name else 8
    frame_width = base_image.width
    frame_height = base_image.height
    sheet = Image.new("RGBA", (frame_width, frame_height * frame_count), (0, 0, 0, 0))

    # The pole and the cloth's attachment edge stay fixed.
    attachment_x = 12
    for frame in range(frame_count):
        phase = 2.0 * math.pi * frame / frame_count
        canvas = Image.new("RGBA", (frame_width, frame_height), (0, 0, 0, 0))
        canvas.paste(base_image.crop((0, 0, attachment_x, frame_height)), (0, 0))

        # The wave travels from the pole toward the free edge with increasing amplitude.
        for x in range(attachment_x, frame_width):
            u = (x - attachment_x) / max(1, frame_width - attachment_x - 1)
            travelling_phase = phase - u * 2.0 * math.pi * 1.35
            vertical_offset = round(math.sin(travelling_phase) * amplitude * (u ** 1.15))
            shade = 1.0 + 0.20 * math.sin(travelling_phase + 0.85) * u
            column = base_image.crop((x, 0, x + 1, frame_height))
            column = ImageEnhance.Brightness(column).enhance(max(0.72, min(1.24, shade)))
            canvas.paste(column, (x, vertical_offset), column)

        sheet.paste(canvas, (0, frame * frame_height))

    (OUT / "item" / f"{flag_name}.png").write_bytes(b"")
    sheet.save(OUT / "item" / f"{flag_name}.png", optimize=True)
    # Medium flags update less often and do not interpolate, keeping the animation light.
    frame_ticks = 8 if "medium" in flag_name else 4
    metadata = {"animation": {"frametime": frame_ticks}}
    (OUT / "item" / f"{flag_name}.png.mcmeta").write_text(
        json.dumps(metadata, indent=2) + chr(10), encoding="utf-8"
    )


def write_flag_family(prefix, draw_flag, third_scale, first_scale):
    for team, rgb in teams.items():
        flag_name = prefix if team == "green" else f"{prefix}_{team}"
        base_flag = draw_flag(rgb)
        amplitude = 3.0 if "mini" in prefix else 2.2
        write_fluttering_flag_texture(flag_name, base_flag, amplitude)
        display = {
            "thirdperson_righthand": {
                "rotation": [0, -12, -18], "translation": [0, 2, 0],
                "scale": [third_scale, third_scale, third_scale]
            },
            "thirdperson_lefthand": {
                "rotation": [0, 12, 18], "translation": [0, 2, 0],
                "scale": [third_scale, third_scale, third_scale]
            },
            "firstperson_righthand": {
                "rotation": [0, -90, 25], "translation": [1, 3, 1],
                "scale": [first_scale, first_scale, first_scale]
            },
            "firstperson_lefthand": {
                "rotation": [0, 90, -25], "translation": [1, 3, 1],
                "scale": [first_scale, first_scale, first_scale]
            }
        }
        (model_item_dir / f"{flag_name}.json").write_text(json.dumps({
            "parent": "minecraft:item/generated",
            "textures": {"layer0": f"ultrasmod:item/{flag_name}"},
            "display": display
        }, indent=2) + "\n", encoding="utf-8")
        (item_definition_dir / f"{flag_name}.json").write_text(json.dumps({
            "model": {"type": "minecraft:model", "model": f"ultrasmod:item/{flag_name}"}
        }, indent=2) + "\n", encoding="utf-8")


write_flag_family("supporter_medium_flag", draw_medium_flag, 2.15, 1.55)
write_flag_family("supporter_mini_flag", draw_mini_flag, 1.15, 0.90)


for name, colour in teams.items():
    # The held item visibly depicts a clothed armor stand, not a spawn egg.
    im = icon()
    d = ImageDraw.Draw(im)
    wood, dark, pale = (151,111,69), (48,43,35), (240,238,219)
    d.ellipse((25,3,39,17), fill=wood, outline=dark, width=3)
    d.rectangle((29,15,35,25), fill=wood, outline=dark, width=2)
    d.rounded_rectangle((19,23,45,42), radius=5, fill=colour, outline=dark, width=3)
    d.polygon([(21,26),(31,30),(43,25),(43,31),(31,36),(21,33)], fill=pale)
    d.ellipse((28,31,36,39), fill=(15,34,21), outline=pale, width=1)
    d.line((20,27,10,13), fill=wood, width=6)
    d.line((44,27,54,13), fill=wood, width=6)
    d.ellipse((6,8,14,16), fill=wood, outline=dark, width=2)
    d.ellipse((50,8,58,16), fill=wood, outline=dark, width=2)
    d.line((27,41,23,56), fill=dark, width=6)
    d.line((37,41,41,56), fill=dark, width=6)
    d.line((22,57,17,60), fill=wood, width=4)
    d.line((42,57,47,60), fill=wood, width=4)
    save(f"ultras_supporter_stand_{name}", im)

    model_name = f"ultras_supporter_stand_{name}"
    (model_item_dir / f"{model_name}.json").write_text(json.dumps({
        "parent":"minecraft:item/generated",
        "textures":{"layer0":f"ultrasmod:item/{model_name}"}
    }, indent=2) + "\n", encoding="utf-8")
    (item_definition_dir / f"{model_name}.json").write_text(json.dumps({
        "model":{"type":"minecraft:model","model":f"ultrasmod:item/{model_name}"}
    }, indent=2) + "\n", encoding="utf-8")

controller = icon(); d = ImageDraw.Draw(controller)
d.rounded_rectangle((7, 9, 57, 56), radius=7, fill=(73, 79, 73), outline=(18, 25, 19), width=3)
d.line((18, 46, 18, 15), fill=(226, 232, 217), width=4)
d.polygon([(18, 7), (9, 18), (27, 18)], fill=(64, 190, 103), outline=(18, 49, 28))
d.polygon([(40, 16), (55, 24), (40, 32)], fill=(64, 190, 103), outline=(18, 49, 28))
d.polygon([(40, 35), (25, 43), (40, 51)], fill=(238, 239, 222), outline=(31, 39, 31))
save("supporter_flag_controller", controller)

for model_name, scale in (("supporter_hand_flag", 2.35), ("supporter_scarf", 2.15)):
    (model_item_dir / f"{model_name}.json").write_text(json.dumps({
        "parent":"minecraft:item/generated",
        "textures":{"layer0":f"ultrasmod:item/{model_name}"},
        "display":{
            "thirdperson_righthand":{"rotation":[0,0,0],"translation":[0,1,0],"scale":[scale,scale,scale]},
            "thirdperson_lefthand":{"rotation":[0,0,0],"translation":[0,1,0],"scale":[scale,scale,scale]},
            "firstperson_righthand":{"rotation":[0,-90,25],"translation":[1.13,3.2,1.13],"scale":[scale,scale,scale]},
            "firstperson_lefthand":{"rotation":[0,90,-25],"translation":[1.13,3.2,1.13],"scale":[scale,scale,scale]}
        }
    }, indent=2) + "\n", encoding="utf-8")
    (item_definition_dir / f"{model_name}.json").write_text(json.dumps({
        "model":{"type":"minecraft:model","model":f"ultrasmod:item/{model_name}"}
    }, indent=2) + "\n", encoding="utf-8")

controller_name = "supporter_flag_controller"
(model_item_dir / f"{controller_name}.json").write_text(json.dumps({
    "parent": "minecraft:item/generated",
    "textures": {"layer0": f"ultrasmod:item/{controller_name}"}
}, indent=2) + "\n", encoding="utf-8")
(item_definition_dir / f"{controller_name}.json").write_text(json.dumps({
    "model": {"type": "minecraft:model", "model": f"ultrasmod:item/{controller_name}"}
}, indent=2) + "\n", encoding="utf-8")

# Original procedural crowd-supporter sound effects, encoded as mono OGG Vorbis.
sound_dir=OUT.parent/"sounds"
sound_dir.mkdir(parents=True,exist_ok=True)
rate=44100

def render_ogg(name,duration,fn):
    wav_path=sound_dir/f"{name}.wav"
    ogg_path=sound_dir/f"{name}.ogg"
    rng=random.Random(4200+len(name))
    pcm=bytearray()
    for i in range(int(rate*duration)):
        value=max(-0.95,min(0.95,fn(i/rate,rng)))
        pcm.extend(struct.pack("<h",int(value*32767)))
    with wave.open(str(wav_path),"wb") as out:
        out.setnchannels(1); out.setsampwidth(2); out.setframerate(rate); out.writeframes(pcm)
    ffmpeg=shutil.which("ffmpeg")
    if not ffmpeg: raise RuntimeError("ffmpeg must be installed to generate OGG files")
    subprocess.run([ffmpeg,"-y","-loglevel","error","-i",str(wav_path),"-ac","1","-c:a","libvorbis","-q:a","4",str(ogg_path)],check=True)
    wav_path.unlink()

def horn(t,rng):
    for start,end,hz in ((0,.36,392),(.34,.72,523.25),(.70,1.18,659.25)):
        if start<=t<=end:
            env=max(0,min(1,(t-start)/.025,(end-t)/.09))
            f=hz*(1+.006*math.sin(2*math.pi*5*t))
            return .30*env*(math.sin(2*math.pi*f*t)+.42*math.sin(4*math.pi*f*t)+.18*math.sin(6*math.pi*f*t))
    return 0

def drum(t,rng):
    kick=math.sin(2*math.pi*(48+92*math.exp(-18*t))*t)*math.exp(-8*t)
    noise=rng.uniform(-1,1)*math.exp(-27*t) if t<.16 else 0
    return .62*kick+.20*noise

def clap(t,rng):
    total=0
    for start in (.015,.105,.205):
        dt=t-start
        if 0<=dt<.085:
            total+=.26*math.exp(-42*dt)*rng.uniform(-1,1)*math.exp(-68*dt)
            total+=.12*math.sin(2*math.pi*1680*dt)*math.exp(-38*dt)
    return total

render_ogg("megaphone_call",1.22,horn)
render_ogg("drum_hit",.52,drum)
render_ogg("clapper",.34,clap)

sound_defs={
 "megaphone_call":{"subtitle":"subtitles.ultrasmod.megaphone_call","sounds":[{"name":"ultrasmod:megaphone_call","volume":.9}]},
 "drum_hit":{"subtitle":"subtitles.ultrasmod.drum_hit","sounds":[{"name":"ultrasmod:drum_hit","volume":1.0}]},
 "clapper":{"subtitle":"subtitles.ultrasmod.clapper","sounds":[{"name":"ultrasmod:clapper","volume":.95}]}
}
(OUT.parent/"sounds.json").write_text(json.dumps(sound_defs,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
stand_labels = {
    "ko_kr": {
        "green":"울트라스 갑옷 거치대 (초록)", "blue":"울트라스 갑옷 거치대 (파랑)",
        "red":"울트라스 갑옷 거치대 (빨강)", "yellow":"울트라스 갑옷 거치대 (노랑)",
        "black":"울트라스 갑옷 거치대 (검정)", "white":"울트라스 갑옷 거치대 (흰색)",
        "purple":"울트라스 갑옷 거치대 (보라)", "orange":"울트라스 갑옷 거치대 (주황)"
    },
    "en_us": {
        "green":"Ultras Supporter Stand (Green)", "blue":"Ultras Supporter Stand (Blue)",
        "red":"Ultras Supporter Stand (Red)", "yellow":"Ultras Supporter Stand (Yellow)",
        "black":"Ultras Supporter Stand (Black)", "white":"Ultras Supporter Stand (White)",
        "purple":"Ultras Supporter Stand (Purple)", "orange":"Ultras Supporter Stand (Orange)"
    }
}
sound_labels = {
    "ko_kr":{"subtitles.ultrasmod.megaphone_call":"확성기 응원","subtitles.ultrasmod.drum_hit":"응원 북","subtitles.ultrasmod.clapper":"클래퍼 박수"},
    "en_us":{"subtitles.ultrasmod.megaphone_call":"Supporter megaphone","subtitles.ultrasmod.drum_hit":"Supporter drum","subtitles.ultrasmod.clapper":"Clapper"}
}
prop_labels = {
    "ko_kr":{
        "item.ultrasmod.supporter_hand_flag":"대형기 (초록)",
        "item.ultrasmod.supporter_hand_flag_blue":"대형기 (파랑)",
        "item.ultrasmod.supporter_hand_flag_red":"대형기 (빨강)",
        "item.ultrasmod.supporter_hand_flag_yellow":"대형기 (노랑)",
        "item.ultrasmod.supporter_hand_flag_black":"대형기 (검정)",
        "item.ultrasmod.supporter_hand_flag_white":"대형기 (흰색)",
        "item.ultrasmod.supporter_hand_flag_purple":"대형기 (보라)",
        "item.ultrasmod.supporter_hand_flag_orange":"대형기 (주황)",
        "item.ultrasmod.supporter_scarf":"응원 머플러",
        "item.ultrasmod.supporter_flag_controller":"깃발 승강 작동기"
    },
    "en_us":{
        "item.ultrasmod.supporter_hand_flag":"Large Supporter Flag (Green)",
        "item.ultrasmod.supporter_hand_flag_blue":"Large Supporter Flag (Blue)",
        "item.ultrasmod.supporter_hand_flag_red":"Large Supporter Flag (Red)",
        "item.ultrasmod.supporter_hand_flag_yellow":"Large Supporter Flag (Yellow)",
        "item.ultrasmod.supporter_hand_flag_black":"Large Supporter Flag (Black)",
        "item.ultrasmod.supporter_hand_flag_white":"Large Supporter Flag (White)",
        "item.ultrasmod.supporter_hand_flag_purple":"Large Supporter Flag (Purple)",
        "item.ultrasmod.supporter_hand_flag_orange":"Large Supporter Flag (Orange)",
        "item.ultrasmod.supporter_scarf":"Supporter Scarf",
        "item.ultrasmod.supporter_flag_controller":"Flag Lift Controller"
    }
}
flag_colour_labels = {
    "ko_kr": {
        "green": "초록", "blue": "파랑", "red": "빨강", "yellow": "노랑",
        "black": "검정", "white": "흰색", "purple": "보라", "orange": "주황"
    },
    "en_us": {
        "green": "Green", "blue": "Blue", "red": "Red", "yellow": "Yellow",
        "black": "Black", "white": "White", "purple": "Purple", "orange": "Orange"
    }
}
for locale in ("ko_kr", "en_us"):
    for team, colour_label in flag_colour_labels[locale].items():
        suffix = "" if team == "green" else f"_{team}"
        if locale == "ko_kr":
            prop_labels[locale][f"item.ultrasmod.supporter_medium_flag{suffix}"] = f"중형기 ({colour_label})"
            prop_labels[locale][f"item.ultrasmod.supporter_mini_flag{suffix}"] = f"소형기 ({colour_label})"
        else:
            prop_labels[locale][f"item.ultrasmod.supporter_medium_flag{suffix}"] = f"Medium Supporter Flag ({colour_label})"
            prop_labels[locale][f"item.ultrasmod.supporter_mini_flag{suffix}"] = f"Mini Supporter Flag ({colour_label})"

for locale in ("ko_kr", "en_us"):
    for team, colour_label in flag_colour_labels[locale].items():
        if locale == "ko_kr":
            prop_labels[locale][f"block.ultrasmod.supporter_flag_2m_{team}"] = f"2m 설치형 깃발 ({colour_label})"
            prop_labels[locale][f"block.ultrasmod.supporter_flag_large_{team}"] = f"대형기 설치형 ({colour_label})"
        else:
            prop_labels[locale][f"block.ultrasmod.supporter_flag_2m_{team}"] = f"2m Installed Flag ({colour_label})"
            prop_labels[locale][f"block.ultrasmod.supporter_flag_large_{team}"] = f"Large Installed Flag ({colour_label})"

for locale in ("ko_kr", "en_us"):
    path=OUT.parent/"lang"/f"{locale}.json"
    data=json.loads(path.read_text(encoding="utf-8"))
    data.update(sound_labels[locale])
    data.update(prop_labels[locale])
    for team, label in stand_labels[locale].items():
        data[f"item.ultrasmod.ultras_supporter_stand_{team}"] = label
        data.pop(f"item.ultrasmod.ultras_fan_spawn_egg_{team}", None)
    path.write_text(json.dumps(data,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")

print(f"Generated enhanced pixel art, animated cloth, and original OGG audio in {OUT}")



# Each independently placed canvas is assigned one of 64 texture slots.
DESIGN_SLOTS = 64

def write_canvas_models(block_name, texture_name, width, height):
    assets = OUT.parent
    models_dir = assets / "models" / "block"
    states_dir = assets / "blockstates"
    item_dir = assets / "models" / "item"
    textures_dir = OUT / "block"
    models_dir.mkdir(parents=True, exist_ok=True)
    states_dir.mkdir(parents=True, exist_ok=True)
    item_dir.mkdir(parents=True, exist_ok=True)

    base_texture = textures_dir / f"{texture_name}.png"
    base_meta = textures_dir / f"{texture_name}.png.mcmeta"
    variants = {}
    rotations = {"north": 0, "east": 90, "south": 180, "west": 270}
    for design in range(DESIGN_SLOTS):
        numbered_texture = f"{texture_name}_{design:02d}"
        shutil.copyfile(base_texture, textures_dir / f"{numbered_texture}.png")
        static_base = textures_dir / f"{texture_name}_static.png"
        if static_base.exists():
            shutil.copyfile(static_base, textures_dir / f"{numbered_texture}_static.png")
        if base_meta.exists():
            shutil.copyfile(base_meta, textures_dir / f"{numbered_texture}.png.mcmeta")
        for part in range(width * height):
            column = part % width
            row = part // width
            u0 = 16.0 * column / width
            u1 = 16.0 * (column + 1) / width
            v0 = 16.0 * row / height
            v1 = 16.0 * (row + 1) / height
            model = {
                "ambientocclusion": False,
                "textures": {
                    "cloth": f"ultrasmod:block/{numbered_texture}",
                    "pole": "minecraft:block/stripped_spruce_log",
                    "mount": "minecraft:block/iron_block",
                    "particle": f"ultrasmod:block/{numbered_texture}"
                },
                "elements": [{
                    "from": [0, 0, 15.0],
                    "to": [16, 16, 16.0],
                    "faces": {
                        "north": {"uv": [u0, v0, u1, v1], "texture": "#cloth"},
                        "south": {"uv": [u1, v0, u0, v1], "texture": "#cloth"}
                    }
                }]
            }

            # The complete pole and cloth are drawn by one block-entity renderer.
            # Keep the 3×5 placement grid invisible; no fence-mounted pole remains behind.
            if block_name == "supporter_flag":
                model["elements"] = []
            model_name = f"{block_name}_d{design:02d}_part_{part}"
            model_path = models_dir / f"{model_name}.json"
            model_path.write_text(json.dumps(model, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
            # Keep the old default model names so existing build checks and old references remain valid.
            if design == 0:
                shutil.copyfile(model_path, models_dir / f"{block_name}_part_{part}.json")
            for facing, rotation in rotations.items():
                variants[f"facing={facing},part={part},design={design}"] = {
                    "model": f"ultrasmod:block/{model_name}",
                    "y": rotation
                }

    (states_dir / f"{block_name}.json").write_text(
        json.dumps({"variants": variants}, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    default_model = f"ultrasmod:block/{block_name}_d00_part_0"
    (models_dir / f"{block_name}.json").write_text(
        json.dumps({"parent": default_model}, indent=2) + "\n", encoding="utf-8"
    )
    if block_name == "supporter_flag":
        icon_path = OUT / "item" / "supporter_flag.png"
        with Image.open(textures_dir / f"{texture_name}_static.png") as icon_image:
            icon_image.resize((64, 64), Image.Resampling.LANCZOS).save(icon_path)
        item_model = {
            "parent": "minecraft:item/generated",
            "textures": {"layer0": "ultrasmod:item/supporter_flag"}
        }
    else:
        item_model = {"parent": default_model}
    (item_dir / f"{block_name}.json").write_text(
        json.dumps(item_model, indent=2) + "\n", encoding="utf-8"
    )

write_canvas_models("supporter_flag", "flag_cloth", 3, 3)
write_canvas_models("supporter_banner", "banner_cloth", 12, 3)


def write_2m_preset_flags():
    """Create eight fixed-color, lightweight 2m installed flag assets."""
    assets = OUT.parent
    block_models = assets / "models" / "block"
    item_models = assets / "models" / "item"
    block_states = assets / "blockstates"
    item_definitions = assets / "items"
    for folder in (block_models, item_models, block_states, item_definitions):
        folder.mkdir(parents=True, exist_ok=True)

    rotations = {"north": 0, "east": 90, "south": 180, "west": 270}
    pale = (246, 246, 232, 255)
    dark = (17, 28, 20, 255)
    for team, rgb in teams.items():
        name = f"supporter_flag_2m_{team}"
        base = tuple(rgb) + (255,)

        # A distinct small installed pennant: solid team colour with a forked tail.
        # It deliberately has no large-flag crest, slogan, or scaled-down artwork.
        cloth = Image.new("RGBA", (144, 96), (0, 0, 0, 0))
        draw = ImageDraw.Draw(cloth)
        draw.polygon([(2, 2), (141, 2), (113, 48), (141, 93), (2, 93)],
                     fill=base)
        edge = tuple(max(0, int(c * 0.62)) for c in rgb) + (255,)
        draw.line([(2, 2), (141, 2), (113, 48), (141, 93), (2, 93), (2, 2)],
                  fill=edge, width=4)
        # A narrow reinforced hoist edge and restrained fabric seams.
        draw.rectangle((4, 5, 10, 90), fill=edge)
        draw.line((14, 8, 14, 88), fill=(255, 255, 255, 42), width=2)
        draw.line((20, 7, 20, 89), fill=(0, 0, 0, 24), width=1)
        cloth.save(OUT / "block" / f"{name}.png", optimize=True)

        # Clear inventory icon showing the preset color and a short planted pole.
        icon_image = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
        icon_draw = ImageDraw.Draw(icon_image)
        icon_draw.line((8, 4, 8, 62), fill=dark, width=5)
        icon_draw.line((8, 5, 8, 61), fill=(151, 112, 74, 255), width=2)
        icon_draw.polygon([(11, 10), (60, 12), (48, 31), (60, 51), (11, 49)],
                          fill=base, outline=dark)
        icon_draw.rectangle((11, 12, 16, 47), fill=edge)
        icon_image.save(OUT / "item" / f"{name}.png", optimize=True)

        # The block is an invisible renderer anchor; the complete pole and cloth are drawn in BER.
        model = {
            "ambientocclusion": False,
            "textures": {"particle": f"ultrasmod:block/{name}"},
            "elements": []
        }
        (block_models / f"{name}.json").write_text(
            json.dumps(model, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
        )
        variants = {}
        for facing, rotation in rotations.items():
            variants[f"facing={facing},part=0,design=0"] = {
                "model": f"ultrasmod:block/{name}",
                "y": rotation
            }
        (block_states / f"{name}.json").write_text(
            json.dumps({"variants": variants}, ensure_ascii=False, indent=2) + "\n",
            encoding="utf-8"
        )
        (item_models / f"{name}.json").write_text(
            json.dumps({
                "parent": "minecraft:item/generated",
                "textures": {"layer0": f"ultrasmod:item/{name}"}
            }, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
        )
        (item_definitions / f"{name}.json").write_text(
            json.dumps({
                "model": {"type": "minecraft:model", "model": f"ultrasmod:item/{name}"}
            }, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
        )


write_2m_preset_flags()


def write_large_preset_flags():
    """Generate eight full-size, solid-color installed flags separate from the editable Ultras flag."""
    assets = OUT.parent
    block_models = assets / "models" / "block"
    item_models = assets / "models" / "item"
    block_states = assets / "blockstates"
    item_definitions = assets / "items"
    for folder in (block_models, item_models, block_states, item_definitions):
        folder.mkdir(parents=True, exist_ok=True)

    rotations = {"north": 0, "east": 90, "south": 180, "west": 270}
    for team, rgb in teams.items():
        name = f"supporter_flag_large_{team}"
        base = tuple(rgb) + (255,)
        edge = tuple(max(0, int(c * 0.55)) for c in rgb) + (255,)
        # Full 4m square fabric: solid team color, with no Ultras crest or lettering.
        cloth = Image.new("RGBA", (160, 160), base)
        draw = ImageDraw.Draw(cloth)
        draw.rectangle((2, 2, 157, 157), outline=edge, width=5)
        draw.rectangle((7, 7, 16, 152), fill=edge)
        draw.line((21, 9, 21, 150), fill=(255, 255, 255, 48), width=2)
        draw.line((10, 22, 150, 22), fill=(255, 255, 255, 28), width=1)
        draw.line((10, 138, 150, 138), fill=(0, 0, 0, 24), width=1)
        for y in range(18, 151, 18):
            draw.ellipse((10, y - 1, 13, y + 2), fill=(235, 235, 220, 170))
        static_cloth = cloth.resize((480, 480), Image.Resampling.NEAREST)
        static_cloth.save(OUT / "block" / f"{name}_static.png", optimize=True)

        sheet = Image.new("RGBA", (160, 160 * CLOTH_FRAME_COUNT), (0, 0, 0, 0))
        for frame in range(CLOTH_FRAME_COUNT):
            sheet.paste(flutter_cloth_surface(cloth, "flag", frame), (0, frame * 160))
        sheet.save(OUT / "block" / f"{name}.png", optimize=True)
        (OUT / "block" / f"{name}.png.mcmeta").write_text(
            json.dumps({"animation": {
                "width": 160, "height": 160, "frametime": 2,
                "interpolate": True, "frames": list(range(CLOTH_FRAME_COUNT))
            }}, indent=2) + "\n", encoding="utf-8"
        )

        icon_image = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
        icon_draw = ImageDraw.Draw(icon_image)
        icon_draw.line((8, 2, 8, 62), fill=(27, 30, 27, 255), width=5)
        icon_draw.line((8, 3, 8, 61), fill=(151, 112, 74, 255), width=2)
        icon_draw.polygon([(11, 5), (60, 8), (60, 48), (11, 46)],
                          fill=base, outline=(25, 31, 26, 255))
        icon_draw.rectangle((11, 8, 15, 44), fill=edge)
        icon_draw.line((17, 10, 56, 12), fill=(255, 255, 255, 70), width=1)
        icon_image.save(OUT / "item" / f"{name}.png", optimize=True)

        model = {
            "ambientocclusion": False,
            "textures": {"particle": f"ultrasmod:block/{name}"},
            "elements": []
        }
        (block_models / f"{name}.json").write_text(
            json.dumps(model, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
        )
        variants = {}
        for facing, rotation in rotations.items():
            variants[f"facing={facing},part=0,design=0"] = {
                "model": f"ultrasmod:block/{name}",
                "y": rotation
            }
        (block_states / f"{name}.json").write_text(
            json.dumps({"variants": variants}, ensure_ascii=False, indent=2) + "\n",
            encoding="utf-8"
        )
        (item_models / f"{name}.json").write_text(
            json.dumps({
                "parent": "minecraft:item/generated",
                "textures": {"layer0": f"ultrasmod:item/{name}"}
            }, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
        )
        (item_definitions / f"{name}.json").write_text(
            json.dumps({
                "model": {"type": "minecraft:model", "model": f"ultrasmod:item/{name}"}
            }, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
        )


write_large_preset_flags()

# Clean up old spawn-egg item models and obsolete zombie texture.

# Clean up old spawn-egg item models and obsolete zombie texture.
for team in teams:
    legacy = f"ultras_fan_spawn_egg_{team}"
    for folder in (assets_root / "items", assets_root / "models" / "item"):
        old_path = folder / f"{legacy}.json"
        if old_path.exists():
            old_path.unlink()
    old_texture = OUT / "item" / f"{legacy}.png"
    if old_texture.exists():
        old_texture.unlink()
legacy_skin = OUT / "entity" / "ultras_fan.png"
if legacy_skin.exists():
    legacy_skin.unlink()
