"""One illustrated language for the whole manifestation: cloud scrolls, lotus rings, fine gold linework."""
import math
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

TAU = 2 * math.pi
STOPS = [0.0, 0.2, 0.42, 0.64, 0.82, 1.0]
RAMP = np.array([(52, 16, 2), (128, 48, 0), (206, 102, 4), (250, 172, 30), (255, 222, 132), (255, 251, 232)], float)
S = 2  # supersampling

class Art:
    def __init__(self, w, h):
        self.w, self.h = w, h
        self.body = Image.new('L', (w * S, h * S), 0)   # silhouette
        self.line = Image.new('L', (w * S, h * S), 0)   # raised gold linework inside it
        self.b, self.l = ImageDraw.Draw(self.body), ImageDraw.Draw(self.line)

    def stroke(self, pts, widths, inner=True, pearls=False):
        """A tapering brush stroke with contour lines that follow it."""
        for (x, y), w in zip(pts, widths):
            r = w / 2 * S
            self.b.ellipse([x * S - r, y * S - r, x * S + r, y * S + r], fill=255)
        if not inner:
            return
        for offset, thick in ((-0.27, 1.6), (0.02, 2.4), (0.29, 1.0)):
            path = []
            for i in range(len(pts) - 1):
                (x, y), (nx, ny) = pts[i], pts[i + 1]
                d = math.hypot(nx - x, ny - y) or 1
                k = offset * widths[i]
                path.append(((x - (ny - y) / d * k) * S, (y + (nx - x) / d * k) * S))
            cut = int(len(path) * 0.88)
            if cut > 1:
                self.l.line(path[:cut], fill=255, width=max(1, int(thick * S)), joint='curve')
        if pearls:
            for i in range(8, len(pts) - 12, 16):
                x, y = pts[i]
                r = widths[i] * 0.09 * S
                self.l.ellipse([x * S - r, y * S - r, x * S + r, y * S + r], fill=255)

    def curl(self, x, y, radius, start, turn, width):
        """A cloud scroll that winds in from (x, y)."""
        cx, cy = x - math.cos(start) * radius, y - math.sin(start) * radius
        n = 90
        pts, widths = [], []
        for i in range(n):
            k = i / (n - 1)
            a, r = start + turn * k * TAU * 1.35, radius * (1 - 0.78 * k)
            pts.append((cx + math.cos(a) * r, cy + math.sin(a) * r))
            widths.append(width * (1 - 0.72 * k))
        self.stroke(pts, widths)
        ex, ey = pts[-1]
        r = width * 0.2 * S
        self.b.ellipse([ex * S - r, ey * S - r, ex * S + r, ey * S + r], fill=255)

    def circle(self, x, y, r, width, line=False):
        d = self.l if line else self.b
        d.ellipse([(x - r) * S, (y - r) * S, (x + r) * S, (y + r) * S], outline=255, width=max(1, int(width * S)))

    def poly(self, pts, line=False, width=0):
        d = self.l if line else self.b
        pts = [(x * S, y * S) for x, y in pts]
        if width:
            d.line(pts + [pts[0]], fill=255, width=max(1, int(width * S)), joint='curve')
        else:
            d.polygon(pts, fill=255)

    def render(self, shine=None, dim=1.0):
        size = (self.w, self.h)
        body = np.array(self.body.resize(size, Image.LANCZOS), float) / 255
        line = np.array(self.line.resize(size, Image.LANCZOS), float) / 255
        mask = Image.fromarray((body * 255).astype(np.uint8))
        blur = lambda im, r: np.array(im.filter(ImageFilter.GaussianBlur(r)), float) / 255
        deep = np.clip((blur(mask, 7) - 0.5) * 2, 0, 1)                      # how far inside the shape
        y, x = np.mgrid[0:self.h, 0:self.w]
        gy, gx = y / self.h, x / self.w
        value = 0.66 - 0.30 * deep + 0.14 * np.sin(TAU * (gx * 0.9 + gy * 0.6)) + 0.08 * np.sin(TAU * (gx * 3 - gy * 2))
        lit = np.clip(body - np.roll(np.roll(body, 3, 0), 2, 1), 0, 1)       # light catches the upper left edge only
        shade = np.clip(body - np.roll(np.roll(body, -5, 0), -3, 1), 0, 1)
        value = value + 0.45 * lit - 0.28 * shade
        emboss = np.clip(np.roll(np.roll(line, 2, 0), 2, 1) - line, 0, 1)
        value = value * (1 - line) + (0.80 + 0.12 * np.sin(TAU * (gx + gy))) * line - 0.30 * emboss
        if shine is not None:
            value = value + 0.28 * np.exp(-(((gx * 0.6 + (1 - gy) * 0.4 - shine) / 0.07) ** 2))
        value = np.clip(value, 0, 1)
        rgb = np.stack([np.interp(value, STOPS, RAMP[:, c]) for c in range(3)], -1) * (0.45 + 0.55 * dim)
        alpha = body * (0.97 - 0.22 * deep * (1 - line))                     # a little see-through in the hollows
        glow = blur(mask, 9) * 0.42 * (1 - body)
        out_rgb = rgb * body[..., None] + np.array((255, 150, 12), float) * (1 - body[..., None])
        out_a = np.clip(alpha + glow, 0, 1) * (0.35 + 0.65 * dim)
        edge = np.clip(np.minimum(np.minimum(x, self.w - 1 - x), np.minimum(y, self.h - 1 - y)) / 6, 0, 1)
        return Image.fromarray(np.concatenate([out_rgb, (out_a * edge * 255)[..., None]], -1).astype(np.uint8), 'RGBA')

