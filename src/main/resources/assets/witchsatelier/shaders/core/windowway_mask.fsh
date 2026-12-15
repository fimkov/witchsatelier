#version 150
uniform sampler2D Depth;
uniform vec2 ScreenSize;
uniform vec2 ScreenOrigin;
uniform mat4 InvViewProj;
uniform vec3 Eye;
uniform vec3 Center;
uniform vec3 Normal;
uniform float Radius;
uniform int Restore;
out vec4 fragColor;
void main() {
    vec2 uv = (gl_FragCoord.xy - ScreenOrigin) / ScreenSize;
    vec4 far = InvViewProj * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
    vec3 d = far.xyz / far.w - Eye;
    float dn = dot(d, Normal);
    if (abs(dn) > 1e-9) {
        float t = dot(Center - Eye, Normal) / dn;
        if (t > 0.0 && length(Eye + d * t - Center) < Radius) discard;
    }
    gl_FragDepth = Restore == 1 ? texture(Depth, uv).r : 0.0;
    fragColor = vec4(0.0);
}
