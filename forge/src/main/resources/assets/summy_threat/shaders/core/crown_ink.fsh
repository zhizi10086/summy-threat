#version 150
#moj_import <summy_threat:vfx_background.glsl>
#moj_import <summy_threat:ink_shape.glsl>
void main(){col=vfxGlow(rgba.rgb*rgba.a*inkShape(),0.);}
