#version 150
in vec3 Position;
in vec2 UV0;
in vec4 Color;
uniform mat4 ClipMatrix;
uniform vec3 Origin;
out vec3 world;
out vec4 paint;
out vec3 key;
void main(){
 gl_Position=ClipMatrix*vec4(Position+Origin,1.);
 world=Position;
 paint=vec4(Color.rgb,Color.a*2.);
 key=vec3(UV0.x,fract(UV0.y)*4.-2.,floor(UV0.y));
}
