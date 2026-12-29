#version 150
// The mist of the way into the labyrinth, laid over the finished picture of the world by its depth: distance fog, a low mist
// that drifts, and wisps and banks that lie somewhere.
uniform sampler2D Scene;
uniform sampler2D Depth;
uniform sampler3D Grain;
uniform vec2 ScreenSize;
uniform mat4 InvViewProj;
uniform vec3 Walk;
uniform float Time;
uniform float Thick;
uniform float Sight;
uniform vec3 Low;
uniform vec3 Colour;
uniform vec2 Grade;
uniform float Hand;
uniform int Balls;
uniform vec4 Ball[8];
uniform vec2 BallKind[8];
uniform vec4 BallCut[8];
uniform int Boxes;
uniform vec3 BoxMid[2];
uniform vec3 BoxHalf[2];
uniform vec3 BoxIn[2];
uniform float BoxNear[2];
out vec4 fragColor;

vec3 place(vec2 uv, float depth) {
    vec4 q = InvViewProj * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    return q.xyz / q.w;
}

float hash(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

// smooth between random values, eight of them for one fetch
float noise(vec3 p) {
    vec3 i = floor(p), f = p - i;
    return textureLod(Grain, (i + f * f * (3.0 - 2.0 * f) + 0.5) / 32.0, 0.0).r;
}

float drift(vec3 at) {
    vec3 p = at * vec3(0.42, 0.75, 0.42) + vec3(Time * 0.16, -Time * 0.05, Time * 0.11);
    return 0.62 * noise(p) + 0.38 * noise(p * 2.3 + 7.0 + Time * 0.09);
}

void main() {
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    vec3 scene = texture(Scene, uv).rgb;
    float depth = texture(Depth, uv).r;
    vec3 to = depth >= 0.999999 ? normalize(place(uv, 0.999) - place(uv, 0.5)) * 300.0 : place(uv, depth);
    float dist = min(length(to), 300.0);
    vec3 ray = normalize(to);
    // close before a window full of mist there is nothing but the mist, however near its plane is or whatever lies behind that
    float whole = 0.0;
    for (int i = 0; i < Balls; i++) if (dot(BallCut[i].xyz, BallCut[i].xyz) > 0.5 && length(Ball[i].xyz) < Ball[i].w && dot(to, BallCut[i].xyz) < BallCut[i].w + 0.03)
        whole = max(whole, 1.0 - smoothstep(0.3, 0.7, -BallCut[i].w));
    // the hand, where a shader pack has drawn it into the picture
    if (dist < (whole > 0.0 ? 0.07 : 0.3)) {
        // and every pack lights it anew in another world: where nothing else is seen the mist about it says how bright it is
        if (Hand > 0.0) {
            vec4 all = vec4(0.0);
            for (int x = 0; x < 14; x++) for (int y = 0; y < 10; y++) {
                vec2 at = vec2(0.5 + (float(x) + 0.5) / 28.0, (float(y) + 0.5) / 20.0);
                if (length(place(at, texture(Depth, at).r)) < 0.3) all += vec4(texture(Scene, at).rgb, 1.0);
            }
            vec3 light = vec3(0.3, 0.59, 0.11);
            if (all.w > 2.0) scene *= mix(1.0, clamp(0.5 * dot(Colour, light) / max(dot(all.rgb / all.w, light), 0.01), 0.25, 4.0), Hand);
        }
        fragColor = vec4(scene, 1.0);
        return;
    }
    float grey = dot(scene, vec3(0.3, 0.59, 0.11));
    scene = mix(scene, vec3(grey), Grade.y) * Grade.x;

    float through = 1.0;
    vec3 mist = vec3(0.0);
    if (Thick > 0.0) {
        float sigma = 3.9 / Sight * Thick;
        float reach = min(dist, clamp(Sight * 1.4, 2.5, 36.0));
        float was = 0.25;
        for (int i = 1; i <= 9 && was < reach; i++) {
            float at = 0.25 + (reach - 0.25) * float(i * i) / 81.0, mid = 0.5 * (was + at);
            vec3 p = ray * mid;
            float n = drift(Walk + p), h = max(p.y + Low.z, 0.0);
            float tau = (sigma * (0.45 + 1.1 * n) + Low.x * exp(-h / Low.y) * smoothstep(0.12, 0.85, n) * 1.7) * (at - was);
            float left = exp(-tau);
            // paler above, where the light comes from
            mist += through * (1.0 - left) * Colour * (0.84 + 0.3 * n + 0.05 * clamp(ray.y, -1.0, 1.0));
            through *= left;
            was = at;
        }
        if (dist > reach) {
            float h = max(ray.y * 0.5 * (reach + min(dist, reach + 40.0)) + Low.z, 0.0);
            float left = exp(-(sigma * (dist - reach) + 0.5 * Low.x * exp(-h / Low.y) * min(dist - reach, 40.0)));
            mist += through * (1.0 - left) * Colour * (0.99 + 0.05 * ray.y);
            through *= left;
        }
    }
    for (int i = 0; i < Balls; i++) {
        // squashed or drawn out in height to a ball round the origin
        float up = BallKind[i].y, r = Ball[i].w;
        vec3 c = vec3(Ball[i].x, Ball[i].y / up, Ball[i].z), d = vec3(ray.x, ray.y / up, ray.z);
        float a = dot(d, d), b = dot(d, c), in2 = b * b - a * (dot(c, c) - r * r);
        if (in2 <= 0.0) continue;
        float s = sqrt(in2), from = max((b - s) / a, 0.2), till = min((b + s) / a, dist);
        if (till <= from) continue;
        float by = (till - from) / 8.0, tau = 0.0, had = 0.0, shade = 0.0;
        for (int k = 0; k < 8; k++) {
            vec3 p = ray * (from + by * (float(k) + 0.5));
            // a small one is of finer stuff, and frayed right to its middle
            float n = drift((Walk + p) * (r < 4.0 ? 3.4 : 1.5));
            vec3 q = vec3(p.x, p.y / up, p.z) - c;
            float e = 1.0 - dot(q, q) / (r * r);
            tau += (r < 4.0 ? e * smoothstep(0.0, 0.75, e * 1.5 - 1.5 * (1.0 - n) + 0.25) : e * e * smoothstep(0.15, 0.7, n + e * 0.35)) * by;
            // one that comes out of a window is only on this side of its wall
            tau -= dot(p, BallCut[i].xyz) < BallCut[i].w ? tau - had : 0.0;
            had = tau;
            shade += n / 8.0;
        }
        float left = exp(-tau * BallKind[i].x);
        scene = mix(Colour * (0.86 + 0.28 * shade), scene, left);
    }
    for (int i = 0; i < Boxes; i++) {
        vec3 inv = 1.0 / (ray + vec3(1e-6)), lo = (BoxMid[i] - BoxHalf[i]) * inv, hi = (BoxMid[i] + BoxHalf[i]) * inv;
        vec3 mn = min(lo, hi), mx = max(lo, hi);
        float from = max(max(mn.x, mn.y), max(mn.z, 0.2)), till = min(min(min(mx.x, mx.y), mx.z), dist);
        if (till <= from) continue;
        float by = (till - from) / 7.0, tau = 0.0, shade = 0.0, half_ = dot(abs(BoxIn[i]), BoxHalf[i]);
        for (int k = 0; k < 7; k++) {
            vec3 p = ray * (from + by * (float(k) + 0.5));
            float n = drift(Walk + p), deep = dot(p - BoxMid[i], BoxIn[i]) + half_;
            tau += smoothstep(-0.5, 9.0, deep + (n - 0.5) * 3.0) * (0.35 + 1.1 * n) * by;
            shade += n / 7.0;
        }
        float left = exp(-tau * 0.85 * BoxNear[i]);
        scene = mix(Colour * (0.86 + 0.28 * shade), scene, left);
    }
    vec3 out_ = mix(mist + through * scene, Colour * (0.97 + 0.05 * ray.y), whole);
    // the eye finds the steps of a slow gradient at once
    out_ += (hash(vec3(gl_FragCoord.xy, 1.0)) - 0.5) / 200.0;
    fragColor = vec4(out_, 1.0);
}
