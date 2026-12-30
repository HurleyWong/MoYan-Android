#version 300 es
precision highp float;

in vec2 vCanvasUv;
in vec2 vUvStroke;
in vec4 vInkData;
in vec2 vBrushMeta;

uniform sampler2D uPaperFiberTex;
uniform vec3 uInkAbsorptionRgb;
uniform vec3 uPaperBaseRgb;

out vec4 fragColor;

void main() {
    float across = abs(vUvStroke.x);
    if (across > 1.0) discard;

    vec4 fiber = texture(uPaperFiberTex, vCanvasUv);
    float tooth = fiber.r;

    float pigment = vInkData.x;
    float drySplit = vInkData.z;
    float inkShade = vInkData.w;
    float strands = vBrushMeta.x;

    // Anti-aliased organic calligraphic ribbon edge + bristle flying-white streaks
    float edgeMask = smoothstep(1.0, 0.72, across + (tooth - 0.5) * (0.16 + drySplit * 0.25));
    float bristle = 0.5 + 0.5 * sin((vUvStroke.x * strands + sin(vUvStroke.y * 0.018) * 0.4) * 3.14159);
    float dryMask = smoothstep(
        mix(0.0, 0.68, drySplit) - 0.16,
        mix(0.0, 0.68, drySplit) + 0.20,
        bristle * 0.58 + tooth * 0.52
    );

    float alpha = edgeMask * mix(1.0, dryMask, smoothstep(0.12, 0.90, drySplit));
    if (alpha < 0.02) discard;

    // Beer-Lambert immediate preview absorbance (matches committed capillary layer seamlessly)
    float absorb = alpha * pigment * inkShade * 2.1;
    vec3 trans = exp(-absorb * uInkAbsorptionRgb);
    vec3 previewColor = uPaperBaseRgb * trans;

    // Soft 1-frame lookahead tip opacity so it merges seamlessly when the real stamp lands 7ms later
    float opacity = clamp(1.0 - (trans.r + trans.g + trans.b) / 3.0, 0.0, 0.88);
    fragColor = vec4(previewColor, opacity * 0.58);
}
