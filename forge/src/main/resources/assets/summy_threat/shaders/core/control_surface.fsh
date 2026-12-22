#version 150
#moj_import <summy_threat:vfx_background.glsl>
uniform sampler2D DepthSampler;
uniform mat4 InvClip;
uniform vec2 size;
uniform vec3 center, owner, touch, impact;
uniform vec4 TimeData, LightData, PowerData;
out vec4 fragColor;
#define tick TimeData.x
#define radius TimeData.y
#define guard TimeData.z
#define footHeight TimeData.w
#define field LightData.x
#define catchGlow LightData.y
#define hit LightData.z
#define chargeAmt LightData.w
#define power PowerData.x
#define warn PowerData.y
#define seal PowerData.z
#define pin PowerData.w
float bell(float x){return exp(-x*x);}
float cut(float a,float b,float x){return 1.-smoothstep(a,b,x);}
// 磁吸二稿：球膜相位独立于磁弧；正视内壁时保留薄纱和接地弧。
float sq(float x){return x*x;}
float ripple(vec3 q){return sin(q.x+sin(q.y)*1.13)+.58*cos(q.z+q.y*.7)+.38*sin(q.x*1.9-q.z+sin(q.x));}
// 同向运动的层间差速和经纬扰动。用三维坐标避免球面投影接缝。
vec4 film(vec3 n,vec3 r,float farSide,float fragment){
 float edge=1.-abs(dot(n,r));float u=tick*.024;float c=cos(u),s=sin(u);vec2 v=mat2(c,-s,s,c)*n.xz;
 float h=n.y;float east=v.x*.79+v.y*.61,polar=h*1.6+v.y*.19;
 float a=sin(6.*v.x+2.9*polar+.8*sin(5.*v.y+u))*.52+.35*sin(6.*v.y-4.*polar-.42*u);
 float b=.5+.5*sin(6.*polar-3.*east+2.1*a+u*.53);
 float w=0.,curl=0.,silk=0.;
 {
  vec3 f=vec3(7.*east+polar*12.+a,polar*14.3+v.y*4.-.66*u,v.x*4.2-v.y*8.+u*.61);
  float g=ripple(f+vec3(a,1.73*a,2.*a));
  float wave=polar*24.+east*4.+3.2*a+g*.98;
  float veil=.5+.5*sin(wave+.45*sin(wave*1.83+east*2.));
  float fiber=.5+.5*sin(wave*2.48+1.03*g+1.5*sin(f.x*2.+f.y));
  w=(.28+.72*b)*(.15+.85*veil)*(.38+.62*fiber);
  curl=pow(max(0.,g*.36+.21),2.)*(.25+.75*b);
  silk=pow(veil,6.)*pow(fiber,2.)*b;
 }
 float rim=pow(edge,2.3);float lip=pow(edge,13.);
 float hot=clamp(.5+.5*a,0.,1.);float band=.43+.57*b;
 float mask=.56+.44*smoothstep(.2,.88,abs(h));
 float bright=(.029+.055*rim+(.19*w+.11*curl)*mask)*(.7+.30*hot);
 float outline=(.13+.24*hot+.28*w)*rim+(.4+.35*b)*lip;
 float flare=bell(length(n*radius+center-touch)*1.9)*catchGlow;
 float startGlow=bell((h+1.-(tick-39.)*.35)*6.)*cut(44.,46.,tick)*smoothstep(39.,40.,tick);
 float inner=.18+.78*smoothstep(.15,.68,length((gl_FragCoord.xy-.5*size)/size.y));
 float att=field*mix(1.,.6,farSide)*mix(1.,.55*inner,guard)*smoothstep(.00,.085,fragment);
 float shade=clamp(att*(.056+rim*.12+w*.076),0.,.32);
 vec3 paint=vec3(.055,.96,.54)*(bright+outline*.72)+vec3(.42,1.,.64)*(.1*silk+.038*curl+lip*.46+flare*.48+startGlow*.21);
 paint+=vec3(.15,.37,.085)*rim*band;
 // 球内正视时轮廓项趋零。只从真实内壁交点补一层薄纱，保留落点与受击的原亮度。
 vec3 light=att*paint;
 if(guard>.0&&farSide>.5){
  float inside=smoothstep(.0,.48,radius-length(-center));
  float side=smoothstep(.095,.60,length((gl_FragCoord.xy-.5*size)/size.y));
  float depth=smoothstep(.0,.10,fragment);
  float facing=guard*inside*depth*field*(.14+.86*side);
  float glow=.024+.023*b+.104*w+.057*curl+.066*silk;
  float y=radius*h+footHeight;
  float hem=(.112*bell((y-.054)*36.)+.072*bell((y-.057)*5.8))*(.52+.48*b);
  float drift=bell((h-.35+.11*east+.12*a-.22*b)*8.)*(.014+.044*w);
  light+=facing*(vec3(.064,.99,.59)*(glow+drift)+vec3(.34,1.,.76)*hem);
  shade+=facing*(.042+.034*w+.016*b);
 }
 return vec4(light,shade);
}

