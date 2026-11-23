#version 150

uniform sampler2D MaskSampler;
uniform sampler2D DepthSampler;
uniform int BandWidth;
out vec4 fragColor;

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    if (BandWidth == 0 || texelFetch(MaskSampler, pixel, 0).a > 0.5) {
        discard;
    }
    ivec2 limit = textureSize(MaskSampler, 0) - ivec2(1);
    float worldDepth = texelFetch(DepthSampler, pixel, 0).r;
    int width = clamp(BandWidth, 2, 4);
    int outerWidth = width + 1;
    // 距离取整到最近一个像素圈，斜边不会比水平和竖直边缘更细。
    int mainRadiusSquared = width * (width + 1);
    int outerRadiusSquared = outerWidth * (outerWidth + 1);
    int nearest = outerRadiusSquared + 1;
    float nearestDepth = 2.0;
    vec3 bands = vec3(0.0);
    // 以最靠近的可见剪影像素为准，两个颜色占不同的像素带。
    for (int y = -outerWidth; y <= outerWidth; ++y) {
        for (int x = -outerWidth; x <= outerWidth; ++x) {
            int distance = x * x + y * y;
            if (distance == 0 || distance > outerRadiusSquared || distance > nearest) {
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

    if (nearest > outerRadiusSquared) {
        discard;
    }
    float strength = nearest <= mainRadiusSquared ? 1.0 : 0.25;
    int goldWidth = (width + 1) / 2;
    bool roseBand = bands.g > 0.0 && (bands.r == 0.0 || nearest > goldWidth * (goldWidth + 1));
    if (roseBand) {
        fragColor = vec4(vec3(255, 114, 196) / 255.0, bands.g * strength);
    } else if (bands.r > 0.0) {
        fragColor = vec4(vec3(244, 230, 176) / 255.0, bands.r * strength);
    } else if (bands.b > 0.0) {
        fragColor = vec4(vec3(143, 211, 255) / 255.0, bands.b * strength);
    } else {
        discard;
    }
}
