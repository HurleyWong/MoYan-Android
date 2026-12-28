#version 300 es
precision highp float;

in vec2 vUv;
out vec4 fragColor;

uniform vec2 uResolution;
uniform float uFiberRoughness;
uniform float uHasGoldFlecks;
uniform float uSeed;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21) + uSeed);
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float valueNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float amp = 0.5;
    mat2 rot = mat2(0.80, -0.60, 0.60, 0.80);
    for (int i = 0; i < 4; i++) {
        v += amp * valueNoise(p);
        p = rot * p * 2.04 + vec2(17.1, 31.7);
        amp *= 0.5;
    }
    return v;
}

void main() {
    vec2 aspect = vec2(uResolution.x / max(1.0, uResolution.y), 1.0);
    vec2 p = vUv * aspect;

    // Fine cotton/mulberry Xuan paper tooth
    float fineTooth = fbm(p * 115.0);
    float midGrain = fbm(p * 32.0 + vec2(4.2, 9.1));

    // Directional long bark fibers at two crossing angles (bamboo screen laid marks)
    float fiberH = valueNoise(vec2(p.x * 26.0, p.y * 260.0));
    float fiberV = valueNoise(vec2(p.x * 190.0 + midGrain * 3.0, p.y * 24.0));
    float longFiber = smoothstep(0.62, 0.94, max(fiberH, fiberV * 0.92));

    // R = tooth elevation (controls dry brush / flying-white catch peaks)
    float tooth = clamp(mix(0.5, fineTooth * 0.68 + midGrain * 0.22 + longFiber * 0.24, uFiberRoughness), 0.0, 1.0);

    // G = capillary porosity (controls uneven organic ink bloom along fibers)
    float porosity = clamp(0.35 + fbm(p * 48.0 + vec2(13.7, 2.3)) * 0.52 + longFiber * 0.25, 0.0, 1.0);

    // B = local fiber orientation bias
    float flowAngle = fbm(p * 16.0 + vec2(8.1, 5.4));

    // A = gold-leaf flecks for 洒金红宣
    float goldMask = 0.0;
    if (uHasGoldFlecks > 0.5) {
        vec2 cell = floor(p * 28.0);
        vec2 f = fract(p * 28.0) - 0.5;
        float rnd = hash21(cell + vec2(7.3, 19.1));
        if (rnd > 0.86) {
            float ang = rnd * 25.0;
            mat2 r = mat2(cos(ang), -sin(ang), sin(ang), cos(ang));
            vec2 q = r * (f + (vec2(hash21(cell + 1.0), hash21(cell + 2.0)) - 0.5) * 0.45);
            vec2 sz = vec2(0.06 + fract(rnd * 13.7) * 0.14, 0.04 + fract(rnd * 29.3) * 0.10);
            float box = max(abs(q.x) - sz.x, abs(q.y) - sz.y);
            goldMask = smoothstep(0.02, -0.01, box) * (0.72 + 0.28 * fineTooth);
        }
    }

    fragColor = vec4(tooth, porosity, flowAngle, goldMask);
}
