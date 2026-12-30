#version 300 es
precision highp float;

in vec2 vUv;
out vec4 fragColor;

uniform sampler2D uPaperFiberTex;
uniform sampler2D uFixedInkTex;
uniform sampler2D uWetInkTex;
uniform sampler2D uCopybookTex;

uniform vec3 uPaperBaseRgb;
uniform vec3 uInkAbsorptionRgb;
uniform float uHasGoldFlecks;

uniform int uShowCopybook;
uniform float uCopybookOpacity;
uniform vec3 uCopybookColorRgb;

uniform int uGridStyle;     // 0=NONE, 1=TIAN_ZI, 2=MI_ZI, 3=JIU_GONG, 4=SQUARE
uniform vec2 uGridCount;    // (cols, rows)
uniform vec2 uCanvasSize;
uniform int uShowGrid;
uniform int uTransparentExport; // 1 = output transparent ink-only layer (去底透明墨迹)

// Zoom, pan, and aspect-preserving fit scale for multi-device screens (identity during export)
uniform vec2 uPanOffset;
uniform float uZoom;
uniform vec2 uAspectFitScale;
uniform vec3 uDeskBgRgb;

float computeGridLine(vec2 uv) {
    if (uShowGrid == 0 || uGridStyle == 0) return 0.0;
    // Paper margin around calligraphy grid
    vec2 margin = vec2(0.055, 0.075);
    vec2 inner = (uv - margin) / (1.0 - 2.0 * margin);
    if (inner.x < 0.0 || inner.x > 1.0 || inner.y < 0.0 || inner.y > 1.0) return 0.0;

    vec2 cellCoord = inner * uGridCount;
    vec2 f = fract(cellCoord);
    vec2 px = vec2(1.0) / (uCanvasSize * (1.0 - 2.0 * margin) / uGridCount);
    float borderThick = max(px.x, px.y) * 1.65;
    float guideThick = max(px.x, px.y) * 1.05;

    // Outer square border of each character cell
    float borderDist = min(min(f.x, 1.0 - f.x), min(f.y, 1.0 - f.y));
    float border = smoothstep(borderThick, borderThick * 0.35, borderDist) * 0.58;

    float innerLine = 0.0;
    if (uGridStyle == 1 || uGridStyle == 2) {
        // 田字格 / 米字格: dashed center cross
        float crossDist = min(abs(f.x - 0.5), abs(f.y - 0.5));
        float dash = step(0.45, fract((f.x + f.y) * 14.0));
        innerLine = max(innerLine, smoothstep(guideThick, guideThick * 0.3, crossDist) * dash * 0.34);
    }
    if (uGridStyle == 2) {
        // 米字格 diagonals
        float diagDist = min(abs(f.x - f.y), abs(f.x + f.y - 1.0)) * 0.7071;
        float dashD = step(0.50, fract(max(f.x, f.y) * 18.0));
        innerLine = max(innerLine, smoothstep(guideThick, guideThick * 0.3, diagDist) * dashD * 0.28);
    }
    if (uGridStyle == 3) {
        // 九宫格 thirds
        float thirdX = min(abs(f.x - 0.3333), abs(f.x - 0.6667));
        float thirdY = min(abs(f.y - 0.3333), abs(f.y - 0.6667));
        innerLine = max(innerLine, smoothstep(guideThick, guideThick * 0.3, min(thirdX, thirdY)) * 0.30);
    }
    return clamp(max(border, innerLine), 0.0, 0.75);
}

