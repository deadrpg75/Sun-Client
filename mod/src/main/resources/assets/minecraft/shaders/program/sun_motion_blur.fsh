#version 120

// Sun Client Motion Blur: the new frame mixed with the blended frames before it.
uniform sampler2D DiffuseSampler;
uniform sampler2D PrevSampler;

varying vec2 texCoord;

uniform float BlendFactor;

void main() {
    vec3 cur = texture2D(DiffuseSampler, texCoord).rgb;
    vec3 prev = texture2D(PrevSampler, texCoord).rgb;
    gl_FragColor = vec4(mix(cur, prev, BlendFactor), 1.0);
}
