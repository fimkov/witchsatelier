#version 150
// The figures of the drop's scene, drawn beforehand into a picture of their own, laid over what is behind them: almost
// black in the dark water, with a thin cold light along their edges, or dark and clear in the golden glare.
uniform sampler2D Color;
uniform sampler2D Depth;
uniform vec2 Screen;
uniform float Near;
uniform float Far;
// how many pixels a block at the distance of one block takes up
uniform float Focal;
// how far they stand in gold, and before that how far his light is on them already
uniform float Gold;
uniform float Warm;
// in the dark: where the light comes from as the picture has it, and how much of it there is
uniform vec3 Light;
uniform float Cold;
// in the gold: how strong the light behind bleeds round the edges, how far the glare veils them, how bright they are
uniform float Rim;
uniform float Haze;
uniform float Expose;
// as it was drawn, nothing added
uniform float Plain;
uniform float Alpha;
out vec4 fragColor;

float away(vec2 uv) {
    float a = texture(Color, uv).a, d = texture(Depth, uv).r;
    return a < 0.4 ? Far : Near * Far / (Far - d * (Far - Near));
}

float light(vec3 c) {
    return dot(c, vec3(0.35, 0.5, 0.15));
}

vec3 ramp(float v) {
    vec3 c = mix(vec3(0.055, 0.036, 0.012), vec3(0.27, 0.19, 0.065), smoothstep(0.02, 0.28, v));
    c = mix(c, vec3(0.66, 0.51, 0.20), smoothstep(0.22, 0.55, v));
    c = mix(c, vec3(0.93, 0.83, 0.52), smoothstep(0.5, 0.8, v));
    return mix(c, vec3(1.0, 0.97, 0.84), smoothstep(0.78, 1.0, v));
}

vec3 place(vec2 uv, float z) {
    return vec3((uv - 0.5) * Screen * z / Focal, -z);
}

// which way the face looks that is seen there
vec3 facing(vec2 uv, vec2 px, float z) {
    float r = away(uv + vec2(px.x, 0.0)), l = away(uv - vec2(px.x, 0.0)), u = away(uv + vec2(0.0, px.y)), d = away(uv - vec2(0.0, px.y));
    vec3 here = place(uv, z);
    vec3 a = abs(r - z) < abs(l - z) ? place(uv + vec2(px.x, 0.0), r) - here : here - place(uv - vec2(px.x, 0.0), l);
    vec3 b = abs(u - z) < abs(d - z) ? place(uv + vec2(0.0, px.y), u) - here : here - place(uv - vec2(0.0, px.y), d);
    return normalize(cross(a, b));
}

void main() {
    vec2 uv = gl_FragCoord.xy / Screen, px = 1.0 / Screen;
    float unit = Screen.y / 1080.0;
    vec4 c = texture(Color, uv);
    if (c.a < 0.002) discard;
    vec3 own = c.rgb / c.a;
    if (Plain > 0.5) {
        fragColor = vec4(own, c.a * Alpha);
        return;
    }
    vec3 seen = vec3(0.0);
    if (Gold > 0.5) {
        float v = clamp(pow(light(own), 0.95) * Expose, 0.0, 1.0);
        // light behind them: the nearer to the edge, the more of it comes round
        float open = 0.0;
        for (int i = 0; i < 12; i++) {
            float t = float(i) * 2.399963, r = sqrt((float(i) + 0.5) / 12.0) * 15.0 * unit;
            open += 1.0 - texture(Color, uv + vec2(cos(t), sin(t)) * r * px).a;
        }
        open /= 12.0;
        seen = mix(ramp(v), own * vec3(1.10, 0.96, 0.66) * min(Expose, 1.2), 0.34);
        seen = mix(seen, vec3(1.0, 0.88, 0.52), clamp(Rim * open * open * 2.2, 0.0, 0.85));
        seen = mix(seen, vec3(1.0, 0.95, 0.76), Haze);
    } else {
        float z = away(uv);
        vec3 tint = mix(vec3(0.72, 0.84, 1.0), vec3(1.0, 0.86, 0.55), Warm);
        // the light comes from over and behind them, so it lies along the edges that are turned to it: of the whole and of what is well before the rest
        float w = clamp(0.085 * Focal / z, 2.0 * unit, 26.0 * unit), open = 0.0, sum = 0.0;
        vec2 to = normalize(Light.xy + vec2(1e-4));
        for (int i = -2; i <= 2; i++) {
            float t = float(i) * 0.42, ct = cos(t), st = sin(t);
            vec2 way = vec2(to.x * ct - to.y * st, to.x * st + to.y * ct);
            for (int j = 1; j <= 6; j++) {
                float r = float(j) / 6.0, k = (1.0 - 0.8 * r) * ct;
                open += k * smoothstep(0.16, 0.34, away(uv + way * r * w * px) - z);
                sum += k;
            }
        }
        float rim = smoothstep(0.05, 0.85, open / sum), lit = max(0.0, dot(facing(uv, px, z), normalize(Light)));
        vec3 dim = mix(vec3(light(own)), own, 0.45);
        seen = dim * vec3(0.085, 0.105, 0.145) + tint * (0.35 + 0.65 * dim) * (0.34 * lit * lit + 1.05 * rim) * Cold * (1.0 + 0.9 * Warm);
        // the eye on his hat was painted in a colour nothing else has
        float mark = smoothstep(0.12, 0.30, min(own.r, own.b) - own.g);
        seen = mix(seen, mix(vec3(0.90, 0.96, 1.0), vec3(1.0, 0.95, 0.80), Warm) * Cold, mark);
    }
    fragColor = vec4(seen, c.a * Alpha);
}
