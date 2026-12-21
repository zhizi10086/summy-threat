#version 150
in vec3 Position;
in vec2 UV0;
in vec4 Color;
uniform mat4 ClipMatrix;
out vec3 world;
out vec4 paint;
out vec2 coord;
flat out float seed;
void main(){
 gl_Position=ClipMatrix*vec4(Position,1.);
 world=Position;paint=vec4(Color.rgb*2.,Color.a);
 seed=floor(UV0.x/4.);coord=vec2(UV0.x-seed*4.-2.,UV0.y);
}
