#version 150
uniform sampler2D DepthSampler,grain;
uniform mat4 InvClip;
uniform float OnTop;
in vec3 topPoint;
uniform vec2 size;
uniform vec3 origin,drift;
uniform vec4 Time,Shape,Mode,Heat,Scene;
out vec4 pixel;
#define guard Scene.x
#define tick Time.x
float hash(vec2 p){vec3 a=fract(p.xyx*vec3(.1031,.1030,.0973));a+=dot(a,a.yzx+33.33);return fract((a.x+a.y)*a.z);}
float bell(float x){return exp(-x*x);}
float cut(float a,float b,float x){return 1.-smoothstep(a,b,x);}
float band(float d,float w,float aa){return 1.-smoothstep(max(0.,w-aa*.4),w+aa,abs(d));}
float boxLine(vec2 p,vec2 a,vec2 b,float w,float aa){vec2 d=b-a;return band(length(p-a-d*clamp(dot(p-a,d)/dot(d,d),0.,1.)),w,aa);}

// 预览的三张遮罩使用手工打包的多级均值层，避免依赖游戏的方块纹理 mip 设置。
vec3 layer(vec2 uv,float n){
 float w=1024.*exp2(-n);
 vec2 base=n<.5?vec2(0):vec2(1024.,1024.-2.*w);
 return texture(grain,(base+clamp(uv*w,vec2(.5),vec2(w-.5)))/vec2(1536,1024)).rgb;
}
vec3 sampleMask(vec2 uv,float level){
 float n=floor(level);return mix(layer(uv,n),layer(uv,n+1.),fract(level));
}
void fracture(vec2 x,float dist,float dy){
 float k=Mode.x,t=Time.x,age=Time.y,rem=Time.z,fade=Time.w;
 float flash=Heat.x,danger=Heat.y,pulse=Heat.z,progress=Heat.w;
 float freeze=Mode.y,shortI=Mode.z,quiet=Mode.w;
 vec3 tint=k<.5?vec3(210,154,69)/255.:k<1.5?vec3(151,103,73)/255.:k<2.5?vec3(255,116,57)/255.:vec3(231,129,50)/255.;
 float ground=1.,lighting=1.;
 // 截面只移动边界。裂纹、流光与计时符号始终取原 XZ，不能按台阶逐块缩放。
 float r=length(x),a=atan(x.y,x.x);float aa=clamp(fwidth(r),.001,.032);
 float limit=sqrt(max(0.,1.-dy*dy));
 if(r>limit+(k==3.?.28:aa))discard;
 float lift=1.-guard*.56*cut(.25,2.65,dist);float awake=age>=0.?1.:.46+.54*smoothstep(0.,5.,t);float show=(1.-fade);float prep=smoothstep(-6.,-.1,age);float done=age<0.?0.:1.;float natural=1.-quiet;
 vec2 uv=.5+x*(.5/1.024);float level=clamp(log2(512.*max(length(dFdx(x)),length(dFdy(x)))),0.,4.);
 vec3 pat=sampleMask(uv,level).rgb;vec3 edge=sampleMask(uv,level+1.77).rgb;vec3 broad=sampleMask(uv,level+3.13).rgb;
 float trim=cut(limit-.043,limit,r),wave=.5+.5*sin(3.*a-.25*t);vec2 fold=abs(x);vec2 q=vec2(min(fold.x,fold.y),max(fold.x,fold.y));
 float close=0.,rim=0.,detail=0.,burn=0.,contact=0.,disk=0.,ink=0.,aura=0.,stone=0.;
 float tooth=fract((a+3.141593)*3.8197186+.5)-.5;
 float tail=1.-smoothstep(.0,.87,age);float hazard=max(danger,done*tail);float next=Scene.z,vent=Scene.w,spacing=Shape.z,fuse=0.;
 float wait=k==3.?mix(.31,1.,next):1.;
 float width=.007+(k==1.?.004:0.)+(.005*flash);
 float ring=band(r-(limit-width),width,aa),halo=bell((r-limit+.012)/.038);
 if(k==0.){
 float lock=smoothstep(-.25,1.45,t-Shape.w);float l=.734-.137*lock-.058*prep;
 float gate=mix(.08+.92*smoothstep(.133,.158,abs(tooth)),1.,freeze);
 rim=gate*mix(.84,1.26,lock);close=hazard*(1.+1.58*bell((t-Shape.w-.4)/1.19));
 detail=boxLine(q,vec2(0.,l),vec2(.132,l+.121),.018,aa)+.64*boxLine(q,vec2(.042,l+.13),vec2(.117,l+.197),.008,aa);
 detail+=.78*band(q.x,.013,aa)*smoothstep(l+.071,l+.19,q.y)*cut(l+.235,l+.245,q.y);
 ink=.11+.88*prep;disk=1.-smoothstep(.25,.95,r);
 }else if(k==1.){
 rim=.62+.38*progress;close=hazard*.9;detail=(.27+.4*wave)*band(r-limit+.027,.0045,aa);ink=.43+.57*smoothstep(0.,26.,t);
 float u=shortI>.5?.55:bell((r-.175*rem)/.185)*cut(4.,6.,rem);burn=u*pulse;disk=.45+.54*wave;}
 else if(k==2.){
 rim=1.24;close=hazard*(.73+.41*progress);
 float l=.70-.45*smoothstep(.02,1.,progress);float X=q.x;float Y=q.y-l;
 detail=boxLine(vec2(X,Y),vec2(0),vec2(.103,.134),.015,aa)+boxLine(vec2(X,Y),vec2(.103,.134),vec2(.103,.205),.012,aa);
 detail+=.66*boxLine(vec2(X,Y),vec2(.038,-.052),vec2(.173,.114),.007,aa)+.66*boxLine(vec2(X,Y),vec2(.173,.114),vec2(.173,.191),.006,aa);
 detail+=.7*band(r-l*.78,.006,aa)*smoothstep(.12,.2,abs(sin(a*2.)));
 detail+=.9*band(abs(X)+abs(Y-.112)*.29,.020,aa)*step(.042,Y);
 ink=.05+.76*prep;disk=.53+.45*bell(r/.3);stone=bell(r/.36)*(.58*prep+.18*flash)*show;
 }else{
 float f=smoothstep(-5.,0.,age);rim=1.08+next*(.48+f);close=hazard*wait;
 vec2 p=abs(x);if(mod(vent,2.)>.5)p=p.yx;
 float l=.68-.43*f;detail=boxLine(p,vec2(l,0),vec2(l+.105,.127),.023,aa)*next;
 detail+=.8*boxLine(p,vec2(l+.08,0),vec2(l+.171,.12),.009,aa)*next;
 float bar=clamp(-age/spacing,0.,1.);
 if(next>.5){
  // 只有下一个爆口显示倒计时。两束沿环相向烧尽，爆前合成一点。
  float arc=abs(a),front=3.14159265*bar;
  float teeth=smoothstep(.055,.18,abs(sin(a*spacing)));
  float wick=band(r-.805,.032,aa)*teeth*cut(front-.025,front+.025,arc);
  float ember=bell((r-.805)/.045)*bell((arc-front)/.083);
  fuse=wick*.84+ember*1.98;
  detail*=.48+.52*(1.-bar);
 }
 ink=.21+.56*next+.29*prep;disk=.49+.46*f;
 }
 float ins=trim*ground;float m=age<0.?ink:1.;float creep=age<0.?cut(m,m+.16,r):cut(1.-fade,1.26-fade,r);
 float branches=cut(.03,.65,fade);float trunk=cut(.34,.98,fade);vec3 ch=vec3(trunk,branches,0.);
 float core=dot(pat,ch)*ins*creep;float rimCrack=dot(edge,ch)*ins*creep;float wide=dot(broad,ch)*ins*creep;
 float charge=(age<0.?ink:(k==1.?.6+burn*.95:cut(0.,k==3.?5.:6.7,age)))*show;
 float gap=(core*.83+rimCrack*.81+wide*.84)*(.63+.28*m);float depthFade=show*(.76+.24*natural);
 float occlusion=clamp((gap+.14*ins*hazard+stone)*depthFade,0.,.92);
 vec3 lit=mix(tint,vec3(1.,.89,.56),.11);vec3 hot=vec3(1.,.90,.66);
 float mainRing=ring*(.73+flash*.33)*rim+halo*(.21+.125*wave)*natural;
 float lines=pat.b*(.7+.32*wave)*step(r,1.)+detail*1.23+fuse*1.27;
 float gleam=(edge.b*.36+broad.b*.38)*step(r,1.02)*natural;
 vec3 color=lit*(mainRing+lines+gleam)*close*awake;
 if(k==3.&&next>.5){color*=vec3(1.12,.73,.38);color+=vec3(.72,.23,.025)*(fuse+.32*detail);}
 color+=hot*(.54*ring+.54*detail)*close*flash;
 color+=tint*(.15*bell((r-.89)/.147)+disk*.075*ins)*close*natural;
 color+=tint*charge*(core*(.71+.44*wave)+rimCrack*.72+wide*.82)*(.82+burn);
 color+=hot*(core*.73*flash+burn*.72*dot(pat.rg,vec2(.34,.69))*creep*ins);
 color+=tint*ins*flash*(.08+.21*cut(.36,.96,r));
 if(k==2.||k==3.){float blast=k==2.?.29:.54; color+=mix(tint,hot,.74)*flash*(1.95*bell(r/blast)+.65*bell((r-.21)/.13));}
 if(k==3.&&next>.5){
  float remain=clamp(-age/spacing,0.,1.);
  float dots=bell((abs(a)-remain*3.14159265)/.156)*bell((r-.805)/.087);
  color+=hot*(.68*dots+.58*fuse)*awake;
 }
 if(k==3.&&age>=0.){float wavefront=.21+.81*(1.-exp(-1.15*age)); color+=hot*cut(.42,3.4,age)*(.59*bell((r-wavefront)/.055)+.33*bell((r-wavefront)/.16));}
 color+=lighting*natural*ground*tint*(flash*.32*bell(r/.79)+wide*.25*charge+.11*bell((r-.96)/.17)*close);
 if(k==0.&&age>=0.)color+=tint*(.42*rimCrack+.82*core+.67*wide)*cut(1.,5.65,age);
 if(k==3.)color+=next*tint*.17*bell((r-.76)/.22)*(.63+.37*wave);
 if(k==1.)color*=vec3(.94,.85,.72);
 if(k==2.)color*=vec3(1.,.84,.76);
 if(k<3.){
  color+=tint*.113*hazard*ins*awake;
  color*=cut(limit,limit+aa,r)*show;
 }
 color*=cut(1.005,1.265,r);pixel=vec4(1.-exp(-color*lift*1.39),occlusion);}
