#version 300 es
precision highp float;

in vec2 vUv;
out vec4 fragColor;

uniform sampler2D uWetTex;
uniform float uEvaporationRate;
uniform float uDt;

/**
 * Rendered with GL_ONE, GL_ONE additive blending into fixedInkFbo:
 * transfers the exact fraction of mobile pigment that dried onto paper fibers this frame.
 */
void main() {
    vec4 wet = texture(uWetTex, vUv);
    if (wet.r < 0.001) discard;

    float dtScaled = clamp(uDt * 60.0, 0.15, 1.5);
    float fixFraction = clamp((uEvaporationRate * 0.065 + (1.0 - clamp(wet.g, 0.0, 1.0)) * 0.09) * dtScaled, 0.008, 0.28);
    float fixedPigment = wet.r * fixFraction;
    float fixedShade = wet.a * fixFraction;
    // Slightly emphasize dark edge accumulation as water runs low
    float edgeBoost = smoothstep(0.30, 0.02, wet.g) * fixedPigment * 0.18;

    fragColor = vec4(fixedPigment + edgeBoost, 0.0, 0.0, fixedShade);
}
