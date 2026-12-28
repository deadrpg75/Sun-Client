#version 330

// Sun Client: lyrics and the Skybeat player, drawn after a smaller world was scaled up. So the text has every pixel of the
// window; what covers it is looked up in the small picture's depth.
layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
    mat4 TextureMat;
};

uniform sampler2D Sampler0;
uniform sampler2D WorldDepth;
uniform sampler2D HandDepth;

in vec2 texCoord0;
in vec4 vertexColor;
in vec4 place;

out vec4 fragColor;

void main() {
    vec2 at = place.xy / place.w * 0.5 + 0.5;
    float world = texture(WorldDepth, at).r, here = gl_FragCoord.z;
    if (texture(HandDepth, at).r < 1.0) discard;      // the hand and what it holds are in front
#ifdef SKY
    if (world < 1.0) discard;                         // only where nothing but sky was drawn
#elif defined(OPEN)
    if (here > world) discard;
#else
    if (here <= world) discard;
#endif
    vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;
    if (color.a == 0.0) discard;
    fragColor = color;
}
