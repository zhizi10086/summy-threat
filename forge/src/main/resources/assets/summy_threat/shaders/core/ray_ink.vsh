#version 150
in vec3 Position;
in vec2 UV0;
in vec4 Color;
uniform mat4 ClipMatrix;
out vec4 rgba;
out vec2 coord;
flat out float kind;
void main(){
 gl_Position=ClipMatrix*vec4(Position,1.);
 rgba=vec4(Color.rgb,Color.a*2.);
 kind=floor(UV0.y);
 coord=vec2(UV0.x,fract(UV0.y)*4.-2.);
}
