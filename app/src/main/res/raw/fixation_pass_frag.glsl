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

    float dtScaled = clamp(uDt * 60.0, 0.15, 1.4);
    // Exact 1:1 mass-conserving fixation rate matching capillary_sim_frag.glsl (zero post-lift darkening!)
    float fixFraction = clamp((0.068 + uEvaporationRate * 0.105) * dtScaled, 0.04, 0.32);
    float fixedPigment = wet.r * fixFraction;
    float fixedShade = wet.a * fixFraction;

    fragColor = vec4(fixedPigment, 0.0, 0.0, fixedShade);
}
