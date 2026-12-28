#version 300 es
precision highp float;

in vec2 vLocalUv;
in vec2 vCanvasUv;
in vec4 vInkParams;  // x = angle, y = pigmentDensity, z = wetness, w = drySplit
in vec3 vBrushMeta;  // x = inkShade, y = strandDensity, z = arcLengthPx

uniform sampler2D uPaperFiberTex;

out vec4 fragColor;

float hash11(float p) {
    p = fract(p * 0.1031);
    p *= p + 33.33;
    p *= p + p;
    return fract(p);
}

void main() {
    float dist = length(vLocalUv);
    if (dist > 1.06) discard;

    vec4 fiber = texture(uPaperFiberTex, vCanvasUv);
    float tooth = fiber.r;
    float porosity = fiber.g;

    float pigment = vInkParams.y;
    float wetness = vInkParams.z;
    float drySplit = vInkParams.w;
    float inkShade = vBrushMeta.x;
    float strandDensity = vBrushMeta.y;
    float arcLen = vBrushMeta.z;

    // Soft organic ellipse edge disturbed subtly by paper fiber tooth
    float edgeNoise = (tooth - 0.5) * (0.22 + drySplit * 0.34);
    float radialAlpha = smoothstep(1.02, 0.22, dist + edgeNoise);

    // Bristle strand modulation across brush width (produces authentic 飞白 / flying white)
    float acrossCoord = vLocalUv.y * strandDensity;
    float strandIdx = floor(acrossCoord);
    float strandFrac = fract(acrossCoord);
    float strandSeed = hash11(strandIdx * 1.73 + 5.1);
    float strandWave = sin((acrossCoord + sin(arcLen * 0.015 + strandSeed * 6.283) * 0.35) * 3.14159);
    float bristleRidge = 0.5 + 0.5 * strandWave;
    float individualTrack = smoothstep(0.15, 0.85, sin(strandFrac * 3.14159)) * (0.55 + 0.45 * strandSeed);

    // Combine bristle ridges with Xuan paper tooth height:
    // High drySplit lets only elevated paper tooth + thick bristle tips transfer pigment
    float dryThreshold = mix(0.02, 0.72, drySplit);
    float strandCatch = smoothstep(
        dryThreshold - 0.18,
        dryThreshold + 0.24,
        bristleRidge * 0.52 + individualTrack * 0.32 + tooth * 0.46
    );

    float coverage = radialAlpha * mix(1.0, strandCatch, smoothstep(0.08, 0.88, drySplit));
    if (coverage < 0.008) discard;

    // Slight center richness + perimeter capillary seed
    float depositedPigment = coverage * pigment * (0.28 + 0.22 * porosity) * inkShade;
    float depositedWater = coverage * wetness * (0.34 + 0.18 * porosity);

    // Write into wetInkFbo (additive blend accumulates dense strokes smoothly):
    // R = mobile pigment, G = mobile water, B = fresh stroke pulse, A = weighted shade
    fragColor = vec4(depositedPigment, depositedWater, coverage * 0.25, depositedPigment * inkShade);
}
