#version 330
#extension GL_ARB_separate_shader_objects : require

// Sun Client Motion Blur: mixes the new frame with the blended frames before it (kept in a persistent target).
uniform sampler2D InSampler;
uniform sampler2D PrevSampler;

layout(location = 0) in vec2 texCoord;

layout(std140) uniform MotionBlurConfig {
    float BlendFactor;
};

layout(location = 0) out vec4 fragColor;

void main() {
    vec3 cur = texture(InSampler, texCoord).rgb;
    vec3 prev = texture(PrevSampler, texCoord).rgb;
    fragColor = vec4(mix(cur, prev, BlendFactor), 1.0);
}