def bezier(p0, p1, p2, p3, n=140):
    pts = []
    for i in range(n):
        t = i / (n - 1); u = 1 - t
        pts.append(tuple(u ** 3 * a + 3 * u * u * t * b + 3 * u * t * t * c + t ** 3 * d for a, b, c, d in zip(p0, p1, p2, p3)))
    return pts

def bough():
    """A limb that grows from the lower left corner, budding scrolls as it goes. 512 x 512."""
    a = Art(512, 512)
    spine = bezier((34, 478), (90, 250), (260, 300), (388, 128))
    a.stroke(spine, [60 * (1 - i / 150) + 6 for i in range(len(spine))], pearls=True)
    a.curl(388, 128, 66, 2.6, 1, 30)
    for t, side, size in ((0.16, -1, 66), (0.32, 1, 58), (0.50, -1, 70), (0.66, 1, 50), (0.82, -1, 44)):
        i = int(t * (len(spine) - 2))
        (x, y), (nx, ny) = spine[i], spine[i + 1]
        heading = math.atan2(ny - y, nx - x)
        out = heading + side * 1.15
        tip = (x + math.cos(out) * size * 1.25, y + math.sin(out) * size * 1.25)
        twig = bezier((x, y), (x + math.cos(heading) * size * 0.7, y + math.sin(heading) * size * 0.7),
                      (tip[0] - math.cos(out) * size * 0.2, tip[1] - math.sin(out) * size * 0.2), tip, 60)
        a.stroke(twig, [size * 0.42 * (1 - k / 80) for k in range(len(twig))])
        a.curl(tip[0], tip[1], size * 0.52, out - side * 0.5, side, size * 0.24)
        lick = bezier(tip, (tip[0] + math.cos(out) * 30, tip[1] + math.sin(out) * 30),
                      (tip[0] + math.cos(heading) * 45, tip[1] + math.sin(heading) * 45),
                      (tip[0] + math.cos(heading) * 72, tip[1] + math.sin(heading) * 72), 50)
        a.stroke(lick, [size * 0.15 * (1 - k / 52) + 1 for k in range(len(lick))], inner=False)
    return a

def cloud():
    a = Art(384, 384)
    for x, y, r, start, turn, w in ((205, 150, 92, 2.9, 1, 46), (150, 240, 72, 0.2, -1, 36), (275, 245, 56, 3.6, 1, 30), (240, 290, 34, 1.0, -1, 18)):
        a.curl(x, y, r, start, turn, w)
    tail = bezier((150, 240), (110, 330), (220, 350), (350, 318))
    a.stroke(tail, [34 * (1 - i / 145) + 2 for i in range(len(tail))])
    return a

def at(c, r, a):
    return (c + math.cos(a) * r, c + math.sin(a) * r)

def ring_outer():
    """Scripture ring: twin rims, cartouches of invented glyphs, fine ticks."""
    a, c = Art(512, 512), 256
    a.circle(c, c, 248, 7); a.circle(c, c, 196, 10)
    rng = np.random.default_rng(3)
    for i in range(24):
        t = i * TAU / 24
        plate = [at(c, 204, t - 0.09), at(c, 232, t - 0.105), at(c, 240, t), at(c, 232, t + 0.105), at(c, 204, t + 0.09)]
        a.poly(plate)
        a.poly(plate, line=True, width=1.5)
        for _ in range(3):
            a.l.line([(p * S, q * S) for p, q in (at(c, rng.uniform(209, 232), t + rng.uniform(-0.06, 0.06)) for _ in range(3))], fill=255, width=3)
        a.poly([at(c, 250, t + 0.13), at(c, 214, t + 0.13 - 0.012), at(c, 214, t + 0.13 + 0.012)])
    for i in range(144):
        a.l.line([(p * S, q * S) for p, q in (at(c, 190, i * TAU / 144), at(c, 196 + (i % 6 == 0) * 4, i * TAU / 144))], fill=255, width=2)
    return a

