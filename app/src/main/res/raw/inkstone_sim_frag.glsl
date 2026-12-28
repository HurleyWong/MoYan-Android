#version 300 es
precision highp float;

in vec2 vUv;
out vec4 fragColor;

uniform sampler2D uStateTex; // R=waveH, G=waveVel, B=inkSwirlField, A=rimAndTangInkFilm(研墨/逼墨回流)
uniform vec2 uTexelSize;
uniform float uDt;

// Active stylus/brush interaction in isotropic inkstone UV space [0..1]
uniform vec2 uTouchPos;
uniform vec2 uTouchVel;
uniform float uTouchActive;   // 0=idle, 1=grinding(研墨), 2=dipping(蘸墨), 3=wiping(逼墨)
uniform float uTouchPressure;
uniform float uPoolConcentration;
uniform float uRimDepositAmount;

float hash21(vec2 p) {
    p = fract(p * vec2(234.34, 435.345));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

// Exact Euclidean signed distance for a symmetric rounded rectangle
float sdRoundedBox(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + vec2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

// Classic Duan Inkstone (传统长方圆角抄手端砚 — 上池下堂):
// Inner carved chamber (砚边内腔)
float chamberSdf(vec2 uv) {
    return sdRoundedBox(uv - vec2(0.50, 0.50), vec2(0.335, 0.405), 0.036);
}

// Upper sunken ink pool (墨池 — 蘸墨区)
float poolSdf(vec2 uv) {
    return sdRoundedBox(uv - vec2(0.50, 0.725), vec2(0.295, 0.135), 0.030);
}

void main() {
    vec4 cur = texture(uStateTex, vUv);
    float h = cur.r;
    float vel = cur.g;
    float swirl = cur.b;
    float film = cur.a;

    float cSdf = chamberSdf(vUv);
    float pSdf = poolSdf(vUv);
    bool inPool = pSdf < 0.0;
    bool onTangOrRim = (pSdf >= -0.015) && (cSdf < 0.015);

    float dtScaled = clamp(uDt * 60.0, 0.2, 1.4);

    // 1. 2D Shallow-Water Wave & Vortex Simulation inside the Upper Rectangular Ink Pool (墨池)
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
        nextVel *= pow(0.945, dtScaled);
        nextH += nextVel * dtScaled;
        nextH *= pow(0.985, dtScaled);

        // Soft damping along carved pool walls
        float wallDamp = smoothstep(0.0, -0.045, pSdf);
        nextH *= wallDamp;

        // Swirl advection during dipping/grinding
        vec2 advUv = vUv;
        if (uTouchActive > 0.5 && uTouchActive < 2.5) {
            vec2 toTouch = vUv - uTouchPos;
            float dist = length(toTouch);
            float influence = exp(-dist * dist * 46.0);
            vec2 tangent = vec2(-toTouch.y, toTouch.x) / max(dist, 0.035);
            advUv -= (uTouchVel * 0.0022 + tangent * 0.0045) * influence * dtScaled;
        }
        float advSwirl = texture(uStateTex, clamp(advUv, vec2(0.02), vec2(0.98))).b;
        nextSwirl = mix(advSwirl, uPoolConcentration, 0.016 * dtScaled);

        // Brush dipping wave & ring wake (Mali-safe square, never negative pow)
        if (uTouchActive > 1.5 && uTouchActive < 2.5) {
            float d = length(vUv - uTouchPos);
            float brushR = 0.068;
            float pulse = exp(-(d * d) / (brushR * brushR));
            float speedMag = clamp(length(uTouchVel) * 0.08, 0.10, 1.0);
            nextVel -= pulse * (0.16 + 0.26 * speedMag) * uTouchPressure * dtScaled;
            float rw = (d - brushR * 0.92) / 0.030;
            float wake = exp(-(rw * rw)) * speedMag;
            nextVel += wake * 0.14 * dtScaled;
            nextSwirl = clamp(nextSwirl + pulse * 0.15 * sin(d * 60.0 + uTouchPos.x * 18.0), 0.05, 1.0);
        }
    } else {
        nextH = 0.0;
        nextVel = 0.0;
        nextSwirl = uPoolConcentration;
    }

    // 2. Sloped 砚堂 & Pool Rim Ink Film + Gravity Rivulet Drain-Back into 墨池 (研墨润堂 + 逼墨挂壁回流)
    float nextFilm = 0.0;
    if (onTangOrRim) {
        // Compute uphill direction opposite to flow into the upper sunken pool (pool bottom edge at y = 0.59)
        vec2 targetInPool = vec2(clamp(vUv.x, 0.24, 0.76), 0.65);
        vec2 toPool = targetInPool - vUv;
        float distToPool = max(length(toPool), 0.001);
        vec2 drainDir = toPool / distToPool;

        // Micro-channeling stone texture creates thin glistening ink rivulets flowing back into the pool
        float channelNoise = 0.62 + 0.68 * sin(vUv.x * 86.0 + hash21(floor(vUv * 42.0)) * 0.65);
        float slopeFactor = smoothstep(0.14, 0.58, vUv.y); // steeper near pool bevel lip!
        float drainSpeed = (0.0024 + film * 0.0072 * (0.45 + 0.85 * slopeFactor)) * channelNoise * dtScaled;

        vec2 uphillUv = vUv - drainDir * drainSpeed;
        float upstreamFilm = texture(uStateTex, clamp(uphillUv, vec2(0.02), vec2(0.98))).a;
        vec2 sideAxis = vec2(-drainDir.y, drainDir.x);
        float sideL = texture(uStateTex, vUv + sideAxis * uTexelSize.x * 1.3).a;
        float sideR = texture(uStateTex, vUv - sideAxis * uTexelSize.x * 1.3).a;

        nextFilm = mix(film, upstreamFilm * 0.86 + (sideL + sideR) * 0.07, 0.40);
        nextFilm *= pow(0.992, dtScaled);

        // Grinding (uTouchActive == 1) leaves lush glossy wet ink track on 砚堂
        if (uTouchActive > 0.5 && uTouchActive < 1.5) {
            float d = length(vUv - uTouchPos);
            float grindSpot = exp(-(d * d) / (0.095 * 0.095));
            nextFilm = clamp(nextFilm + grindSpot * 0.42 * uTouchPressure * dtScaled, 0.0, 1.0);
        }
        // Wiping / 逼墨 (uTouchActive == 3) deposits thick glossy film along pool lip that trickles back in
        if (uTouchActive > 2.5 || uRimDepositAmount > 0.001) {
            float d = length(vUv - uTouchPos);
            float wipeSpot = exp(-(d * d) / (0.078 * 0.078));
            nextFilm = clamp(nextFilm + wipeSpot * (0.38 + uRimDepositAmount * 0.65) * dtScaled, 0.0, 1.0);
        }
    } else if (inPool && pSdf > -0.045) {
        // Trickling rivulets entering the pool lip gently excite meniscus ripples!
        float feeding = texture(uStateTex, vUv - vec2(0.0, uTexelSize.y * 2.5)).a;
        nextVel += feeding * 0.022 * dtScaled;
    }

    fragColor = vec4(
        clamp(nextH, -1.0, 1.0),
        clamp(nextVel, -1.0, 1.0),
        clamp(nextSwirl, 0.0, 1.0),
        clamp(nextFilm, 0.0, 1.0)
    );
}
