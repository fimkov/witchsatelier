#version 150
// The pale light of the labyrinth over the finished picture of a shader pack, which takes the place for the Nether and draws it black.
uniform sampler2D Scene;
uniform sampler2D Depth;
uniform sampler2D Meter;
uniform vec2 ScreenSize;
uniform mat4 InvViewProj;
uniform vec3 Colour;
uniform vec2 Haze;
uniform float Want;
uniform float Much;
out vec4 fragColor;

vec3 place(vec2 uv, float depth) {
    vec4 q = InvViewProj * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    return q.xyz / q.w;
}

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

void main() {
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    vec3 scene = texture(Scene, uv).rgb;
    float depth = texture(Depth, uv).r;
    float dist = depth >= 0.999999 ? 1.0e4 : length(place(uv, depth));
    // lifted from below, so that what is bright already does not burn out
    float gain = clamp(log(1.0 - Want) / log(1.0 - clamp(texelFetch(Meter, ivec2(0), 0).r, 0.02, 0.9)), 1.0, 5.0);
    vec3 lit = 1.0 - pow(1.0 - clamp(scene, 0.0, 1.0), vec3(gain));
    float far = clamp((dist - Haze.x) / (Haze.y - Haze.x), 0.0, 1.0);
    lit = mix(lit, Colour, far);
    lit += (hash(gl_FragCoord.xy) - 0.5) / 200.0;
    fragColor = vec4(mix(scene, lit, Much), 1.0);
}
