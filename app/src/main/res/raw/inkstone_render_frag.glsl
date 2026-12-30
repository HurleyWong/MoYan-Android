#version 300 es
precision highp float;

in vec2 vUv;
out vec4 fragColor;

uniform sampler2D uStateTex;
uniform vec2 uTexelSize;
uniform float uViewAspect;        // viewWidth / viewHeight for exact non-distorted Duan rectangle
uniform float uPoolConcentration;
uniform float uPoolVolume;
uniform vec3 uInkTintRgb;
uniform vec2 uTouchPos;
uniform float uTouchActive;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 19.19);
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

float sdRoundedBox(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + vec2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

// Classic Rectangular Rounded-Corner Duan Inkstone (传统长方圆角抄手端砚 — 4:5 黄金规整比例)
float outerSdf(vec2 uv) {
    return sdRoundedBox(uv - vec2(0.50, 0.50), vec2(0.395, 0.465), 0.056);
}

float chamberSdf(vec2 uv) {
    return sdRoundedBox(uv - vec2(0.50, 0.50), vec2(0.335, 0.405), 0.036);
}

float poolSdf(vec2 uv) {
    return sdRoundedBox(uv - vec2(0.50, 0.725), vec2(0.295, 0.135), 0.030);
}

// Map viewport UV into isotropic square UV preserving exact 1:1 geometric symmetry
vec2 toIsoUv(vec2 uv, float aspect) {
    vec2 c = uv - 0.5;
    if (aspect > 1.0) {
        c.x *= aspect;
    } else {
        c.y /= max(aspect, 0.01);
    }
    return c + 0.5;
}

void main() {
    vec2 isoUv = toIsoUv(vUv, uViewAspect);
    float oSdf = outerSdf(isoUv);
    if (oSdf > 0.035) {
        fragColor = vec4(0.0);
        return;
    }

    // Soft ambient desk drop-shadow right outside carved stone perimeter
    if (oSdf > 0.0) {
        float shadowAlpha = exp(-oSdf * 85.0) * 0.48;
        fragColor = vec4(0.03, 0.025, 0.02, shadowAlpha);
        return;
    }

    float cSdf = chamberSdf(isoUv);
    float pSdf = poolSdf(isoUv);

    // Authentic Laokeng Duan Stone (老坑端砚紫青细润石纹 + 微弱金线青花)
    float fineGrain = noise(isoUv * 48.0) * 0.55 + noise(isoUv * 135.0) * 0.45;
    float mineralVein = smoothstep(0.62, 0.88, noise(vec2(isoUv.x * 14.0 + isoUv.y * 5.0, isoUv.y * 22.0)));
    vec3 duanBorder = vec3(0.195, 0.172, 0.188) + (fineGrain - 0.5) * 0.035 + vec3(0.032, 0.026, 0.038) * mineralVein;
    vec3 duanTang = vec3(0.145, 0.132, 0.144) + (fineGrain - 0.5) * 0.024 + vec3(0.020, 0.018, 0.026) * mineralVein;

    vec2 lightDir = normalize(vec2(-0.60, 0.80));
    // Compute outer bevel normal analytically via SDF finite difference
    float eps = 0.004;
    vec2 oGrad = normalize(vec2(
        outerSdf(isoUv + vec2(eps, 0.0)) - outerSdf(isoUv - vec2(eps, 0.0)),
        outerSdf(isoUv + vec2(0.0, eps)) - outerSdf(isoUv - vec2(0.0, eps))
    ) + vec2(1e-5));

    vec3 color = duanBorder;

    if (cSdf >= 0.0) {
        // Raised carved outer Duan stone wall (规整砚边 + 倒角高光)
        float bevelBand = smoothstep(0.060, 0.0, -oSdf);
        float innerEdge = smoothstep(0.024, 0.0, cSdf);
        float topLeftLit = max(0.0, dot(-oGrad, lightDir));
        color += vec3(0.10, 0.092, 0.098) * bevelBand * (0.28 + 0.72 * topLeftLit);
        color -= vec3(0.045) * innerEdge * (0.4 + 0.6 * max(0.0, dot(oGrad, lightDir)));

        // Subtle traditional carved double-fillet line (线刻装饰边, Mali-safe square)
        float gd = abs(cSdf - 0.028) / 0.0045;
        float groove = exp(-(gd * gd));
        color *= (1.0 - groove * 0.22);

        // Authentic Duan Stone "Eye" (鸲鹆石眼 — classic olive-jade mineral accent on upper-right frame)
        float eyeDist = length((isoUv - vec2(0.77, 0.915)) * vec2(1.0, 1.15));
        if (eyeDist < 0.026) {
            float ring = smoothstep(0.026, 0.014, eyeDist);
            float pupil = smoothstep(0.010, 0.003, eyeDist);
            vec3 jadeEye = mix(vec3(0.32, 0.37, 0.28), vec3(0.11, 0.13, 0.10), pupil);
            color = mix(color, jadeEye, ring * 0.65);
        }
    } else {
        // Inside carved inner chamber: smooth sloped 砚堂 + recessed inner wall shadow
        float wallShadow = smoothstep(-0.048, 0.0, cSdf);
        // Gentle downward slope illumination from bottom 砚堂 up toward sunken upper 墨池
        float tangSlope = 0.88 + 0.18 * smoothstep(0.12, 0.58, isoUv.y);
        color = duanTang * tangSlope * (1.0 - wallShadow * 0.28);

        // Subtle carved stepped bevel divider between 砚堂 and upper sunken 墨池 (逼墨斜坡沿)
        if (isoUv.y > 0.54 && isoUv.y < 0.60 && abs(isoUv.x - 0.50) < 0.305) {
            float lipCurve = sin(clamp((isoUv.y - 0.54) / 0.06, 0.0, 1.0) * 3.14159);
            color += vec3(0.055, 0.050, 0.056) * lipCurve;
        }
    }

    vec4 sim = texture(uStateTex, clamp(isoUv, vec2(0.0), vec2(1.0)));

    // 1. Glossy 3D Ink Beads on Full Duan Rim & Trickling Rivulets on 砚堂 / 池沿 (周边点墨 + 研墨 + 逼墨回流)
    float film = sim.a;
    float freshPulse = sim.r;
    if (oSdf < -0.004 && pSdf >= -0.012 && film > 0.010) {
        float aL = texture(uStateTex, isoUv - vec2(uTexelSize.x, 0.0)).a;
        float aR = texture(uStateTex, isoUv + vec2(uTexelSize.x, 0.0)).a;
        float aD = texture(uStateTex, isoUv - vec2(0.0, uTexelSize.y)).a;
        float aU = texture(uStateTex, isoUv + vec2(0.0, uTexelSize.y)).a;

        // Analytical 3D domed meniscus normal of the liquid ink droplet sitting on the stone
        vec3 filmNormal = normalize(vec3((aL - aR) * 5.2, (aD - aU) * 5.2, 1.0));
        vec3 halfVecMain = normalize(vec3(-0.44, 0.56, 1.0));
        vec3 halfVecSoft = normalize(vec3(0.32, 0.42, 1.0));
        float wetSpecSharp = pow(max(0.0001, dot(filmNormal, halfVecMain)), 68.0);
        float wetSpecBroad = pow(max(0.0001, dot(filmNormal, halfVecSoft)), 16.0);
        float rimFresnel = clamp(1.0 - filmNormal.z, 0.0, 1.0);

        float filmMask = smoothstep(0.010, 0.16, film);
        // Subtle dark contact meniscus shadow around droplet perimeter gives 3D relief
        float meniscusEdge = smoothstep(0.010, 0.075, film) * smoothstep(0.24, 0.075, film);
        vec3 wetInkDeep = mix(vec3(0.018, 0.020, 0.025), uInkTintRgb * 0.10, 0.45);
        vec3 wetInkThin = mix(duanBorder * 0.42, wetInkDeep, smoothstep(0.04, 0.36, film));
        vec3 inkBody = mix(wetInkThin, wetInkDeep, smoothstep(0.18, 0.65, film));

        color = mix(color, inkBody, filmMask * 0.93);
        color *= (1.0 - meniscusEdge * 0.24);
        // Studio skylight glint + fresh-dab subtle liquid shimmer
        float glintBoost = 1.0 + freshPulse * 0.55;
        color += vec3(0.70, 0.72, 0.78) * wetSpecSharp * filmMask * glintBoost;
        color += vec3(0.22, 0.24, 0.28) * wetSpecBroad * filmMask * 0.42;
        color += vec3(0.18, 0.20, 0.24) * rimFresnel * filmMask * 0.70;
    }

    // 2. Sunken Upper Rectangular Ink Pool (墨池) with Live Ripple Normals & Fresnel Sheen
    if (pSdf < 0.015) {
        float poolMask = smoothstep(0.015, -0.018, pSdf);
        float hL = texture(uStateTex, isoUv - vec2(uTexelSize.x, 0.0)).r;
        float hR = texture(uStateTex, isoUv + vec2(uTexelSize.x, 0.0)).r;
        float hD = texture(uStateTex, isoUv - vec2(0.0, uTexelSize.y)).r;
        float hU = texture(uStateTex, isoUv + vec2(0.0, uTexelSize.y)).r;

        vec3 normal = normalize(vec3((hL - hR) * 4.8, (hD - hU) * 4.8, 1.0));
        vec3 viewDir = vec3(0.0, 0.0, 1.0);
        vec3 light3D = normalize(vec3(-0.48, 0.58, 0.85));
        vec3 halfVec = normalize(light3D + viewDir);

        float specMain = pow(max(0.0, dot(normal, halfVec)), 64.0);
        float specBroad = pow(max(0.0, dot(normal, normalize(vec3(0.35, 0.45, 0.9)))), 18.0);
        float fresnel = pow(1.0 - max(0.0, dot(normal, viewDir)), 3.0);

        float localConc = clamp(mix(uPoolConcentration, sim.b, 0.55), 0.08, 1.0);
        vec3 clearPool = mix(duanTang * 0.78, vec3(0.08, 0.09, 0.10), 0.55);
        vec3 deepInk = mix(vec3(0.015, 0.016, 0.020), uInkTintRgb * 0.09, 0.35);
        vec3 poolColor = mix(clearPool, deepInk, smoothstep(0.08, 0.88, localConc));

        float swirlGlow = abs(sim.b - uPoolConcentration) * 0.14;
        poolColor += vec3(0.05, 0.06, 0.08) * swirlGlow;
        poolColor += vec3(0.74, 0.76, 0.80) * specMain * (0.45 + 0.55 * uPoolVolume);
        poolColor += vec3(0.24, 0.27, 0.32) * specBroad * 0.45;
        poolColor += vec3(0.15, 0.17, 0.21) * fresnel;

        // Deep carved pool wall meniscus shadow
        float meniscus = smoothstep(-0.045, 0.0, pSdf);
        poolColor *= (1.0 - meniscus * 0.38);

        color = mix(color, poolColor, poolMask);
    }

    // Active stylus contact shadow inside inkstone
    if (uTouchActive > 0.5) {
        float d = length(isoUv - uTouchPos);
        float contactShadow = exp(-(d * d) / (0.060 * 0.060));
        color *= (1.0 - contactShadow * 0.30);
    }

    float alpha = smoothstep(0.008, -0.008, oSdf);
    fragColor = vec4(clamp(color, 0.0, 1.0), alpha);
}
