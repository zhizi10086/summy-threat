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
 col=vec4(rgba.rgb*rgba.a*g,0.);
}
