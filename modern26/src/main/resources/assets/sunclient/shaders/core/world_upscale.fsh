#version 330
#extension GL_ARB_separate_shader_objects : require

// Sun Client: scales the world up to the window. A cubic filter keeps edges smooth, then detail is sharpened where the
// neighbourhood has room for it, and the result stays between the darkest and brightest pixels around it (no halos).
uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() {
    vec2 size = vec2(textureSize(InSampler, 0)), px = 1.0 / size;
    vec2 p = texCoord * size - 0.5, f = fract(p), c = (floor(p) + 0.5) * px;

    // Catmull-Rom in nine bilinear reads
    vec2 w0 = f * (-0.5 + f * (1.0 - 0.5 * f));
    vec2 w1 = 1.0 + f * f * (-2.5 + 1.5 * f);
    vec2 w2 = f * (0.5 + f * (2.0 - 1.5 * f));
    vec2 w3 = f * f * (-0.5 + 0.5 * f);
    vec2 wm = w1 + w2;
    vec2 a = c - px, b = c + px * (w2 / wm), d = c + 2.0 * px;
    vec4 sum = vec4(texture(InSampler, vec2(b.x, b.y)).rgb, 1.0) * (wm.x * wm.y);
    sum += vec4(texture(InSampler, vec2(b.x, a.y)).rgb, 1.0) * (wm.x * w0.y);
    sum += vec4(texture(InSampler, vec2(b.x, d.y)).rgb, 1.0) * (wm.x * w3.y);
    sum += vec4(texture(InSampler, vec2(a.x, b.y)).rgb, 1.0) * (w0.x * wm.y);
    sum += vec4(texture(InSampler, vec2(d.x, b.y)).rgb, 1.0) * (w3.x * wm.y);
    vec3 col = sum.rgb / sum.a;

    vec3 n = texture(InSampler, texCoord + vec2(0.0, px.y)).rgb, s = texture(InSampler, texCoord - vec2(0.0, px.y)).rgb;
    vec3 e = texture(InSampler, texCoord + vec2(px.x, 0.0)).rgb, w = texture(InSampler, texCoord - vec2(px.x, 0.0)).rgb;
    vec3 m = texture(InSampler, texCoord).rgb;
    vec3 lo = min(m, min(min(n, s), min(e, w))), hi = max(m, max(max(n, s), max(e, w)));
    vec3 room = min(lo, 1.0 - hi) / max(hi, 0.001);
    vec3 k = 0.45 * sqrt(clamp(room, 0.0, 1.0));
    col += (col - (n + s + e + w) * 0.25) * k * 1.6;
    fragColor = vec4(clamp(col, lo, hi), 1.0);
}
