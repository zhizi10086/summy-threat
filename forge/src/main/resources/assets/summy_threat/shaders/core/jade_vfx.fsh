#version 150
#moj_import <summy_threat:vfx_background.glsl>
uniform sampler2D DepthSampler;
uniform mat4 InvProjMat;
uniform vec3 FootView;
uniform vec3 UpView;
uniform vec2 ScreenSize;
uniform float PixelWorldScale;
uniform float BeamHeight;
uniform float Time;
uniform float Opacity;
uniform float Impact;
uniform float Progress;
uniform float Guard;
uniform float Pre;
uniform float Fire;
uniform float Warning;
uniform float Fading;
uniform float FadeElapsed;
uniform float ShowBeam;
uniform float ShowOrb;
uniform vec3 EastView;
uniform vec3 TargetDelta;
uniform vec2 GroundY;
uniform float Front;
uniform float Lateral;
uniform float Pulse;
uniform float ShowGround;
out vec4 fragColor;

const vec3 jade = vec3(0.14, 1.0, 0.46);
const vec3 mint = vec3(0.29, 1.0, 0.78);
const vec3 ivory = vec3(0.94, 1.0, 0.83);
const vec3 grass = vec3(0.45, 1.0, 0.18);
float bell(float x) { return exp(-x * x); }
float cut(float a, float b, float x) { return 1.0 - smoothstep(a, b, x); }
float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}
float releaseAt(float y) { return 0.84 + (BeamHeight - clamp(y, 0.0, BeamHeight)) * 0.434; }
float unravel(float y, float elapsed) {
    float phase = elapsed - releaseAt(y) + 0.26 * sin(7.1 * y) + 0.13 * sin(y * 19.6);
    return cut(-0.37, 0.77, phase);
}
float fissure(vec2 p, float elapsed) {
    vec2 cell = floor(p);
    float first = 10.0;
    float second = 10.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 index = cell + vec2(float(x), float(y));
            vec2 delta = vec2(float(x), float(y)) + 0.14
                    + 0.72 * vec2(hash21(index + 3.0), hash21(index + 53.0)) - fract(p);
            float d = dot(delta, delta);
            if (d < first) { second = first; first = d; }
            else if (d < second) { second = d; }
        }
    }
    float gap = second - first;
    return mix(1.0, smoothstep(0.014 + 0.27 * elapsed * elapsed,
            0.068 + 0.27 * elapsed * elapsed, gap), smoothstep(0.0, 0.34, elapsed));
}

// 分别绘制目标脚下的四方刻纹与实际落点，外晕不作判定提示。
float ring(float r,float x,float w,float aa){return 1.-smoothstep(w,w+aa,abs(r-x));}
vec3 seal(vec2 a,vec2 b,float lit,float aa,vec2 mask){
 float r=length(a),z=length(b);vec2 p=abs(a);float u=max(p.x,p.y),v=min(p.x,p.y);
 float aim=.43*ring(r,.608,.009,aa)*smoothstep(.052,.11,v)+.64*ring(r,.556,.012,aa)*cut(.127,.176,v);
 float diamonds=abs(u-.64)+v;
 aim+=ring(diamonds,.088,.016,aa)+.7*cut(.02,.026+aa,diamonds);
 float close=.83-.32*Progress;
 aim+=(1.-lit)*(.72*ring(r,close,.01,aa)+.6*ring(u-v*.7,close,.018,aa)*cut(.078,.105,v));
 vec2 mark=abs(b);float side=max(mark.x,mark.y),along=min(mark.x,mark.y);
 float burn=ring(z,.4,.011,aa)*(.54+.4*lit)+.6*ring(z,.353,.005,aa)*cut(.09,.14,along);
 burn+=ring(side,.4,.014,aa)*smoothstep(.245,.30,along)*cut(.385,.41,along);
 return mask.x*mint*aim*.86+mask.y*mix(grass,ivory,.29)*burn*.87;
}

