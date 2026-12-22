uniform sampler2D VfxBackground;
uniform vec2 VfxPixel;

// 暗底保留原加色。亮底用光的强度逐渐替换背景，避免蓝天上多层光全部溢出为白。
// 原有烟雾和遮盖越实，能透进来的背景越少，不再重复压暗；白芯也不强行染色。
vec4 vfxGlow(vec3 emission, float cover) {
    float peak = max(emission.r, max(emission.g, emission.b));
    vec4 original = vec4(emission, cover);
    if (peak <= 0.0 || VfxPixel.x == 0.0) return original;
    vec3 bg = textureLod(VfxBackground, gl_FragCoord.xy * VfxPixel, 0.0).rgb;
    float value = dot(bg, vec3(.24, .64, .12));
    float weight = smoothstep(.40, .73, value) * (1.0 - clamp(cover, 0.0, 1.0));
    if (weight <= 0.0) return original;
    vec3 tint = emission / peak;
    tint *= .58 + .42 * tint;
    float opacity = 1.0 - exp(-1.85 * peak);
    return vec4(mix(emission, tint * opacity, weight), cover + weight * opacity);
}