float noise3(vec3 p){vec3 i=floor(p);vec3 f=fract(p);f=f*f*(3.-2.*f);
 vec2 cell=i.xy+vec2(37.,17.)*i.z+f.xy;vec2 z=textureLod(grain,(cell+.5)/256.,0.).rg;return mix(z.r,z.g,f.z);}
float clouds(vec3 p){float a=noise3(p);p=p.yzx*2.17+vec3(-3.1,1.7,4.9);float b=noise3(p);return .57*a+.289*b+.141*noise3(p.zxy*2.18);}
float line(float a,float w,float px){return 1.-smoothstep(w,w+px,abs(a));}
float safe(float d){return 1.-guard*.79*cut(.23,2.35,d);}
// 裂纹锚定世界坐标。泰森多边形的两条最近边界负责断面，贯穿主缝负责传播方向。
const vec3 honey=vec3(1.,.49,.058),golden=vec3(1.,.754,.279),ember=vec3(1.,.212,.025),core=vec3(1.,.938,.691);
vec2 fractured(vec2 p,float id){
 vec2 base=floor(p),f=fract(p);float a=10.,b=10.;
 for(int k=-1;k<2;k++)for(int j=-1;j<2;j++){
  vec2 d=vec2(float(j),float(k)),h=base+d+id;vec2 off=.13+.74*vec2(hash(h),hash(h+91.7));
  vec2 r=d+off-f;float v=dot(r,r);b=min(b,max(a,v));a=min(a,v);
 }
 return vec2(sqrt(b)-sqrt(a),sqrt(a));
}
float seam(float z){float k=floor(z*2.8);return .49*(mix(hash(vec2(k,17.)),hash(vec2(k+1.,17.)),fract(z*2.8))-.5);}
float contactArc(vec2 p,float i,float a){
 float insideL=i>0.?cut(1.18,1.39,length(p+vec2(0,Shape.z))):0.;
 float insideR=i<Shape.y-1.?cut(1.18,1.39,length(p-vec2(0,Shape.z))):0.;
 float left=insideL*cut(7.66,9.46,a);
 float right=insideR*(cut(-1.66,.45,a)+smoothstep(3.05,4.87,a));
 return 1.-.955*max(left,right);
}
// 线芯固定在 1.3 格；内侧做间断的熔金刻痕。只降低亮度、削短残弧，不收缩判定圈。
vec3 etched(vec2 p,float i,float a,float r,float aa,float charge,float stage,float limit){
 float d=r-limit; if(abs(d)>.34)return vec3(0);
 vec2 u=p/max(.01,r);float t=atan(u.x,u.y+.0001),v=t*3.8197186+.21*i;
 float f=fract(v)-.5;
 float metal=noise3(vec3(u*4.14,i+18.));float grain=noise3(vec3(u*9.12,i+16.));
 float seamMask=smoothstep(.10,.52,metal+.11*grain);
 float k=.37+.63*seamMask;float warmth=smoothstep(-8.,0.,a)*cut(2.1,12.96,a);
 float linger=cut(11.62+grain*1.16,12.91+grain*1.57,a);
 float emberTail=cut(12.24+metal*.95,13.79+1.92*metal,a);
 // 内侧有长短不一的断口，外侧用薄光保留精确范围。每个碎段分别熄灭。
 float cutmark=smoothstep(.021,.136,abs(f+.27+.079*metal));
 float nick=mix(.38,1.,cutmark)*(.55+.53*smoothstep(.22,.68,grain));
 float tip=(bell(d/(.010+.74*aa))+.17*bell(d/(.034+aa)))*nick;
 float halo=bell(d/.107)*(.13+.09*metal);
 float chipped=bell((d+.046+.023*grain+.032*abs(f))/(.009+aa*.87));
 float gaps=smoothstep(.32,.70,grain+.27*metal);
 float arc=chipped*(.12+.88*gaps)*cut(.12,.47,abs(f))*.88;
 float notch=cut(.026,.053+aa*.77,abs(f)*.34);
 float notchPath=abs(.34*(f+.27)-.45*d);
 float jaw=bell(notchPath/(.009+aa*.59))*smoothstep(-.159,-.044,d)*cut(-.024,.003,d)*(.51+.72*metal);
 float power=.31+.76*charge+.67*stage;
 vec3 hue=mix(honey,golden,.75*charge+.18*warmth);
 float band=(tip*(.77+.30*k)+halo)*power*linger;
 float inward=bell((d+.24*(1.-charge))/(.016+aa))*charge*(.25+.59*gaps)*notch;
 vec3 color=hue*band+mix(ember,golden,.34+.42*warmth)*((jaw+arc)*(.32+.56*warmth+.61*stage)*emberTail+inward);
 return color*contactArc(p,i,a)*1.;
}
// 退火使用落点自身年龄。裂纹的种子和坐标不变，只把断面宽度与热芯逐渐收回石面。
vec4 healedGround(vec2 p,float i,float a,float r,float aa,float limit){
 float x=i+1.,z=p.y+Shape.z*x,feed=smoothstep(-2.3,.8,Time.w-11.04*x/Shape.y);
 if(feed<.001||r>limit+aa||a>=21.65)return vec4(0);
 float wind=smoothstep(-8.,0.,a),hot=step(0.,a),charge=wind*(1.-hot),flame=hot*cut(0.,4.4,a);
 float mask=cut(limit-.09,limit,r),stage=hot*(.59+.41*cut(3.,13.,a));
 vec3 edge=etched(p,i,a,r,aa,charge,stage,limit)+honey*.085*mask*cut(12.,13.,a);
 if(r>limit)return vec4(edge*feed,0.);
 vec2 flow=vec2(p.x,z)*vec2(2.06,2.67);
 vec2 bend=vec2(noise3(vec3(flow*1.29,11.8)),noise3(vec3(flow*1.2,8.4)))-.5;
 vec2 q=fractured(flow+.48*bend+vec2(.37,.29)*p.y,0.);
 float shard=noise3(vec3(p.x*2.2,z*1.7,31.));
 float f=.5+.5*noise3(vec3(p*4.11,x));
 // 分叉先从外沿和细小末梢愈合，中轴按冲击波的行进方向抚平。
 float endBranch=14.9+3.15*cut(.12,1.29,r)+1.56*(shard-.45)+.49*bend.x;
 float endSpine=19.32+1.68*clamp(p.y,-1.,1.)+.61*bend.y;
 float branch=cut(endBranch-3.08,endBranch,a),mainLine=cut(endSpine-3.57,endSpine,a);
 float cool=smoothstep(11.49,15.26,a);
 float v=p.x-seam(z)-.31*seam(z*3.19),spineW=.22+.78*mainLine;
 float spine=bell(v/(.018*spineW+aa*.87))+.31*bell(v/(.119*spineW));
 float fissure=bell(q.x/(.035*branch+aa*1.21))+.27*bell(q.x/(.036+.091*branch));
 float veins=fissure*(.31+.69*bell(r/.88))*smoothstep(.19,.64,shard)*(.56+.56*f)*smoothstep(.02,.58,q.y+.15);
 float along=bell((z-Shape.z*(1.+(tick-Time.y-Time.z+1.)/Heat.x))/1.43)*cut(-2.,-.05,a);
 float lineOn=spine*(.52+.44*charge+.16*stage)*cut(.77,.98,abs(p.y));
 vec3 cold=honey*(.056+.11*charge+.23*stage)+ember*.25*stage;
 vec3 side=(cold+golden*along+stage*honey*.84)*veins;
 vec3 spineLight=golden*lineOn+stage*ember*spine*.48;
 float soft=stage*cut(8.,13.62,a);
 float heat=bell(r/(.41+.31*cut(1.,4.,a))),ripple=1.31*(1.-pow(max(0.,1.-a*.251),2.));
 vec3 flash=ember*.18*along+ember*stage*.19*veins*branch*cut(10.,14.,a)+soft*(ember*.28*bell(r/.92)+golden*heat*.31);
 flash+=charge*(golden*(.47*veins+.51*spine)*cut(wind+.06,wind+.51,r/1.3)+honey*.162*bell(r/.74));
 flash+=flame*(core*(heat*2.65+.93*veins)+honey*.75*bell((r-ripple)/.2));
 // 余温从金色转为暗红；最后只留下细窄的石缝阴影，再恢复原有地砖。
 vec3 heatTint=mix(vec3(1.),vec3(.22,.069,.03),cool);
 vec3 cracks=heatTint*(side*branch+spineLight*mainLine);
 float mark=bell(q.x/(.026+.078*branch+aa))*branch*.64*shard+bell(v/(.013+.055*mainLine+aa*.6))*mainLine*cut(.8,1.,abs(p.y));
 float scar=clamp(mark*.63,0.,.81)*smoothstep(13.22,16.21,a);
 return vec4(feed*(edge+mask*(cracks+flash)),scar*mask*feed);
}
// 重心压在地面，只有头两刻有白金爆芯。尘浪受深度裁剪，各段独立退场。
vec4 plume(vec3 rel,vec3 rd,float depth,float a,float i){
 if(a<0.||a>14.)return vec4(0);
 float ra=1.93;vec3 center=vec3(0,.57,0)-rel;float at=dot(center,rd),dd=ra*ra-dot(center,center)+at*at;if(dd<=0.)return vec4(0);
 float lo=max(.06,at-sqrt(dd)),hi=min(depth,at+sqrt(dd));
 float ground=(.016-rel.y)/(rd.y+.000001),top=(2.1-rel.y)/(rd.y+.000001);
 lo=max(lo,min(ground,top));hi=min(hi,max(ground,top));if(hi<=lo)return vec4(0);
 float dt=(hi-lo)/(Mode.w>.5?7.:17.),rise=smoothstep(-.22,2.1,a),glare=cut(.02,2.74,a),dust=smoothstep(.15,1.82,a)*cut(4.,13.94,a);
 float trans=1.;vec3 sum=vec3(0);float spread=.29+1.21*(1.-exp(-a*.278));float seed=hash(vec2(i,8.3))*41.;
 for(int j=0;j<17;j++){
  if(Mode.w>.5&&j>=7)break;
  float dist=lo+dt*(float(j)+.42+.16*hash(gl_FragCoord.xy));vec3 v=rel+rd*dist;float r=length(v.xz);
  vec2 u=v.xz/max(r,.001);float off=r-spread;
  if(v.y>1.66||r>1.9)continue;
  float n=clouds(vec3(u*1.52+seed+.6*v.xz,off*2.43-v.y*2.06+a*.114));
  float charge=glare*bell(r/(.58+.21*rise))*bell((v.y-.082)/(.242+.74*rise*n))*(.17+2.25*n);
  float fume=dust*bell((off+.51*(n-.42))/.415)*bell((v.y-.033-.19*rise-.18*(n-.37))/(.098+.54*n))*smoothstep(.23,.67,n)*cut(1.54,1.86,r);
  float rip=glare*bell((r-.23-.69*a+.27*n)/.224)*bell(v.y/.18);
  float spray=cut(1.,5.,a)*rise*bell(r/.58)*bell((v.y-.44)/.61)*smoothstep(.41,.76,n);
  vec3 col=mix(vec3(.41,.34,.266),vec3(1.13,.576,.156),cut(1.,6.,a));
  sum+=trans*dt*safe(dist)*(fume*col*3.08+charge*(core*1.45+honey*1.72)+rip*golden*1.51+spray*honey*1.82);
  trans*=exp(-dt*(fume*4.26+charge*.88));
 }
 return vec4(sum,1.-trans);
}