void main() {
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    vec2 ndc = uv * 2.0 - 1.0;
    vec4 farPoint = InvProjMat * vec4(ndc, 1.0, 1.0);
    vec3 ray = normalize(farPoint.xyz / max(abs(farPoint.w), 0.00001));
    float rawDepth = texture(DepthSampler, uv).r;
    float sceneDistance = 1.0e6;
    if (rawDepth < 0.999999) {
        vec4 scenePoint = InvProjMat * vec4(ndc, rawDepth * 2.0 - 1.0, 1.0);
        vec3 sceneView = scenePoint.xyz / max(abs(scenePoint.w), 0.00001);
        sceneDistance = max(0.0, dot(sceneView, ray));
    }

    vec3 axis = normalize(UpView);
    float active = 1.0 - Warning;
    float pre = Pre;
    float energy = mix(0.16 + 0.24 * Progress + 0.12 * pre,
            1.0 + 0.26 * Impact + 0.31 * Fire, active);
    float time = Time;
    vec3 light = vec3(0.0);

    // 将同帧深度反投影到柱脚局部世界坐标。两种地印独立按落地高度裁切，墙面不接印。
    vec3 surface = ray * sceneDistance - FootView;
    vec3 normal = cross(dFdx(surface), dFdy(surface));
    float down = -dot(axis, ray);
    if (ShowGround > .5 && down > .001 && rawDepth < .999999
            && dot(normal, axis) > .75 * length(normal)) {
        vec3 p = vec3(dot(surface, EastView), dot(surface, axis), dot(surface, cross(EastView, axis)));
        vec2 mask = 1.0 - step(vec2(.012), abs(p.y - GroundY));
        vec2 toTarget = p.xz - TargetDelta.xz;
        float dz = length(p.xz);
        if (min(dz, length(toTarget)) < 1.55) {
            float aa = clamp(.8 * PixelWorldScale * sceneDistance / max(.22, down), .0005, .048);
            light += cut(.0, 2.65, FadeElapsed) * seal(toTarget, p.xz, active, aa, mask);
            float spokes = .57 + .43*cos(atan(p.z, p.x)*9.0 + time*.29 + dz*3.6);
            light += mask.y * cut(5.46, 8.26, FadeElapsed) * energy * (ivory*.67*bell(dz/.245)
                    + jade*.27*bell(dz/.49) + grass*.18*spokes*bell(dz/.62));
            light += mask.y * Pulse*.58*mint*ring(dz,.18+1.25*(1.0-Pulse),.012,aa);
        }
    }

    // 逐像素求相机射线到有限竖轴的最近点，保持 HTML 中五层横截面剖面的含义。
    if (ShowBeam > 0.5) {
        float rayAxis = dot(ray, axis);
        float rayFoot = dot(ray, FootView);
        float axisFoot = dot(axis, FootView);
        float denominator = max(0.0001, 1.0 - rayAxis * rayAxis);
        float h = clamp((rayAxis * rayFoot - axisFoot) / denominator, 0.0, BeamHeight);
        vec3 axisPoint = FootView + axis * h;
        float alongRay = max(0.0, dot(axisPoint, ray));
        float distanceToAxis = length(axisPoint - ray * alongRay);
        float show = smoothstep(0.025, 0.105, alongRay);
        if (alongRay > sceneDistance + 0.035) show = 0.0;
        if (alongRay > 0.0 && distanceToAxis < 2.25 && show > 0.0) {
            float trail = (BeamHeight - h) * 0.78 - time * 0.286;
            float flow = fract(trail);
            float bump = bell((flow - 0.64) / 0.115);
            float edge = 0.5 + 0.5 * sin(12.0 * h + time * 3.83
                    + 1.1 * sin(time * 0.83 + h * 4.1));
            float ripple = 0.94 + 0.049 * sin(h * 16.0 + time * 2.95)
                    + 0.046 * sin(h * 6.5 + time * 1.93);
            float nearFade = 1.0 - Guard * cut(0.21, 2.15, alongRay);
            float width = mix(0.015 + 0.023 * Progress,
                    0.074 + 0.015 * Impact + 0.016 * Fire, active) * ripple;
            width *= mix(0.24, 1.0, nearFade) * (1.0 + 0.17 * edge + 0.13 * bump);
            float aa = max(0.001, alongRay * PixelWorldScale);
            float core = 1.0 - smoothstep(0.42 * width, width + aa * 1.5, distanceToAxis);
            float thin = bell(distanceToAxis / (width * 1.72 + aa));
            float bodyGlow = bell(distanceToAxis / (0.12 + width * 1.36 + 0.045 * bump));
            float radiance = bell(distanceToAxis / 0.49) * (0.88 + 0.12 * sin(trail * 3.14159));
            float drift = bell((distanceToAxis - 0.114 - 0.034 * sin(h * 4.7 + time * 1.63))
                    / (0.014 + aa)) * (0.15 + 0.85 * bump);
            vec3 column = ivory * (1.38 * core) + grass * (0.23 * thin) + mint * (0.49 * thin)
                    + jade * (0.34 * bodyGlow + 0.105 * radiance + 0.09 * drift);
            column += mint * (0.18 * bump * bodyGlow);
            if (Fading > 0.5) {
                float keep = unravel(h, FadeElapsed);
                column *= keep * (1.0 - 0.26 * smoothstep(0.02, 1.3, FadeElapsed));
                column += mint * 0.23 * bell(distanceToAxis / 0.22)
                        * bell((FadeElapsed - releaseAt(h)) / 0.33) * keep;
            }
            light += show * energy * column * (0.15 + 0.85 * nearFade);
        }
    }

    // 光球按 HTML 的相机径向坐标绘制：紧凑亮核、双向十字星芒和七瓣外冠独立分层。
    if (ShowOrb > 0.5) {
        vec3 orb = FootView + axis * BeamHeight;
        float alongRay = dot(orb, ray);
        vec3 off = orb - ray * alongRay;
        if (alongRay > 0.1 && alongRay < sceneDistance + 0.065) {
            vec2 radial = off.xy;
            float radius = mix(0.093 + 0.085 * Progress, 0.27 + 0.033 * Impact, active)
                    * (1.0 + 0.045 * sin(time * 0.69));
            float m = length(off) / max(0.001, radius);
            float glint = bell(radial.y / 0.034) * bell(radial.x / (radius * 3.9))
                    + bell(radial.x / 0.025) * bell(radial.y / (radius * 1.9)) * 0.42;
            float corona = bell((m - 1.23) / 0.11)
                    * (0.55 + 0.45 * cos(atan(radial.y, radial.x) * 7.0 - time * 0.38));
            float spark = 0.39 + 0.21 * Progress + 0.30 * active + 0.21 * pre + 0.23 * Fire + 0.17 * Impact;
            if (Fading > 0.5) {
                float surface = cut(1.02, 1.54, m);
                float crack = m < 1.54 && FadeElapsed < 1.8
                        ? fissure(radial * 7.5 + 4.12, FadeElapsed) : 1.0;
                spark *= mix(cut(0.0, 2.15, FadeElapsed),
                        crack * cut(0.44, 1.5, FadeElapsed), surface);
                glint *= cut(0.0, 0.53, FadeElapsed);
                corona *= cut(0.04, 0.93, FadeElapsed);
            }
            light += spark * (ivory * (1.34 * bell(m / 0.76) + 0.46 * glint)
                    + grass * (0.48 * bell(m / 1.43))
                    + jade * (0.40 * bell(m / 2.0) + 0.21 * bell(m / 3.6) + 0.08 * bell(m / 6.7))
                    + mint * (0.45 * corona));
        }
    }

 // 只在接触检查成功时加边缘闪光。第一人称保留中间大部分视野。
 if(Front>.5 && ShowGround > .5){float margin=length((uv-.5)*vec2(1.51,1.));float close=cut(.23,.92,length(TargetDelta));
  // 脚下和正上方都在玩家视野之外：用两侧下行光丝指示来向，中央留空。
  float side=abs(uv.x-.5)*2.,lateral=clamp(Lateral,-1.,1.);
  float cue=(.24+.72*close)*(.29+.55*Progress)*(1.+.62*lateral*sign(uv.x-.5))*(1.-.48*Guard);
  float fringe=smoothstep(.57,.99,side)*(.21+.79*uv.y*uv.y);
  float sliver=0.;for(int i=0;i<5;i++){
   float k=float(i),u=fract(time*(.038+.005*k)+k*.412+step(.5,uv.x)*.26);
   float loc=.77+.215*hash21(vec2(k,24.))+(.50-uv.y)*(.025+.038*k);
   float seg=uv.y-(1.45-1.96*u),b=bell((seg-.05)/.21);
   sliver+=b*(bell((side-loc)/.0034)*.64+.26*bell((side-loc)/.028));
  }
  float throb=.75+.25*cos(time*1.25664);
  light+=cut(0.,2.5,FadeElapsed)*jade*(.11*energy*close+.26*Impact+.06*pre)*(1.3-.3*Guard)*smoothstep(.24,.92,margin);
  light+=cut(0.,2.5,FadeElapsed)*cue*(.17*mint*fringe*throb+mix(mint,grass,.32)*sliver*(.61+.26*throb)*smoothstep(.48,.7,side));
 }
    fragColor = vfxGlow(light * Opacity, 0.0);
}