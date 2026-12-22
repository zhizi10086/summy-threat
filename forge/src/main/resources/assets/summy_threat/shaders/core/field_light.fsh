#version 150
#moj_import <summy_threat:vfx_background.glsl>
// 05：各场只读同一份世界深度，以预乘辐亮度和遮盖率合成，不采正在写入的颜色。
uniform sampler2D DepthSampler, grain;
uniform mat4 InvClip;
uniform vec2 size;
uniform vec3 origin, drift;
uniform vec4 Time, Shape, Mode, Heat, Scene, Cue;
out vec4 result;
#define clock Time.x
#define e Time.y
#define fade Time.z
#define age Time.w
#define radius Shape.x
#define figure Shape.y
#define nozzle Shape.z
#define born Shape.w
#define skill Mode.x
#define warning Mode.y
#define quiet step(1.5,Mode.z)
#define SceneSteps (Mode.z>.5?.5:1.)
#define uptime Mode.w
#define charge Heat.x
#define settle Heat.y
#define flash Heat.z
#define power Heat.w
#define guard Scene.x
#define front Scene.y
#define day Scene.z
#define lens Scene.w
#define tick (clock+e)
const float lighting=1.,runes=1.;
float bell(float x){return exp(-x*x);}
float cut(float a,float b,float x){return 1.-smoothstep(a,b,x);}
float hash(vec2 p){vec3 a=fract(p.xyx*vec3(.1031,.1030,.0973));a+=dot(a,a.yzx+33.33);return fract((a.x+a.y)*a.z);}
const vec3 coal=vec3(.83,.095,.011),amber=vec3(1.,.378,.034),sun=vec3(1.,.814,.31),lemon=vec3(.78,1.,.19),lime=vec3(.23,.88,.18);
// 由固定种子的随机数表插值得到连续三维扰动，两通道按原稿 (37,17) 错位。
float noise3(vec3 p){vec3 i=floor(p);vec3 f=fract(p);f=f*f*(3.-2.*f);
 vec2 cell=i.xy+vec2(37.,17.)*i.z+f.xy;vec2 z=textureLod(grain,(cell+.5)/256.,0.).rg;return mix(z.r,z.g,f.z);}
