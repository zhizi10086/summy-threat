#version 150
in vec3 Position;
uniform mat4 GroundClip;
uniform float OnTop;
out vec3 topPoint;
void main() {
    topPoint = Position;
    // 高差计算使用未偏移的支撑面，只有深度测试上抬少许，防止与地表争深度。
    gl_Position = OnTop > .5 ? GroundClip * vec4(Position + vec3(0,.012,0),1) : vec4(Position.xy,0,1);
}
