#version 150
uniform sampler2D Depth;
uniform vec2 ScreenSize;
uniform vec2 ScreenOrigin;
uniform mat4 ProjMat;
uniform float PixelSlack;
// the sky as the game draws it, worked out for each pixel from the way it looks: its colour overhead and the fog's at
// the horizon (measured against the plain renderer's own sky, so the hole shows the same sky as round it)
uniform mat4 InvViewProj;
uniform vec3 SkyTop;
uniform vec3 SkyLow;
in vec4 tint;
out vec4 fragColor;
// Wherever the disc is the nearest thing on screen, the depth goes back to the far plane and the colour to the sky, so
// the far side can be drawn into the hole; see FarSide.PunchProgram.
float eyeDistance(float depth) {
    float a = -ProjMat[2][2] / ProjMat[2][3];
    return ProjMat[3][2] / (depth * 2.0 - 1.0 + a);
}
void main() {
    float stored = texture(Depth, (gl_FragCoord.xy - ScreenOrigin) / ScreenSize).r;
    float disc = eyeDistance(gl_FragCoord.z);
    float slack = 0.01 + PixelSlack * fwidth(disc) + 8.0 * disc * disc / abs(ProjMat[3][2]) / 16777216.0;
    if (stored < gl_FragCoord.z && eyeDistance(stored) < disc - slack) discard;
    vec2 uv = (gl_FragCoord.xy - ScreenOrigin) / ScreenSize;
    vec4 a = InvViewProj * vec4(uv * 2.0 - 1.0, -1.0, 1.0);
    vec4 b = InvViewProj * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
    vec3 dir = normalize(b.xyz / b.w - a.xyz / a.w);
    fragColor = vec4(mix(SkyLow, SkyTop, smoothstep(0.05, 0.25, dir.y)), 1.0);
    gl_FragDepth = 1.0;
}
