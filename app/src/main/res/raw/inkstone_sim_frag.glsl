#version 300 es
precision highp float;

in vec2 vUv;
out vec4 fragColor;

// Inside 墨池:  R=waveH, G=waveVel, B=inkSwirlField, A=0
// Outside 墨池: R=freshDabBloom(点墨微扩散/光泽脉冲), G=beadTension, B=conc, A=rimAndTangInkFilm(点墨墨珠/逼墨回流)
uniform sampler2D uStateTex;
uniform vec2 uTexelSize;
uniform float uDt;

// Active stylus/brush interaction in isotropic inkstone UV space [0..1]
uniform vec2 uTouchPos;
uniform vec2 uTouchVel;
uniform float uTouchActive;   // 0=idle, 1=grinding(研墨), 2=dipping(蘸墨), 3=dab/wipe(点墨/逼墨)
uniform float uTouchPressure;
uniform float uPoolConcentration;
uniform float uRimDepositAmount;
uniform float uDabPulse;      // Transient tap-ink impulse [0..1] on rim dab (轻轻点墨)
uniform vec2 uDabOrigin;      // Isotropic UV where rim dab landed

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
float outerSdf(vec2 uv) {
    return sdRoundedBox(uv - vec2(0.50, 0.50), vec2(0.395, 0.465), 0.056);
}

float chamberSdf(vec2 uv) {
    return sdRoundedBox(uv - vec2(0.50, 0.50), vec2(0.335, 0.405), 0.036);
}

float poolSdf(vec2 uv) {
    return sdRoundedBox(uv - vec2(0.50, 0.725), vec2(0.295, 0.135), 0.030);
}

