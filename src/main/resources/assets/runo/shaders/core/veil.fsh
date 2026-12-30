#version 150

// Writes only depth: that of another picture, or, with red in the colour, as far away as there is.
uniform sampler2D Sampler0;
uniform vec4 ColorModulator;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    gl_FragDepth = max(texture(Sampler0, texCoord0).r, vertexColor.r * ColorModulator.r);
    fragColor = vec4(0.0);
}
