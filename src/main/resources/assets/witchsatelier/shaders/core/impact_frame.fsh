#version 150

// An anime impact frame over a copy of the finished picture: two flat tones split on brightness, ink on the edges,
// the element's colour as the one accent. Negative = 1: dark field with the lit shapes in paper (frame A);
// Negative = 0: paper field, ink shapes, accent in the mid tones (frame B).
uniform sampler2D Sampler0;
uniform vec2 ScreenSize;
uniform float Negative;
uniform vec3 Ink;
uniform vec3 Paper;
uniform vec3 Accent;

out vec4 fragColor;

float lum(vec2 uv) {
    return dot(texture(Sampler0, uv).rgb, vec3(0.299, 0.587, 0.114));
}

void main() {
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    vec2 px = vec2(max(1.0, ScreenSize.y / 540.0)) / ScreenSize;
    float c = lum(uv);
    float tl = lum(uv + vec2(-px.x, px.y)), t = lum(uv + vec2(0.0, px.y)), tr = lum(uv + px);
    float l = lum(uv - vec2(px.x, 0.0)), r = lum(uv + vec2(px.x, 0.0));
    float bl = lum(uv - px), b = lum(uv - vec2(0.0, px.y)), br = lum(uv + vec2(px.x, -px.y));
    float gx = (tr + 2.0 * r + br) - (tl + 2.0 * l + bl);
    float gy = (tl + 2.0 * t + tr) - (bl + 2.0 * b + br);
    bool edge = length(vec2(gx, gy)) > 0.55;

    vec3 col;
    if (Negative > 0.5) {
        col = c > 0.52 ? Ink : Paper;
        if (edge) col = Paper;
    } else {
        col = c < 0.3 ? Ink : c < 0.5 ? Accent : Paper;
        if (edge) col = Ink;
    }
    fragColor = vec4(col, 1.0);
}
