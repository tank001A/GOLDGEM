"""Generates every Gold Gem texture, model and screen shader, then zips the resource pack."""
import json, math, os, shutil, zipfile
import celestial as c
from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), '..')
A = os.path.join(ROOT, 'build-pack/assets/goldgem')  # Gradle reads these from the zip
shutil.rmtree(os.path.join(ROOT, 'build-pack'), ignore_errors=True)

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

def animated(name, frames, draw):
    images = [draw(i / frames) for i in range(frames)]
    strip = Image.new('RGBA', (images[0].width, images[0].height * frames))
    for i, im in enumerate(images): strip.paste(im, (0, images[0].height * i))
    save(name, strip, True)

def composite(size, parts):
    out = Image.new('RGBA', (size, size))
    for image, scale in parts:
        s = int(size * scale)
        out.alpha_composite(image.resize((s, s), Image.LANCZOS), ((size - s) // 2, (size - s) // 2))
    return out

# ---------- the manifestation ----------
art = c.sprites()
for name, image in art.items(): save(name, image)

# ---------- everything else, painted in the same hand ----------
for key, dim in (('gold', 1.0), ('white', 1.0), ('silver', 0.85), ('dark', 0.6), ('black', 0.35)):
    animated(f'ribbon_{key}', 12, lambda t: c.stroke_texture(t * 1.4 - 0.2, dim))
    veil = c.cloud().render(dim=dim * 0.6).resize((256, 256), Image.LANCZOS)
    save(f'veil_{key}', veil)
seal = composite(512, [(art['ring_outer'], 1.0), (art['ring_lotus'], 0.79), (art['ring_star'], 0.75), (art['core'], 0.29)])
for name in ('seal', 'molten'): save(name, seal)
save('mandala', composite(512, [(art['ring_star'], 1.6), (art['core'], 0.5)]))
for name in ('molten_eye', 'eclipse', 'sun'): save(name, art['core'])
save('gear', art['ring_outer'])
for name in ('thorns', 'crack'): save(name, art['ring_lotus'])
curl = c.Art(128, 128); curl.curl(98, 70, 38, 0.1, 1, 24)
for name, dim in (('shard', 1.0), ('shard_silver', 0.85), ('shard_dark', 0.65), ('shard_black', 0.45)): save(name, curl.render(dim=dim))
upright = art['bough_r'].rotate(45, resample=Image.BICUBIC, expand=True)
w, h = upright.size
upright = upright.crop((w // 2 - 110, h // 2 - 330, w // 2 + 110, h // 2 + 330))
save('monolith', upright.resize((170, 512), Image.LANCZOS))
for name in ('feather_black', 'feather_gold', 'feather_silver'): save(name, upright.resize((96, 288), Image.LANCZOS))

eye = c.Art(512, 256)
for side in (-1, 1):
    lid = c.bezier((24, 128), (150, 128 + side * 128), (362, 128 + side * 128), (488, 128))
    eye.stroke(lid, [4 + 24 * math.sin(math.pi * i / 139) for i in range(140)], pearls=True)
    for i in (24, 48, 91, 115):
        x, y = lid[i]
        eye.curl(x + (x - 256) * 0.12, y + side * 16, 17, -side * 1.57, side if x > 256 else -side, 9)
iris = art['core'].resize((178, 178), Image.LANCZOS)
painted = eye.render()
painted.alpha_composite(iris, (167, 39))
save('eye', painted)

sword = c.Art(192, 576)
sword.poly([(96, 568), (64, 500), (56, 170), (96, 196), (136, 170), (128, 500)])
sword.l.line([(96 * 2, 210 * 2), (96 * 2, 530 * 2)], fill=255, width=12)
sword.poly([(70, 220), (96, 520), (122, 220)], line=True, width=2)
for side in (-1, 1):
    sword.stroke(c.bezier((96, 150), (96 + side * 30, 190), (96 + side * 70, 160), (96 + side * 66, 112)), [30 - i * 0.17 for i in range(140)])
    sword.curl(96 + side * 66, 112, 22, 0 if side > 0 else math.pi, -side, 11)
sword.stroke([(96, 150 - i) for i in range(100)], [20] * 100, pearls=True)
sword.circle(96, 34, 22, 9)
for name in ('blade', 'blade_dark'): save(name, sword.render().resize((128, 384), Image.LANCZOS))

moon = c.Art(512, 512)
arc = [c.at(256, 190, math.pi * (1.05 + 0.9 * i / 199)) for i in range(200)]
moon.stroke(arc, [3 + 74 * math.sin(math.pi * i / 199) ** 1.5 for i in range(200)], pearls=True)
for name in ('crescent', 'crescent_dark'): save(name, moon.render().resize((256, 256), Image.LANCZOS))

def card(dim):
    a = c.Art(192, 288)
    a.poly([(14, 14), (178, 14), (178, 274), (14, 274)], width=10)
    a.poly([(30, 30), (162, 30), (162, 258), (30, 258)], line=False, width=3)
    for x, y, start in ((50, 50, 3.9), (142, 50, 5.5), (50, 238, 2.4), (142, 238, 0.8)): a.curl(x, y, 16, start, 1, 8)
    out = a.render(dim=dim)
    out.alpha_composite(art['core'].resize((132, 132), Image.LANCZOS), (30, 78))
    return out.resize((128, 192), Image.LANCZOS)
save('card', card(1.0)); save('card_dark', card(0.6))

hexagon = c.Art(256, 256)
for r, w in ((116, 9), (80, 4)): hexagon.poly([c.at(128, r, i * math.pi / 3) for i in range(6)], width=w)
for i in range(6): hexagon.curl(*c.at(128, 62, i * math.pi / 3), 17, i * math.pi / 3, 1, 9)
save('ward', hexagon.render())

star = c.Art(256, 256)
for i in range(8):
    t = i * math.pi / 4
    star.poly([c.at(128, 12, t - 1.57), c.at(128, 120 if i % 2 == 0 else 66, t), c.at(128, 12, t + 1.57)])
star.circle(128, 128, 22, 14)
save('flare', star.render())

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

os.makedirs(f'{A}/shaders/post', exist_ok=True)
open(f'{A}/shaders/post/gem.fsh', 'w').write(SHADER)
open(f'{A}/shaders/post/copy.fsh', 'w').write(COPY)
effect('charge', 0.6, 0, 0, 0, 0.25, mono=0.3)
effect('aura', 0.6, 0, 0, 0, 0.08, mono=0.15)
effect('impact', 0.5, 0, 0, 0, 0, impact=0.35)
effect('flash', 0.9, 0.05, 1.0, 0.2, 0)
effect('wave1', 0.8, 0.22, 1.0, 0.08, 0, mono=0.25)
effect('wave2', 0.7, 0.45, 0.8, 0, 0, mono=0.15)
effect('wave3', 1.2, 0.70, 0.55, 0, 0, mono=0.45)
effect('wave4', 1.0, 0.95, 0.3, 0, 0, mono=0.2)

with zipfile.ZipFile(f'{ROOT}/goldgem-pack.zip', 'w', zipfile.ZIP_DEFLATED) as z:
    z.writestr('pack.mcmeta', json.dumps({'pack': {'description': 'Gold Gem visuals', 'min_format': 97, 'max_format': 97}}))
    for base, _, files in os.walk(A):
        for name in sorted(files):
            path = os.path.join(base, name)
            z.write(path, 'assets/goldgem/' + os.path.relpath(path, A))
