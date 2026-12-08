#version 330
#extension GL_ARB_separate_shader_objects : require

// Sun Client liquid glass: blurs the world behind the Solar Mods panel (always centred) and bends it at the rounded edge.
uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;

layout(std140) uniform GlassConfig {
    float Density;
    float Blur;
    float Points;
};

layout(location = 0) out vec4 fragColor;

void main() {
    vec2 screen = vec2(textureSize(InSampler, 0)), at = texCoord * screen;
    float u = Points * Density, radius = 14.0 * u;
    vec2 size = min(vec2(660.0, 390.0), screen / u - 24.0) * u;
    vec2 p = at - screen * 0.5, q = abs(p) - size * 0.5 + radius;
    float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
    vec3 cur = texture(InSampler, texCoord).rgb;
    if (d > 1.0) { fragColor = vec4(cur, 1.0); return; }
    vec2 n = (q.x > 0.0 && q.y > 0.0) ? normalize(q) * sign(p) : (q.x > q.y ? vec2(sign(p.x), 0.0) : vec2(0.0, sign(p.y)));
    float band = 16.0 * Density, t = clamp(1.0 + d / band, 0.0, 1.0);
    vec2 from = at - n * t * t * band * 1.5;
    vec3 c = vec3(0.0);
    float a = 0.0;
    for (int i = 0; i < 36; i++) {
        a += 2.39996;
        float r = sqrt((float(i) + 0.5) / 36.0) * Blur * Density;
        c += texture(InSampler, clamp((from + vec2(cos(a), sin(a)) * r) / screen, 0.001, 0.999)).rgb;
    }
    c /= 36.0;
    c = mix(vec3(dot(c, vec3(0.299, 0.587, 0.114))), c, 1.25);
    fragColor = vec4(mix(c, cur, smoothstep(-0.75, 0.75, d)), 1.0);
}
