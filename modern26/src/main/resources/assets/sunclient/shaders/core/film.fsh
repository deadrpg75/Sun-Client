#version 330
#extension GL_ARB_separate_shader_objects : require

// Sun Client: Afterglow's frames, shrunk to the recording's size and in the byte order the video encoder takes.
uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() { fragColor = vec4(texture(InSampler, texCoord).bgr, 1.0); }
