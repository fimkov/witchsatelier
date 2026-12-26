#version 150
// The city of the drop's scene, hanging in its own light: how bright each face is was drawn beforehand (red: seen along
// it, green: seen from over the roofs); here it gets its gold, its haze and its glare.
uniform sampler2D Color;
uniform sampler2D Depth;
uniform vec2 Screen;
uniform mat4 Back;
uniform float Blur;
out vec4 fragColor;

float hash(vec2 p) {
    p = fract(p * vec2(127.13, 311.71));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

vec3 place(vec2 uv, float d) {
    vec4 q = Back * vec4(uv * 2.0 - 1.0, d * 2.0 - 1.0, 1.0);
    return q.xyz / q.w;
}

vec3 ramp(float v) {
    vec3 c = mix(vec3(0.075, 0.045, 0.012), vec3(0.30, 0.20, 0.055), smoothstep(0.0, 0.30, v));
    c = mix(c, vec3(0.74, 0.54, 0.17), smoothstep(0.25, 0.60, v));
    c = mix(c, vec3(0.96, 0.84, 0.47), smoothstep(0.55, 0.85, v));
    return mix(c, vec3(1.0, 0.97, 0.80), smoothstep(0.82, 1.0, v));
}

vec3 tone(vec2 uv) {
    float d = texture(Depth, uv).r;
    vec3 p = place(uv, min(d, 0.99999)), dir = normalize(p);
    vec3 sky = mix(vec3(0.90, 0.70, 0.27), vec3(1.0, 0.985, 0.92), smoothstep(-0.005, 0.075, dir.y));
    if (d >= 0.999999) return sky;
    vec4 m = texture(Color, uv);
    float dist = length(p);
    vec3 c = ramp(m.r);
    float veil = 1.0 - exp(-pow(dist / 330.0, 1.7));
    c = mix(c, vec3(0.88, 0.68, 0.26), veil * (1.0 - 0.75 * m.b));
    // what stands up out of the city goes into the light, the further off the sooner
    float up = smoothstep(-14.0, 95.0, p.y) * mix(0.34, 1.0, smoothstep(40.0, 230.0, dist));
    return mix(c, vec3(1.0, 0.95, 0.74), up * m.b);
}

void main() {
    vec2 uv = gl_FragCoord.xy / Screen, px = 1.0 / Screen;
    float unit = Screen.y / 1080.0;
    vec3 c = vec3(0.0);
    if (Blur > 0.4) {
        // out of focus: every bright spot opens into a soft patch
        float sum = 0.0;
        for (int i = 0; i < 56; i++) {
            float t = float(i) * 2.399963 + 0.7 * hash(gl_FragCoord.xy * 0.173), k = sqrt((float(i) + 0.5) / 56.0) * Blur * unit;
            vec3 q = tone(uv + vec2(cos(t), sin(t)) * k * px);
            float w = 1.0 + 9.0 * pow(dot(q, vec3(0.333)), 3.0) * min(1.0, Blur * 0.2);
            c += q * w;
            sum += w;
        }
        c /= sum;
    } else c = tone(uv);
    fragColor = vec4(c, 1.0);
}
