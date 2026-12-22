#version 150
in vec3 Position;
in vec2 UV0;
in vec4 Color;
uniform mat4 ClipMatrix;
out vec4 rgba;
out vec2 coord;
flat out float kind;
flat out float waveTick;
out vec3 relativePoint;
void main(){
 gl_Position=ClipMatrix*vec4(Position,1.);
 rgba=vec4(Color.rgb,Color.a*2.);
 kind=floor(UV0.y);
 waveTick=(kind==13. || kind==14. || (kind>=32. && kind<207.) || (kind>=220. && kind<257.))?floor(UV0.x*.5)/64.:0.;
 relativePoint=Position;
 coord=vec2(UV0.x-waveTick*128.,fract(UV0.y)*4.-2.);
}
