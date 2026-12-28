#version 300 es
precision highp float;

in vec2 vUv;
out vec4 fragColor;

uniform sampler2D uStateTex; // R=vx, G=vy, B=inkPlumeDensity, A=rippleHeight
uniform vec2 uTexelSize;
uniform float uDt;
uniform float uTime;

uniform vec2 uTouchPos;
uniform vec2 uTouchVel;
uniform float uTouchActive;      // 1 = rinsing brush inside basin
uniform float uInjectedPigment;  // Pigment released off brush this frame
uniform float uFlushPulse;       // > 0 when user taps 换清水 (expanding fresh-water wave)

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash21(i), hash21(i + vec2(1.0, 0.0)), u.x),
        mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), u.x),
        u.y
    );
}

void main() {
    vec2 centered = vUv - vec2(0.5);
    float r = length(centered);
    float basinRadius = 0.425;
    if (r > basinRadius + 0.02) {
        fragColor = vec4(0.0);
        return;
    }

    float dtScaled = clamp(uDt * 60.0, 0.2, 1.4);
    vec4 cur = texture(uStateTex, vUv);
    vec2 vel = cur.rg;
    float plume = cur.b;
    float ripple = cur.a;

    // 1. Curl-noise micro-vorticity gives washed ink authentic smoky tendrils (水墨云烟扩散!)
    float eps = 0.015;
    float nY1 = noise(vUv * 7.5 + vec2(0.0, eps) + uTime * 0.14);
    float nY0 = noise(vUv * 7.5 - vec2(0.0, eps) + uTime * 0.14);
    float nX1 = noise(vUv * 7.5 + vec2(eps, 0.0) + uTime * 0.14);
    float nX0 = noise(vUv * 7.5 - vec2(eps, 0.0) + uTime * 0.14);
    vec2 curlForce = vec2(nY1 - nY0, -(nX1 - nX0)) * 0.18;

    // Semi-Lagrangian backtrace advection
    vec2 advUv = vUv - (vel * 0.0085 + curlForce * 0.006) * dtScaled;
    // Softly reflect advection sample inside circular bowl boundary
    vec2 advC = advUv - vec2(0.5);
    if (length(advC) > basinRadius - 0.01) {
        advUv = vec2(0.5) + normalize(advC) * (basinRadius - 0.012);
    }

    vec4 advected = texture(uStateTex, advUv);
    vec2 nextVel = advected.rg * pow(0.955, dtScaled);

    // Diffuse ink plume smoothly across neighboring water while slowly dissolving into turbidity
    float pL = texture(uStateTex, vUv - vec2(uTexelSize.x, 0.0)).b;
    float pR = texture(uStateTex, vUv + vec2(uTexelSize.x, 0.0)).b;
    float pD = texture(uStateTex, vUv - vec2(0.0, uTexelSize.y)).b;
    float pU = texture(uStateTex, vUv + vec2(0.0, uTexelSize.y)).b;
    float pAvg = (pL + pR + pD + pU) * 0.25;

    float nextPlume = mix(advected.b, pAvg, clamp(0.11 * dtScaled, 0.0, 0.35));
    // Plume gently dissipates into the background turbidity over several seconds
    nextPlume *= pow(0.988, dtScaled);

    // 2. Water surface ripple propagation (concentric expanding waves!)
    float rL = texture(uStateTex, vUv - vec2(uTexelSize.x, 0.0)).a;
    float rR = texture(uStateTex, vUv + vec2(uTexelSize.x, 0.0)).a;
    float rD = texture(uStateTex, vUv - vec2(0.0, uTexelSize.y)).a;
    float rU = texture(uStateTex, vUv + vec2(0.0, uTexelSize.y)).a;
    float nextRipple = mix(ripple, (rL + rR + rD + rU) * 0.25, 0.45 * dtScaled) * pow(0.94, dtScaled);

    // 3. Brush rinsing force + ink cloud injection
    if (uTouchActive > 0.5) {
        vec2 diff = vUv - uTouchPos;
        float d = length(diff);
        float brushCore = exp(-d * d / (0.068 * 0.068));

        // Swirling tangential vortex + drag velocity from brush movement
        vec2 tangent = vec2(-diff.y, diff.x) / max(d, 0.03);
        float swirlSign = (uTouchVel.x >= 0.0) ? 1.0 : -1.0;
        nextVel += (uTouchVel * 0.28 + tangent * 0.22 * swirlSign) * brushCore * dtScaled;

        // Release dark smoky ink plume off the bristles!
        float plumeBoost = uInjectedPigment * 3.8 + 0.04;
        nextPlume = clamp(nextPlume + brushCore * plumeBoost * dtScaled, 0.0, 1.35);

        // Emit concentric shimmering water wave ring around the brush
        float waveRing = sin(d * 52.0 - uTime * 14.0) * exp(-d * 10.5);
        nextRipple = clamp(nextRipple + waveRing * 0.28 * dtScaled, -1.0, 1.0);
    }

    // 4. Refresh clean water wave (换清水动效, Mali-safe square)
    if (uFlushPulse > 0.01) {
        float flushFront = (1.0 - uFlushPulse) * basinRadius * 1.35;
        float fw = (r - flushFront) / 0.065;
        float wave = exp(-(fw * fw));
        nextRipple += wave * 0.55;
        if (r < flushFront + 0.04) {
            nextPlume *= 0.45;
            nextVel += normalize(centered + vec2(1e-4)) * wave * 0.45;
        }
    }

    // Circular rim damping
    float wallMask = smoothstep(basinRadius, basinRadius - 0.045, r);
    nextVel *= wallMask;

    fragColor = vec4(
        clamp(nextVel.x, -1.5, 1.5),
        clamp(nextVel.y, -1.5, 1.5),
        clamp(nextPlume, 0.0, 1.4),
        clamp(nextRipple, -1.0, 1.0)
    );
}
