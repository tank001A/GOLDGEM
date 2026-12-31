"""Seamless, looping molten gold: warped bands, concentric eyes, white-hot lips over amber hollows."""
import math
import numpy as np
from PIL import Image

TAU = 2 * math.pi
STOPS = [0.0, 0.2, 0.4, 0.6, 0.8, 0.92, 1.0]
RAMP = np.array([(176, 78, 0), (232, 120, 0), (255, 165, 6), (255, 200, 28), (255, 226, 86), (255, 243, 170), (255, 254, 236)], float)
EYES = [(0.22, 0.27, 0.19, 1), (0.72, 0.68, 0.23, -1), (0.78, 0.14, 0.12, 1), (0.18, 0.77, 0.13, -1)]  # x, y, size, spin

def colour(v):
    return np.stack([np.interp(v, STOPS, RAMP[:, c]) for c in range(3)], -1)

def field(u, v, t):
    """Returns a height field on a torus; every term repeats in u, v and t."""
    wu = u + 0.085 * np.sin(TAU * (2 * v + u + t)) + 0.04 * np.sin(TAU * (3 * v - 2 * u - t))
    wv = v + 0.085 * np.sin(TAU * (2 * u - v - t)) + 0.04 * np.sin(TAU * (3 * u + v + t))
    near, rings = 0 * u, 0 * u
    for x, y, size, spin in EYES:
        dx, dy = (wu - x + 0.5) % 1 - 0.5, (wv - y + 0.5) % 1 - 0.5
        d = np.hypot(dx * 1.25, dy)  # slightly eye shaped
        w = np.exp(-(d / size) ** 4)
        swirl = np.arctan2(dy, dx) / TAU
        rings = rings + w * np.sin(TAU * (d / size * 2.3 + spin * swirl - t))
        near = np.maximum(near, w)
    bands = np.sin(TAU * (2 * wu + 0.55 * np.sin(TAU * (wv + t)) + wv)) * 0.6 + np.sin(TAU * (wv * 2 - wu + 0.35 * np.sin(TAU * 2 * wu))) * 0.4
    return bands * (1 - near) + rings * near

def frame(n, t):
    y, x = (np.mgrid[0:n, 0:n] + 0.5) / n
    f = field(x, y, t)
    value = 0.47 + 0.36 * np.tanh(f * 2.2)          # broad smooth masses
    value += 0.62 * np.exp(-((f - 0.16) / 0.085) ** 2)  # white-hot lips
    value -= 0.34 * np.exp(-((f + 0.12) / 0.10) ** 2)   # amber hollows beside them
    value += 0.22 * np.exp(-((f + 0.62) / 0.06) ** 2)   # cream inlay
    return colour(np.clip(value, 0, 1))

def image(rgb, alpha):
    return Image.fromarray(np.concatenate([rgb, np.clip(alpha, 0, 1)[..., None] * 255], -1).astype(np.uint8), 'RGBA')
