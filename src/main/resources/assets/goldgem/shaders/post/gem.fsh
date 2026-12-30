#version 330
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
