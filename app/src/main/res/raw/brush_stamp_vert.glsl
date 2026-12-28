#version 300 es
precision highp float;

// Per-vertex quad corner (-1..1)
layout(location = 0) in vec2 aCorner;
// Per-instance stamp attributes
layout(location = 1) in vec4 aPosRadius;      // xy = canvasPosPx, z = radiusMajor, w = radiusMinor
layout(location = 2) in vec4 aInkParams;      // x = angleRad, y = pigmentDensity, z = wetness, w = drySplit
layout(location = 3) in vec4 aBrushMeta;      // x = inkShade, y = strandDensity, z = arcLengthPx, w = pad

uniform vec2 uCanvasSize;

out vec2 vLocalUv;
out vec2 vCanvasUv;
out vec4 vInkParams;
out vec3 vBrushMeta;

void main() {
    float angle = aInkParams.x;
    float c = cos(angle);
    float s = sin(angle);
    // Expand quad slightly for soft feathered bristle edge
    vec2 scaled = aCorner * vec2(aPosRadius.z * 1.18, aPosRadius.w * 1.18);
    vec2 rotated = vec2(c * scaled.x - s * scaled.y, s * scaled.x + c * scaled.y);
    vec2 canvasPos = aPosRadius.xy + rotated;

    vec2 uv = canvasPos / uCanvasSize;
    // Flip Y from Android top-left canvas pixels to OpenGL NDC
    vec2 ndc = vec2(uv.x * 2.0 - 1.0, 1.0 - uv.y * 2.0);

    vLocalUv = aCorner * 1.18;
    vCanvasUv = vec2(uv.x, 1.0 - uv.y);
    vInkParams = aInkParams;
    vBrushMeta = aBrushMeta.xyz;
    gl_Position = vec4(ndc, 0.0, 1.0);
}
