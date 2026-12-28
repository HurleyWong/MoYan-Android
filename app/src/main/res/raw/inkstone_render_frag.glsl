#version 300 es
precision highp float;

in vec2 vUv;
out vec4 fragColor;

uniform sampler2D uStateTex;
uniform vec2 uTexelSize;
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

float poolSdf(vec2 uv) {
    vec2 p = (uv - vec2(0.50, 0.44)) / vec2(0.32, 0.28);
    return length(p) - 1.0;
}

float bowlSdf(vec2 uv) {
    vec2 p = (uv - vec2(0.50, 0.50)) / vec2(0.45, 0.43);
    return length(p) - 1.0;
}

float outerSdf(vec2 uv) {
    vec2 p = (uv - vec2(0.50, 0.50)) / vec2(0.485, 0.470);
    return length(p) - 1.0;
}

void main() {
    float oSdf = outerSdf(vUv);
    if (oSdf > 0.025) {
        fragColor = vec4(0.0);
        return;
    }

    float bSdf = bowlSdf(vUv);
    float pSdf = poolSdf(vUv);

    // Carved Duan stone texture (端砚紫青细石纹)
    float grain = noise(vUv * 42.0) * 0.6 + noise(vUv * 120.0) * 0.4;
    vec3 stoneOuter = vec3(0.165, 0.160, 0.168) + (grain - 0.5) * 0.04;
    vec3 stoneBevel = vec3(0.125, 0.122, 0.130) + (grain - 0.5) * 0.03;

    // Sculpted rim lighting from upper-left studio lamp (GL bottom-up UV: +Y is up)
    vec2 radial = normalize(vUv - vec2(0.50, 0.50) + vec2(1e-4));
    vec2 lightDir = normalize(vec2(-0.65, 0.75));
    float rimHighlight = max(0.0, dot(radial, lightDir));

    vec3 color = stoneOuter;
    if (bSdf < 0.0) {
        // Inside carved bowl: recessed shadow + inner bevel slope
        float slopeShade = 0.78 + 0.30 * max(0.0, dot(-radial, lightDir));
        color = stoneBevel * slopeShade;
        // Subtle grinding area polish on upper 砚堂 (vUv.y ~ 0.76)
        float grindPad = exp(-length((vUv - vec2(0.50, 0.76)) / vec2(0.24, 0.14)) * 1.4);
        color += vec3(0.03, 0.03, 0.035) * grindPad;
    } else {
        // Raised outer stone lip highlight
        float lipCurve = sin(clamp(-oSdf / 0.055, 0.0, 1.0) * 3.14159);
        color += vec3(0.09, 0.085, 0.082) * lipCurve * (0.4 + 0.6 * rimHighlight);
    }

    vec4 sim = texture(uStateTex, vUv);

    // 1. Render glistening rim ink film & trickling rivulets (逼墨动态挂壁回流)
    float rimFilm = sim.a;
    if (pSdf >= -0.025 && bSdf < 0.02 && rimFilm > 0.015) {
        float aL = texture(uStateTex, vUv - vec2(uTexelSize.x, 0.0)).a;
        float aR = texture(uStateTex, vUv + vec2(uTexelSize.x, 0.0)).a;
        float aD = texture(uStateTex, vUv - vec2(0.0, uTexelSize.y)).a;
        float aU = texture(uStateTex, vUv + vec2(0.0, uTexelSize.y)).a;
        vec3 rimNormal = normalize(vec3((aL - aR) * 3.5, (aD - aU) * 3.5, 1.0));
        vec3 halfVec = normalize(vec3(-0.45, 0.55, 1.0));
        float wetSpec = pow(max(0.0, dot(rimNormal, halfVec)), 36.0);

        float filmMask = smoothstep(0.015, 0.22, rimFilm);
        vec3 inkFilmRgb = mix(vec3(0.05, 0.05, 0.06), uInkTintRgb * 0.12, uPoolConcentration);
        color = mix(color, inkFilmRgb, filmMask * 0.88) + vec3(0.42, 0.44, 0.48) * wetSpec * filmMask;
    }

    // 2. Render live liquid ink pool with real-time ripple normals & glossy Fresnel sheen
    if (pSdf < 0.02) {
        float poolMask = smoothstep(0.02, -0.04, pSdf);
        float hL = texture(uStateTex, vUv - vec2(uTexelSize.x, 0.0)).r;
        float hR = texture(uStateTex, vUv + vec2(uTexelSize.x, 0.0)).r;
        float hD = texture(uStateTex, vUv - vec2(0.0, uTexelSize.y)).r;
        float hU = texture(uStateTex, vUv + vec2(0.0, uTexelSize.y)).r;

        vec3 normal = normalize(vec3((hL - hR) * 4.8, (hD - hU) * 4.8, 1.0));
        vec3 viewDir = vec3(0.0, 0.0, 1.0);
        vec3 light3D = normalize(vec3(-0.48, 0.58, 0.85));
        vec3 halfVec = normalize(light3D + viewDir);

        float specMain = pow(max(0.0, dot(normal, halfVec)), 64.0);
        float specBroad = pow(max(0.0, dot(normal, normalize(vec3(0.35, -0.45, 0.9)))), 18.0);
        float fresnel = pow(1.0 - max(0.0, dot(normal, viewDir)), 3.0);

        // Ink pool gets deeper & richer black as concentration grows via grinding (研墨)
        float localConc = clamp(mix(uPoolConcentration, sim.b, 0.55), 0.08, 1.0);
        vec3 clearWaterPool = mix(stoneBevel * 0.82, vec3(0.08, 0.10, 0.11), 0.55);
        vec3 richInkPool = mix(vec3(0.018, 0.020, 0.024), uInkTintRgb * 0.09, 0.35);
        vec3 poolColor = mix(clearWaterPool, richInkPool, smoothstep(0.08, 0.88, localConc));

        // Subtle swirling pigment sheen streaks visible inside the ink
        float swirlGlow = (sim.b - uPoolConcentration) * 0.14;
        poolColor += vec3(0.05, 0.06, 0.08) * abs(swirlGlow);

        // Specular lamp reflection rippling across moving ink surface!
        poolColor += vec3(0.72, 0.74, 0.78) * specMain * (0.45 + 0.55 * uPoolVolume);
        poolColor += vec3(0.24, 0.27, 0.32) * specBroad * 0.45;
        poolColor += vec3(0.16, 0.18, 0.22) * fresnel;

        // Meniscus dark shadow ring around pool wall
        float meniscus = smoothstep(-0.12, 0.0, pSdf);
        poolColor *= (1.0 - meniscus * 0.35);

        color = mix(color, poolColor, poolMask);
    }

    // Active stylus brush/inkstick contact halo inside inkstone
    if (uTouchActive > 0.5) {
        float d = length(vUv - uTouchPos);
        float shadow = exp(-d * d / (0.065 * 0.065));
        color *= (1.0 - shadow * 0.32);
    }

    // Smooth anti-aliased outer alpha boundary + soft drop shadow rim
    float alpha = smoothstep(0.012, -0.018, oSdf);
    fragColor = vec4(clamp(color, 0.0, 1.0), alpha);
}
