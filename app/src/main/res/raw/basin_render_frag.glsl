#version 300 es
precision highp float;

in vec2 vUv;
out vec4 fragColor;

uniform sampler2D uStateTex; // R=vx, G=vy, B=inkPlumeDensity, A=rippleHeight
uniform vec2 uTexelSize;
uniform float uViewAspect;     // Preserves exact circle geometry across all layouts
uniform float uWaterTurbidity; // 0 = crystal clear celadon water, 1 = murky dark wash
uniform vec3 uInkTintRgb;
uniform vec2 uTouchPos;
uniform float uTouchActive;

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
    vec2 centered = isoUv - vec2(0.5);
    float r = length(centered);
    float outerRadius = 0.482;
    float waterRadius = 0.415;

    if (r > outerRadius + 0.015) {
        fragColor = vec4(0.0);
        return;
    }

    vec2 dir = centered / max(r, 1e-4);
    vec2 lightDir = normalize(vec2(-0.62, 0.78));
    float rimLight = max(0.0, dot(dir, lightDir));

    // Celadon glazed porcelain bowl rim (龙泉青瓷水盂)
    vec3 celadonBase = vec3(0.66, 0.73, 0.69);
    vec3 celadonShadow = vec3(0.36, 0.43, 0.40);
    float rimProfile = sin(clamp((r - waterRadius) / (outerRadius - waterRadius), 0.0, 1.0) * 3.14159);
    vec3 ceramicRgb = mix(celadonShadow, celadonBase, 0.42 + 0.58 * rimLight);
    // Porcelain glaze specular arc on rim lip
    ceramicRgb += vec3(0.28, 0.30, 0.29) * pow(rimLight, 6.0) * rimProfile;
    // Delicate antique brown clay lip edge
    float edgeLip = smoothstep(outerRadius - 0.018, outerRadius, r);
    ceramicRgb = mix(ceramicRgb, vec3(0.36, 0.30, 0.24), edgeLip * 0.55);

    vec3 color = ceramicRgb;

    if (r < waterRadius + 0.012) {
        float waterMask = smoothstep(waterRadius + 0.012, waterRadius - 0.012, r);
        vec4 sim = texture(uStateTex, isoUv);

        // Compute water ripple normal for glistening reflections & caustics
        float rL = texture(uStateTex, isoUv - vec2(uTexelSize.x, 0.0)).a;
        float rR = texture(uStateTex, isoUv + vec2(uTexelSize.x, 0.0)).a;
        float rD = texture(uStateTex, isoUv - vec2(0.0, uTexelSize.y)).a;
        float rU = texture(uStateTex, isoUv + vec2(0.0, uTexelSize.y)).a;
        vec3 waterNormal = normalize(vec3((rL - rR) * 5.2, (rD - rU) * 5.2, 1.0));

        // Recessed porcelain bottom visible through clear water (fades as water gets murky)
        float bowlDepthShade = 1.0 - 0.22 * (r / waterRadius) * (r / waterRadius);
        float innerWallShadow = smoothstep(waterRadius - 0.08, waterRadius, r) * max(0.0, dot(dir, lightDir));
        vec3 clearWaterBottom = vec3(0.56, 0.65, 0.61) * bowlDepthShade * (1.0 - innerWallShadow * 0.35);

        // Background turbidity (水越洗越浑)
        vec3 murkyWater = mix(vec3(0.28, 0.31, 0.32), vec3(0.09, 0.10, 0.12), uWaterTurbidity);
        vec3 waterColor = mix(clearWaterBottom, murkyWater, smoothstep(0.0, 0.92, uWaterTurbidity));

        // Dynamic curling smoky ink plumes diffusing in real time!
        float plumeDensity = clamp(sim.b, 0.0, 1.4);
        vec3 plumeTrans = exp(-plumeDensity * 2.2 * (vec3(1.0) - uInkTintRgb * 0.15));
        waterColor *= plumeTrans;

        // Soft caustic glow + crisp overhead water ripple specular highlights
        vec3 light3D = normalize(vec3(-0.45, 0.58, 0.88));
        vec3 halfVec = normalize(light3D + vec3(0.0, 0.0, 1.0));
        float spec = pow(max(0.0, dot(waterNormal, halfVec)), 52.0);
        float caustic = max(0.0, (rL + rR + rD + rU - 4.0 * sim.a)) * 1.4;

        waterColor += vec3(0.75, 0.82, 0.80) * spec * 0.72;
        waterColor += vec3(0.22, 0.28, 0.26) * clamp(caustic, 0.0, 0.35) * (1.0 - uWaterTurbidity * 0.7);

        // Gentle brush tip ring underwater during active rinsing (Mali-safe square)
        if (uTouchActive > 0.5) {
            float d = length(isoUv - uTouchPos);
            float tw = (d - 0.055) / 0.022;
            float tipRing = exp(-(tw * tw));
            waterColor += vec3(0.32, 0.38, 0.36) * tipRing * 0.35;
        }

        color = mix(color, waterColor, waterMask);
    }

    float alpha = smoothstep(outerRadius + 0.008, outerRadius - 0.012, r);
    fragColor = vec4(clamp(color, 0.0, 1.0), alpha);
}
