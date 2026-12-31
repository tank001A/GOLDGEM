"""Generates every Gold Gem texture, model and screen shader, then zips the resource pack."""
import json, math, os, zipfile
import numpy as np
import molten
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.join(os.path.dirname(__file__), '..')
A = os.path.join(ROOT, 'build-pack/assets/goldgem')  # Gradle reads these from the zip
TINT = {'gold': (255, 188, 20), 'white': (255, 244, 188), 'dark': (226, 116, 0), 'silver': (255, 224, 112), 'black': (150, 64, 0)}
rng = np.random.default_rng(7)

def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f: json.dump(data, f)

def save(name, img, animate=False):
    os.makedirs(f'{A}/textures/item', exist_ok=True)
    img.save(f'{A}/textures/item/{name}.png', optimize=True)
    if animate: write(f'{A}/textures/item/{name}.png.mcmeta', {'animation': {'frametime': 2, 'interpolate': True}})
    tex = f'goldgem:item/{name}'
    face = {'uv': [0, 0, 16, 16], 'texture': '#t'}
    write(f'{A}/models/item/{name}.json', {'textures': {'t': tex, 'particle': tex}, 'elements': [
        {'from': [0, 0, 8], 'to': [16, 16, 8], 'shade': False, 'light_emission': 15, 'faces': {'north': face, 'south': face}}]})
    write(f'{A}/items/{name}.json', {'model': {'type': 'minecraft:model', 'model': f'goldgem:item/{name}'}})

def rgba(intensity, tint, white_at=0.75, alpha=1.0):
    """Light ramp: transparent, then the tint, then white hot."""
    i = np.clip(intensity, 0, 1)
    hot = np.clip((i - white_at) / (1 - white_at), 0, 1)[..., None]
    rgb = np.array(tint, float) * (1 - hot) + np.array((255, 255, 245), float) * hot
    a = np.clip(i ** 0.85 * 255 * alpha, 0, 255)[..., None]
    return Image.fromarray(np.concatenate([rgb, a], -1).astype(np.uint8), 'RGBA')

def flow(u, t, seed):
    r = np.random.default_rng(seed)
    out = 0
    for k in (1, 2, 3, 5):
        out = out + np.sin(2 * math.pi * (k * u - t * (1 + k % 2)) + r.uniform(0, 6.3)) / k
    return out / 2.0

def solid(alpha, colour):
    a = (np.clip(alpha, 0, 1) * 255)[..., None]
    rgb = np.ones(alpha.shape + (3,)) * np.array(colour, float)
    return Image.fromarray(np.concatenate([rgb, a], -1).astype(np.uint8), 'RGBA')

def paint(w, h, layers):
    """Each layer is (draw function, fill, rim colour, glow colour)."""
    out = Image.new('RGBA', (w, h))
    for draw_fn, fill, rim, glow in layers:
        mask = Image.new('L', (w * 2, h * 2), 0)
        draw_fn(ImageDraw.Draw(mask), 2)
        mask = mask.resize((w, h), Image.LANCZOS)
        m = np.array(mask, float) / 255
        if glow:
            soft = np.array(mask.filter(ImageFilter.GaussianBlur(7)), float) / 255
            out = Image.alpha_composite(out, solid(soft * 1.3, glow))
        if rim:
            out = Image.alpha_composite(out, solid(np.array(mask.filter(ImageFilter.MaxFilter(5)), float) / 255, rim))
        out = Image.alpha_composite(out, solid(m, fill))
    return out

def poly(points, **style):
    return lambda d, s: d.polygon([(x * s, y * s) for x, y in points], **({'fill': 255} | style))

def segments(lines, width):
    return lambda d, s: [d.line([(x * s, y * s) for x, y in pts], fill=255, width=int(width * s), joint='curve') for pts in lines]

def rings(cx, cy, radii, width):
    return lambda d, s: [d.ellipse([(cx - r) * s, (cy - r) * s, (cx + r) * s, (cy + r) * s], outline=255, width=int(width * s)) for r in radii]

def polar(c, r, a):
    return (c + math.cos(a) * r, c + math.sin(a) * r)

