#version 150

// The picture last seen through the window she looks through, laid into a window of the same pair seen again
// inside it: a little darker each time, so the corridor reads as going deeper.
uniform sampler2D Prev;
uniform float Dim;

in vec2 uv;
out vec4 fragColor;

void main() {
    fragColor = vec4(texture(Prev, uv).rgb * Dim, 1.0);
}
