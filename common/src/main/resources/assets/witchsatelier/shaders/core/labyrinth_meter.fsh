#version 150
// How bright a shader pack has drawn what stands about the eye in the labyrinth, as one value that follows slowly (it is blended in).
uniform sampler2D Scene;
uniform sampler2D Depth;
uniform mat4 InvViewProj;
uniform float Rate;
out vec4 fragColor;

void main() {
    float sum = 0.0, all = 0.0;
    for (int x = 0; x < 20; x++) for (int y = 0; y < 12; y++) {
        vec2 uv = (vec2(float(x), float(y)) + 0.5) / vec2(20.0, 12.0);
        float depth = texture(Depth, uv).r;
        if (depth >= 0.999999) continue;
        vec4 q = InvViewProj * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
        float dist = length(q.xyz / q.w);
        if (dist < 0.6) continue;
        // what is near counts for more: the pack's own dark lies over what is far
        float k = 1.0 / (1.0 + dist / 40.0);
        sum += k * min(dot(texture(Scene, uv).rgb, vec3(0.3, 0.59, 0.11)), 0.8);
        all += k;
    }
    fragColor = all < 0.5 ? vec4(0.0) : vec4(sum / all, 0.0, 0.0, Rate);
}