def motifs():
    G, D, S, W, K = TINT['gold'], TINT['dark'], TINT['silver'], TINT['white'], TINT['black']
    GREY = (214, 130, 10)

    # eclipse: a black sun inside a turning corona
    n, frames = 256, 12
    y, x = (np.mgrid[0:n, 0:n] - (n - 1) / 2) / (n / 2)
    r, a = np.hypot(x, y), np.arctan2(y, x)
    strip = Image.new('RGBA', (n, n * frames))
    for f in range(frames):
        t = f / frames * 2 * math.pi
        rays = (np.clip(np.sin(13 * a + t + 2 * np.sin(4 * a)), 0, 1) ** 3 * 0.8 + np.clip(np.sin(29 * a - t), 0, 1) ** 8) * np.exp(-(r - 0.46) * 4.5)
        corona = (np.exp(-((r - 0.47) / 0.035) ** 2) + rays * (r > 0.46)) * np.clip((0.98 - r) * 6, 0, 1)
        im = rgba(corona, G, 0.7)
        im = Image.alpha_composite(im, solid((0.455 - r) * 90, K))
        diamond = np.exp(-((r - 0.455) / 0.012) ** 2) * np.clip(np.cos(a - t), 0, 1) ** 6
        strip.paste(Image.alpha_composite(im, rgba(diamond, W, 0.3)), (0, n * f))
    save('eclipse', strip, True)

    c = 256
    flower = [rings(*polar(c, 62, i * math.pi / 3), [62], 2) for i in range(6)]
    nodes = [polar(c, rr, i * math.pi / 3) for rr in (90, 180) for i in range(6)]
    save('mandala', paint(512, 512, [
        (rings(c, c, [246, 196], 9), K, G, None), (rings(c, c, [232, 214], 2), D, None, None)]
        + [(fn, G, None, D) for fn in flower]
        + [(segments([[p, q] for i, p in enumerate(nodes) for q in nodes[i + 1:]], 1), S, None, None),
           (segments([[polar(c, 198, i * math.pi / 36), polar(c, 244, i * math.pi / 36 + 0.07)] for i in range(72)], 3), G, None, None),
           (rings(c, c, [62, 18], 5), W, None, G)]))

    c = 128
    teeth = []
    for i in range(20):
        a = i * math.pi / 10
        teeth += [polar(c, 100, a), polar(c, 122, a + 0.06), polar(c, 122, a + 0.2), polar(c, 100, a + 0.26)]
    save('gear', paint(256, 256, [
        (poly(teeth, fill=0, outline=255, width=14), S, K, None), (rings(c, c, [78], 6), GREY, K, None),
        (segments([[polar(c, 26, i * math.pi / 3), polar(c, 92, i * math.pi / 3 + 0.35)] for i in range(6)], 7), S, K, None),
        (rings(c, c, [28, 10], 5), G, K, D)]))

    seam = [[(64, 40), (64, 140), (40, 164), (88, 216), (64, 240), (64, 344)], [(36, 80), (64, 108), (92, 80)], [(36, 304), (64, 276), (92, 304)]]
    save('monolith', paint(128, 384, [
        (poly([(64, 6), (116, 60), (104, 366), (24, 366), (12, 60)]), K, S, None),
        (segments(seam, 4), G, None, D), (rings(64, 190, [13], 4), W, None, G)]))

    r = np.random.default_rng(11)
    cracks, veins = [], []
    for i in range(11):
        a = i * 2 * math.pi / 11 + r.uniform(-0.2, 0.2)
        pts = [(256, 256)]
        for k in range(1, 9):
            a += r.uniform(-0.28, 0.28)
            px, py = pts[-1]
            pts.append((px + math.cos(a) * 29, py + math.sin(a) * 29))
            if k % 3 == 0:
                b = a + r.choice((-0.9, 0.9))
                veins.append([pts[-1], (pts[-1][0] + math.cos(b) * 40, pts[-1][1] + math.sin(b) * 40)])
        cracks.append(pts)
    save('crack', paint(512, 512, [(segments(cracks, 11), K, G, D), (segments(veins, 5), K, G, None)]))

    vine = [polar(c, 92 + 12 * math.sin(i / 120 * 2 * math.pi * 7), i / 120 * 2 * math.pi) for i in range(121)]
    twin = [polar(c, 92 - 12 * math.sin(i / 120 * 2 * math.pi * 7), i / 120 * 2 * math.pi) for i in range(121)]
    spikes = []
    for i in range(28):
        a = i * math.pi / 14
        out = 1 if i % 2 else -1
        spikes.append(poly([polar(c, 92, a - 0.07), polar(c, 92 + out * 33, a + 0.12), polar(c, 92, a + 0.07)]))
    save('thorns', paint(256, 256, [(segments([vine, twin], 7), K, G, None)] + [(fn, K, D, None) for fn in spikes]))

    quill = [(32, 4), (48, 70), (56, 140), (44, 214), (32, 252), (20, 214), (8, 140), (16, 70)]
    barbs = [[(32, yy), (32 + side * 22, yy - 26)] for yy in range(60, 232, 17) for side in (-1, 1)]
    for name, fill, rim, line in (('feather_black', K, G, D), ('feather_gold', D, G, W), ('feather_silver', S, W, GREY)):
        save(name, paint(64, 256, [(poly(quill), fill, rim, None), (segments(barbs, 1.5), line, None, None), (segments([[(32, 14), (32, 250)]], 3), rim, None, None)]))

    outline = [(64, 378), (38, 318), (30, 116), (64, 138), (98, 116), (90, 318)]
    save('blade_dark', paint(128, 384, [
        (poly(outline), K, G, D), (segments([[(64, 150), (64, 352)]], 5), G, None, G),
        (poly([(6, 82), (50, 96), (64, 76), (78, 96), (122, 82), (84, 122), (64, 112), (44, 122)]), S, K, None),
        (segments([[(64, 80), (64, 30)]], 11), K, S, None), (rings(64, 20, [13], 5), G, K, D)]))

    curve = [polar(128, 100, math.pi * (1.06 + 0.88 * i / 40)) for i in range(41)]
    curve = [(x, y + 22) for x, y in curve]
    inner = [(x, y + 34 * math.sin(math.pi * i / 40)) for i, (x, y) in enumerate(curve)]
    save('crescent_dark', paint(256, 256, [(poly(curve + inner[::-1]), K, G, G), (segments([[(x, y - 16) for x, y in curve[6:-6]]], 3), S, None, None)]))

    save('card_dark', paint(128, 192, [
        (lambda d, s: d.rounded_rectangle([12 * s, 12 * s, 116 * s, 180 * s], radius=10 * s, fill=255), K, S, None),
        (lambda d, s: d.rounded_rectangle([22 * s, 22 * s, 106 * s, 170 * s], radius=6 * s, outline=255, width=3 * s), G, None, None),
        (poly([(64 + math.cos(i * math.pi / 8) * (34 if i % 2 == 0 else 11), 96 + math.sin(i * math.pi / 8) * (34 if i % 2 == 0 else 11)) for i in range(16)]), S, None, W),
        (rings(64, 96, [42], 3), D, None, None), (lambda d, s: d.ellipse([54 * s, 86 * s, 74 * s, 106 * s], fill=255), K, G, None)]))
    for name, fill, rim in (('shard_black', K, G), ('shard_silver', S, W), ('shard_dark', D, G)):
        save(name, paint(128, 128, [(poly([(64, 6), (92, 48), (78, 112), (52, 122), (34, 60)]), fill, rim, None),
                                    (segments([[(64, 6), (78, 112)], [(34, 60), (92, 48)]], 3), rim, None, None)]))

