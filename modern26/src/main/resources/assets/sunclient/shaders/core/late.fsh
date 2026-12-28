#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

// Sun Client: lyrics and the Skybeat player, drawn after a smaller world was scaled up. So the text has every pixel of the
// window; what covers it is looked up in the small picture's depth.

uniform sampler2D Sampler0;
uniform sampler2D WorldDepth;
uniform sampler2D HandDepth;

layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 2) in vec4 place;

layout(location = 0) out vec4 fragColor;

void main() {
    vec2 at = place.xy / place.w * 0.5 + 0.5;
    float world = texture(WorldDepth, at).r, here = gl_FragCoord.z;
    if (texture(HandDepth, at).r > 0.0) discard;      // the hand and what it holds are in front
#ifdef SKY
    if (world > 0.0) discard;                         // only where nothing but sky was drawn
#elif defined(OPEN)
    if (here < world) discard;
#else
    if (here >= world) discard;
#endif
    vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;
    if (color.a == 0.0) discard;
    fragColor = color;
}