float clouds(vec3 p){float a=noise3(p);p=p.yzx*2.17+vec3(-3.1,1.7,4.9);float b=noise3(p);return .57*a+.289*b+.141*noise3(p.zxy*2.18);}
float line(float a,float w,float px){return 1.-smoothstep(w,w+px,abs(a));}
float safe(float d){return 1.-guard*.79*cut(.23,2.35,d);}
// 两个交点独立裁剪。近面、背面都沿球面上升，火根随半径移动而非整屏发光。
// 主墙和碎焰各有自己的频率。沿球面取样，让远近两侧的流向都朝上。
vec3 flame(vec3 p,float d,float z,float R,vec3 ray,float shell){
 if(d<.025||d>z+.008)return vec3(0.);
 float lat=abs(p.y/R),rim=1.-abs(dot(ray,p/R));vec2 axis=normalize(p.xz+vec2(.00001));
 float u=clock+.72*e,m=clamp(.56*R,1.1,5.45);
 float seed=noise3(vec3(axis*m*1.4,clock*.081));
 float y=p.y-e*(.126+.198*seed);if(y<-.12||y>6.7)return vec3(0);
 float top=min(.89*R,2.64+.098*R),h=y/max(.15,top);
 vec3 f=vec3(axis*m,(y-u*.172)*.684);
 float warp=clouds(f*1.14+vec3(4.,0.,u*.031));
 f.xy+=vec2(-axis.y,axis.x)*(.51+.91*y)*(warp-.5);
 float curl=clouds(f*vec3(2.16,2.16,1.43)+vec3(1.,3.,0.));
 float fine=clouds(f*vec3(5.36,5.36,2.01)+vec3(vec2(2.*warp),u*.041));
 float heat=.68*curl+.32*fine-.41*h+.14*(warp-.52);
 float latMask=cut(.16,.93,lat)*cut(.62,1.44,h);
 float hot=smoothstep(.12,.49,heat)*latMask;
 float film=bell((heat-.29)/.154)*latMask;
 float veil=(.062+.103*rim*rim)*cut(.24,.98,lat)*cut(.63,1.7,h);
 // 主幕先烧穿，低处没有整齐向上移动的切面；小火簇最后熄灭。
 float thin=smoothstep(-.115,.14+.21*e,y)*cut(.23+.94*seed,2.78+seed*4.2,e);
 float holes=smoothstep(.02,.26,heat+.35-e*.154+.26*seed+.21*(fine-.5));
 float life=thin*holes;
 float base=bell(y/(.21+.19*curl));
 vec3 fire=mix(vec3(.59,.087,.014),vec3(1.,.41,.076),smoothstep(.18,.545,heat));
 vec3 hotLayer=fire*hot*(.32+.51*curl)+coal*.22*film+vec3(.96,.208,.033)*veil;
 hotLayer+=vec3(1.,.65,.19)*base*(.18+.31*heat)*latMask;
 return hotLayer*shell*life*safe(d)*(.92+.07*day)*cut(.0,.02,d-z);
}
// 火墙尾侧的低矮碎火。独立于高处的橙色幕，根部按周向分片熄灭。
vec3 flares(vec3 p,float dist,float depth,float rad,float phase,float side){
 if(dist<.025||dist>depth||p.y<-.02||p.y>1.79||rad<.18)return vec3(0);
 vec2 u=normalize(p.xz+vec2(.00001));float t=clock+.78*e;
 vec2 st=u*max(1.35,rad*.83);float seed=clouds(vec3(st*1.88,phase+clock*.086));
 float y=p.y-e*(.025+.056*seed),rise=y-t*.140;
 float bend=noise3(vec3(st*2.38,rise*2.))+noise3(vec3(st*.94,t*.08))-.99;
 st+=vec2(-u.y,u.x)*(.14+y*.45)*bend;
 float rand=clouds(vec3(st*3.84,rise*2.73+phase));
 float fuel=(.59*rand+.41*seed)-.36*y+.12*bend;
 float root=bell(y/.087);
 float pieces=smoothstep(.31,.67,seed+.19*(rand-.52));
 float k=smoothstep(.25,.48,fuel)*(.32+.68*pieces)*cut(.54,1.27,y);
 float die=cut(.2+seed,3.31+5.7*seed,e)*smoothstep(.09,.245,fuel+.24*seed-.085*e);
 vec3 color=mix(vec3(.94,.193,.015),vec3(1.,.758,.263),smoothstep(.25,.58,fuel));
 return (.14+.86*pieces)*side*die*(color*k*(.717+.46*rand)+sun*root*.28*pieces)*safe(dist)*smoothstep(-.09,.035,y);
}
// 起手火舌按左右两股相向爬升，回压只落到当前波前。分九步积累很薄的体积层。
vec3 emberLift(vec3 O,vec3 r,float depth){
 float liftPhase=Cue.x;float k=charge, fall=settle, sizeBody=figure;
 if(k<.001)return vec3(0.);
 vec3 o=O/sizeBody;
 float mid=dot(vec3(0.,.98,0.)-o,r),crossing=2.97-dot(o+mid*r-vec3(0.,.98,0.),o+mid*r-vec3(0.,.98,0.));
 if(crossing<.001)return vec3(0.);
 float span=sqrt(crossing),lo=max(.06,mid-span),hi=min(mid+span,depth/sizeBody);
 if(hi<=lo)return vec3(0.);
 vec3 light=vec3(0.);
 float m=clock*.21,top=.18+1.67*liftPhase*(1.-fall),stepD=(hi-lo)/9.;
 for(int i=0;i<9;i++){
   float dist=lo+(float(i)+.5)*stepD;
   vec3 p=o+dist*r;float y=p.y;
   if(y<.03||y>top+.42)continue;
   float b=abs(p.x),v=y/(top+.15);
   float turbulence=noise3(vec3(b*6.+p.z,y*3.-clock*.58,p.z*5.));
   float curl=sin(y*3.3-m+.32*p.x)+.65*(turbulence-.5);
   float belt=.67+.21*(1.-v)+.115*curl+.06*fall;
   float radial=length(vec2((b-belt)*1.31,p.z-.1-.19*sin(3.25*y-m)));
   float tongue=bell(radial/(.22+.19*turbulence))*(.38+.75*turbulence);
   float tip=cut(top-.34+.28*turbulence,top+.03+.39*turbulence,y)*smoothstep(.04,.42,y+.21*fall);
   float core=bell((radial-.13-.08*curl)/.111)*smoothstep(.44,.86,turbulence);
   light+=((coal*.82+amber*.43)*tongue+sun*.74*core)*tip*stepD*safe(dist*sizeBody);
 }
 return light*k*(1.03+.66*liftPhase);
}
// 把疏密不同的拂地丝束沿径向送向外缘，不叠加定宽描边。
vec3 pool(vec2 x,float r,float t){
 if(r>=3.||r<.38)return vec3(0);
 vec2 pos=x+drift.xz*.25,u=pos/max(.001,length(pos));float wave=r-t*.218;
 float turn=clouds(vec3(u*2.56,wave*.84))-.50;
 float fringe=smoothstep(1.45,2.89,r);
 vec2 g=u+vec2(-u.y,u.x)*(.096*sin(wave*2.9+u.x*3.)+(.41+.38*fringe)*turn);
 float a=clouds(vec3(g*3.8,r*.46-t*.094));
 float b=clouds(vec3(g*11.4+turn,wave*.94));
 float plume=smoothstep(.29,.68,.77*a+.23*b);
 float stroke=bell((b+.25*(a-.5)-.496)/.067);
 float st=clouds(vec3(x*2.08+turn*2.,r*2.1-t*.27));
 float ridges=bell((st-.54)/.068),v=clamp(plume+.52*(st-.45),0.,1.);
 float band=bell((r-2.59-.47*turn-.30*(st-.5))/(.228+.18*plume));
 float strands=smoothstep(.38,1.27,r)*cut(2.15,2.8,r);
 float rise=smoothstep(-.19,.27,born*.35-r);
 float soft=cut(2.78+.23*turn,3.,r);
 float disperse=smoothstep(-.45,.38,r-.40*e)*cut(.35,6.85,e);
 vec3 lo=vec3(.112,.209,.018),hi=vec3(.58,.68,.097);
 float breadth=.73+.27*rise;
 vec3 edge=lo*(.29+.68*v)*(.6+band*.63)+hi*(.021+.22*ridges*v+.12*st*st+.063*stroke)*band;
 vec3 flow=(lo*.17+hi*(.11*stroke+.11*ridges+.15*st))*strands*v*v*rise;
 return (edge*(.17+.83*band)*smoothstep(1.67,2.23,r)*breadth*max(quiet,runes)+flow)*soft*disperse*(.64+.23*day+.51*quiet);
}
// 视线同时裁到平底柱和可见深度。体积雾在外缘卷起，底部仍贴地。
vec4 haze(vec3 local,vec3 ray,float depth){
 float aa=max(.0000001,dot(ray.xz,ray.xz)),bb=dot(local.xz,ray.xz),cc=dot(local.xz,local.xz)-9.;
 float D=bb*bb-aa*cc;if(D<=0.)return vec4(0.);D=sqrt(D);
 float a=max(.04,(-bb-D)/aa),z=min(depth,(-bb+D)/aa);
 float inv=1./(ray.y+.0000001),lo=(.006-local.y)*inv,hi=(1.12+.031*e-local.y)*inv;
 a=max(a,min(lo,hi));z=min(z,max(lo,hi));if(z<=a)return vec4(0);
 float ds=(z-a)/(24.*SceneSteps),at=a+ds*(.42+.16*hash(gl_FragCoord.xy)),trans=1.;vec3 fog=vec3(0);
 float t=clock+.58*e;
 for(int i=0;i<int(24.*SceneSteps);i++,at+=ds){
  vec3 p=local+at*ray;float r=length(p.xz),y=p.y-.031*e;
  float drain=smoothstep(-.55,.27,r-.375*e+.04)*cut(1.8,9.,e);
  if(y<-.05||drain<.001||y> .74+.34*smoothstep(1.41,2.69,r))continue;
  vec2 x=p.xz+drift.xz*smoothstep(.1,2.39,r)*.57;
  float l=length(x);vec2 u=x/max(l,.0001);
  float wave=l-t*.216;
  float ridge=smoothstep(1.12,2.68,r),live=smoothstep(-.25,.26,born*.367-r+.18);
  float curl=clouds(vec3(u*3.12,wave*.77-y*.9))-.50;
  vec2 steer=u+vec2(-u.y,u.x)*(.11*sin(wave*2.78+u.x*3.+y*1.83)+(.49+.5*ridge)*curl);
  float split=clouds(vec3(steer*3.53,wave*.66+y*.64));
  // 喷口贴在脚底：起步平铺，中间只抬一小段，外沿卷浪单独定高。
  float run=smoothstep(.26,1.52,l),open=smoothstep(.28,1.87,l);
  float head=mix(nozzle,.132,ridge)+.063*run*(1.-ridge);
  float crest=bell((r-2.505-.59*curl)/.315);
  float roll=crest*(.062+.207*split)*(.62+.38*sin(10.*r-1.5*y-t*.54+curl*5.));
  float center=head+roll+open*(.51*curl+.061*sin(3.43*wave+split*4.3));
  // 以半径减去时间得到向外流动的雾纹，不用结算节拍改变亮度。
  float gust=smoothstep(.24,.79,clouds(vec3(steer*2.5,wave*.83+curl*.55)));
  center+=.073*gust*open*cut(1.18,2.07,l);
  float thick=.052+.087*split+.048*open+.051*crest;
  float core=bell((y-max(.043,center))/thick);
  float blanket=bell((y-.079-roll*.65-.183*curl)/(.102+.095*crest))*ridge;
  if(core<.007&&blanket<.007)continue;
  vec3 coord=vec3(steer*(8.4+2.*ridge)+vec2(.56,-.21)*curl,wave*1.12+y*2.74);
  float v=clouds(coord+vec3(.82*y,.4*y,split)), streak=bell((v-.515)/.061);
  float sheet=smoothstep(.32,.64,.69*split+.31*v+.07*curl);
  float fan=smoothstep(.30,.72,clouds(vec3(u*2.91+curl*.35,wave*.36)));
  float jet=core*(.009+(1.21+1.69*gust)*sheet*sheet*sheet)*(.48+.58*streak+.83*v)*live;
  jet*=smoothstep(.13,.47,l)*mix(.34+1.15*fan,1.,ridge);
  float edge=crest*(.29+.62*live)*max(quiet,runes);
  float floorFog=blanket*(.027+.34*edge+.11*sheet*live)*(.4+.96*sheet+.45*streak);
  // 外雾头有高低差，细薄的翻边随低雾转移，间隙处露出地面。
  float wisps=bell((y-.16-.198*curl-.19*split-.12*sin(r*8.4+4.3*curl-t*.52))/.064)*crest*sheet*streak;
  float density=(jet*(.91-.36*ridge)+floorFog+wisps*live*.74)*cut(2.695+.29*curl,3.,r)*drain;
  float alpha=(1.-exp(-ds*1.88*density))*safe(at);
  vec3 color=mix(vec3(.085,.134,.012),vec3(.264,.362,.025),smoothstep(.35,.76,v+.2*curl));
  color+=vec3(.65,.74,.129)*(.16*streak+.245*sheet*sheet+.032*edge+.36*wisps);
  fog+=alpha*trans*color;trans*=1.-alpha;
 }
 return vec4(fog,1.-trans);
}
const vec3 red=vec3(.92,.026,.115), rose=vec3(1.,.236,.327), pearl=vec3(1.,.69,.68),violet=vec3(.493,.155,1.),lilac=vec3(.826,.576,1.),blue=vec3(.277,.206,1.);
vec2 spin(vec2 a,float b){float c=cos(b),s=sin(b);return vec2(a.x*c-a.y*s,a.x*s+a.y*c);}
// 0–29 刻预警和生效后共用实际半径；亮斑沿边缘游走，不改变边界。
vec3 rim(vec2 p,float r,float t,float aa,float seed){
 vec2 u=p/max(.001,r);float d=r-3.,a=atan(u.y,u.x+.000001);
 float f=.5+.5*cos(4.*a-t*.158+seed+sin(a*3.+seed)*.68);
 float hot=pow(f,6.);float roll=clouds(vec3(spin(u,-t*.036)*5.6,seed+t*.034));
 float light=.34+.35*hot+.54*roll*roll;
 float edge=line(d,.011,aa)*.57+bell(d/(.036+aa))*.46+bell(d/.143)*.31;
 float patches=bell((d+.084+.042*sin(5.*a-t*.21+seed))/(.027+aa+.06*hot))*smoothstep(.24,.81,f*.55+roll*.63);
 vec3 col=mix(red,violet,skill),warm=mix(rose,lilac,skill);
 float strength=warning>.5?.60+.42*power:.85;
 vec3 ink=(col*edge*light+warm*(patches*(.37+hot*.35)+hot*.62*line(d,.012,aa)))*strength;
 if(warning>.5){
  // 分段弧由内部靠向边界；终点不另生一圈伤害范围。
  float mark=bell((d+.46*(1.-power))/(.025+aa));
  ink+=warm*mark*smoothstep(.4,.97,f)*(.29+.48*power)+col*.085*bell(d/.40);
 }
 float fracture=clouds(vec3(u*10.,seed+14.));float depart=skill>.5?.2:0.;
 return ink*max(quiet,runes)*cut(.02+fracture*1.35,1.+fracture*2.72+depart,e);
}
// 绯红雾层：外沿波纹沿周向移动，亮脊在体内向心传递，不把半径随呼吸缩放。
vec4 leech(vec3 o,vec3 ray,float depth,float t,float seed){
 float aa=dot(ray.xz,ray.xz)+.000001,bb=dot(o.xz,ray.xz),cc=dot(o.xz,o.xz)-9.;float dd=bb*bb-aa*cc;
 if(dd<=0.)return vec4(0);float d=sqrt(dd);float a=max(.055,(-bb-d)/aa),b=min(depth,(-bb+d)/aa);
 float low=(.008-o.y)/(ray.y+.000001),high=(1.62-o.y)/(ray.y+.000001);a=max(a,min(low,high));b=min(b,max(low,high));if(a>=b)return vec4(0);
 float dt=(b-a)/(22.*SceneSteps),it=a+dt*(.45+.1*hash(gl_FragCoord.xy));vec3 rgb=vec3(0);float tr=1.;
 float lift=.52+.48*sin(t*.314159-.5),breathe=.48+.52*cos(t*.314159-.23),peak=uptime*(.80+.25*lift);
 for(int j=0;j<int(22.*SceneSteps);j++,it+=dt){
 vec3 p=o+ray*it;float shrink=max(.025,cut(.4,9.55,e));p.xz/=shrink;
 float r=length(p.xz),y=e>0.?p.y/(.23+.77*shrink):p.y;vec2 u=p.xz/max(.001,r);float x=r/3.;
 float arc=1.-x*x;float envelope=sqrt(max(.0,arc));if(y<-.04||y>1.45*envelope+.17)continue;
 float travel=r+.124*t;vec2 v=spin(u,seed*.82+.28*r-.027*t);
 float n=clouds(vec3(v*2.61+vec2(.2*y,.44*y),travel*.81-y*1.16+seed))-.50;
 float delta=x+.082*n;float roll=smoothstep(.47,.99,x);
 float z=.092+.038*lift+.15*n+.039*sin(4.3*travel+4.*v.x+3.*n)+.109*roll;
 float mantle=bell((y-z)/(.142+.081*roll+.121*n));
 float air=bell((y-.123)/.265);
 float h=length(vec2(x/.948,(y-.046)/(.96+.35*lift)));
 float veil=bell((h-.94-.033*n+.047*breathe)/.091)*cut(.04,1.46,y);
 if(mantle+air+veil<.007)continue;
 float thin=clouds(vec3(spin(v,r*.9+2.21*n)*5.1,travel*1.76-y*3.2+seed));
 float fold=bell((thin-.538+.18*n)/.073);float ink=smoothstep(.12,.66,thin+.82*n);
 float rush=bell((fract(travel/2.48+.056*n)-.50)/.107);
 float strands=bell((y-z+.127*(thin-.48))/(.024+.014*roll))*fold;
 float reach=smoothstep(.025,.24,x)*cut(2.85,3.,r);
 float mist=(.044*air+.68*mantle*ink*ink+.19*veil*ink+.18*roll*mantle)*(.56+.53*roll+.24*breathe);
 float glow=reach*((.32*mantle*ink+.33*veil*ink)*fold+.57*strands*ink+.40*rush*mantle*(.15+ink));
 float mass=reach*mist+glow;float w=safe(it)*tr*dt*peak*.80;
 rgb+=w*(red*(mass*.67+mist*.16)+rose*glow*(.68+.34*rush)+pearl*strands*ink*.19*reach);
 tr*=exp(-dt*(mist*.75+glow*.52)*peak*reach);
 }
 return vec4(rgb,1.-tr);
}