def fill(mask, t=0.0, lip=True):
    """Pour molten gold into a shape and give it a white-hot rim."""
    h, w = mask.shape
    n = max(h, w)
    rgb = molten.frame(n, t)[:h, :w]
    if lip:
        eroded = np.array(Image.fromarray((mask * 255).astype(np.uint8)).filter(ImageFilter.MinFilter(5)), float) / 255
        edge = np.clip(mask - eroded, 0, 1)[..., None]
        rgb = rgb * (1 - edge) + np.array((255, 250, 214), float) * edge
    return molten.image(rgb, mask)

def strip_of(name, frames, draw, quantize=True):
    first = draw(0.0)
    sheet = Image.new('RGBA', (first.width, first.height * frames))
    for i in range(frames): sheet.paste(draw(i / frames), (0, first.height * i))
    save(name, sheet.quantize(256, method=Image.FASTOCTREE).convert('RGBA') if quantize else sheet, True)

def soft(mask_fn, w, h):
    mask = Image.new('L', (w * 2, h * 2), 0)
    mask_fn(ImageDraw.Draw(mask), 2)
    return np.array(mask.resize((w, h), Image.LANCZOS), float) / 255

def gild():
    strip_of('molten', 20, lambda t: molten.image(molten.frame(256, t), np.ones((256, 256))))

    y, x = (np.mgrid[0:256, 0:256] - 127.5) / 128
    r, a = np.hypot(x, y), np.arctan2(y, x)
    def eye(t):
        lid = 0.74 * np.clip(1 - (x / 0.97) ** 2, 0, 1)          # almond outline
        inside = np.clip((lid - np.abs(y)) * 40, 0, 1)
        d = np.hypot(x, y * 1.3) + 0.03 * np.sin(3 * a + 6.283 * t)
        f = np.sin(6.283 * (d * 2.6 - t) + 2 * a)                # two-armed spiral iris
        v = 0.5 + 0.34 * np.tanh(f * 2.5) + 0.55 * np.exp(-((f - 0.2) / 0.14) ** 2) - 0.3 * np.exp(-((f + 0.2) / 0.16) ** 2)
        flow = np.sin(6.283 * ((np.abs(y) / np.maximum(lid, 0.05)) * 1.6 + x * 0.8 - t))
        v = np.where(d < 0.6, v, 0.55 + 0.3 * np.tanh(flow * 2.5)) # molten "white" of the eye
        v = v + 0.6 * np.exp(-((d - 0.6) / 0.03) ** 2) + 0.6 * np.exp(-((lid - np.abs(y)) / 0.05) ** 2)
        v = np.where(np.hypot(x * 3.2, y * 1.5) < 0.3, 1.0, v)   # white-hot slit pupil
        return molten.image(molten.colour(np.clip(v, 0, 1)), inside)
    strip_of('molten_eye', 16, eye)
    strip_of('eclipse', 16, eye)

    # ribbons: a thick liquid stroke that swells and pinches as it flows
    gy, gx = (np.mgrid[0:128, 0:128] + 0.5) / 128
    for key, lift in (('gold', 0.0), ('white', 0.25), ('dark', -0.2), ('silver', 0.12), ('black', -0.3)):
        def ribbon(t):
            d = np.abs(gy - 0.5 - 0.06 * np.sin(6.283 * (gx - t)))
            half = (0.25 + 0.05 * np.sin(6.283 * (2 * gx - t))) * np.clip(np.sin(math.pi * gx), 0, 1) ** 0.22
            body = np.clip((half - d) * 60, 0, 1)
            glow = np.exp(-(np.clip(d - half, 0, 1) / 0.09) ** 2) * 0.6 * (half > 0.02)
            flow = np.sin(6.283 * (d * 9 + 0.6 * np.sin(6.283 * (gx - t)) + t))
            v = 0.55 + lift + 0.25 * np.tanh(flow * 2.5) + 0.5 * np.exp(-((half - d) / 0.035) ** 2)
            rgb = molten.colour(np.clip(v, 0, 1))
            rgb = np.where(body[..., None] > 0.5, rgb, np.array((255, 160, 10), float))  # warm halo, no banding
            return molten.image(rgb, np.maximum(body, glow))
        strip_of(f'ribbon_{key}', 16, ribbon, quantize=False)
        def veil(t):
            v = molten.frame(128, (t + lift) % 1)
            return molten.image(v, np.full((128, 128), 0.9) * np.clip(np.sin(math.pi * gy) * 4, 0, 1))
        strip_of(f'veil_{key}', 12, veil)

    drop = [(64, 4), (78, 44), (100, 78), (102, 98), (88, 116), (64, 124), (40, 116), (26, 98), (28, 78), (50, 44)]
    for name, shift in (('shard', 0.0), ('shard_black', 0.3), ('shard_silver', 0.55), ('shard_dark', 0.8)):
        save(name, fill(soft(poly(drop), 128, 128), shift))
    pillar = [(64, 4), (88, 90), (112, 210), (108, 330), (88, 378), (40, 378), (20, 330), (16, 210), (40, 90)]
    save('monolith', fill(soft(poly(pillar), 128, 384), 0.4))
    # smooth curled blades for feathers: no barbs
    quill = [(30, 4), (46, 40), (56, 110), (52, 190), (36, 252), (22, 200), (10, 120), (14, 46)]
    for name, shift in (('feather_black', 0.2), ('feather_gold', 0.5), ('feather_silver', 0.75)):
        save(name, fill(soft(poly(quill), 64, 256), shift))

    def swirl_ring(turns, waves):
        def draw(d, s):
            for i in range(turns):
                base = i * 2 * math.pi / turns
                pts = [polar(128, 104 - 62 * (k / 40) + waves * math.sin(k / 3), base + k / 40 * 3.4) for k in range(41)]
                for k in range(40):
                    w = int((17 * (1 - k / 44)) * s)
                    d.line([(pts[k][0] * s, pts[k][1] * s), (pts[k + 1][0] * s, pts[k + 1][1] * s)], fill=255, width=w)
                    d.ellipse([pts[k + 1][0] * s - w / 2, pts[k + 1][1] * s - w / 2, pts[k + 1][0] * s + w / 2, pts[k + 1][1] * s + w / 2], fill=255)
            d.ellipse([10 * s, 10 * s, 246 * s, 246 * s], outline=255, width=12 * s)
        return draw
    save('gear', fill(soft(swirl_ring(5, 0), 256, 256), 0.15))
    save('thorns', fill(soft(swirl_ring(9, 4), 256, 256), 0.65))

