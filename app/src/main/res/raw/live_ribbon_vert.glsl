#version 300 es
precision highp float;

layout(location = 0) in vec2 aPos;
layout(location = 1) in vec2 aUvStroke;     // x = uAcross (-1..1), y = vAlong (arcLengthPx)
layout(location = 2) in vec4 aInkData;      // x = pigment, y = wetness, z = drySplit, w = inkShade
layout(location = 3) in vec2 aBrushMeta;    // x = strandDensity, y = radius

uniform vec2 uCanvasSize;
uniform vec2 uPanOffset;
uniform float uZoom;
uniform vec2 uAspectFitScale;

out vec2 vCanvasUv;
out vec2 vUvStroke;
out vec4 vInkData;
out vec2 vBrushMeta;

void main() {
    vec2 paperUv = vec2(aPos.x / uCanvasSize.x, 1.0 - aPos.y / uCanvasSize.y);
    // Apply exact inverse of paper_composite_frag's aspect-preserving zoom/pan mapping
    vec2 screenUv = (paperUv + uPanOffset - 0.5) * uZoom / uAspectFitScale + 0.5;
    vec2 ndc = screenUv * 2.0 - 1.0;

    vCanvasUv = paperUv;
    vUvStroke = aUvStroke;
    vInkData = aInkData;
    vBrushMeta = aBrushMeta;
    gl_Position = vec4(ndc, 0.0, 1.0);
}
