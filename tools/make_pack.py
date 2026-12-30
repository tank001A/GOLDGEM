"""Generates every Gold Gem texture, model and screen shader, then zips the resource pack."""
import json, math, os, zipfile
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.join(os.path.dirname(__file__), '..')
A = os.path.join(ROOT, 'src/main/resources/assets/goldgem')
TINT = {'gold': (255, 184, 28), 'white': (255, 236, 180), 'amber': (255, 130, 0)}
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
            ribbon.append(rgba((body + threads) * taper * edge, tint))
            streak = np.clip(flow(x * 3, 0, 4) + 0.6 * flow(y + 0.3 * flow(x, 0, 5), t, 6) + 0.35, 0, 1)
            veil.append(rgba(streak * np.clip(np.sin(math.pi * y), 0, 1) ** 0.3, tint, 0.85, 0.6))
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
    col *= 1.0 - Dim * edge * 0.85;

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

def effect(name, bloom, ring, ring_strength, flash, dim):
    values = {'Bloom': bloom, 'Ring': ring, 'RingStrength': ring_strength, 'Flash': flash, 'Dim': dim}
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

os.makedirs(f'{A}/shaders/post', exist_ok=True)
open(f'{A}/shaders/post/gem.fsh', 'w').write(SHADER)
open(f'{A}/shaders/post/copy.fsh', 'w').write(COPY)
effect('charge', 0.6, 0, 0, 0, 0.8)
effect('aura', 1.0, 0, 0, 0, 0.15)
effect('flash', 1.6, 0.05, 1.0, 0.65, 0)
effect('wave1', 1.5, 0.22, 1.0, 0.3, 0)
effect('wave2', 1.3, 0.45, 0.8, 0.1, 0)
effect('wave3', 1.2, 0.70, 0.55, 0, 0)
effect('wave4', 1.0, 0.95, 0.3, 0, 0)

with zipfile.ZipFile(f'{ROOT}/goldgem-pack.zip', 'w', zipfile.ZIP_DEFLATED) as z:
    z.writestr('pack.mcmeta', json.dumps({'pack': {'description': 'Gold Gem visuals', 'min_format': 97, 'max_format': 97}}))
    for base, _, files in os.walk(A):
        for name in sorted(files):
            path = os.path.join(base, name)
            z.write(path, 'assets/goldgem/' + os.path.relpath(path, A))
