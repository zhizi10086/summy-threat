#version 150
#moj_import <summy_threat:vfx_background.glsl>
in vec2 strokeCoord;
in vec4 tone;
flat in int kind;
out vec4 fragColor;
float bell(float x) { return exp(-x*x); }
float cut(float a, float b, float x) { return 1.0 - smoothstep(a,b,x); }
void main() {
    float x = strokeCoord.x, y = strokeCoord.y;
    vec2 q = vec2(x * 2.0 - 1.0, y);
    float g = bell(y * 2.38) * smoothstep(0.0, .18, min(x, 1.0 - x));
    if (kind == 1) g = bell(y * 1.85 / (.09 + .91*x)) * smoothstep(.02,.68,x) * cut(.8,1.0,x);
    else if (kind == 2) g = cut(.32,1.0,max(abs(q.x),abs(q.y)));
    else if (kind == 3) {
        float noise = fract(sin(dot(floor(q * 13.0), vec2(91.7, 143.3))) * 43758.5453);
        g = bell(length(q)*1.84) * (.52 + .48 * noise) * cut(.84,1.0,max(abs(q.x),abs(q.y)));
    }
    else if (kind == 5) {
        // 不对称棱线和斜切面随晶片旋转，中心与边缘分开提亮。
        float edge = min(x / .32, (1.0 - x) / .68) - abs(y + .22*x - .10);
        float facet = smoothstep(-.04, .02, y + .41*x - .18);
        g = smoothstep(-.08,.045,edge) * (.46 + .36*facet + .56*cut(0.0,.135,edge));
    }
    fragColor = vfxGlow(tone.rgb * tone.a * (2.0 * g), 0.0);
}
