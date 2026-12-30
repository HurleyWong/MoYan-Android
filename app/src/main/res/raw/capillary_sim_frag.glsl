#version 300 es
precision highp float;

in vec2 vUv;
out vec4 fragColor;

uniform sampler2D uWetTex;        // R=mobilePigment, G=mobileWater, B=edgeAge, A=shadeAccum
uniform sampler2D uPaperFiberTex; // R=tooth, G=porosity, B=flowAngle, A=goldMask
uniform vec2 uTexelSize;
uniform float uBleedStrength;     // Paper-dependent capillary bleed (RAW_XUAN high, SIZED low)
uniform float uEvaporationRate;   // Paper-dependent drying speed
uniform float uDt;                // Frame delta clamped (sec)

void main() {
    vec4 center = texture(uWetTex, vUv);
    vec4 fiber = texture(uPaperFiberTex, vUv);

    float pigment = center.r;
    float water = center.g;
    float age = center.b;
    float shadeAccum = center.a;

    // Early out when pixel and neighbors are completely dry
    vec4 nL = texture(uWetTex, vUv - vec2(uTexelSize.x, 0.0));
    vec4 nR = texture(uWetTex, vUv + vec2(uTexelSize.x, 0.0));
    vec4 nD = texture(uWetTex, vUv - vec2(0.0, uTexelSize.y));
    vec4 nU = texture(uWetTex, vUv + vec2(0.0, uTexelSize.y));
    vec4 nLD = texture(uWetTex, vUv + vec2(-uTexelSize.x, -uTexelSize.y));
    vec4 nRU = texture(uWetTex, vUv + vec2(uTexelSize.x, uTexelSize.y));
    vec4 nLU = texture(uWetTex, vUv + vec2(-uTexelSize.x, uTexelSize.y));
    vec4 nRD = texture(uWetTex, vUv + vec2(uTexelSize.x, -uTexelSize.y));

    float maxNeighborWater = max(max(max(nL.g, nR.g), max(nD.g, nU.g)), water);
    if (maxNeighborWater < 0.002 && pigment < 0.001) {
        fragColor = vec4(0.0);
        return;
    }

    // Anisotropic Xuan fiber capillary conductance
    float porosity = 0.42 + fiber.g * 0.95;
    float flowDir = fiber.b * 6.28318;
    float biasX = 0.85 + 0.30 * abs(cos(flowDir));
    float biasY = 0.85 + 0.30 * abs(sin(flowDir));

    vec4 avgOrth = (nL * biasX + nR * biasX + nD * biasY + nU * biasY) / (2.0 * (biasX + biasY));
    vec4 avgDiag = (nLD + nRU + nLU + nRD) * 0.25;
    vec4 avgNeighbor = avgOrth * 0.72 + avgDiag * 0.28;

    // Delicate Xuan fiber capillary micro-feathering (strictly mass-conserving so strokes never bloat after lift)
    float activeFlow = smoothstep(0.03, 0.34, max(water, avgNeighbor.g));
    float dtScaled = clamp(uDt * 60.0, 0.15, 1.4);
    float waterDiff = clamp(uBleedStrength * porosity * 0.12 * activeFlow * dtScaled, 0.0, 0.22);
    float pigmentDiff = clamp(uBleedStrength * porosity * 0.075 * activeFlow * dtScaled, 0.0, 0.14);

    float nextWater = mix(water, avgNeighbor.g, waterDiff);
    float nextPigment = mix(pigment, avgNeighbor.r, pigmentDiff);
    float nextShade = mix(shadeAccum, avgNeighbor.a, pigmentDiff);

    // Exact mass-conserving fixation rate matching fixation_pass_frag.glsl 1:1
    float fixFraction = clamp((0.068 + uEvaporationRate * 0.105) * dtScaled, 0.04, 0.32);
    float remainingPigment = max(0.0, nextPigment * (1.0 - fixFraction));
    float evapWater = max(0.0, nextWater - (0.011 + uEvaporationRate * 0.022) * dtScaled * (1.0 - 0.25 * fiber.g));

    // Clean cutoff to zero when fully dried
    if (evapWater < 0.002 && remainingPigment < 0.002) {
        fragColor = vec4(0.0);
    } else {
        fragColor = vec4(remainingPigment, evapWater, min(1.0, age + 0.02 * dtScaled), max(0.0, nextShade * (1.0 - fixFraction)));
    }
}