def ring_lotus():
    a, c = Art(512, 512), 256
    a.circle(c, c, 148, 12); a.circle(c, c, 142, 2, True)
    for i in range(16):
        t = i * TAU / 16
        for reach, spread, lift in ((244, 0.17, 0), (212, 0.09, 1)):
            left = bezier(at(c, 148, t - spread), at(c, 190, t - spread * 1.5), at(c, reach - 30, t - spread * 0.3), at(c, reach, t), 30)
            right = bezier(at(c, reach, t), at(c, reach - 30, t + spread * 0.3), at(c, 190, t + spread * 1.5), at(c, 148, t + spread), 30)
            if lift:
                a.poly(left + right, line=True, width=2.5)
            else:
                a.poly(left + right)
                a.poly(left + right, line=True, width=1.2)
        a.l.line([(p * S, q * S) for p, q in (at(c, 156, t), at(c, 196, t))], fill=255, width=4)
        a.curl(*at(c, 186, t + TAU / 32), 15, t, 1, 9)
    return a

def ring_star():
    a, c = Art(512, 512), 256
    a.circle(c, c, 146, 6); a.circle(c, c, 86, 8)
    for turn in (0, TAU / 24):
        for i in range(12):
            a.stroke([at(c, 141, turn + i * TAU / 12 + k / 40 * (at_b)) for k, at_b in ((k, 0) for k in range(1))], [1], inner=False)
            p, q = at(c, 141, turn + i * TAU / 12), at(c, 141, turn + (i + 5) * TAU / 12)
            a.b.line([(p[0] * S, p[1] * S), (q[0] * S, q[1] * S)], fill=255, width=5 * S)
            a.l.line([(p[0] * S, p[1] * S), (q[0] * S, q[1] * S)], fill=255, width=2 * S)
    for i in range(12):
        x, y = at(c, 141, i * TAU / 12)
        a.circle(x, y, 13, 7); a.circle(x, y, 5, 5, True)
    return a

def core():
    """Three interlocking tomoe inside a rayed sun."""
    a, c = Art(384, 384), 192
    a.circle(c, c, 112, 10); a.circle(c, c, 100, 2, True)
    for i in range(36):
        t = i * TAU / 36
        a.poly([at(c, 116, t - 0.05), at(c, 182 if i % 3 == 0 else 146, t), at(c, 116, t + 0.05)])
    for i in range(3):
        t = i * TAU / 3
        path = [at(c, 56 + 30 * k / 60, t + k / 60 * 2.7) for k in range(61)]
        a.stroke(path, [66 * (1 - k / 64) + 3 for k in range(61)])
        x, y = at(c, 52, t)
        a.circle(x, y, 17, 4, True)
    a.circle(c, c, 14, 14, True)
    return a

def stroke_texture(t, dim=1.0):
    """For straight light: a brush stroke with filigree, never stripes."""
    a = Art(256, 64)
    pts = [(12 + i * 232 / 79, 32 + 5 * math.sin(i / 79 * TAU)) for i in range(80)]
    a.stroke(pts, [6 + 30 * math.sin(math.pi * i / 79) ** 0.7 for i in range(80)], pearls=True)
    return a.render(shine=t, dim=dim).resize((128, 128), Image.LANCZOS)

def sprites():
    """Every texture the manifestation uses."""
    b = bough().render()
    return {
        'bough_r': b, 'bough_l': b.transpose(Image.FLIP_LEFT_RIGHT),
        'cloud': cloud().render(), 'cloud_far': cloud().render(dim=0.4), 'cloud_veil': cloud().render(dim=0.6),
        'ring_outer': ring_outer().render(), 'ring_far': ring_outer().render(dim=0.4),
        'ring_lotus': ring_lotus().render(), 'ring_star': ring_star().render(), 'core': core().render(),
    }

def layout():
    """(texture, x, y, z, half size, roll in degrees) around a bearer at the origin who faces +z."""
    out = [('ring_far', 0, 8, -11, 13.5, 0)]
    for i in range(10):
        a = i * TAU / 10 + 0.3
        out.append(('cloud_far', math.cos(a) * 14, 8 + math.sin(a) * 11, -11.4 - (i % 3) * 0.6, 3.6, math.degrees(a) - 90))
    hub = (0, 6.5)
    for name, z, half in (('ring_outer', -7.2, 8), ('ring_lotus', -6.9, 6.3), ('ring_star', -6.6, 6), ('core', -6.3, 2.3)):
        out.append((name, hub[0], hub[1], z, half, 0))
    for theta, half, reach, z in ((18, 6.2, 5.4, -6.8), (52, 4.4, 6.4, -7.6), (-24, 4.6, 4.6, -5.4), (78, 2.8, 7.2, -6.0)):
        for side in (1, -1):
            angle = theta if side > 0 else 180 - theta
            roll = angle - (45 if side > 0 else 135)
            root = (hub[0] + math.cos(math.radians(angle)) * reach, hub[1] + math.sin(math.radians(angle)) * reach)
            rx, ry, k = -0.867 * half * side, -0.867 * half, math.radians(roll)
            centre = (root[0] - (rx * math.cos(k) - ry * math.sin(k)), root[1] - (rx * math.sin(k) + ry * math.cos(k)))
            out.append(('bough_r' if side > 0 else 'bough_l', centre[0], centre[1], z + side * 0.02, half, roll))
    return out