def strips():
    n, frames = 64, 16
    y, x = np.mgrid[0:n, 0:n] / (n - 1)
    for key, tint in TINT.items():
        ribbon, veil = [], []
        for f in range(frames):
            t = f / frames
            wob = 0.07 * flow(x, t, 1)
            d = np.abs(y - 0.5 - wob)
            taper = np.clip(np.sin(math.pi * x), 0, 1) ** 0.25
            body = np.exp(-(d / 0.055) ** 2) + 0.55 * np.exp(-(d / 0.17) ** 2) * (0.75 + 0.35 * flow(x * 2, t, 2))
            threads = 0.5 * np.exp(-((y - 0.5 - 0.22 * flow(x, t, 3)) / 0.025) ** 2)
            edge = np.clip(1 - (np.abs(y - 0.5) * 2) ** 4, 0, 1)
            im = rgba((body + threads) * taper * edge, tint)
            if key == 'black':
                ink = np.clip(np.exp(-(d / 0.12) ** 4) * taper * 1.3, 0, 1)
                rim = np.clip(np.exp(-((d - 0.15) / 0.035) ** 2) * taper + threads * 0.6, 0, 1)
                im = Image.alpha_composite(rgba(rim, TINT['gold']), solid(ink, TINT['black']))
            ribbon.append(im)
            streak = np.clip(flow(x * 3, 0, 4) + 0.6 * flow(y + 0.3 * flow(x, 0, 5), t, 6) + 0.35, 0, 1)
            amount = streak * np.clip(np.sin(math.pi * y), 0, 1) ** 0.3
            veil.append(solid(amount * 0.92, tint) if key == 'black' else rgba(amount, tint, 0.85, 0.6))
        for name, seq in (('ribbon', ribbon), ('veil', veil)):
            strip = Image.new('RGBA', (n, n * frames))
            for f, im in enumerate(seq): strip.paste(im, (0, n * f))
            save(f'{name}_{key}', strip, True)

