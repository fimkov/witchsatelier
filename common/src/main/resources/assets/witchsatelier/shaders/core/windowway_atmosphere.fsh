#version 150
uniform sampler2D Depth;
uniform vec2 ScreenSize;
uniform vec2 ScreenOrigin;
uniform mat4 InvViewProj;
uniform vec3 Eye;
uniform vec3 Center;
uniform vec3 Normal;
uniform float Radius;
uniform int Mode;
uniform vec3 SkyTop;
uniform vec3 SkyLow;
uniform vec3 Fog;
uniform vec3 FogRange;
uniform vec3 Grade;
out vec4 fragColor;
void main() {
    vec2 uv = (gl_FragCoord.xy - ScreenOrigin) / ScreenSize;
    float depth = texture(Depth, uv).r;
    vec4 farPoint = InvViewProj * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
    vec3 dir = farPoint.xyz / farPoint.w - Eye;
    float dn = dot(dir, Normal);
    if (abs(dn) < 1e-9) discard;
    float t = dot(Center - Eye, Normal) / dn;
    if (t <= 0.0 || length(Eye + dir * t - Center) > Radius) discard;
    float facing = sign(dot(Eye - Center, Normal));
    bool sky = depth >= 0.999999;
    vec3 p = vec3(0.0);
    if (!sky) {
        vec4 q = InvViewProj * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
        p = q.xyz / q.w;
        // in front of the disc: whatever stands there (the hand among it) is this place's own
        if (dot(p - Center, Normal) * facing > -0.01) discard;
    }
    if (Mode == 0) {
        if (sky) discard;
        fragColor = vec4(Grade, 1.0);
        return;
    }
    if (sky) {
        float up = clamp(normalize(dir).y * 2.2 + 0.15, 0.0, 1.0);
        fragColor = vec4(mix(SkyLow, SkyTop, up), 1.0);
        return;
    }
    float f = clamp((length(p - Eye) - FogRange.x) / max(1e-3, FogRange.y - FogRange.x), 0.0, 1.0) * FogRange.z;
    if (f <= 0.0) discard;
    fragColor = vec4(Fog, f);
}