// 盘面沿世界 Y 轴转动。以 +X 向右、+Z 向下俯视，正角是顺时针。
// 坑口只画在地表。三股细流由外向内贴地沉降，不对视线做弯折。
float pit(){return .59*cut(7.55,9.96,e);}
float streamScale(){return max(.016,cut(1.45,8.35,e));}
float spinOut(){return .026*e*e;}
vec4 disk(vec3 o,vec3 ray,float depth,float t,float seed){
 if(e>=8.32)return vec4(0);
 float w0=streamScale(),rc=pit(),R=rc+(2.98-.59)*w0;
 float t0=t*.035+seed+spinOut();float occ=0.;vec3 rgb=vec3(0);float maxD=depth;
 float aa=dot(ray.xz,ray.xz)+.000001,bb=dot(o.xz,ray.xz),cc=dot(o.xz,o.xz)-R*R,dd=bb*bb-aa*cc;
 if(dd>0.){
  float d=sqrt(dd),a=max(.042,(-bb-d)/aa),b=min(maxD,(-bb+d)/aa);
  float low=(.009-o.y)/(ray.y+.0000001),high=(.49-o.y)/(ray.y+.0000001);
  a=max(a,min(low,high));b=min(b,max(low,high));
  if(b>a){float dt=(b-a)/(24.*SceneSteps),jitter=hash(gl_FragCoord.xy);float tr=1.;
  for(int j=0;j<int(24.*SceneSteps);j++){
   float dist=a+dt*(float(j)+.42+.12*jitter);vec3 p=o+ray*dist;float rr=length(p.xz);if(rr<rc-.025)continue;
   float r=.59+(rr-rc)/w0; if(r<.5||r>2.96)continue;
   float f=r/3.,hot=cut(.7,1.65,r);vec2 n=p.xz/max(.001,rr);
   float sink=smoothstep(.535,1.41,rr);float plane=.012+sink*(.112+.065*bell((rr-1.64)/.84)+.031*sin(t0*2.+n.x*3.+n.y*1.2+f*2.));
   float y=p.y-plane;float w=(.028+.044*f+.044*hot)*(.33+.67*sink);
   if(abs(y)>3.45*w)continue;
   float rate=.046+.096/(.31+r);float phase=2.20*log(3.1/(r+.21));
   vec2 u=spin(n,-t0-phase);vec2 z=spin(n,-rate*t-seed-spinOut());
   float arc=.5+.5*(u.x*u.x*u.x-3.*u.x*u.y*u.y);
   float fog=clouds(vec3(u*2.7,r*3.+t*.13+seed))-.5;
   float fil=clouds(vec3(z*2.41,r*12.+.25*t+fog*.87+seed));
   float drift=sink*((.032+.081*f)*fog+.016*sin(r*11.+t*.24+u.x*2.7));
   float sheet=bell((y-drift)/w);float thread=bell((y-drift)/(.014+.012*f));
   float flare=clamp(.87+.29*dot(vec2(-n.y,n.x),-ray.xz),.25,1.24);
   float wave=pow(max(0.,arc),3.)*(.46+.64*fil);float spar=.45+.69*smoothstep(.22,.79,fil+.37*fog);
   float fine=bell((fil+.19*fog-.55)/.071);float lip=bell((r-.76-.055*fog)/.225);
   float band=(.08+.15*hot+1.22*wave+.13*lip)*spar;
   float heat=pow(max(.0,1.-f),1.53);float peak=(band+.43*lip+.32*heat)*(.40+.70*fil+.67*fine);
   float density=(sheet*band*2.65+thread*peak*2.83)*cut(2.39+fog*.39,2.94,r)*cut(6.75,8.3,e);
   float gain=(.81+.18*smoothstep(.06,.40,abs(ray.y)))*flare*dt*safe(dist)*tr*density*(1.24+.31*hot);
   vec3 shade=mix(blue,violet,.28+.67*arc);shade+=lilac*(.73*hot+.46*fine+.38*wave)+vec3(.94,.86,1.)*lip*.46;
   rgb+=shade*gain;tr*=exp(-dt*density*1.8);
  }
  occ=1.-tr;
  }
 }
 return vec4(rgb,occ)*uptime;
}

