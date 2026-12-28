#version 300 es
precision highp float;

in vec2 vUv;
out vec4 fragColor;

uniform sampler2D uStateTex; // R=waveH, G=waveVel, B=inkSwirlField, A=rimInkFilm(逼墨)
uniform vec2 uTexelSize;
uniform float uDt;

// Active stylus/brush interaction inside the inkstone view [0..1]
uniform vec2 uTouchPos;
uniform vec2 uTouchVel;
uniform float uTouchActive;   // 0=idle, 1=grinding, 2=dipping, 3=wiping(逼墨)
uniform float uTouchPressure;
uniform float uPoolConcentration;
uniform float uRimDepositAmount;

float hash21(vec2 p) {
    p = fract(p * vec2(234.34, 435.345));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

// Signed distance to inner elliptical ink pool (lower-center of slab in GL bottom-up UV)
float poolSdf(vec2 uv) {
    vec2 p = (uv - vec2(0.50, 0.44)) / vec2(0.32, 0.28);
    return length(p) - 1.0;
}

// Signed distance to full carved stone bowl inner bevel (includes 砚堂 grinding flat + 逼墨 rim)
float bowlSdf(vec2 uv) {
    vec2 p = (uv - vec2(0.50, 0.50)) / vec2(0.45, 0.43);
    return length(p) - 1.0;
}

void main() {
    vec4 cur = texture(uStateTex, vUv);
    float h = cur.r;
    float vel = cur.g;
    float swirl = cur.b;
    float rimFilm = cur.a;

    float pSdf = poolSdf(vUv);
    float bSdf = bowlSdf(vUv);
    bool inPool = pSdf < 0.0;
    bool onRim = (pSdf >= -0.02) && (bSdf < 0.04);

    float dtScaled = clamp(uDt * 60.0, 0.2, 1.4);

    // 1. 2D Shallow-Water Wave Simulation inside the Ink Pool (蘸墨/研墨实时波纹)
    float nextH = h;
    float nextVel = vel;
    float nextSwirl = swirl;
    if (inPool) {
        float hL = texture(uStateTex, vUv - vec2(uTexelSize.x, 0.0)).r;
        float hR = texture(uStateTex, vUv + vec2(uTexelSize.x, 0.0)).r;
        float hD = texture(uStateTex, vUv - vec2(0.0, uTexelSize.y)).r;
        float hU = texture(uStateTex, vUv + vec2(0.0, uTexelSize.y)).r;

        float laplacian = (hL + hR + hD + hU - 4.0 * h);
        nextVel += laplacian * 0.26 * dtScaled;
        nextVel *= pow(0.945, dtScaled); // Viscous glossy ink damping
        nextH += nextVel * dtScaled;
        nextH *= pow(0.985, dtScaled);

        // Soft edge damping near stone pool wall
        float edgeDamp = smoothstep(0.0, -0.14, pSdf);
        nextH *= edgeDamp;

        // Advect swirling ink pigment ribbons slightly when dipping or grinding
        vec2 advUv = vUv;
        if (uTouchActive > 0.5 && uTouchActive < 2.5) {
            vec2 toTouch = vUv - uTouchPos;
            float dist = length(toTouch);
            float influence = exp(-dist * dist * 42.0);
            vec2 tangent = vec2(-toTouch.y, toTouch.x) / max(dist, 0.04);
            advUv -= (uTouchVel * 0.0022 + tangent * 0.0045) * influence * dtScaled;
        }
        float advSwirl = texture(uStateTex, clamp(advUv, vec2(0.02), vec2(0.98))).b;
        nextSwirl = mix(advSwirl, uPoolConcentration, 0.015 * dtScaled);

        // Stylus ripple & vortex excitation
        if (uTouchActive > 0.5 && uTouchActive < 2.5) {
            float d = length(vUv - uTouchPos);
            float brushR = (uTouchActive < 1.5) ? 0.11 : 0.075; // Grinding stick wider than brush tip
            float pulse = exp(-d * d / (brushR * brushR));
            float speedMag = clamp(length(uTouchVel) * 0.08, 0.08, 1.0);
            nextVel -= pulse * (0.14 + 0.26 * speedMag) * uTouchPressure * dtScaled;
            // Ring wake around moving brush (Mali-safe: avoid pow() on signed difference)
            float rw = (d - brushR * 0.9) / 0.035;
            float wake = exp(-(rw * rw)) * speedMag;
            nextVel += wake * 0.12 * dtScaled;
            // Swirl bright/dark concentration streaks for visual fluid motion
            nextSwirl = clamp(nextSwirl + pulse * 0.16 * (sin(d * 55.0 + uTouchPos.x * 20.0)), 0.05, 1.0);
        }
    } else {
        nextH = 0.0;
        nextVel = 0.0;
        nextSwirl = uPoolConcentration;
    }

    // 2. Rim Ink Film & Gravity Rivulet Drain-Back (逼墨瓷壁/砚沿墨膜汇成细流淌回墨池!)
    float nextRimFilm = 0.0;
    if (onRim) {
        // Compute inward direction pointing down the sloped stone rim toward the ink pool center
        vec2 toCenter = vec2(0.50, 0.44) - vUv;
        float rLen = max(length(toCenter), 0.001);
        vec2 inwardDir = toCenter / rLen;

        // Organic micro-channeling noise makes film gather into distinct thin rivulets!
        float angle = atan(toCenter.y, toCenter.x);
        float rivuletChannel = 0.65 + 0.65 * sin(angle * 22.0 + hash21(floor(vUv * 40.0)) * 0.6);
        float drainSpeed = (0.0038 + rimFilm * 0.0085) * rivuletChannel * dtScaled;

        // Pull ink film from slightly further up the rim wall (outward) -> flows inward toward pool!
        vec2 uphillUv = vUv - inwardDir * drainSpeed;
        float upstreamFilm = texture(uStateTex, clamp(uphillUv, vec2(0.01), vec2(0.99))).a;
        float leftFilm = texture(uStateTex, vUv + vec2(-inwardDir.y, inwardDir.x) * uTexelSize.x * 1.4).a;
        float rightFilm = texture(uStateTex, vUv - vec2(-inwardDir.y, inwardDir.x) * uTexelSize.x * 1.4).a;

        // Surface tension coalesces film slightly sideways into rivulet beads
        nextRimFilm = mix(rimFilm, upstreamFilm * 0.86 + (leftFilm + rightFilm) * 0.07, 0.42);
        nextRimFilm *= pow(0.992, dtScaled);

        // Deposit glossy rim ink wherever brush wipes along the rim (逼墨)
        if (uTouchActive > 2.5 || uRimDepositAmount > 0.001) {
            float d = length(vUv - uTouchPos);
            float wipeSpot = exp(-d * d / (0.085 * 0.085));
            nextRimFilm = clamp(nextRimFilm + wipeSpot * (0.35 + uRimDepositAmount * 0.65) * dtScaled, 0.0, 1.0);
        }
    } else if (inPool && pSdf > -0.08) {
        // When a rivulet reaches the pool boundary, gently excite a tiny meniscus ripple!
        vec2 outward = normalize(vUv - vec2(0.50, 0.44));
        float feedingRivulet = texture(uStateTex, vUv + outward * uTexelSize * 2.5).a;
        nextVel += feedingRivulet * 0.018 * dtScaled;
    }

    fragColor = vec4(clamp(nextH, -1.0, 1.0), clamp(nextVel, -1.0, 1.0), clamp(nextSwirl, 0.0, 1.0), clamp(nextRimFilm, 0.0, 1.0));
}
