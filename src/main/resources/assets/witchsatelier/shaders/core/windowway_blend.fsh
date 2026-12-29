#version 150
uniform sampler2D Depth;
uniform sampler2D Prev;
uniform sampler2D PrevDepth;
uniform vec2 ScreenSize;
uniform mat4 InvViewProj;
uniform mat4 ToPrev;
uniform mat4 PrevViewProj;
uniform mat4 InvPrevViewProj;
uniform vec3 Center;
uniform vec3 Normal;
uniform float Radius;
uniform float Near;
uniform float Far;
out vec4 fragColor;

vec3 place(mat4 inv, vec2 uv, float depth) {
    vec4 q = inv * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    return q.xyz / q.w;
}

void main() {
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    float depth = texture(Depth, uv).r;
    bool sky = depth >= 0.999999;
    // the sky's direction from two points of the ray: the swing of her walk moves the ray off the eye
    vec3 p = sky ? normalize(place(InvViewProj, uv, 0.999) - place(InvViewProj, uv, 0.5)) * 1000.0 : place(InvViewProj, uv, depth);
    float dist = length(p);
    // the hand
    if (dist < 0.2) discard;
    vec3 q = (ToPrev * vec4(p, 1.0)).xyz;
    // only what was seen through the window: the rest of the last picture is the place she left
    float dn = dot(q, Normal);
    if (dn >= -1e-6) discard;
    float t = dot(Center, Normal) / dn;
    if (t <= 0.0 || t >= 1.0) discard;
    float hole = 1.0 - smoothstep(0.8, 1.0, length(q * t - Center) / Radius);
    if (hole <= 0.0) discard;
    vec4 clip = PrevViewProj * vec4(q, 1.0);
    if (clip.w <= 1e-4) discard;
    vec2 at = clip.xy / clip.w * 0.5 + 0.5;
    // a little outside the last picture its rim goes on: let go there, a frame of the new sky would show round it
    vec2 over = max(max(-at, at - 1.0), 0.0);
    float edge = 1.0 - smoothstep(0.03, 0.15, max(over.x, over.y));
    if (edge <= 0.0) discard;
    at = clamp(at, 0.001, 0.999);
    float was = texture(PrevDepth, at).r;
    float wasDist = was >= 0.999999 ? 1000.0 : length(place(InvPrevViewProj, at, was));
    // her hand was before it: what was beside the hand stands in, or its outline would show
    bool hand = wasDist < 0.2;
    for (int i = 0; i < 16 && wasDist < 0.2; i++) {
        at = mix(at, vec2(0.5), 0.08);
        was = texture(PrevDepth, at).r;
        wasDist = was >= 0.999999 ? 1000.0 : length(place(InvPrevViewProj, at, was));
    }
    if (wasDist < 0.2) discard;
    float far = smoothstep(24.0, 30.0, dist);
    if (far > 0.0) {
        // something near stood before the distance here in the last picture: the distance just above it stands in
        for (int i = 0; i < 12 && wasDist < 20.0 && at.y < 0.97; i++) {
            at.y += 0.025;
            was = texture(PrevDepth, at).r;
            wasDist = was >= 0.999999 ? 1000.0 : length(place(InvPrevViewProj, at, was));
        }
        if (wasDist < 20.0) discard;
    }
    // near by, only where the last picture shows the same thing; further off everything it shows stands for the distance
    float same = 1.0 - smoothstep(0.25, 0.6, abs(wasDist - length(q)) / (1.0 + 0.04 * dist));
    if (hand && wasDist < 20.0) same = 1.0;
    float a = hole * mix(Near * same, Far, far) * edge;
    if (a <= 0.002) discard;
    fragColor = vec4(texture(Prev, at).rgb, a);
}
