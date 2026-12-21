#version 150
in vec3 world;
in vec4 paint;
in vec2 coord;
flat in float seed;
out vec4 color;
float hash(vec2 p){vec3 a=fract(p.xyx*vec3(.1031,.1030,.0973));a+=dot(a,a.yzx+33.33);return fract((a.x+a.y)*a.z);}
float bell(float x){return exp(-x*x);}
float cut(float a,float b,float x){return 1.-smoothstep(a,b,x);}
float noise2(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),mix(hash(i+vec2(0,1)),hash(i+vec2(1,1)),f.x),f.y);}
void main(){
 float a=paint.a;vec3 rgb=paint.rgb;
 if(seed<.5){vec3 face=normalize(cross(dFdx(world),dFdy(world)));
  float dust=hash(floor(coord*18.));rgb*=.79+.39*dust+.16*max(dot(face,normalize(vec3(.3,.84,-.46))),0.);
 }else{
  float r=length(coord);if(r>=1.)discard;
  vec2 p=coord*2.25+seed+vec2(.8,0.);
  float n=noise2(p)*.74+.26*noise2(p*2.61);
  a*=cut(.17,.96,r+.45*(.54-n))*smoothstep(.12,.68,n);rgb*=.65+.76*n;
 }
 color=vec4(rgb*a,a);
}
