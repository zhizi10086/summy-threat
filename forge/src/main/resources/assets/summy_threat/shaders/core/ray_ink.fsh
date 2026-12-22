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
// 幕障沿肩根至下摆采样；暗底与加色层使用相同的流噪轮廓。
vec4 veil(){
 float seed=(mod(kind-190.,10.)+17.)*.715,u=(coord.x*2.-1.),v=.5+.5*coord.y;
 float f=emberFlow(vec2(3.*u+seed+sin(5.*v-waveTick*.225)*.3,v*2.8-waveTick*.138));
 float warp=u+.14*sin(7.*v-waveTick*.243+seed)+.44*(f-.5);
 float fine=emberFlow(vec2(warp*7.+seed,3.47*v-waveTick*.21));
 float mass=(.93-abs(warp)*1.08)*(1.-.76*v)+.77*(f-.55)+.61*(fine-.45);
 float veins=pow(max(.0,cos(warp*14.+f*4.+seed)),7.);
 float mask=cut(.71,.99,abs(u))*smoothstep(.0,.14,v)*cut(.64,1.,v)*smoothstep(-.17,.3,mass);
 float edge=bell((mass-.17)*6.5);
 vec3 tint=rgba.rgb*(.62+edge*1.1+veins*.55+fine*.45);
 float a=rgba.a*mask*(.36+.41*f+.35*veins); return vec4(tint*a,kind>=200.?a:0.);
}
// TL 魂火与肩焰：预乘暗底和加光层沿同一条流噪轴采样。
vec4 tlWisp(){
 float seed=(kind-(kind>=240.?240.:220.)+11.)*1.715;
 float u=coord.x*2.-1.,v=.5+.5*coord.y;
 float f=emberFlow(vec2(2.18*u+seed,v*2.1-waveTick*.192));
 float x=u+.22*sin(5.*v-waveTick*.4+seed)*v+.69*(f-.5);
 float fil=emberFlow(vec2(6.*x+seed,v*2.45-.23*waveTick));
 float core=1.-abs(x)*1.41-v*.914+.85*(f-.48)+.81*(fil-.5);
 float m=smoothstep(-.21,.23,core)*smoothstep(.0,.16,v)*cut(.64,1.,v)*cut(.73,1.,abs(u));
 float edge=bell(7.4*(core-.14)),stream=bell(x*7.);
 float a=rgba.a*m*(.48+.55*fil+.52*stream);
 return vec4(rgba.rgb*(.61+.61*edge+.43*stream+.86*fil)*a,kind>=240.?a:0.);
}
void main(){
 if(kind==211.){float s=length(vec2(coord.x*2.-1.,coord.y));float a=rgba.a*bell(2.55*s)*cut(.73,1.,s);col=vec4(rgba.rgb*a,a);return;}
 if(kind>=220.&&kind<257.){col=tlWisp();return;}
 if(kind==210.){col=vec4(rgba.rgb*rgba.a,rgba.a);return;}
 if(kind>=190. && kind<207.){col=veil();return;}
 vec3 light=(kind>=32. && kind<189.)?emberTongue():rgba.rgb*inkShape();
 col=vec4(light*rgba.a,0.);
}
