#version 150
#moj_import <summy_threat:ink_shape.glsl>
// 仅裂界的碎焰使用三频流噪。沿火舌自己的纵轴上升，不按世界方块或镜头重采样。
float emberNoise(vec2 p){
 vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);
 return mix(mix(hash(i),hash(i+vec2(1.,0.)),f.x),mix(hash(i+vec2(0.,1.)),hash(i+1.),f.x),f.y);
}
float emberFlow(vec2 p){return .55*emberNoise(p)+.29*emberNoise(p*2.03+7.1)+.16*emberNoise(p*4.15+16.);}
vec3 emberTongue(){
 // 32…188 编码 157 个偏移，原稿的模式号从 13 起算。
 float seed=(kind-32.+13.)*.731,v=coord.y*.5+.5,u=coord.x*2.-1.;
 vec2 g=vec2(u*2.27+seed,v*3.81-waveTick*.32+seed);
 float ed=emberFlow(g+vec2(waveTick*.048,0.));
 float w=u+.19*sin(v*5.6+seed+waveTick*.56)*v+(ed-.5)*(.62+.62*v);
 float parts=emberFlow(vec2(w*4.2+seed,v*3.3-waveTick*.42)+ed);
 float field=.96-abs(w)*1.05-v*.97+(ed-.54)*.9+(parts-.54)*.9;
 float flame=smoothstep(.005,.25,field)*cut(.69,1.,v)*cut(.57,.98,abs(u))*smoothstep(0.,.14,v);
 float edge=bell((field-.25)*7.5),hot=smoothstep(.25,.79,field);
 vec3 tint=mix(rgba.rgb*.75,rgba.rgb*1.2+vec3(.09,.044,.016),edge);
 tint=mix(tint,mix(vec3(1.05,.72,.19),vec3(.96,.74,1.),step(rgba.r,rgba.b)),hot);
 return tint*flame*(.39+.56*edge+hot*.68);
}
void main(){
 vec3 light=(kind>=32. && kind<189.)?emberTongue():rgba.rgb*inkShape();
 col=vec4(light*rgba.a,0.);
}