void main() {
    vec4 cur = texture(uStateTex, vUv);
    float oSdf = outerSdf(vUv);
    float cSdf = chamberSdf(vUv);
    float pSdf = poolSdf(vUv);
    bool inPool = pSdf < 0.0;
    // Entire carved Duan inkstone surface outside the sunken pool supports rim dabbing (端砚周边全缘点墨!)
    bool onStoneSurface = (pSdf >= -0.014) && (oSdf < -0.005);

    float dtScaled = clamp(uDt * 60.0, 0.2, 1.4);

    if (inPool) {
        // 1. 2D Shallow-Water Wave & Vortex Simulation inside the Upper Rectangular Ink Pool (墨池)
        float h = cur.r;
        float vel = cur.g;
        float swirl = cur.b;

        float hL = texture(uStateTex, vUv - vec2(uTexelSize.x, 0.0)).r;
        float hR = texture(uStateTex, vUv + vec2(uTexelSize.x, 0.0)).r;
        float hD = texture(uStateTex, vUv - vec2(0.0, uTexelSize.y)).r;
        float hU = texture(uStateTex, vUv + vec2(0.0, uTexelSize.y)).r;

        float laplacian = (hL + hR + hD + hU - 4.0 * h);
        float nextVel = vel + laplacian * 0.26 * dtScaled;
        nextVel *= pow(0.945, dtScaled);
        float nextH = (h + nextVel * dtScaled) * pow(0.985, dtScaled);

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
        float nextSwirl = mix(advSwirl, uPoolConcentration, 0.016 * dtScaled);

        // Brush dipping wave & concentric ring wake (Mali-safe square)
        if (uTouchActive > 1.5 && uTouchActive < 2.5) {
            float d = length(vUv - uTouchPos);
            float brushR = 0.064;
            float pulse = exp(-(d * d) / (brushR * brushR));
            float speedMag = clamp(length(uTouchVel) * 0.08, 0.12, 1.0);
            nextVel -= pulse * (0.16 + 0.25 * speedMag) * uTouchPressure * dtScaled;
            float rw = (d - brushR * 0.92) / 0.028;
            float wake = exp(-(rw * rw)) * speedMag;
            nextVel += wake * 0.15 * dtScaled;
            nextSwirl = clamp(nextSwirl + pulse * 0.15 * sin(d * 60.0 + uTouchPos.x * 18.0), 0.05, 1.0);
        }

        // Trickling rivulets or nearby rim dabs entering the pool lip gently excite meniscus ripples!
        if (pSdf > -0.055) {
            float feedDown = texture(uStateTex, vUv - vec2(0.0, uTexelSize.y * 2.5)).a;
            float feedLeft = texture(uStateTex, vUv - vec2(uTexelSize.x * 2.5, 0.0)).a;
            float feedRight = texture(uStateTex, vUv + vec2(uTexelSize.x * 2.5, 0.0)).a;
            float feedUp = texture(uStateTex, vUv + vec2(0.0, uTexelSize.y * 2.5)).a;
            float feeding = max(max(feedDown, feedUp), max(feedLeft, feedRight));
            nextVel += feeding * 0.028 * dtScaled;
            if (uDabPulse > 0.05) {
                float dd = length(vUv - uDabOrigin);
                nextVel += exp(-(dd * dd) / (0.10 * 0.10)) * uDabPulse * 0.11 * dtScaled;
            }
        }

        fragColor = vec4(
            clamp(nextH, -1.0, 1.0),
            clamp(nextVel, -1.0, 1.0),
            clamp(nextSwirl, 0.0, 1.0),
            0.0
        );
        return;
    }

    if (onStoneSurface) {
        // 2. Full-Perimeter Rim Ink Beads (点墨/掭笔) + Sloped 砚堂/池沿 Gravity Rivulet Drain-Back!
        float fresh = cur.r;
        float beadHold = cur.g;
        float film = cur.a;

        // Direction from current stone position toward the sunken upper pool
        vec2 targetInPool = vec2(clamp(vUv.x, 0.24, 0.76), clamp(vUv.y, 0.62, 0.80));
        vec2 toPool = targetInPool - vUv;
        float distToPool = max(length(toPool), 0.001);
        vec2 drainDir = toPool / distToPool;

        bool onFlatOuterRim = cSdf >= -0.008;
        float nextFilm = film;

        // Sample 4 neighbors for gentle surface-tension capillary bloom right after a dab
        float aL = texture(uStateTex, vUv - vec2(uTexelSize.x, 0.0)).a;
        float aR = texture(uStateTex, vUv + vec2(uTexelSize.x, 0.0)).a;
        float aD = texture(uStateTex, vUv - vec2(0.0, uTexelSize.y)).a;
        float aU = texture(uStateTex, vUv + vec2(0.0, uTexelSize.y)).a;
        float avg4 = (aL + aR + aD + aU) * 0.25;

        if (onFlatOuterRim) {
            // Flat carved Duan rim (端砚周边砚边): dabbed ink forms raised glossy beads that gently
            // settle via surface tension, with only inner-lip overflow weeping slowly down into chamber
            float bloomRate = clamp((0.18 * fresh + 0.015) * dtScaled, 0.0, 0.28);
            nextFilm = mix(film, avg4, bloomRate);

            // Inner rim bevel near chamber wall gently pulls excess bead over edge
            if (cSdf < 0.022 && film > 0.28) {
                vec2 uphillUv = vUv - drainDir * (0.0022 * dtScaled);
                float upFilm = texture(uStateTex, clamp(uphillUv, vec2(0.02), vec2(0.98))).a;
                nextFilm = mix(nextFilm, upFilm * 0.90, 0.22 * dtScaled);
            }
            // Slow evaporation keeps rim ink beads visibly glossy for ~10-14 seconds
            nextFilm *= pow(0.9974, dtScaled);
        } else {
            // Inside recessed 砚堂 & sloped pool bevel lip (逼墨斜坡沿):
            // Light dabs bead gently; heavier film forms thin glistening rivulets flowing back into 墨池!
            float channelNoise = 0.65 + 0.65 * sin(vUv.x * 84.0 + hash21(floor(vUv * 44.0)) * 0.65);
            float slopeFactor = smoothstep(0.14, 0.58, vUv.y);
            float gravityFlow = smoothstep(0.16, 0.62, film);
            float drainSpeed = (0.0014 + film * 0.0068 * gravityFlow * (0.45 + 0.90 * slopeFactor)) * channelNoise * dtScaled;

            vec2 uphillUv = vUv - drainDir * drainSpeed;
            float upstreamFilm = texture(uStateTex, clamp(uphillUv, vec2(0.02), vec2(0.98))).a;
            vec2 sideAxis = vec2(-drainDir.y, drainDir.x);
            float sideL = texture(uStateTex, vUv + sideAxis * uTexelSize.x * 1.25).a;
            float sideR = texture(uStateTex, vUv - sideAxis * uTexelSize.x * 1.25).a;

            float advectWeight = mix(0.16, 0.42, gravityFlow);
            nextFilm = mix(film, upstreamFilm * 0.86 + (sideL + sideR) * 0.07, advectWeight);
            // Fresh dab micro-spread
            if (fresh > 0.04) {
                nextFilm = mix(nextFilm, avg4, clamp(fresh * 0.16 * dtScaled, 0.0, 0.24));
            }
            nextFilm *= pow(0.9958, dtScaled);
        }

        float nextFresh = fresh * pow(0.90, dtScaled);
        float nextBeadHold = beadHold * pow(0.992, dtScaled);

        // Grinding (uTouchActive == 1) leaves lush glossy wet ink track on 砚堂
        if (uTouchActive > 0.5 && uTouchActive < 1.5 && cSdf < 0.006) {
            float d = length(vUv - uTouchPos);
            float grindSpot = exp(-(d * d) / (0.092 * 0.092));
            nextFilm = clamp(nextFilm + grindSpot * 0.40 * uTouchPressure * dtScaled, 0.0, 1.25);
            nextFresh = max(nextFresh, grindSpot * 0.55);
        }

        // Tap-Ink / 轻点点墨 (uDabPulse > 0): oriented pointed-brush teardrop droplet blooming onto rim!
        if (uDabPulse > 0.01) {
            vec2 rel = vUv - uDabOrigin;
            // Point the subtle brush-tip teardrop gently toward the ink pool
            vec2 dabAxis = normalize(vec2(clamp(uDabOrigin.x, 0.26, 0.74), 0.72) - uDabOrigin + vec2(0.0001, 0.001));
            vec2 dabSide = vec2(-dabAxis.y, dabAxis.x);
            float along = dot(rel, dabAxis);
            float across = dot(rel, dabSide);
            // Subtle tapered brush-tip oval (slightly fuller heel, sleek tapered tip)
            float widthScale = mix(0.036, 0.025, clamp(along * 12.0 + 0.5, 0.0, 1.0));
            float lenScale = 0.048;
            float u = along / lenScale;
            float v = across / widthScale;
            float dropR2 = u * u + v * v;
            float organic = 0.92 + 0.14 * sin(atan(v, u) * 3.0 + uDabOrigin.x * 23.0);
            float dabSpot = exp(-dropR2 * organic * 1.15);
            float addBead = dabSpot * uDabPulse * (0.52 + uRimDepositAmount * 0.45) * dtScaled;
            nextFilm = clamp(nextFilm + addBead, 0.0, 1.35);
            nextFresh = max(nextFresh, dabSpot * uDabPulse);
            nextBeadHold = max(nextBeadHold, dabSpot * 0.95);
        }

        // Continuous rim wiping / 逼墨 drag (uTouchActive == 3)
        if (uTouchActive > 2.5 || uRimDepositAmount > 0.008) {
            float d = length(vUv - uTouchPos);
            float wipeR = onFlatOuterRim ? 0.044 : 0.062;
            float wipeSpot = exp(-(d * d) / (wipeR * wipeR));
            float strength = (uTouchActive > 2.5 ? 0.34 : 0.0) + uRimDepositAmount * 0.52;
            nextFilm = clamp(nextFilm + wipeSpot * strength * dtScaled, 0.0, 1.30);
            nextFresh = max(nextFresh, wipeSpot * 0.65);
            nextBeadHold = max(nextBeadHold, wipeSpot * 0.85);
        }

        fragColor = vec4(
            clamp(nextFresh, 0.0, 1.0),
            clamp(nextBeadHold, 0.0, 1.0),
            uPoolConcentration,
            clamp(nextFilm, 0.0, 1.35)
        );
        return;
    }

    fragColor = vec4(0.0, 0.0, uPoolConcentration, 0.0);
}