def painted(w, h, draw_fn, tint=TINT['gold'], glow=(3, 12), strength=(1.0, 0.8)):
    """Draw white strokes, then wrap them in two layers of bloom."""
    s = 2
    mask = Image.new('L', (w * s, h * s), 0)
    draw_fn(ImageDraw.Draw(mask), s)
    mask = mask.resize((w, h), Image.LANCZOS)
    core = np.array(mask, float) / 255
    near = np.array(mask.filter(ImageFilter.GaussianBlur(glow[0])), float) / 255
    far = np.array(mask.filter(ImageFilter.GaussianBlur(glow[1])), float) / 255
    total = core + near * strength[0] + far * strength[1]
    y, x = np.mgrid[0:h, 0:w]
    fade = np.clip(np.minimum(np.minimum(x, w - 1 - x), np.minimum(y, h - 1 - y)) / 8, 0, 1)
    return rgba(total * fade, tint, 0.82)

def seal(d, s):
    c = 256 * s
    def circle(r, w): d.ellipse([c - r * s, c - r * s, c + r * s, c + r * s], outline=255, width=int(w * s))
    def pt(r, a): return (c + math.cos(a) * r * s, c + math.sin(a) * r * s)
    for r, w in ((236, 5), (222, 1), (186, 2), (112, 3), (100, 1), (34, 4)): circle(r, w)
    for n, skip, r, w in ((7, 3, 186, 3), (12, 5, 112, 1), (3, 1, 96, 3)):
        for i in range(n):
            d.line([pt(r, i * 2 * math.pi / n - 1.57), pt(r, (i + skip) * 2 * math.pi / n - 1.57)], fill=255, width=w * s)
    for i in range(48):  # invented runes
        a = i * 2 * math.pi / 48
        pts = [pt(196 + rng.uniform(0, 20), a + rng.uniform(-0.04, 0.04)) for _ in range(4)]
        d.line(pts, fill=255, width=2 * s)
    for i in range(7):
        x, y = pt(186, i * 2 * math.pi / 7 - 1.57)
        d.ellipse([x - 14 * s, y - 14 * s, x + 14 * s, y + 14 * s], outline=255, width=3 * s)
        d.ellipse([x - 4 * s, y - 4 * s, x + 4 * s, y + 4 * s], fill=255)