// 同一路径的尘浪与接缝一次合成。局部 z 沿施法方向，横向按本次半径归一。
vec3 orient(vec3 p){return vec3(dot(p.xz,vec2(drift.z,-drift.x)),p.y,dot(p.xz,drift.xz));}
void main(){
 vec2 uv=gl_FragCoord.xy/size;
 float z=texture(DepthSampler,uv).r;
 vec4 pos=InvClip*vec4(uv*2.-1.,z*2.-1.,1.);
 vec3 world=pos.xyz/max(.000001,pos.w);
 vec3 norm=normalize(cross(dFdx(world),dFdy(world)));
 bool surface=z<.9999999;
 // 圆心可能悬在空中，先求标记平面交点再裁到最近可见深度，不把高处印记贴到墙上。
 vec3 dir=normalize(world);
 float h=(origin.y+.019)/(abs(dir.y)<.00001?.00001:dir.y);
 bool ground=h>0.&&h<=length(world)+.014;
 vec3 point=dir*h-origin;
 // 齐射仅在可见的水平高差面取球截线，平地交给世界笔刷，墙壁不作投影面。
 if(Mode.x==4.){
  vec3 d=world-origin;
  if(!surface||abs(norm.y)<.85||abs(d.y)<.09||abs(d.y)>=Shape.x)discard;
  float r=sqrt(max(0.,Shape.x*Shape.x-d.y*d.y));
  float power=Time.y<0.?.5:.23*cut(.6,6.,Time.y);
  pixel=vec4(vec3(.58,.78,.49)*power*bell((length(d.xz)-r)/.043),0.);return;
 }
 // 尸爆只照亮可见表面，锚点和衰减对应 localLight；不复制场景颜色。
 if(Mode.x==5.){
  vec3 v=origin+vec3(0,.85,0)-world;float d=length(v);
  if(!surface||d>=4.2)discard;
  float gain=Time.y<0.?.34+.61*smoothstep(-12.,0.,Time.y):3.6*cut(0.,7.,Time.y);
  float g=gain*pow(1.-d/4.2,2.)*(.14+.86*max(0.,dot(norm,v/max(.001,d))));
  pixel=vec4(vec3(.27,.95,.87)*g*.62*safe(length(world)),0.);return;
 }
 if(OnTop>.5){
  point=topPoint-origin;h=length(topPoint);ground=true;
  if(abs(point.y)>=Shape.x)discard;
 }else if(Mode.x<0.)ground=false;
 if(Mode.x>=0.){
  if(!ground)discard;
  fracture(point.xz/Shape.x,h,OnTop>.5?point.y/Shape.x:0.);return;
 }
 float k=1.3/Shape.x;
 vec3 scale=vec3(k,1.,k),ray=normalize(orient(world)*scale),eye=-orient(origin)*scale;
 float depth=length(world*scale),aa=clamp(h*k*Scene.y/size.y*1.48/max(.1,abs(ray.y)),.006,.055);
 vec3 q=orient(point)*scale,add=vec3(0);float cover=0.;
 for(int j=0;j<16;j++){
  float i=float(j);if(i>=Shape.y)break;
  float elapsed=tick-Time.y-Time.z-Heat.x*i;
  float a=elapsed<0.?elapsed*8./Time.z:elapsed>=Heat.y?13.+elapsed-Heat.y:elapsed*13./Heat.y;
  vec3 c=vec3(0,0,Shape.z*(i+1.));vec2 d=q.xz-c.xz;float r=length(d);
  if(ground&&r<1.64){
   float limit=sqrt(max(0.,1.69-point.y*point.y*k*k));
   vec4 rock=healedGround(d,i,a,r,aa,limit);add+=rock.rgb;cover=1.-(1.-cover)*(1.-rock.a);}
  if(!ground&&elapsed>=0.&&elapsed<min(14.,Heat.y+1.)){
   vec3 w=origin+drift*c.z/k+vec3(0,.48,0)-world;
   if(surface&&length(w)<3.7){
    float weight=bell(length(w)/1.81)*(.128*cut(3.,13.,a)+1.11*cut(.2,3.7,elapsed));
    add+=honey*weight*(.21+.79*max(0.,dot(norm,normalize(w))));}
   if(Mode.w<1.5){vec4 cloud=plume(eye-c,ray,depth,elapsed,i);add+=cloud.rgb;cover=1.-(1.-cover)*(1.-cloud.a);}
  }
 }
 float t=Time.w,prep=smoothstep(0.,18.5,t)*cut(19.,24.,t);
 float tap=smoothstep(18.8,20.,t)*cut(20.,23.3,t);
 if(ground){
  float r=length(q.xz),theta=atan(q.z,q.x+.0001);
  add+=honey*(.38*prep*bell((r-.54)/.094)*(.63+.37*sin(5.*theta+t*.25))+tap*(1.36*bell(r/.61)+.42*bell((r-.36-max(0.,t-20.)*.24)/.077)));
  add+=golden*bell((q.x-seam(q.z)-.31*seam(q.z*3.19))/.035)*smoothstep(.26,.54,q.z)*cut(.89,1.19,q.z)*prep;
 }
 if(!ground&&surface)add+=honey*prep*.45*bell(length(world-origin-vec3(0,1.,0))/.97);
 vec3 lum=add*Heat.z*(1.-Scene.z*.41*cut(.0,.72,length(uv-.5)));
 lum=lum/(1.+.29*lum);lum=min(lum,vec3(.83))+.169*(1.-exp(-max(vec3(0),lum-.83)*5.92));
 pixel=vec4(lum,Heat.z*cover);
}
