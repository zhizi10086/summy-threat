#version 150
in vec4 rgba;
in vec2 coord;
flat in float kind;
out vec4 col;
float hash(vec2 p){vec3 a=fract(p.xyx*vec3(.1031,.1030,.0973));a+=dot(a,a.yzx+33.33);return fract((a.x+a.y)*a.z);}
float bell(float x){return exp(-x*x);}
float cut(float a,float b,float x){return 1.-smoothstep(a,b,x);}
void main(){
 float strength=smoothstep(0.,.18,min(coord.x,1.-coord.x));float g=bell(coord.y*2.38)*strength;
 if(kind==1.){ // 锥尖和锐边：长火花由细尾过渡到亮头。
 float x=coord.x;g=bell(coord.y*1.85/(.09+.91*x))*smoothstep(.02,.68,x)*cut(.8,1.,x);
 }else if(kind==2.){ // 细粒保留方块高光，外围用同色柔化。
 vec2 q=abs(vec2(coord.x*2.-1.,coord.y));g=cut(.32,1.,max(q.x,q.y));
 }else if(kind==3.){ // 撞点悬尘。局部噪声跟随粒子，不随镜头抖动。
 vec2 q=vec2(coord.x*2.-1.,coord.y);g=bell(length(q)*1.84)*(.52+.48*hash(floor(q*13.)));
 }else if(kind==4.){g=bell(coord.y*2.4)*smoothstep(0.,.27,min(coord.x,1.-coord.x));}
 if(kind==5.)g=1.;
 // 连续圆弧只按径向衰减，相邻扇片的公共边不收尖。
 if(kind==8.)g=bell(coord.y*1.78);
 if(kind==9.)g=bell(length(vec2(coord.x*2.-1.,coord.y))*1.86);
 if(kind==6.){ // 非对称晶片，单侧亮棱和斜切面分别随翻转扫过视线。
  float x=coord.x,y=coord.y;
  float ridge=min(x/.32,(1.-x)/.68),edge=ridge-abs(y+.22*x-.10);
  float facet=smoothstep(-.04,.02,y+.41*x-.18);
  g=smoothstep(-.08,.045,edge)*(.46+.36*facet+.56*cut(.0,.135,edge));
 }
 if(kind==7.){
  vec2 q=vec2(coord.x*2.-1.,coord.y);vec2 m=abs(q);
  if(max(m.x,m.y)>.93||m.y+.49*m.x>1.145)discard;
  float face=q.y>abs(q.x)*.49-.27?1.24:q.x<0.?.37:.68;
  g=(.73+.36*hash(floor(q*4.)))*face;
 }
 // 弧线原稿 air：窄芯、柔光与菱形亮节，线段接缝不削亮。
 if(kind==10.){float e=abs(coord.y);g=.78*cut(.015,.28,e)+.31*bell(2.75*e)+.085*cut(.33,1.,e);}
 if(kind==11.){float s=length(vec2(coord.x*2.-1.,coord.y));g=bell(2.55*s)*cut(.73,1.,s);}
 if(kind==12.)g=cut(.01,1.,abs(coord.x*2.-1.)+abs(coord.y));
 col=vec4(rgba.rgb*rgba.a*g,0.);
}