def eye(d, s):
    def lid(sign, h, w):
        d.line([((256 + x) * s, (128 + sign * h * (1 - (x / 230) ** 2)) * s) for x in range(-230, 231, 5)], fill=255, width=w * s)
    for sign in (-1, 1):
        lid(sign, 96, 7); lid(sign, 76, 2)
    for r, w in ((66, 6), (52, 2), (34, 4)):
        d.ellipse([(256 - r) * s, (128 - r) * s, (256 + r) * s, (128 + r) * s], outline=255, width=w * s)
    d.polygon([(256 * s, 64 * s), (268 * s, 128 * s), (256 * s, 192 * s), (244 * s, 128 * s)], fill=255)
    for i in range(36):
        a = i * math.pi / 18
        r0, r1 = 38, 50 + (i % 3) * 5
        d.line([((256 + math.cos(a) * r0) * s, (128 + math.sin(a) * r0) * s), ((256 + math.cos(a) * r1) * s, (128 + math.sin(a) * r1) * s)], fill=255, width=2 * s)
    for x in range(-180, 181, 45):
        for sign in (-1, 1):
            y = 128 + sign * 96 * (1 - (x / 230) ** 2)
            d.line([((256 + x) * s, (y + sign * 6) * s), ((256 + x * 1.12) * s, (y + sign * 26) * s)], fill=255, width=3 * s)

def blade(d, s):  # point at the bottom
    def p(pts, **k): d.polygon([(x * s, y * s) for x, y in pts], **k)
    p([(64, 376), (40, 320), (42, 110), (86, 110), (88, 320)], outline=255, width=4 * s)
    d.line([(64 * s, 116 * s), (64 * s, 350 * s)], fill=255, width=7 * s)
    p([(8, 96), (64, 78), (120, 96), (64, 112)], fill=210)
    d.line([(64 * s, 78 * s), (64 * s, 30 * s)], fill=255, width=9 * s)
    d.ellipse([50 * s, 8 * s, 78 * s, 36 * s], outline=255, width=4 * s)
    for y in range(150, 310, 32):
        p([(64, y - 9), (73, y), (64, y + 9), (55, y)], outline=255, width=2 * s)

def crescent(d, s):
    for i in range(60):
        a, b = math.pi * (1.08 + 0.84 * i / 60), math.pi * (1.08 + 0.84 * (i + 1.4) / 60)
        w = 2 + 26 * math.sin(math.pi * (i + 0.5) / 60) ** 2
        for r, k in ((100, 1.0), (78, 0.3), (112, 0.12)):
            d.line([((128 + math.cos(a) * r) * s, (150 + math.sin(a) * r) * s), ((128 + math.cos(b) * r) * s, (150 + math.sin(b) * r) * s)], fill=255, width=max(1, int(w * k * s)))

def flare(d, s):
    c = 128
    for i in range(8):
        a = i * math.pi / 4
        length, half = (118, 7) if i % 2 == 0 else (62, 5)
        d.polygon([((c + math.cos(a) * length) * s, (c + math.sin(a) * length) * s), ((c + math.cos(a + 1.57) * half) * s, (c + math.sin(a + 1.57) * half) * s),
                   ((c - math.cos(a + 1.57) * half) * s, (c - math.sin(a + 1.57) * half) * s)], fill=255)
    d.ellipse([(c - 18) * s, (c - 18) * s, (c + 18) * s, (c + 18) * s], fill=255)

def ward(d, s):
    def hexagon(cx, cy, r, w):
        pts = [((cx + math.cos(i * math.pi / 3) * r) * s, (cy + math.sin(i * math.pi / 3) * r) * s) for i in range(7)]
        d.line(pts, fill=255, width=w * s)
    hexagon(128, 128, 112, 6); hexagon(128, 128, 94, 2); hexagon(128, 128, 34, 4)
    for i in range(6):
        a = i * math.pi / 3 + math.pi / 6
        hexagon(128 + math.cos(a) * 58.9, 128 + math.sin(a) * 58.9, 34, 2)

