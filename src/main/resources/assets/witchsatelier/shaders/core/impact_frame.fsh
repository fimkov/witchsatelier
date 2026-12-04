#version 150

// The ink flash: the finished picture redrawn for a moment as a pen-and-ink illustration on paper. Ink on the edges,
// hatching in the shadows (crossed in the deeper ones), a faint wash of the scene's own colour and of the accent on
// the paper, and focus lines drawn in from the page's edges; Mix fades it back into the picture.
//
// Edges and shading are read against the local brightness, not as fixed steps: a shader pack's soft, bright picture
// (a snowfield in fog, bloom over everything) has gentle steps that fixed thresholds never draw, and the drawing came
// out as blank paper, hardly different from the snow it replaced.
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

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

// Sobel edge strength across a step of px, relative to the brightness round it; mean: that brightness.
float edgeAt(vec2 uv, vec2 px, out float mean) {
    float tl = lum(uv + vec2(-px.x, px.y)), t = lum(uv + vec2(0.0, px.y)), tr = lum(uv + px);
    float l = lum(uv - vec2(px.x, 0.0)), r = lum(uv + vec2(px.x, 0.0));
    float bl = lum(uv - px), b = lum(uv - vec2(0.0, px.y)), br = lum(uv + vec2(px.x, -px.y));
    float gx = (tr + 2.0 * r + br) - (tl + 2.0 * l + bl);
    float gy = (tl + 2.0 * t + tr) - (bl + 2.0 * b + br);
    mean = (tl + t + tr + l + r + bl + b + br) * 0.125;
    return length(vec2(gx, gy)) / (mean + 0.12);
}

void main() {
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    float unit = max(1.0, ScreenSize.y / 540.0);
    vec2 px = vec2(unit) / ScreenSize;
    vec3 scene = texture(Sampler0, uv).rgb;
    float c = dot(scene, vec3(0.299, 0.587, 0.114));
    vec2 s = gl_FragCoord.xy / unit;

    // ink lines: a fine pass and a broad one (soft, blurred edges), the pen pressing harder now and then
    float nearMean, farMean;
    float fine = smoothstep(0.2, 0.45, edgeAt(uv, px, nearMean));
    float broad = smoothstep(0.3, 0.65, edgeAt(uv, px * 3.0, farMean));
    float pressure = 0.7 + 0.3 * hash(floor(s / 9.0));
    float edge = clamp(max(fine, broad * 0.8) * pressure * 1.25, 0.0, 1.0);

    // tone: the picture's own brightness, darker where it lies below its surroundings (the shade side of a drift)
    float tone = c - max(0.0, farMean - c) * 1.6;
    float h1 = step(mod(s.x + s.y, 6.0), 1.1) * step(tone, 0.56);
    float h2 = step(mod(s.x - s.y, 6.0), 1.1) * step(tone, 0.36);
    float h3 = step(mod(s.x + s.y + 3.0, 6.0), 1.1) * step(tone, 0.16);
    float ink = max(edge, max(h1, max(h2, h3)) * 0.85);

    // focus lines: thin pen strokes drawn in from the page's edges toward the middle, never over it
    vec2 q = (gl_FragCoord.xy - 0.5 * ScreenSize) / ScreenSize.y;
    float rad = length(q);
    float k = (atan(q.y, q.x) / 6.2831853 + 0.5) * 150.0;
    float id = floor(k);
    float start = 0.34 + 0.2 * hash(vec2(id, 7.0));
    float width = (0.1 + 0.22 * hash(vec2(id, 3.0))) * smoothstep(start, start + 0.3, rad);
    // a pixel's width in k, worked out rather than fwidth(k), which jumps where the angle wraps round
    float aa = 150.0 / (6.2831853 * max(rad, 0.001) * ScreenSize.y);
    float ray = (1.0 - smoothstep(width * 0.5 - aa, width * 0.5 + aa, abs(fract(k) - 0.5)))
            * step(0.5, hash(vec2(id, 11.0))) * step(start, rad);
    ink = max(ink, ray * 0.9);

    // the paper: warm, a faint wash of the scene and of the accent, a little grain and darker toward the corners
    vec3 paper = Paper * mix(vec3(1.0), clamp(scene * 1.4 + 0.2, 0.0, 1.2), 0.22);
    paper = mix(paper, Paper * (Accent * 0.35 + 0.65), 0.18 + 0.2 * smoothstep(0.3, 0.8, rad));
    paper *= (0.97 + 0.03 * hash(floor(s))) * (1.0 - 0.12 * smoothstep(0.45, 0.95, rad));
    vec3 col = mix(paper, Ink, ink);
    fragColor = vec4(col, Mix);
}
