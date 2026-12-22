#version 150
uniform sampler2D DepthSampler;
uniform mat4 InvClip;
uniform vec2 size;
uniform vec4 Point0,Point1,Point2,Point3,Tint0,Tint1,Tint2,Tint3;
out vec4 pixel;
// 选择最强光源的原色，避免重叠闪光洗白。
void localLight(vec3 p,vec3 n,vec4 src,vec4 tint,inout vec4 best){
 if(src.w<=0.)return;
 vec3 delta=src.xyz+vec3(0.,.88,0.)-p;
 float d=length(delta);
 float g=src.w*(.22+.78*max(0.,dot(n,delta/max(.001,d))))*(1.-smoothstep(0.,tint.w,d))/(1.+.52*d*d);
 if(g>best.w)best=vec4(tint.rgb,g);
}
void main(){
 vec2 uv=gl_FragCoord.xy/size;
 float z=texture(DepthSampler,uv).r;
 vec4 q=InvClip*vec4(uv*2.-1.,z*2.-1.,1.);
 vec3 p=q.xyz/q.w,n=normalize(cross(dFdx(p),dFdy(p)));
 if(z>=1.)discard;
 vec4 best=vec4(0.);
 localLight(p,n,Point0,Tint0,best);localLight(p,n,Point1,Tint1,best);
 localLight(p,n,Point2,Tint2,best);localLight(p,n,Point3,Tint3,best);
 pixel=vec4(best.rgb*best.w*.64,0.);
}
