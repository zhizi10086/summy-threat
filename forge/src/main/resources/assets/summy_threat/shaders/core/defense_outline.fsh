#version 150

uniform sampler2D MaskSampler;
uniform sampler2D DepthSampler;
out vec4 fragColor;

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    if (texelFetch(MaskSampler, pixel, 0).a > 0.5) {
        discard;
    }
    ivec2 limit = textureSize(MaskSampler, 0) - ivec2(1);
    float worldDepth = texelFetch(DepthSampler, pixel, 0).r;
    int nearest = 9;
    float nearestDepth = 2.0;
    vec3 bands = vec3(0.0);
    // 以最靠近的可见剪影像素为准，两个颜色占不同的像素带。
    for (int y = -2; y <= 2; ++y) {
        for (int x = -2; x <= 2; ++x) {
            int distance = x * x + y * y;
            if (distance == 0 || distance > 5 || distance > nearest) {
                continue;
            }
            ivec2 neighbor = clamp(pixel + ivec2(x, y), ivec2(0), limit);
            vec4 sampleMask = texelFetch(MaskSampler, neighbor, 0);
            if (sampleMask.a < 0.5) {
                continue;
            }
            float depth = texelFetch(DepthSampler, neighbor, 0).r;
            if (depth > worldDepth + 0.0000004 || (distance == nearest && depth >= nearestDepth)) {
                continue;
            }
            nearest = distance;
            nearestDepth = depth;
            bands = sampleMask.rgb;
        }
    }

    if (nearest <= 2 && bands.r > 0.0) {
        fragColor = vec4(vec3(244, 230, 176) / 255.0, bands.r);
    } else if (bands.g > 0.0 && ((bands.r > 0.0 && nearest <= 5) || nearest <= 2)) {
        fragColor = vec4(vec3(255, 114, 196) / 255.0, bands.g);
    } else if (nearest <= 2 && bands.b > 0.0) {
        fragColor = vec4(vec3(143, 211, 255) / 255.0, bands.b);
    } else {
        discard;
    }
}
