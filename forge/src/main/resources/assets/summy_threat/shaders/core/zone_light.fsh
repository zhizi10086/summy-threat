#version 150
// 天穹三稿与提速轮盘共用真实场心和世界深度，不读取场景颜色。
uniform sampler2D DepthSampler;
uniform mat4 InvClip;
uniform vec3 center;
uniform vec2 size;
uniform float kind, age, outer, inner, angle, start, level, gain, ease, chargeIn, lite, front, guard;
uniform float wind, drawSafe, drawOuter, seal, releaseArc, drain, flow, locked;
out vec4 frag;
const float PI = 3.14159265;
float bell(float x){return exp(-x*x);}
float sat(float x){return clamp(x,0.,1.);}
float fall(float lo,float hi,float x){return 1.-smoothstep(lo,hi,x);}
float hash(vec2 p){vec3 a=fract(p.xyx*vec3(.1031,.103,.0973));a+=dot(a,a.yzx+33.33);return fract((a.x+a.y)*a.z);}
float noise(vec2 p){vec2 f=fract(p);f=f*f*(3.-2.*f);vec2 i=floor(p);return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),mix(hash(i+vec2(0,1)),hash(i+1.),f.x),f.y);}
mat2 rot(float t){float c=cos(t),s=sin(t);return mat2(c,s,-s,c);}
float dust(vec2 p){return .62*noise(p)+.27*noise(rot(.84)*p*2.1+5.4)+.11*noise(rot(-.48)*p*4.53-7.1);}
float stroke(float d,float w,float aa){return bell(d/max(w,aa)) * min(1.,w/max(aa,.0001));}
vec3 inward(vec2 p,float r,float aa){
  if (r<inner || r>outer) discard;
  float u=(r-inner)/max(.0001,outer-inner), x=r-inner, y=outer-r;
  vec2 unit=p/max(r,.001);
  float az=r<.00001?0.:atan(unit.y,unit.x);
  vec2 ed=rot(-wind)*unit;
  float ta=ed.x*ed.x-ed.y*ed.y;
  float cyanPatch=.56+.44*pow(abs(ta),4.);
  vec3 ice=vec3(.21,.91,.93), honey=vec3(1.,.54,.158), gold=vec3(1.,.80,.47);
  // 三个起笔点各描 120°。以弧长控制亮梢，内外圈错时，预备期始终保留准确的细边。
  float arc=fract((-az-PI*.5)*3./(2.*PI)+1.);
  float safeArc=fract(arc+.5);
  float pen=1.-smoothstep(drawOuter-.007,drawOuter+.007,arc);
  float penIn=1.-smoothstep(drawSafe-.01,drawSafe+.01,safeArc);
  float tip=bell((arc-drawOuter+.012)/.032)*smoothstep(0.,.06,drawOuter)*fall(.94,1.,drawOuter);
  float tipIn=bell((safeArc-drawSafe+.02)/.058)*smoothstep(0.,.1,drawSafe)*fall(.93,1.,drawSafe);
  float dissolve=releaseArc*(1.12+.07*sin(57.*az+age*.28)+.045*sin(29.*az));
  float leave=smoothstep(dissolve-.016,dissolve+.016,arc);
  float leaveIn=smoothstep(dissolve-.025,dissolve+.025,safeArc);
  float endtip=bell((arc-dissolve)/.036)*smoothstep(0.,.07,releaseArc)*fall(.79,1.,releaseArc);
  float edgeLine=stroke(y-.072,.067,aa),fineEdge=stroke(x-.073,.074,aa);
  float softness=1.-.66*drain;
  // 预备时为单线和三组开口，待三道锁扣合拢才形成完整外轨。内层断弧与内向刻齿常驻到停判。
  float seam=min(arc,1.-arc);
  float catchUp=smoothstep(.038*(1.-seal)-.002,.038*(1.-seal)+.002,seam);
  float socket=abs(fract(arc*4.+.5)-.5)*outer*.5235988;
  float relief=clamp((outer-inner)/7.,.3,1.);
  float rise=y/relief;
  float key=stroke(rise-.46,.043,aa)*smoothstep(.40,.62,socket);
  float notch=stroke(rise+.98*socket-.94,.067,aa)*fall(.47,.53,socket);
  float tooth=stroke(rise+.76*socket-.69,.068,aa)*fall(.22,.29,socket);
  float guide=bell(y/.33)*.085;
  vec3 rim=ice*(fineEdge*(.21+.63*penIn)+bell(x/.30)*.18*penIn)*(.8+.2*cyanPatch)*leaveIn*softness;
  rim+=gold*edgeLine*(.16+.39*pen*catchUp+.24*locked)*leave*softness;
  rim+=honey*(guide*pen+.13*bell((rise-.24)/.43)*locked)*leave*softness;
  float lid=(smoothstep(.04,.97,seal)*.31+.69*locked)*fall(.0,.06,releaseArc);
  float corners=stroke(abs(rise-.46)+socket-.38,.06,aa)*fall(.43,.5,socket);
  float lockMarks=(locked>.5 ? notch*.85+tooth*.58 : corners*.50*pen*seal*fall(.0,.06,releaseArc));
  rim+=mix(honey,gold,.55)*(key*lid*.58+lockMarks)*leave*softness;
  if(lite<.5){
    rim+=vec3(1.,.92,.72)*(tip+.51*endtip)*(1.48*bell((y-.08)/.16)+.41*bell(y/.71));
    rim+=vec3(.78,1.,1.)*tipIn*(1.18*bell((x-.09)/.15)+.32*bell(x/.63));
  }
  if(flow<.001)return rim;
  // 同一极坐标流场中的三条主旋臂、断续细纹与贴地薄雾，避开角度接缝。
  float spiral=2.10*log(max(.05,r/outer)) + wind;
  vec2 arm=rot(-spiral)*unit;
  float advect=r+age*.133;
  float broad=dust(arm*2.65+advect*.21);
  float streams=noise(vec2(arm.x*4.3,arm.y*3.5)+advect*.65+1.28*broad);
  float tide=atan(arm.y,arm.x)*3.+(broad-.5)*2.5+.19*(streams-.5);
  float mainLobe=pow(max(0.,.5+.5*cos(tide)),3.4);
  float smoke=pow(max(0.,.5+.5*cos(tide+.85+streams*.8)),1.7);
  float seed=sin(tide*2.+1.2*broad+streams*.5);
  float hot=.33+.72*smoothstep(.23,.77,broad*.55+streams*.65);
  float fade=smoothstep(.035,.48,x)*smoothstep(.05,1.67,y);
  float depth=pow(max(0.,1.-u),.64);
  vec3 col=honey*(.023+.045*smoke+.083*mainLobe)*fade*hot;
  if(lite>.5)return rim+flow*(col+honey*fade*.14*mainLobe*hot);
  float strand=dust(vec2(arm.x*6.,arm.y*6.)+advect*1.24+1.37*broad);
  float lace=tide+.72*(strand-.5)+.41*(streams-.5);
  float ridge=abs(sin(lace*.5))*2.;
  float thin=abs(sin(lace*2.+.94*sin(advect*.53)));
  float line=stroke(ridge,.068,aa*.46)+.4*stroke(ridge-.29,.039,aa*.39);
  float slips=stroke(seed+.46*(strand-.46),.095,aa*.9)*mainLobe;
  float thread=stroke(thin,.095,aa*.9)*(.18+mainLobe*.82);
  vec3 ember=mix(vec3(.85,.28,.09),vec3(1.,.77,.34),sat(depth*.71+strand*.62));
  col+=fade*hot*(ember*(.22*mainLobe*(.32+strand*1.1)+.115*smoke*strand+.14*thread+.09*slips)
          +gold*line*(.29+.39*depth)*smoothstep(.18,.71,streams*.45+strand*.65));
  col+=honey*bell((x-.55)/.55)*(.045+.15*cyanPatch*streams) * smoothstep(.1,.45,x);
  return rim+flow*col*fall(.86,1.1,drain+.34*u);
}
vec3 detonation(vec2 p,float r,float aa){
  if(r>outer)discard;
  vec2 q=rot(-angle)*p;
  float a=r<.00001?0.:atan(q.y,q.x), side=(q.x-abs(q.y))*.70710678;
  float h=outer-r, u=r/outer;
  vec3 metal=vec3(.90,.57,.27), warm=vec3(1.,.78,.46), iris=vec3(.56,.32,.95), pearl=vec3(.90,.78,1.);
  float seam=abs(abs(q.x)-abs(q.y))*.70710678;
  float base=(stroke(h-.055,.063,aa)*.35+stroke(seam,.047,aa)*.32)*smoothstep(.25,1.,r);
  vec3 c=metal*base*ease;
  if(side<0.)return c;
  float f=clamp(a/(PI*.25),-1.,1.);
  float inwardMask=smoothstep(0.,.29,side)*smoothstep(.0,.47,h);
  float edge=stroke(side-.08,.068,aa)+stroke(h-.095,.076,aa);
  float charge=sat(1.+start/5.);
  float noiseR=dust(vec2(u*3.7-age*.038, f*3.1+2.7));
  float folds=sin(f*15.3+u*2.8+noiseR*2.4)+.35*sin(f*22.5-u*8.3+1.8*noiseR);
  float gauze=pow(.5+.5*cos(f*22.5+noiseR*4.3+u*3.6),2.);
  float fine=stroke(folds,.13,aa*.78);
  float flick=stroke(folds-.36,.065,aa*.54);
  float breathing=.70+.3*sin(age*.24-12.*u+f*4.7);
  if(start<0.){
    // 预闪落在向外游动的纹脉和边线，保留地砖和暗部。
    float glint=pow(.5+.5*cos(12.*u-age*.32+f*2.4),4.);
    float glow=(.56+level*.32)*(.55+.45*chargeIn);
    c+=warm*edge*glow*.81+iris*(bell(side/.42)+bell(h/.46))*.16;
    c+=chargeIn*inwardMask*(iris*(.055+.095*gauze+.08*noiseR)+warm*fine*.16*breathing)*(.68+.49*level);
    if(lite<.5)c+=chargeIn*inwardMask*(pearl*(.21+.18*charge)*fine*(.24+.76*glint)+iris*flick*.18+iris*.14*gauze*glint)*(.52+level*.51);
    return c;
  }
  // 短促根部、前推的折光膜和尾端分离的光脉；判定时钟独立。
  float wave=front+.13*max(0.,start-5.1)-u+.036*(noiseR-.5)+.024*folds;
  float approach=smoothstep(-.11,.055,wave);
  float tail=fall(.055,.75,wave)*approach;
  float pulse=bell(wave/.098);
  float narrow=bell(wave/.031);
  float burn=fall(0.,1.7,start)*bell(r/2.7);
  float ghost=fall(3.5,8.35,start)*approach;
  float release=fall(2.85,4.,start);
  vec3 flame=mix(iris,pearl,sat(.5*gauze+.23*folds+.61*pulse));
  float brightSide=bell(side/.35)+bell(h/.38);
  c+=warm*edge*(.47+.30*approach)*release + iris*brightSide*.17*release;
  c+=inwardMask*(vec3(1.,.58,.91)*burn*1.09 + iris*(.044+.076*gauze)*release + flame*tail*(.094+.21*gauze+.17*noiseR)
    +flame*pulse*(.19+.37*gauze)+pearl*narrow*(.044+.21*noiseR));
  if(lite<.5){
    float lace=sin(f*36.+3.2*noiseR+u*6.1-.12*age);
    float crack=stroke(lace,.093,aa*1.02);
    c+=inwardMask*(pearl*(.58*fine+.33*flick)*(.70*tail+.40*ghost+.45*pulse)
       +vec3(.44,.73,1.)*crack*tail*.33 + vec3(1.,.40,.64)*bell((wave+.025)/.086)*gauze*.16);
  }
  return c;
}
void main(){
  vec2 uv=gl_FragCoord.xy/size;
  vec4 q=InvClip*vec4(uv*2.-1.,texture(DepthSampler,uv).r*2.-1.,1.);
  vec3 world=q.xyz/max(.000001,q.w);
  vec3 ray=normalize(world);
  if(ray.y>=-.0001)discard;
  float d=(center.y+.039)/ray.y;
  vec2 p=(ray*d-center).xz;
  float r=length(p), px=max(.01,.45*fwidth(r));
  if(d<=0.||d>length(world)+.009||r>outer)discard;
  vec3 value=kind<.5?inward(p,r,px):detonation(p,r,px);
  float keep=guard>.5?.43+.36*smoothstep(.45,5.5,d):1.;
  vec3 rgb=value*gain*keep;
  frag=vec4(rgb/(1.+.39*rgb),0.);
}