// 反投影到相对眼点的世界空间。远近膜分别遮挡，预乘合成保留后方场景。
void main(){
 vec2 uv=gl_FragCoord.xy/size;
 float z=texture(DepthSampler,uv).r;
 vec4 q=InvClip*vec4(2.*uv-1.,z*2.-1.,1.);
 vec3 p=q.xyz/max(q.w,1.e-6),r=normalize(p),a=p-center;
 float d=z>=1.?1.e5:length(p);
 vec3 L=vec3(0.);float shade=0.;
 if(z<1.){
  float h=length(p-owner);
  if(radius>0.){
   float dist=length(a),rot=.63+.37*sin(a.x*1.66+a.z*1.44+tick*.115+.75*sin(a.z*2.-tick*.074));
   float light=power*.61*bell(h*1.41)+.14*warn*bell(dist*1.4);
   light+=chargeAmt*(.065*bell(dist*.38)+.09*bell(dist*1.15)+bell((dist-radius)*2.95)*(.037+.10*rot));
   L=vec3(.06,.91,.57)*(light+.36*catchGlow*bell(length(p-touch)*1.96))+vec3(1.,.61,.27)*hit*.74*bell(length(p-impact)*2.);
  }else{
   float dist=length(a.xz),edge=max(abs(a.x),abs(a.z));
   float ring=bell((dist-1.09)*3.)+.69*bell((edge-1.56)*3.6)*cut(1.56,2.1,edge);
   float body=cut(.58,.83,dist)*smoothstep(.02,.19,a.y)*cut(1.8,2.1,a.y);
   float rim=smoothstep(.06,.7,fwidth(d));
   L=vec3(.42,.19,.88)*power*(.85*bell(h*.74)+.11*bell(h*.31))+vec3(1.,.53,.18)*power*power*.72*bell(h*1.2);
   L+=vec3(.57,.33,1.)*(warn*.18*bell(length(a-vec3(0.,1.,0.)))+seal*(.14*ring*bell(a.y*1.7)+.15*bell(dist*.79)*bell(a.y*.8))+hit*.56*bell(length(a-vec3(0.,1.26,0.))*.78));
   L+=vec3(.68,.52,1.)*body*(.16+.75*rim)*(seal*.61+warn*.72+pin*.3);
  }
 }
 float span=dot(center,r),dis=radius*radius-dot(center,center)+span*span;
 if(dis>=0.&&field>.0001){
  for(int i=0;i<2;i++){
   float x=span+(i==0?1.:-1.)*sqrt(dis);
   if(x<.075||x>d+.004)continue;
   vec4 layer=film((r*x-center)/radius,r,float(1-i),d-x);
   L=L*(1.-layer.a)+layer.rgb; shade=shade*(1.-layer.a)+layer.a;
  }
 }
 fragColor=vfxGlow(L,shade);
}
