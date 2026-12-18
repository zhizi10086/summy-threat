#version 150
in vec3 Position;
in vec2 UV0;
in vec4 Color;
uniform mat4 SceneProjection;
out vec2 strokeCoord;
out vec4 tone;
flat out int kind;
void main() {
    gl_Position = SceneProjection * vec4(Position, 1.0);
    kind = int(floor(UV0.y));
    strokeCoord = vec2(UV0.x, fract(UV0.y) * 4.0 - 2.0);
    tone = Color;
}
