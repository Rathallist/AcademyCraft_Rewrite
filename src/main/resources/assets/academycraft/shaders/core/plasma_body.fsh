#version 150

// Port of the original academy:shaders/plasma_body.frag: metaballs ray-marched through a camera-facing billboard.
// balls: xyz = position in camera space (z negated, like the original), w = size. Max 10 (the original spawns 8..10).
uniform vec4 Ball0;
uniform vec4 Ball1;
uniform vec4 Ball2;
uniform vec4 Ball3;
uniform vec4 Ball4;
uniform vec4 Ball5;
uniform vec4 Ball6;
uniform vec4 Ball7;
uniform vec4 Ball8;
uniform vec4 Ball9;
uniform float BallCount;
uniform float Alpha;

in vec3 camspace;

out vec4 fragColor;

vec4 balls[10];

float f(vec3 position) {
    float ret = 0.0;
    for (int i = 0; i < 10; ++i) {
        if (float(i) >= BallCount) break;
        float distance = max(0.1, length(position - balls[i].xyz));
        ret += Alpha * balls[i].w / (distance * distance);
    }
    return clamp(ret, 0.0, 2.0);
}

vec4 rayMarch(vec3 begin, vec3 dir) {
    dir *= 0.15;
    vec3 pos = begin;
    vec4 accum = vec4(0.0);
    for (int i = 0; i < 20 && accum.a < 1.0; ++i) {
        float density = f(pos);
        float a = 0.075 * density;
        vec3 crl = mix(vec3(0.43, 0.74, 1.0), vec3(0.98, 0.51, 0.92), 1.0 - density / 2.0);
        accum.rgb = mix(accum.rgb, crl, a / (accum.a + a + 1e-6));
        accum.a += a;
        pos += dir;
    }
    if (accum.a < 0.2) {
        accum.a = 2.0 * accum.a - 0.2;
    }
    return accum;
}

void main() {
    balls = vec4[10](Ball0, Ball1, Ball2, Ball3, Ball4, Ball5, Ball6, Ball7, Ball8, Ball9);
    vec3 cam = camspace;
    cam.z = -cam.z;
    vec3 dir = normalize(cam);
    vec4 rc = rayMarch(cam - dir * 3.0, dir);
    rc.a = clamp(rc.a, 0.0, 1.0) * (0.5 + Alpha * 0.5);
    if (rc.a <= 0.0) discard;
    fragColor = rc;
}
