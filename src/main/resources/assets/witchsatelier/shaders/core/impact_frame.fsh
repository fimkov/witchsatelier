#version 150

// The ink flash: the finished picture redrawn for a moment as a pen-and-ink illustration on paper. Ink on the edges,
// hatching in the shadows (crossed in the deeper ones), a faint wash of the scene's own colour and of the accent on
// the paper; Mix fades it back into the picture.
uniform sampler2D Sampler0;
uniform vec2 ScreenSize;
uniform float Mix;
uniform vec3 Ink;
uniform vec3 Paper;
uniform vec3 Accent;

out vec4 fragColor;

float lum(vec2 uv) {
    return dot(texture(Sampler0, uv).rgb, vec3(0.299, 0.587, 0.114));
}

void main() {
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    float unit = max(1.0, ScreenSize.y / 540.0);
    vec2 px = vec2(unit) / ScreenSize;
    vec3 scene = texture(Sampler0, uv).rgb;
    float c = dot(scene, vec3(0.299, 0.587, 0.114));
    float tl = lum(uv + vec2(-px.x, px.y)), t = lum(uv + vec2(0.0, px.y)), tr = lum(uv + px);
    float l = lum(uv - vec2(px.x, 0.0)), r = lum(uv + vec2(px.x, 0.0));
    float bl = lum(uv - px), b = lum(uv - vec2(0.0, px.y)), br = lum(uv + vec2(px.x, -px.y));
    float gx = (tr + 2.0 * r + br) - (tl + 2.0 * l + bl);
    float gy = (tl + 2.0 * t + tr) - (bl + 2.0 * b + br);
    float edge = smoothstep(0.32, 0.6, length(vec2(gx, gy)));

    vec2 s = gl_FragCoord.xy / unit;
    float h1 = step(mod(s.x + s.y, 6.0), 1.1) * step(c, 0.52);
    float h2 = step(mod(s.x - s.y, 6.0), 1.1) * step(c, 0.32);
    float h3 = step(mod(s.x + s.y + 3.0, 6.0), 1.1) * step(c, 0.15);
    float ink = max(edge, max(h1, max(h2, h3)));

    vec3 paper = Paper * mix(vec3(1.0), clamp(scene * 1.4 + 0.2, 0.0, 1.2), 0.22);
    paper = mix(paper, Paper * (Accent * 0.35 + 0.65), 0.18);
    vec3 col = mix(paper, Ink, ink);
    fragColor = vec4(col, Mix);
}