def card(d, s):
    d.rounded_rectangle([14 * s, 14 * s, 114 * s, 178 * s], radius=12 * s, outline=255, width=5 * s)
    d.rounded_rectangle([24 * s, 24 * s, 104 * s, 168 * s], radius=8 * s, outline=255, width=2 * s)
    d.ellipse([40 * s, 72 * s, 88 * s, 120 * s], outline=255, width=4 * s)
    for i in range(12):
        a = i * math.pi / 6
        d.line([((64 + math.cos(a) * 29) * s, (96 + math.sin(a) * 29) * s), ((64 + math.cos(a) * (38 + 8 * (i % 2))) * s, (96 + math.sin(a) * (38 + 8 * (i % 2))) * s)], fill=255, width=3 * s)
    d.polygon([(64 * s, 78 * s), (74 * s, 96 * s), (64 * s, 114 * s), (54 * s, 96 * s)], fill=255)

def shard(d, s):
    pts = [(64, 6), (92, 48), (78, 112), (52, 122), (34, 60)]
    d.polygon([(x * s, y * s) for x, y in pts], fill=120, outline=255, width=4 * s)
    for a, b in ((0, 2), (1, 4), (0, 3)):
        d.line([(pts[a][0] * s, pts[a][1] * s), (pts[b][0] * s, pts[b][1] * s)], fill=255, width=2 * s)

def sun():
    """A broken sun: fractured corona around a dark heart. Animated."""
    n, frames = 256, 12
    y, x = (np.mgrid[0:n, 0:n] - (n - 1) / 2) / (n / 2)
    r, a = np.hypot(x, y), np.arctan2(y, x)
    strip = Image.new('RGBA', (n, n * frames))
    for f in range(frames):
        t = f / frames * 2 * math.pi
        warp = 0.05 * np.sin(5 * a + t) + 0.03 * np.sin(11 * a - t)
        rim = np.exp(-((r - 0.40 - warp) / 0.022) ** 2) + 0.55 * np.exp(-((r - 0.40) / 0.11) ** 2)
        gaps = np.clip(1.4 * np.sin(3 * a + 1.3) + 1.1, 0, 1)
        rays = np.clip(np.sin(17 * a + 2 * np.sin(3 * a + t)), 0, 1) ** 6 * np.exp(-(r - 0.4) * 3.2) * (r > 0.4)
        halo = np.exp(-((r - 0.66 - 0.02 * np.sin(t)) / 0.012) ** 2) * (np.sin(5 * a - t) > 0.2)
        total = (rim * gaps + rays * 0.9 + halo * 0.8) * np.clip((0.98 - r) * 5, 0, 1)
        strip.paste(rgba(total, TINT['gold'], 0.8), (0, n * f))
    save('sun', strip, True)

SHADER = '''#version 330
#extension GL_ARB_separate_shader_objects : enable

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform GemConfig {
    float Bloom;
    float Ring;
    float RingStrength;
    float Flash;
    float Dim;
    float Mono;
    float Impact;
};

void main() {
    float aspect = OutSize.x / OutSize.y;
    vec2 p = (texCoord - 0.5) * vec2(aspect, 1.0);
    float dist = length(p);
    vec2 dir = p / max(dist, 0.001) / vec2(aspect, 1.0);

    // shockwave: bend the picture around an expanding ring
    float wave = exp(-pow((dist - Ring) / 0.06, 2.0)) * RingStrength;
    vec2 uv = texCoord - dir * wave * 0.06;
    vec3 col;
    col.r = texture(InSampler, uv - dir * wave * 0.012).r;
    col.g = texture(InSampler, uv).g;
    col.b = texture(InSampler, uv + dir * wave * 0.012).b;

    // bloom: warm, bright pixels bleed light
    vec3 glow = vec3(0.0);
    for (int i = 1; i <= 40; i++) {
        float f = float(i) / 40.0;
        float a = float(i) * 2.39996;
        vec2 off = vec2(cos(a), sin(a)) * sqrt(f) * 0.055 * vec2(1.0 / aspect, 1.0);
        vec3 s = texture(InSampler, uv + off).rgb;
        float warm = smoothstep(0.02, 0.25, s.r - s.b);
        float bright = smoothstep(0.72, 1.0, s.r);
        glow += s * bright * warm * (1.0 - f * 0.6);
    }
    col += glow * vec3(1.0, 0.82, 0.45) * Bloom / 12.0;

    // darken and drain the edges while power gathers
    float edge = smoothstep(0.15, 0.95, dist);
    float grey = dot(col, vec3(0.3, 0.6, 0.1));
    col = mix(col, vec3(grey) * vec3(1.1, 0.95, 0.7), Dim * 0.6);
    col = mix(col, vec3(0.75, 0.38, 0.0), Dim * edge * 0.7);

    // drain the world to silver and ink while gold keeps its colour
    float gold = smoothstep(0.08, 0.3, col.r - col.b);
    float lum = dot(col, vec3(0.3, 0.6, 0.1));
    float g = smoothstep(0.04, 0.85, lum);
    vec3 silver = mix(mix(vec3(0.22, 0.08, 0.0), vec3(0.95, 0.55, 0.05), g), vec3(1.0, 0.95, 0.7), g * g);
    col = mix(col, silver, Mono * (1.0 - gold));

    // impact frame: hard black and white with gold speed lines
    float angle = atan(p.y, p.x);
    float streak = step(0.86, fract(sin(floor(angle * 45.0) * 91.7) * 437.5)) * smoothstep(0.22, 0.6, dist);
    vec3 frame = mix(vec3(0.55, 0.24, 0.0), vec3(1.0, 0.96, 0.78), step(0.42, lum));
    frame = mix(frame, vec3(1.0, 0.8, 0.15), streak);
    col = mix(col, frame, Impact);

    col += vec3(1.0, 0.8, 0.35) * wave * 0.35;
    col = mix(col, vec3(1.0, 0.95, 0.8), Flash * (1.0 - edge * 0.5));
    fragColor = vec4(col, 1.0);
}
'''
COPY = '''#version 330
#extension GL_ARB_separate_shader_objects : enable

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    fragColor = texture(InSampler, texCoord);
}
'''

