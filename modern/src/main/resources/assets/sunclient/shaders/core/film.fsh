#version 330

// Sun Client: Afterglow's frames, shrunk to the recording's size and in the byte order the video encoder takes.
uniform sampler2D InSampler;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec2 uv = texCoord;
#ifdef FLIP
    uv.y = 1.0 - uv.y;      // Vulkan's pictures start at the top, the encoder takes them from the bottom
#endif
    fragColor = vec4(texture(InSampler, uv).bgr, 1.0);
}
