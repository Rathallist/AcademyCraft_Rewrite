#version 150

// Port of the original academy:shaders/plasma_body.vert (camera-space position for the ray march).
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

in vec3 Position;

out vec3 camspace;

void main() {
    vec4 cs = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * cs;
    camspace = cs.xyz / cs.w;
}
