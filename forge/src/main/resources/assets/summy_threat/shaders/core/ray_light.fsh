#version 150
uniform sampler2D DepthSampler;
uniform mat4 InvClip,ClipMatrix;
uniform vec2 size;
uniform vec3 origin,goal,rt,up,fw,normal;
uniform vec4 Params,View,Touch0,Touch1,Touch2,Touch3;
#define age Params.x
#define charge Params.y
#define verdict Params.z
#define lens Params.w
#define front View.x
#define guard View.y
#define day View.z
#define wall View.w
const vec3 eye=vec3(0.);
#define core (mix(vec3(255.,252.,225.),vec3(255.,246.,222.),verdict)/255.)
#define hue (mix(vec3(255.,224.,90.),vec3(255.,170.,50.),verdict)/255.)
#define outer (mix(vec3(255.,172.,40.),vec3(255.,84.,27.),verdict)/255.)
out vec4 result;
float hash(vec2 p){vec3 a=fract(p.xyx*vec3(.1031,.1030,.0973));a+=dot(a,a.yzx+33.33);return fract((a.x+a.y)*a.z);}
float bell(float x){return exp(-x*x);}
float cut(float a,float b,float x){return 1.-smoothstep(a,b,x);}
// 取观察射线与有限线段的最近点，光核与装饰共用真实的截断端点。
vec3 closest(vec3 r,vec3 v,float depth,bool hitFace){
 vec3 p=origin-eye;float b=dot(r,v),k=dot(r,p);
 float t=clamp((b*k-dot(v,p))/max(1.e-6,dot(v,v)-b*b),0.,1.);
 // 临近视点时取截面，避免最近点退到眼后。均衡模式压缩角宽而保留连续的入射核心。
 if(b<-.001)t=min(t,clamp((k-.14)/(-b),0.,1.));
 vec3 d=p+v*t;float h=dot(r,d);
 // 观察线也有终点。斜视命中面时，两线最近点可能落到墙后；改取墙上像素到有限束的距离。
 // 只延续同一受光面的外晕，前景遮挡物、墙背和其他平面仍做原深度裁剪。
 if(hitFace && h>depth){
  vec3 surface=r*depth-p;
  t=clamp(dot(surface,v)/dot(v,v),0.,1.);
  return vec3(length(surface-v*t),t,depth);
 }
 if(h<.095||h>depth+.012)return vec3(1.e4,t,0.);
 return vec3(length(d-h*r),t,h);
}
vec3 flare(vec3 r,float depth,vec3 anchor,float radius,float gain,float star,bool hitFace){
 vec3 delta=anchor-eye;float d=dot(delta,r);if(d<.10)return vec3(0);
 // 与锚点相隔明显的前景保留硬遮挡；同一墙面斜视时，用半径内的深度差连续退辉，避免截出硬圆。
 vec3 q=delta-d*r;float x=length(q)/radius;
 float behind=max(d-depth,dot(delta,fw)-depth*dot(r,fw));
 // 墙上亮斑按实际表面距离自然衰减，避免观察角越斜，光晕越像一条竖线。
 if(hitFace){
  float over=max(0.,d-depth);
  x=length(vec2(x,over/radius));
 }else gain*=cut(.018,.045+min(.53,radius*.91),behind);
 gain*=cut(6.,9.5,x);
 vec2 s=vec2(dot(q,rt),dot(q,up))/radius;
 float spoke=bell(s.x/3.3)*bell(s.y/.12)+.47*bell(s.x/.105)*bell(s.y/2.1);
 return gain*(core*(1.15*bell(x/.56)+spoke*.60*star)+hue*(.73*bell(x)+.23*bell(x/2.))+outer*.16*bell(x/4.5));
}
// 以本帧不透明深度替代预览静态石柱。仅在光源范围内做短距离屏幕空间遮挡检查。
float visible(vec3 p,vec3 light){
 for(int i=1;i<=5;i++){
  vec4 q=ClipMatrix*vec4(mix(p,light,float(i)/6.),1.);
  if(q.w<=0.)continue;
  vec3 uv=q.xyz/q.w*.5+.5;
  if(any(lessThan(uv.xy,vec2(0.)))||any(greaterThan(uv.xy,vec2(1.))))continue;
  if(texture(DepthSampler,uv.xy).r+.000025<uv.z)return 0.;
 }
 return 1.;
}
float lampAt(vec3 p,vec3 n,vec3 source,float radius){
 vec3 dif=source-p;float d=length(dif),face=dot(n,dif)/max(.001,d);
 if(d>=radius||face<=0.)return 0.;
 float r=d/radius;return (.22*smoothstep(0.,.12,face)+.78*face)*cut(.15,1.,r)/(1.+4.*r*r)*visible(p+n*.012,source);
}
vec3 bounce(vec3 p,vec3 n){
 if(age>10.)return vec3(0.);
 vec3 axis=goal-origin;float f=clamp(dot(p-origin,axis)/dot(axis,axis),0.,1.);
 float v=verdict,t=max(0.,age),flash=exp(-t*1.28),e=age<0.?0.:1.;
 float wind=charge*charge*(.44+.42*v+.1*sin(age*1.56));
 float src=mix(wind,(1.93+.85*v)*exp(-t*.6)*cut(3.,6.,t),e);
 float tube=e*(.68+.37*v+.57*flash)*cut(.35+f*(1.1+v),4.4+v*1.7+f,t);
 float endLight=e*((2.6+.63*v)*flash+(.91+.6*v)*cut(.5,6.4+v*2.5,t));
 vec3 emissive=mix(outer,hue,.47);vec3 highlight=mix(hue,core,.37);
 float source=lampAt(p,n,origin+normalize(axis)*.31,4.8+v)*src;
 float along=lampAt(p,n,origin+axis*f,3.9+.6*v)*tube;
 float impact=wall*lampAt(p,n,goal+normal*.64,4.6+.65*v)*endLight;
 // 角色受光只取四个真实命中点，额外目标仍各自绘制接触碎光。
 float actor=0.;
 if(age>=0. && age<3.7){
  if(Touch0.w>0.)actor+=lampAt(p,n,Touch0.xyz,2.9);
  if(Touch1.w>0.)actor+=lampAt(p,n,Touch1.xyz,2.9);
  if(Touch2.w>0.)actor+=lampAt(p,n,Touch2.xyz,2.9);
  if(Touch3.w>0.)actor+=lampAt(p,n,Touch3.xyz,2.9);
 }
 vec3 radiance=emissive*(along+source*.74+impact*.87+actor*.85*cut(.12,3.7,t))+highlight*(source*.26+impact*.13);
 return radiance*.61*(.96-.23*day);
}
void main(){
 vec2 uv=gl_FragCoord.xy/size;
 float z=texture(DepthSampler,uv).r;
 vec4 h=InvClip*vec4(uv*2.-1.,z*2.-1.,1.);
 vec3 point=h.xyz/max(h.w,1.e-6),r=normalize(point);
 vec3 n=cross(dFdx(point),dFdy(point));n/=max(1.e-8,length(n));
 float depth=length(point);
 bool hitFace=wall>.5 && z<.999999 && dot(normal,-goal)>0. && dot(n,normal)>.93
              && abs(dot(point-goal,normal))<.012+min(.025,depth*.0005);
 // 平面法线直接取命中面，消除端点附近由深度量化产生的条纹。
 if(hitFace)n=normal;
 vec3 delta=goal-origin;vec3 L=closest(r,delta,depth,hitFace);float d=L.x,u=L.y;
 float aa=max(.0005,L.z*lens*2./size.y);float nearEye=guard*cut(.52,3.45,L.z);
 float safe=(1.-.09*guard-.31*nearEye)*mix(1.,smoothstep(.14,1.13,L.z),front);
 float closeFade=guard*cut(.34,2.2,L.z);
 vec3 fx=vec3(0);float v=verdict;
 if(age<0.){
 float w=mix(max(aa*.68,.014+.003*charge),max(aa*.7,L.z*.0035),front*cut(.25,3.9,L.z));float a=(.74+.22*charge)*smoothstep(0.,.11,charge);
 float beads=pow(.5+.5*cos(u*108.+age*1.23),12.);
 fx+=safe*a*(mix(hue,core,.50)*bell(d/w)*(.78+.19*beads)+hue*.15*bell(d/(3.*w)));
 float load=charge*(.83+.07*sin(age*1.31)+.12*smoothstep(-2.,-.5,age));
 float radius=(.075+.16*charge+v*.135*charge)*(1.-.36*smoothstep(-1.5,-.25,age));
 fx+=flare(r,depth,origin,radius,load*(1.02+.35*v),.88,false);
 }else{
 float blow=exp(-age*(1.04-.30*v))*cut(3.,6.,age);float energy=cut(.75+v*.58,4.75+v*1.9,age);
 // 中心贯通仍是第一帧；宽光峰和余辉逐段向末端转移。
 float sweep=smoothstep(.08+u*1.6,2.3+u*2.7,age);
 float lift=1.+.092*sin(u*21.-age*2.65)*v;
 float pulse=bell((u-.16-age*.53)/.26);
 float width=mix(.046,.089,v)*(1.+.52*blow+.12*pulse)*mix(1.09-.34*u,.73+.56*u,v)*(1.-sweep*(.49+.19*v));
 float endBloom=smoothstep(.67,1.,u)*(.6+.85*v);
 float shaft=safe*(1.+.29*pulse+.32*blow)*(.87+.3*energy)*cut(1.2+u*(1.1+1.1*v),5.3+2.*v+u*.69,age);
 float halfW=max(.65*aa,mix(width*lift,min(width*lift,L.z*(.035+.017*v)),guard));
 float off=d/halfW;float fill=1.-smoothstep(max(.0,halfW-aa),halfW+aa,d);
 fill=mix(fill,bell(off/.94),closeFade);
 float halo=1.-.73*nearEye;
 fx+=shaft*(core*(fill*.78+.64*bell(off/.73))+hue*.76*bell(off/1.68)+halo*(hue*.36*bell(off/3.25)+outer*(.162+.12*blow)*bell(off/7.8)+outer*.053*bell(off/(14.+endBloom*5.))));
 float muzzle=(1.57+.45*v)*exp(-age*(.94-.27*v))*cut(3.,6.,age)*(1.-.12*guard);
 fx+=flare(r,depth,origin+normalize(delta)*.13,.295+.17*v+.077*blow,muzzle,1.,false);
 if(wall>.5){
   fx+=flare(r,depth,goal+normal*.185,.195+.185*v+blow*.435,(2.05*blow+.91*cut(1.,5.8+2.*v,age))*(1.+.12*v),1.,hitFace);
   fx+=flare(r,depth,goal+normal*.36,.59+.24*v+.19*age,blow*.36*cut(.6,3.,age),.12,hitFace);
 }
 }
 if(z<.999999)fx+=bounce(point,n);
 // 用滤色混合完成原稿 bg+(1-bg)*fx，不为每束复制背景。
 result=vec4(1.-exp(-1.28*max(vec3(0.),fx)),0.);
}