void main(){
 vec2 uv=gl_FragCoord.xy/size;
 float z=texture(DepthSampler,uv).r;
 vec4 pos=InvClip*vec4(uv*2.-1.,z*2.-1.,1.);
 vec3 world=pos.xyz/max(.000001,pos.w);
 vec3 norm=normalize(cross(dFdx(world),dFdy(world)));
 bool surface=z<.9999999;
 // 只缩放水平轴。沿观察方向一并变换参数和深度，避免非默认半径时穿墙。
 float k=Cue.z;
 vec3 scale=vec3(k,1.,k), O=-origin*scale, loc=(world-origin)*scale;
 float depth=length(world*scale);
 vec3 ray=normalize(world*scale);
 bool ground=surface && norm.y>.5 && abs(loc.y)<.075;
 float cover=0.;
 if(Cue.w<1.5){
 vec3 p=loc,r=ray,n=norm,c=vec3(0);
 float d=length(p.xz),R=max(.055,radius),wallDist=length(p),flick=clock+.26*e,hot=power;
 float angle=atan(p.z,p.x+.00001),aa=max(.003,min(.068,depth*lens/size.y*1.64/max(.13,abs(r.y))));
 float deco=1.-quiet,light=lighting*deco,mark=max(quiet,runes),trail=cut(.14,2.7,e);
 float near=1.-(front>.5?.45*guard:guard*.96*cut(.44,4.25,abs(length(O)-R)))*cut(.1,.71,length((uv-.5)*vec2(2.,1.)));
 if(skill<.5){
  if(warning>.5){
   float gather=power*power,u=angle*3.+clock*.11,dist=d-.80;
   if(ground){
    float seg=smoothstep(.42,.54,cos(u*2.)),accent=line(dist,.018,aa)*(.62+.48*seg);
    c+=mark*(amber*accent+sun*.76*seg*line(dist-.07,.017,aa))*(.50+.46*power);
    c+=deco*(amber*bell(dist/.16)*.23+sun*.76*line(d-(1.41-.87*power),.012,aa)*smoothstep(.1,.18,cos(4.*u)))*trail;
   }
   if(surface)c+=light*(amber*(.09+.39*gather)*bell(d/1.44)*bell(p.y/1.73)+sun*gather*.15*bell(d/.63));
  }else{
   float q=dot(O,r),h=q*q-dot(O,O)+R*R,stretch=.97+.03*sin(clock*.67);
   if(h>0.&&R>.075){
    h=sqrt(h);float back=-q+h,face=-q-h;
    if(quiet<.5){
     c+=flame(O+back*r,back,depth,R,r,.51*near);
     c+=flame(O+face*r,face,depth,R,r,near);
    }else{
     for(int i=0;i<2;i++){float t=i==0?face:back;if(t<.04||t>=depth)continue;vec3 b=O+t*r;
      c+=amber*cut(0.,R*.72,b.y)*(.19+.49*bell(b.y/.42))*safe(t)*trail;}
    }
   }
    // 沿实际波前向内错开两簇低火，避免重复整面球壳。
    if(quiet<.5&&R>.34){
     for(int j=0;j<2;j++){
      float W=R-(j==0?.055:.427)*smoothstep(0.,1.64,R);
      float det=q*q-dot(O,O)+W*W;if(det<=0.)continue;
      float k=sqrt(det),first=-q-k,last=-q+k,intensity=(j==0?.86:.52)*near;
      c+=flares(O+r*first,first,depth,W,float(j)*3.12,intensity);
      c+=flares(O+r*last,last,depth,W,float(j)*3.12,intensity*.68);
     }
    }
   if(surface){
    float dWall=wallDist-R,fall=bell(dWall/1.25)*bell(p.y/2.42),f=bell(dWall/.51);
    float gain=.54+.36*noise3(p*1.65+clock*.11);float face=.39+.61*max(0.,dot(n,normalize(vec3(-p.x*.12,1.22-p.y,-p.z*.12))));
    c+=light*(amber*.45*fall+coal*.21*bell(dWall/2.12)+sun*.105*f)*gain*face*near*cut(.2,6.45,e);
    c+=light*flash*(amber*.52+sun*.15)*bell(length(p-vec3(0,.57,0))/2.12);
    if(ground){
     float delta=d-R;
     if(delta<.62&&delta>-3.25){
      vec2 ax=p.xz/max(.03,d);vec2 st=ax*max(1.5,R*.84);
      float t=clock+.56*e;
      float large=clouds(vec3(st,t*.115));
      float chips=clouds(vec3(st*4.2+vec2(large),t*.23));
      float frontJitter=(chips-.5)*.153+(large-.5)*.21;
      float root=delta+frontJitter,fray=clouds(vec3(p.xz*3.53,t*.216));
      float life=cut(.1+large*.63,1.32+large*2.21,e);
      float mainBand=bell(root/(.039+.055*chips+aa))*(.64+.69*fray);
      float lip=bell((delta+.312+.22*large+.56*frontJitter)/(.045+.095*fray+aa));
      float island=smoothstep(.387,.65,.55*large+.45*fray);
      float flecks=bell((delta+.204+.103*fray)/.23)*smoothstep(.34,.79,chips+fray*.16);
      vec3 core=vec3(1.,.795,.361)*mainBand+amber*.32*bell(root/.227);
      c+=mark*life*core*(.77+.51*quiet)*near;
      c+=deco*near*(vec3(1.,.54,.106)*lip*island*.96+sun*flecks*.37)*cut(.45+chips,2.47+4.23*chips,e);
      // 破碎热痕只落在火线扫过的内侧，留白隔断，不画第二圈连续的判定线。
      float trailWidth=clamp(R*.42,.34,2.24),back=-delta/trailWidth;
      float stripe=clouds(vec3(st*2.73+frontJitter,back*.91-t*.053));
      float tail=bell((stripe-.53)/.09)*smoothstep(.40,.69,large+.24*(chips-.44))*smoothstep(.06,.4,back)*cut(.44,1.21,back);
      c+=deco*(amber*.33*tail+coal*.19*flecks)*cut(.26+chips*1.84,3.32+large*4.12,e)*near;
     }
    }
   }
   // 从身体高度发出的短促热闪，仅在起爆时出现。
   vec3 k=vec3(0.,.7,0.)-O;float a=dot(k,r);if(a>0.&&a<depth)c+=flash*deco*amber*.73*bell(length(k-a*r)/1.47)*safe(a);
  }
 }else{
  float strokeClock=clock+e*.48;
  if(surface){
   float port=bell(length(vec3(p.x,p.y-nozzle,p.z))/.58)*.070*smoothstep(0.,1.3,born);
   float arcGlow=bell((d-2.48)/.64)*bell(p.y/.44)*cut(2.69,3.05,d);
   c+=light*vec3(.78,.89,.18)*(port+.084*arcGlow)*cut(.1,4.8,e);
   if(ground&&d<3.){
    vec3 gas=pool(p.xz,d,strokeClock);
    cover=fade*min(.38,dot(gas,vec3(.42,.29,.07)));
    c+=gas;
   }
  }
  if(quiet<.5){vec4 fog=haze(O,r,depth);cover=1.-(1.-cover)*(1.-fog.a*near*.89*fade);c+=fog.rgb*near;}
 }
 if(charge>0.){
  c+=deco*near*emberLift(O,r,depth);
  float h=p.y/figure;
  float across=bell((abs(p.x/figure)-.53)/.38)*bell(p.z/(.74*figure));
  float lit=across*bell((h-(.29+1.03*Cue.x*(1.-settle)))/.57);
  c+=light*charge*near*(amber*.51+sun*.11)*lit;
 }
 result=vfxGlow(c*fade,cover);
 return;
 }
 // 一团一次绘制，槽序控制旋臂相位。命中、回复与牵引另走有深度的真实事件笔触。
 float seed=Cue.y;
 vec3 add=vec3(0);float protectedView=1.-front*guard*.41*cut(.0,.72,length(uv-.5));float bright=lighting*(1.-quiet);
 {
  float t=age+.52*e; float r=length(loc.xz);vec2 u=loc.xz/max(.001,r);vec3 c=vec3(0.);float fog=0.;
  if(ground&&r<3.65){
   float aa=clamp(depth*lens/size.y*1.75/max(.095,abs(ray.y)),.005,.072);
   c+=rim(loc.xz,r,tick,aa,seed);
   float x=r/3.,lip=bell((r-2.76)/.32);float soft=cut(2.81,3.,r);
   float seedFlow=clouds(vec3(spin(u,-tick*.022+seed+.76*r)*3.,r*2.+tick*.093));
    // 结算独立于颜色、半径、纹理相位。用反向采样让先前的纹路随盘面一起卷入坑口。
    float rise=warning>.5?.055+.114*power:.19+.04*flash;
    if(skill<.5){
     float shrink=max(.028,cut(.4,9.55,e));float rad=r/shrink;
     if(e>0.){lip=bell((rad-2.76)/.32);soft=cut(2.81,3.,rad);seedFlow=clouds(vec3(spin(u,-tick*.022+seed+.76*rad)*3.,rad*2.+tick*.093));}
     float push=bell((fract((t*.05+rad/2.48)+.098*(seedFlow-.5))-.5)/.082);
     float mass=rise*(.17+seedFlow*.47+.62*lip)*soft;
     c+=red*(mass+uptime*push*seedFlow*.25*mix(1.,soft,smoothstep(0.,1.48,e)))*cut(.1,8.,e);
     c+=rose*(.33*lip+.12*push)*smoothstep(.49,.82,seedFlow)*soft;
     fog+=mass*.87;
    }else{
     float rc=pit(), d=r-rc, w=streamScale(),rad=.59+d/w;
     float phase=seed+spinOut()+.035*t+2.20*log(3.1/(max(.0,rad)+.21));
     vec2 v=spin(u,-phase);
     float arms=pow(max(.0,.5+.5*(v.x*v.x*v.x-3.*v.x*v.y*v.y)),4.);
     float core=bell((rad-.73)/.32);lip=bell((rad-2.76)/.32);
     soft=cut(2.81,3.,rad)*cut(7.0,8.29,e);float spinLight=(.31+.65*seedFlow)*(.21+1.18*arms+.35*lip+.81*core);
     float hole=cut(-.026,aa*.65,d)*uptime;
     float thread=clouds(vec3(spin(u,-.137*t-spinOut())*3.3,rad*9.+.28*t));
     float inside=bell((d+.056+.023*sin(d*36.+.48*t+v.x*3.))/(.015+aa*.26));
     float edge=bell((d-.018)/(.019+aa*.4))*(.35+.92*thread+.28*arms);
     float silk=bell((d-.076)/(.125+aa*.43));
     c+=(violet*(rise+.29*uptime+.32*quiet*uptime)*spinLight+.24*blue*uptime*core)*soft*(1.-hole);
     c+=uptime*(lilac*edge*.92+violet*silk*(.23+.48*thread)+blue*inside*.3*thread);
     fog+=mix(soft*rise*(1.6+spinLight),.995,hole);
    }
  }
  if(surface&&r<4.1&&bright>.0){
    float source=skill>.5?.14:.19;vec3 q=vec3(0,source,0)-loc;
    float atten=bell((r-2.89)/.48)*bell(loc.y/.71)*.118+uptime*(skill>.5?.3:.105)*bell(length(q)/1.64);
    c+=mix(red,violet,skill)*atten*bright*(.32+.68*max(.0,dot(norm,normalize(q))))*cut(.0,5.,e);
  }
  if(quiet<.5&&uptime>.0001){vec4 bulk=skill<.5?leech(O,ray,depth,t,seed):disk(O,ray,depth,t,seed);c+=bulk.rgb;fog+=bulk.a;}
  float weight=1.;add+=c*weight;cover=1.-(1.-cover)*(1.-min(.989,fog)*weight);
 }
 // 叠加时柔和压缩峰值，近端不冲白。
 float v=fade*protectedView;vec3 lum=add*v;lum=lum/(1.+.29*lum);lum=min(lum,vec3(.83))+.169*(1.-exp(-max(vec3(0),lum-.83)*5.92));
 result=vfxGlow(lum,fade*cover);
}
