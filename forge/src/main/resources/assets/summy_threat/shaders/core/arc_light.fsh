#version 150
uniform sampler2D DepthSampler;
uniform mat4 InvClip;
uniform vec2 size;
uniform vec4 Bolt0, Bolt1, Bolt2, Bolt3, Bolt4, Bolt5, Bolt6, Bolt7, Bolt8, Bolt9, Bolt10, Bolt11;
out vec4 pixel;
// 三稿 copy.lightAt：按表面法向和落点距离求最大贡献，重叠不重复曝光。
float lightAt(vec3 p,vec3 n,vec4 bolt){
 if(bolt.w<=0.)return 0.;
 vec3 delta=bolt.xyz+vec3(0.,.85,0.)-p;
 float d=length(delta);
 return bolt.w*(.22+.78*max(0.,dot(n,delta/max(.001,d))))*(1.-smoothstep(0.,4.25,d))/(1.+.52*d*d);
}
void main(){
 vec2 uv=gl_FragCoord.xy/size;
 float z=texture(DepthSampler,uv).r;
 vec4 q=InvClip*vec4(uv*2.-1.,z*2.-1.,1.);
 vec3 p=q.xyz/q.w,n=normalize(cross(dFdx(p),dFdy(p)));
 if(z>=1.)discard;
 float gain=0.;
 gain=max(gain,lightAt(p,n,Bolt0));
 gain=max(gain,lightAt(p,n,Bolt1));
 gain=max(gain,lightAt(p,n,Bolt2));
 gain=max(gain,lightAt(p,n,Bolt3));
 gain=max(gain,lightAt(p,n,Bolt4));
 gain=max(gain,lightAt(p,n,Bolt5));
 gain=max(gain,lightAt(p,n,Bolt6));
 gain=max(gain,lightAt(p,n,Bolt7));
 gain=max(gain,lightAt(p,n,Bolt8));
 gain=max(gain,lightAt(p,n,Bolt9));
 gain=max(gain,lightAt(p,n,Bolt10));
 gain=max(gain,lightAt(p,n,Bolt11));
 pixel=vec4(vec3(.34,.78,1.)*gain*.73,0.);
}