void main() {
    // Apply aspect-preserving viewport zoom/pan centered around (0.5, 0.5)
    vec2 paperUv = (vUv - 0.5) * uAspectFitScale / uZoom + 0.5 - uPanOffset;

    if (paperUv.x < 0.0 || paperUv.x > 1.0 || paperUv.y < 0.0 || paperUv.y > 1.0) {
        if (uTransparentExport == 1) {
            fragColor = vec4(0.0);
        } else {
            // Soft cast shadow around Xuan paper sheet resting on desk backdrop
            vec2 over = max(max(-paperUv, paperUv - 1.0), vec2(0.0));
            float shadowDist = length(over);
            float shadow = exp(-shadowDist * 42.0) * 0.42;
            fragColor = vec4(uDeskBgRgb * (1.0 - shadow), 1.0);
        }
        return;
    }

    vec4 fiber = texture(uPaperFiberTex, paperUv);
    vec4 fixedInk = texture(uFixedInkTex, paperUv);
    vec4 wetInk = texture(uWetInkTex, paperUv);

    // Combine Beer-Lambert optical absorbance of dried + wet pigment layers
    float totalPigment = max(0.0, fixedInk.r + wetInk.r);
    // Subtle Xuan fiber catch makes pale dry washes reveal authentic paper grain
    float fiberMod = 0.88 + 0.24 * fiber.r;
    float opticalDepth = totalPigment * 2.55 * fiberMod;
    vec3 transmittance = exp(-opticalDepth * uInkAbsorptionRgb);

    if (uTransparentExport == 1) {
        // Unmatted transparent ink layer (去底透明墨迹层)
        float avgTrans = (transmittance.r + transmittance.g + transmittance.b) / 3.0;
        float alpha = clamp(1.0 - avgTrans, 0.0, 1.0);
        if (alpha < 0.004) {
            fragColor = vec4(0.0);
            return;
        }
        // Derive pure ink tint from absorption spectrum (dark soot or cinnabar red)
        vec3 inkTint = clamp(vec3(1.0) - uInkAbsorptionRgb * 0.94, 0.03, 0.88);
        fragColor = vec4(inkTint, alpha);
        return;
    }

    // Lit Xuan paper surface with tactile tooth shading & slight warm vignette
    float toothLight = (fiber.r - 0.5) * 0.075;
    vec2 edgeDist = abs(paperUv - 0.5) * 2.0;
    float vignette = 1.0 - 0.035 * dot(edgeDist, edgeDist);
    vec3 paperRgb = uPaperBaseRgb * (1.0 + toothLight) * vignette;

    // Gold-leaf flecks shimmer gently on 洒金红宣 (partially veiled under thick ink)
    if (uHasGoldFlecks > 0.5 && fiber.a > 0.01) {
        vec3 goldColor = vec3(0.92, 0.76, 0.34);
        paperRgb = mix(paperRgb, goldColor, fiber.a * 0.82);
    }

    // Subtle printed calligraphy guides sit under copybook & ink
    float gridMask = computeGridLine(paperUv);
    if (gridMask > 0.001) {
        vec3 gridColor = (uHasGoldFlecks > 0.5)
            ? vec3(0.86, 0.70, 0.36)  // Gold lines on red Xuan
            : vec3(0.76, 0.32, 0.28); // Classic muted vermilion grid on white Xuan
        paperRgb = mix(paperRgb, gridColor, gridMask * 0.45);
    }

    // Copybook tracing layer (字帖临摹) rests between Xuan paper and live wet/dried ink!
    if (uShowCopybook == 1 && uCopybookOpacity > 0.01) {
        // Flip V because Bitmap upload is top-down while paperUv is GL bottom-up
        float copyAlpha = texture(uCopybookTex, vec2(paperUv.x, 1.0 - paperUv.y)).a;
        if (copyAlpha > 0.01) {
            paperRgb = mix(paperRgb, uCopybookColorRgb, copyAlpha * uCopybookOpacity);
        }
    }

    // Apply Beer-Lambert ink attenuation over Xuan paper (user ink naturally covers copybook!)
    vec3 inkedRgb = paperRgb * transmittance;

    // Subtle live wet ink gloss (kept gentle so drying never shifts perceived stroke blackness!)
    float wetSheen = smoothstep(0.06, 0.36, wetInk.g) * smoothstep(0.08, 0.50, totalPigment);
    vec3 glossTint = vec3(0.022, 0.025, 0.030) * wetSheen * (0.65 + 0.35 * fiber.r);
    vec3 finalRgb = clamp(inkedRgb + glossTint, 0.0, 1.0);

    fragColor = vec4(finalRgb, 1.0);
}