def effect(name, bloom, ring, ring_strength, flash, dim, mono=0, impact=0):
    values = {'Bloom': bloom, 'Ring': ring, 'RingStrength': ring_strength, 'Flash': flash, 'Dim': dim, 'Mono': mono, 'Impact': impact}
    def step(src, dst, shader, uniforms):
        p = {'vertex_shader': 'minecraft:core/screenquad', 'fragment_shader': shader,
             'inputs': [{'sampler_name': 'In', 'target': src, 'bilinear': True}], 'output': dst}
        if uniforms: p['uniforms'] = uniforms
        return p
    config = {'GemConfig': [{'name': k, 'type': 'float', 'value': float(v)} for k, v in values.items()]}
    write(f'{A}/post_effect/{name}.json', {'targets': {'swap': {}}, 'passes': [
        step('minecraft:main', 'swap', 'goldgem:post/gem', config), step('swap', 'minecraft:main', 'goldgem:post/copy', None)]})

strips()
save('seal', painted(512, 512, seal))
save('eye', painted(512, 256, eye))
save('blade', painted(128, 384, blade, glow=(3, 10)))
save('crescent', painted(256, 256, crescent, glow=(4, 14)))
save('flare', painted(256, 256, flare, glow=(5, 22), strength=(1.0, 1.2)))
save('ward', painted(256, 256, ward, glow=(3, 9), strength=(0.8, 0.5)))
save('card', painted(128, 192, card, glow=(2, 8)))
save('shard', painted(128, 128, shard, glow=(3, 9)))
sun()
motifs()
gild()   # the molten material replaces the hard-edged art

os.makedirs(f'{A}/shaders/post', exist_ok=True)
open(f'{A}/shaders/post/gem.fsh', 'w').write(SHADER)
open(f'{A}/shaders/post/copy.fsh', 'w').write(COPY)
effect('charge', 0.8, 0, 0, 0, 0.75, mono=0.9)
effect('aura', 1.2, 0, 0, 0, 0.3, mono=0.6)
effect('impact', 0.8, 0, 0, 0, 0, impact=0.85)
effect('flash', 1.6, 0.05, 1.0, 0.55, 0)
effect('wave1', 1.5, 0.22, 1.0, 0.25, 0, mono=0.9)
effect('wave2', 1.3, 0.45, 0.8, 0.1, 0, mono=0.7)
effect('wave3', 1.2, 0.70, 0.55, 0, 0, mono=0.45)
effect('wave4', 1.0, 0.95, 0.3, 0, 0, mono=0.2)

with zipfile.ZipFile(f'{ROOT}/goldgem-pack.zip', 'w', zipfile.ZIP_DEFLATED) as z:
    z.writestr('pack.mcmeta', json.dumps({'pack': {'description': 'Gold Gem visuals', 'min_format': 97, 'max_format': 97}}))
    for base, _, files in os.walk(A):
        for name in sorted(files):
            path = os.path.join(base, name)
            z.write(path, 'assets/goldgem/' + os.path.relpath(path, A))
