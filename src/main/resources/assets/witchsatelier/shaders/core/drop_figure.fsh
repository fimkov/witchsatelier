#version 150
// The figures of the drop's scene, drawn beforehand into a picture of their own, laid over what is behind them: as a
// few white strokes on nothing, or dark in the golden glare.
uniform sampler2D Color;
uniform sampler2D Depth;
uniform vec2 Screen;
uniform float Near;
uniform float Far;
uniform float Seed;
// how much of the strokes there is, how far the forms are filled with white, how far they stand in gold
uniform float Lines;
uniform float Fill;
// how much of the pattern on them is drawn as well, without a gap: a face is to have its eyes
uniform float Marks;
uniform float Gold;
// how strong the light behind bleeds round the edges, how far the glare veils them, and how bright they are
uniform float Rim;
uniform float Haze;
uniform float Expose;
// a hand drawn plain on the black: flat, with thin dark strokes in it
uniform float Paper;
uniform float Alpha;
out vec4 fragColor;

float hash(vec2 p) {
    p = fract(p * vec2(127.13, 311.71));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

float away(vec2 uv) {
    float a = texture(Color, uv).a, d = texture(Depth, uv).r;
    return a < 0.4 ? Far : Near * Far / (Far - d * (Far - Near));
}

float light(vec4 c) {
    return dot(c.rgb, vec3(0.35, 0.5, 0.15));
}

// how much of an edge there is within w of it: of the form, of what lies before what, of a fold, and of the pattern on it
vec3 edge(vec2 uv, vec2 px, float w) {
    float amin = 1.0, amax = 0.0, z = away(uv), fold = 0.0, mark = 0.0;
    float here = light(texture(Color, uv));
    for (int i = 0; i < 4; i++) {
        float t = float(i) * 0.7853982;
        vec2 o = vec2(cos(t), sin(t)) * px * w;
        vec4 a = texture(Color, uv + o), b = texture(Color, uv - o);
        amin = min(amin, min(a.a, b.a));
        amax = max(amax, max(a.a, b.a));
        float za = away(uv + o), zb = away(uv - o);
        fold = max(fold, abs(za + zb - 2.0 * z) / (z * w));
        mark = max(mark, abs(light(a) - light(b)));
    }
    return vec3(smoothstep(0.3, 0.7, amax - amin), fold, mark);
}

vec3 ramp(float v) {
    vec3 c = mix(vec3(0.055, 0.036, 0.012), vec3(0.27, 0.19, 0.065), smoothstep(0.02, 0.28, v));
    c = mix(c, vec3(0.66, 0.51, 0.20), smoothstep(0.22, 0.55, v));
    c = mix(c, vec3(0.93, 0.83, 0.52), smoothstep(0.5, 0.8, v));
    return mix(c, vec3(1.0, 0.97, 0.84), smoothstep(0.78, 1.0, v));
}

void main() {
    vec2 uv = gl_FragCoord.xy / Screen, px = 1.0 / Screen;
    float unit = Screen.y / 1080.0;
    vec4 c = texture(Color, uv);
    if (Paper > 0.5) {
        vec3 e = edge(uv, px, 1.3 * unit);
        vec3 flat_ = c.a > 0.01 ? c.rgb / c.a : vec3(0.0);
        float dark = smoothstep(0.010, 0.022, e.y / unit) * 0.75;
        flat_ = mix(flat_, flat_ * vec3(1.0, 0.86, 0.55) * 1.05, Gold);
        fragColor = vec4(mix(flat_, vec3(0.16, 0.14, 0.15), dark), c.a * Alpha);
        return;
    }
    vec3 out_ = vec3(0.0);
    float cover = 0.0;
    if (Gold > 0.0 && c.a > 0.002) {
        vec3 own = c.rgb / c.a;
        float v = clamp(pow(light(vec4(own, 1.0)), 0.95) * Expose, 0.0, 1.0);
        // light behind them: the nearer to the edge, the more of it comes round
        float open = 0.0;
        for (int i = 0; i < 12; i++) {
            float t = float(i) * 2.399963, r = sqrt((float(i) + 0.5) / 12.0) * 15.0 * unit;
            open += 1.0 - texture(Color, uv + vec2(cos(t), sin(t)) * r * px).a;
        }
        open /= 12.0;
        vec3 g = ramp(v);
        g = mix(g, own * vec3(1.15, 0.98, 0.55), 0.20);
        vec3 e = edge(uv, px, 1.1 * unit);
        g *= 1.0 - 0.42 * max(smoothstep(0.012, 0.030, e.y / unit), 0.35 * smoothstep(0.16, 0.4, e.z));
        g = mix(g, vec3(1.0, 0.88, 0.52), clamp(Rim * open * open * 2.2, 0.0, 0.85));
        g = mix(g, vec3(1.0, 0.95, 0.76), Haze);
        out_ = g;
        cover = c.a * Gold;
    }
    if (Lines > 0.0) {
        vec2 p = gl_FragCoord.xy / unit;
        // a hand drew it: the stroke wanders a little, swells and thins, and breaks off here and there
        vec2 wander = (vec2(noise(p * 0.021 + Seed), noise(p * 0.021 + Seed + 41.0)) - 0.5) * 7.0 * unit;
        vec2 at = uv + wander * px;
        float n = noise(p * 0.017 + Seed * 3.1 + 9.0), w = mix(0.55, 1.75, n * n) * unit;
        vec3 e = edge(at, px, w);
        float gap = smoothstep(0.24, 0.40, noise(p * 0.030 + Seed * 1.7 + 70.0));
        float s = max(e.x * mix(0.55, 1.0, gap), smoothstep(0.015, 0.04, e.y / max(unit, 0.5)) * gap);
        s = max(s, smoothstep(0.10, 0.34, e.z) * 0.62 * smoothstep(0.38, 0.55, noise(p * 0.036 + Seed + 23.0)));
        s = max(s, smoothstep(0.13, 0.26, e.z) * 0.9 * Marks);
        // the form comes out of the dark stroke by stroke
        s *= smoothstep(0.0, 0.25, Lines * 1.25 - noise(p * 0.008 + Seed + 5.0));
        vec4 q = texture(Color, at);
        float full = 0.0;
        if (Fill > 0.0 && q.a > 0.5) {
            float z = away(at), h = 3.0 * unit;
            float zx = away(at + vec2(h, 0.0) * px) - away(at - vec2(h, 0.0) * px), zy = away(at + vec2(0.0, h) * px) - away(at - vec2(0.0, h) * px);
            vec3 nrm = normalize(vec3(-zx, -zy, 2.0 * h * z / Screen.y));
            float lit = dot(nrm, normalize(vec3(0.55, -0.62, 0.55))) + (noise(p * 0.006 + Seed) - 0.5) * 0.35;
            full = smoothstep(1.02 - Fill, 1.08 - Fill, lit * 0.5 + 0.5) * mix(0.60, 0.88, noise(p * 0.009 + 4.0));
        }
        float a = max(s * 0.96, full);
        out_ = mix(out_, vec3(0.95, 0.945, 0.95), a);
        // a form hides what is drawn behind it
        cover = max(cover, max(a, q.a * 0.94 * smoothstep(0.1, 0.6, Lines)));
    }
    fragColor = vec4(out_, cover * Alpha);
}
