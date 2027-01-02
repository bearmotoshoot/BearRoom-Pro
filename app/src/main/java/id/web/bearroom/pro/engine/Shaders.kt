package id.web.bearroom.pro.engine

object Shaders {

    const val VERTEX_QUAD = """#version 300 es
precision highp float;

layout(location = 0) in vec2 aPosition;
layout(location = 1) in vec2 aTexCoord;

uniform vec2 uZoomPanScale;     // x=scaleX, y=scaleY
uniform vec2 uPanOffset;        // normalized screen pan
uniform float uRotationRad;     // total rotation (quarterTurns*90 + rotationDeg)
uniform vec2 uFlip;             // x=flipH (-1/1), y=flipV (-1/1)
uniform vec2 uPerspective;      // x=vertical, y=horizontal
uniform vec4 uTileUvRect;       // x=u0, y=v0, z=u1, w=v1 (for 2048x2048 tiled export)
uniform float uSrcAspect;       // imageWidth / imageHeight
uniform vec2 uEffSize;          // (1, uSrcAspect) saat 90°/270°, (uSrcAspect, 1) saat 0°/180°
uniform float uStraightenScale; // Auto-zoom saat meluruskan (-45..45°) agar sudut bebas bingkai hitam

out vec2 vUv;
out vec2 vRawUv;

void main() {
    vec2 uv = mix(uTileUvRect.xy, uTileUvRect.zw, aTexCoord);
    vRawUv = uv;

    // Centered coordinates [-0.5 .. 0.5]
    vec2 c = uv - 0.5;
    c *= uFlip;

    // Perspective skew (Upright Vertical/Horizontal)
    float pz = 1.0 + c.y * uPerspective.x * 0.45 + c.x * uPerspective.y * 0.45;
    c /= max(pz, 0.25);

    // Aspect-safe rotation + Lightroom auto-crop scale agar sudut tetap terisi foto
    vec2 q = vec2(c.x * max(uEffSize.x, 0.001), c.y * max(uEffSize.y, 0.001));
    float cs = cos(uRotationRad);
    float sn = sin(uRotationRad);
    vec2 s = vec2(q.x * cs + q.y * sn, -q.x * sn + q.y * cs) * clamp(uStraightenScale, 0.2, 1.0);
    c = vec2(s.x / max(uSrcAspect, 0.001), s.y);
    vUv = c + 0.5;

    vec2 pos = aPosition * uZoomPanScale + uPanOffset;
    gl_Position = vec4(pos, 0.0, 1.0);
}
"""

    /**
     * Pass 1 (GL_RGBA16F Half-Float): Optics, Exposure, WB, Highlights/Shadows/Whites/Blacks,
     * 4-Channel Tone Curve LUT, HSL 8-Channel Color Mixer, 3-Way Color Grading Wheels,
     * Color Calibration, 3D LUT, dan Masking Lokal (Linear, Radial, Luma, Color, Object/Brush).
     */
    const val FRAGMENT_CORE_GRADE = """#version 300 es
precision highp float;
precision highp sampler3D;

in vec2 vUv;
in vec2 vRawUv;
out vec4 fragColor;

uniform sampler2D uTexture;
uniform sampler2D uCurveLut;     // 256x1 RGBA LUT (r=R, g=G, b=B, a=Master)
uniform sampler3D uCubeLut;      // 3D LUT (.cube) opsional
uniform sampler2D uMaskTex;      // RGBA8 atlas mask untuk Object / Brush (ch 0..3)
uniform int uHasMaskTex;
uniform int uHasCubeLut;
uniform float uLutStrength;      // 0..1
uniform vec2 uTexelSize;

// Show original when user holds canvas (Before/After) atau garis Split
uniform int uShowOriginal;
uniform int uSplitCompare;
uniform float uSplitPos;         // 0..1

// Optics
uniform float uLensDistortion;   // -1..1
uniform float uLensVignette;     // -1..1
uniform int uChromaticAb;

// Light
uniform float uExposure;         // EV -5..5
uniform float uContrast;         // -1..1
uniform float uHighlights;       // -1..1
uniform float uShadows;          // -1..1
uniform float uWhites;           // -1..1
uniform float uBlacks;           // -1..1

// Color WB & Presence
uniform float uTemp;             // -1..1
uniform float uTint;             // -1..1
uniform float uVibrance;         // -1..1
uniform float uSaturation;       // -1..1

// HSL 8-Channel Color Mixer: vec3(hueShift, satShift, lumShift) + mode Hitam & Putih
uniform vec3 uHsl[8];
uniform int uIsBW;

// 3-Way + Global Color Grading Wheels (linear RGB tint + lum)
uniform vec4 uGradeShadows;      // rgb=tint, a=lum
uniform vec4 uGradeMidtones;
uniform vec4 uGradeHighlights;
uniform vec4 uGradeGlobal;
uniform float uGradeBlending;    // 0..1
uniform float uGradeBalance;     // -1..1

// Live 4-Corner Quad Perspective Homography (inverse dst -> src)
uniform int uUseQuad;
uniform vec3 uQuadRow0;
uniform vec3 uQuadRow1;
uniform vec3 uQuadRow2;

// Color Calibration (RGB Primaries + Shadow Tint)
uniform float uCalShadowTint;    // -1..1
uniform vec2 uCalRed;            // x=hue, y=sat (-1..1)
uniform vec2 uCalGreen;          // x=hue, y=sat (-1..1)
uniform vec2 uCalBlue;           // x=hue, y=sat (-1..1)

// Masking overlay & up to 4 active GPU mask layers
uniform int uMaskCount;
uniform int uMaskOverlayIndex;
uniform vec4 uMaskGeom[4];       // xy=center/start/lumaMinMax, zw=radius/end
uniform vec4 uMaskParams[4];     // x=type(1=linear,2=radial,3=luma,4=color,5..8=texCh), y=feather, z=invert, w=rotationRad
uniform vec4 uMaskTone[4];       // x=exposure, y=contrast, z=saturation, w=temp
uniform vec4 uMaskTone2[4];      // x=highlights, y=shadows, z=tint, w=hueShift
uniform float uMaskOp[4];        // +1.0 = Tambahkan (+), -1.0 = Kecualikan (-)

// Indikator peringatan Clipping (segitiga Histogram)
uniform int uShowShadowClip;
uniform int uShowHighlightClip;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);

vec2 barrelDistort(vec2 uv, float k) {
    vec2 p = uv - 0.5;
    float r2 = dot(p, p);
    float f = 1.0 + k * r2 * 0.65;
    return p * f + 0.5;
}

vec3 rgbToHsv(vec3 c) {
    vec4 K = vec4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
    vec4 p = mix(vec4(c.bg, K.wz), vec4(c.gb, K.xy), step(c.b, c.g));
    vec4 q = mix(vec4(p.xyw, c.r), vec4(c.r, p.yzx), step(p.x, c.r));
    float d = q.x - min(q.w, q.y);
    float e = 1.0e-10;
    return vec3(abs(q.z + (q.w - q.y) / (6.0 * d + e)), d / (q.x + e), q.x);
}

vec3 hsvToRgb(vec3 c) {
    vec4 K = vec4(1.0, 2.0 / 3.0, 1.0 / 3.0, 3.0);
    vec3 p = abs(fract(c.xxx + K.xyz) * 6.0 - K.www);
    return c.z * mix(K.xxx, clamp(p - K.xxx, 0.0, 1.0), c.y);
}

float bandWeight(float hueDeg, float centerDeg, float widthDeg) {
    float d = abs(hueDeg - centerDeg);
    d = min(d, 360.0 - d);
    return clamp(1.0 - d / widthDeg, 0.0, 1.0);
}

vec3 applyWhiteBalance(vec3 c, float temp, float tint) {
    vec3 wb = vec3(
        1.0 + temp * 0.24 - tint * 0.05,
        1.0 + tint * 0.16,
        1.0 - temp * 0.26 - tint * 0.05
    );
    return max(c * wb, vec3(0.0));
}

vec3 srgbToLinear(vec3 c) {
    return mix(c / 12.92, pow((c + 0.055) / 1.055, vec3(2.4)), step(vec3(0.04045), c));
}

vec3 linearToSrgb(vec3 c) {
    return mix(c * 12.92, 1.055 * pow(c, vec3(1.0 / 2.4)) - 0.055, step(vec3(0.0031308), c));
}

// Exposure di ruang linear dengan soft shoulder. Netral saat EV 0; nilai tertinggi mendarat di 1.0.
vec3 exposeFilmic(vec3 c, float ev, float peak) {
    float gain = exp2(ev);
    vec3 lin = srgbToLinear(max(c, vec3(0.0))) * gain;
    float white = max(1.0, srgbToLinear(vec3(peak)).r * gain);
    float m = max(lin.r, max(lin.g, lin.b));
    const float KNEE = 0.6;
    if (white > 1.0001 && m > KNEE) {
        float x = (m - KNEE) / (1.0 - KNEE);
        float xMax = (white - KNEE) / (1.0 - KNEE);
        float f = x * (1.0 + x / (xMax * xMax)) / (1.0 + x);
        lin *= (KNEE + (1.0 - KNEE) * min(f, 1.0)) / m; // rasio RGB (rona) tetap
    }
    return linearToSrgb(clamp(lin, 0.0, 1.0));
}

// Positif mengisi sisa ruang ke putih, negatif mengecil proporsional: tidak pernah clipping.
vec3 softShift(vec3 c, float d) {
    return d >= 0.0 ? c + d * 1.4 * (1.0 - c) * sqrt(c + 0.04) : c * (1.0 + d);
}

// S-curve dengan titik hitam & putih terkunci
vec3 sContrast(vec3 c, float k) {
    if (k >= 0.0) return mix(c, c * c * (3.0 - 2.0 * c), k * 0.8);
    return (c - 0.5) * (1.0 + k * 0.5) + 0.5;
}

// Saturasi mengitari luminans (rona tetap), ditahan lembut sebelum ada kanal yang mentok
vec3 safeSaturate(vec3 c, float factor) {
    float l = dot(c, LUMA);
    vec3 d = c - vec3(l);
    float f = max(factor, 0.0);
    if (f > 1.0) {
        float limit = 100.0;
        for (int i = 0; i < 3; i++) {
            if (d[i] > 1e-4) limit = min(limit, (1.0 - l) / d[i]);
            else if (d[i] < -1e-4) limit = min(limit, l / -d[i]);
        }
        float room = max(limit - 1.0, 1e-4);
        f = 1.0 + room * (1.0 - exp(-(f - 1.0) / room));
    }
    return clamp(vec3(l) + d * f, 0.0, 1.0);
}

vec3 applyTone(vec3 c) {
    float peak = max(1.0, max(1.0 + uTemp * 0.24 - uTint * 0.05,
        max(1.0 + uTint * 0.16, 1.0 - uTemp * 0.26 - uTint * 0.05)));
    c = exposeFilmic(c, uExposure, peak);
    float lum = dot(c, LUMA);
    float delta = uShadows * smoothstep(0.55, 0.0, lum) * 0.42 * (0.2 + lum)
        + uHighlights * smoothstep(0.45, 1.0, lum) * 0.30
        + uBlacks * smoothstep(0.24, 0.0, lum) * 0.22
        + uWhites * smoothstep(0.76, 1.0, lum) * 0.22;
    c = clamp(softShift(c, delta), 0.0, 1.0);
    return clamp(sContrast(c, uContrast), 0.0, 1.0);
}

vec3 applyCurve(vec3 c) {
    vec3 u = (clamp(c, 0.0, 1.0) * 255.0 + 0.5) / 256.0;
    float mR = (texture(uCurveLut, vec2(u.r, 0.5)).a * 255.0 + 0.5) / 256.0;
    float mG = (texture(uCurveLut, vec2(u.g, 0.5)).a * 255.0 + 0.5) / 256.0;
    float mB = (texture(uCurveLut, vec2(u.b, 0.5)).a * 255.0 + 0.5) / 256.0;
    float r = texture(uCurveLut, vec2(mR, 0.5)).r;
    float g = texture(uCurveLut, vec2(mG, 0.5)).g;
    float b = texture(uCurveLut, vec2(mB, 0.5)).b;
    vec3 mapped = vec3(r, g, b);
    return mapped + max(c - 1.0, vec3(0.0));
}

vec3 applyHslMixer(vec3 c) {
    vec3 hsv = rgbToHsv(clamp(c, 0.0, 1.0));
    float deg = hsv.x * 360.0;
    const float centers[8] = float[8](0.0, 30.0, 58.0, 118.0, 180.0, 224.0, 276.0, 322.0);
    float dHue = 0.0;
    float dSat = 0.0;
    float dLum = 0.0;
    float satGate = smoothstep(0.03, 0.16, hsv.y);
    for (int i = 0; i < 8; i++) {
        float w = bandWeight(deg, centers[i], 38.0) * satGate;
        dHue += uHsl[i].x * w;
        dSat += uHsl[i].y * w;
        dLum += uHsl[i].z * w;
    }
    if (uIsBW == 1) {
        // B&W Mix ala Lightroom: luminansi kanal warna mengatur kecerahan abu-abu
        float baseL = dot(clamp(c, 0.0, 1.0), LUMA);
        float bw = clamp(baseL * (1.0 + dLum * 0.65), 0.0, 1.5);
        return vec3(bw);
    }
    hsv.x = fract(hsv.x + dHue * 0.085);
    hsv.y = clamp(hsv.y * (1.0 + dSat * 0.85), 0.0, 1.0);
    vec3 outRgb = hsvToRgb(hsv);
    outRgb *= (1.0 + dLum * 0.45);
    return max(outRgb, vec3(0.0));
}

vec3 applyColorGrading(vec3 c) {
    float lum = clamp(dot(c, LUMA) + uGradeBalance * 0.25, 0.0, 1.0);
    float blendSpan = mix(0.20, 0.55, uGradeBlending);
    float wS = 1.0 - smoothstep(0.12, 0.12 + blendSpan, lum);
    float wH = smoothstep(0.88 - blendSpan, 0.88, lum);
    float wM = clamp(1.0 - max(wS, wH) * 0.85, 0.0, 1.0);

    vec3 outC = c;
    outC += uGradeShadows.rgb * wS * 0.35 + uGradeShadows.a * wS * 0.12;
    outC += uGradeMidtones.rgb * wM * 0.28 + uGradeMidtones.a * wM * 0.12;
    outC += uGradeHighlights.rgb * wH * 0.35 + uGradeHighlights.a * wH * 0.12;
    outC += uGradeGlobal.rgb * 0.26 + uGradeGlobal.a * 0.10;
    return max(outC, vec3(0.0));
}

float evalMask(vec2 rawUv, vec2 imgUv, vec3 baseColor, int idx) {
    vec4 g = uMaskGeom[idx];
    vec4 p = uMaskParams[idx];
    float m = 0.0;
    if (p.x < 0.5) {
        m = 0.0;
    } else if (p.x < 1.5) {
        // 1: Linear gradient from g.xy to g.zw in display space
        vec2 dir = g.zw - g.xy;
        float lenSq = max(dot(dir, dir), 1e-4);
        float t = dot(rawUv - g.xy, dir) / lenSq;
        float f = max(p.y, 0.05) * 0.5;
        m = 1.0 - smoothstep(0.5 - f, 0.5 + f, t);
    } else if (p.x < 2.5) {
        // 2: Radial oval mask with rotation in display space
        vec2 d = rawUv - g.xy;
        float cs = cos(-p.w);
        float sn = sin(-p.w);
        d = vec2(d.x * cs - d.y * sn, d.x * sn + d.y * cs);
        float dist = length(d / max(g.zw, vec2(0.02)));
        float inner = max(0.0, 1.0 - max(p.y, 0.05));
        m = 1.0 - smoothstep(inner, 1.0, dist);
    } else if (p.x < 3.5) {
        // 3: Luma Range [g.x .. g.y]
        float lum = clamp(dot(baseColor, LUMA), 0.0, 1.0);
        float soft = max(0.04, p.y * 0.22);
        float lowEdge = smoothstep(g.x - soft, g.x + soft * 0.4, lum);
        float highEdge = 1.0 - smoothstep(g.y - soft * 0.4, g.y + soft, lum);
        m = clamp(lowEdge * highEdge, 0.0, 1.0);
    } else if (p.x < 4.5) {
        // 4: Color Range (g.x = hue [0..1], g.y = halfWidth [0..0.5], g.z = minSat)
        vec3 hsv = rgbToHsv(clamp(baseColor, 0.0, 1.0));
        float dh = abs(hsv.x - g.x);
        dh = min(dh, 1.0 - dh);
        float soft = max(0.02, p.y * 0.12);
        float hueW = 1.0 - smoothstep(max(0.01, g.y - soft), g.y + soft, dh);
        float satW = smoothstep(0.04, max(0.08, g.z), hsv.y);
        m = clamp(hueW * satW, 0.0, 1.0);
    } else {
        // 5..8: Uploaded Object/Brush Mask Channel (R/G/B/A in uMaskTex)
        if (uHasMaskTex == 1) {
            vec4 texM = texture(uMaskTex, clamp(imgUv, 0.0, 1.0));
            if (p.x < 5.5) m = texM.r;
            else if (p.x < 6.5) m = texM.g;
            else if (p.x < 7.5) m = texM.b;
            else m = texM.a;
        }
    }
    if (p.x < 0.5) return 0.0; // layer belum siap: jangan dibalik menjadi seluruh foto
    return p.z > 0.5 ? (1.0 - m) : m;
}

vec3 applyMaskGrade(vec3 c, vec4 tone1, vec4 tone2) {
    vec3 mc = exposeFilmic(clamp(c, 0.0, 1.0), tone1.x * 2.0, 1.0); // tone1.x = EV / 2
    float lum = dot(mc, LUMA);
    float delta = tone2.y * smoothstep(0.55, 0.0, lum) * 0.42 * (0.2 + lum)
        + tone2.x * smoothstep(0.45, 1.0, lum) * 0.30;
    mc = clamp(softShift(mc, delta), 0.0, 1.0);
    mc = sContrast(mc, tone1.y);
    mc = applyWhiteBalance(mc, tone1.w * 0.65, tone2.z * 0.65);
    if (abs(tone2.w) > 0.002) {
        vec3 hsv = rgbToHsv(clamp(mc, 0.0, 1.0));
        hsv.x = fract(hsv.x + tone2.w * 0.16);
        mc = hsvToRgb(hsv);
    }
    return safeSaturate(clamp(mc, 0.0, 1.0), 1.0 + tone1.z);
}

void main() {
    vec2 baseUv = vUv;
    if (uUseQuad == 1) {
        vec3 p = vec3(baseUv, 1.0);
        float qw = dot(uQuadRow2, p);
        if (abs(qw) < 1e-5) {
            fragColor = vec4(0.055, 0.055, 0.055, 1.0);
            return;
        }
        baseUv = vec2(dot(uQuadRow0, p), dot(uQuadRow1, p)) / qw;
    }
    vec2 uv = barrelDistort(baseUv, uLensDistortion);
    if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) {
        fragColor = vec4(0.055, 0.055, 0.055, 1.0); // Neutral #0E0E0E
        return;
    }

    vec3 color;
    if (uChromaticAb == 1) {
        vec2 off = (uv - 0.5) * uTexelSize * 3.5;
        float r = texture(uTexture, uv + off).r;
        float g = texture(uTexture, uv).g;
        float b = texture(uTexture, uv - off).b;
        color = vec3(r, g, b);
    } else {
        color = texture(uTexture, uv).rgb;
    }

    if (uShowOriginal == 1 || (uSplitCompare == 1 && vRawUv.x < uSplitPos)) {
        fragColor = vec4(color, 1.0);
        return;
    }

    // Lens vignette correction
    float dCenter = length((uv - 0.5) * 1.414);
    color *= (1.0 + uLensVignette * smoothstep(0.35, 1.0, dCenter) * 0.35);

    // Core 16-bit Half-Float grading
    color = applyWhiteBalance(color, uTemp, uTint);
    color = applyTone(color);
    color = applyCurve(color);
    color = applyHslMixer(color);
    color = applyColorGrading(color);

    // Color Calibration (Shadow Tint + RGB Primaries)
    float calLum = clamp(dot(color, LUMA), 0.0, 1.0);
    float calShMask = 1.0 - smoothstep(0.0, 0.45, calLum);
    color.g -= uCalShadowTint * 0.12 * calShMask;
    color.r += uCalShadowTint * 0.06 * calShMask;
    color.b += uCalShadowTint * 0.06 * calShMask;
    vec3 cb = color;
    color.r = max(0.0, cb.r * (1.0 + uCalRed.y * 0.28) + cb.g * (uCalGreen.x * 0.24) + cb.b * (uCalBlue.x * 0.24));
    color.g = max(0.0, cb.g * (1.0 + uCalGreen.y * 0.28) + cb.r * (uCalRed.x * 0.24) - cb.b * (uCalBlue.x * 0.12));
    color.b = max(0.0, cb.b * (1.0 + uCalBlue.y * 0.28) - cb.r * (uCalRed.x * 0.14) - cb.g * (uCalGreen.x * 0.14));

    // 3D LUT (.cube) trilinear hardware lookup
    if (uHasCubeLut == 1 && uLutStrength > 0.001) {
        vec3 lutColor = texture(uCubeLut, clamp(color, 0.0, 1.0)).rgb;
        color = mix(color, lutColor, clamp(uLutStrength, 0.0, 1.0));
    }

    // Vibrance (protects skin tones & already-saturated colors)
    float luma = dot(color, LUMA);
    float maxC = max(color.r, max(color.g, color.b));
    float minC = min(color.r, min(color.g, color.b));
    float sat = (maxC - minC) / (maxC + 1e-4);
    float skin = (color.r > color.g && color.g > color.b) ? 0.75 : 1.0; // lindungi rona kulit
    float vibAmt = uVibrance * (1.0 - sat * 0.85) * skin;
    color = safeSaturate(clamp(color, 0.0, 1.0), 1.0 + uSaturation + vibAmt * 0.65);

    // Terapkan hingga 4 layer mask aktif (Tambah +, Kecualikan -, Irisan ∩)
    float overlayAlpha = 0.0;
    float maskWeights[4];
    for (int i = 0; i < 4; i++) {
        maskWeights[i] = (i < uMaskCount) ? evalMask(vRawUv, uv, color, i) : 0.0;
    }
    for (int i = 0; i < 4; i++) {
        if (i >= uMaskCount) break;
        if (uMaskOp[i] > 0.5 && uMaskOp[i] < 1.5) {
            float mw = maskWeights[i];
            for (int j = i + 1; j < 4; j++) {
                if (j >= uMaskCount) break;
                if (uMaskOp[j] < -0.5) {
                    mw = clamp(mw * (1.0 - maskWeights[j]), 0.0, 1.0);
                } else if (uMaskOp[j] > 1.5) {
                    mw = clamp(mw * maskWeights[j], 0.0, 1.0);
                } else {
                    break;
                }
            }
            if (mw > 0.001) {
                vec3 mc = applyMaskGrade(color, uMaskTone[i], uMaskTone2[i]);
                color = mix(color, mc, mw);
            }
            if (i == uMaskOverlayIndex) {
                overlayAlpha = mw * 0.36;
            }
        } else if (i == uMaskOverlayIndex) {
            overlayAlpha = maskWeights[i] * 0.36;
        }
    }
    if (overlayAlpha > 0.001) {
        color = mix(color, vec3(0.90, 0.22, 0.24), overlayAlpha); // Overlay Merah klasik Lightroom
    }

    // Zebra indikator Clipping Bayangan (Biru Cyan) & Sorotan (Merah)
    if (uShowHighlightClip == 1 && (color.r >= 0.992 && color.g >= 0.992 && color.b >= 0.992)) {
        color = vec3(0.937, 0.267, 0.267);
    }
    if (uShowShadowClip == 1 && (color.r <= 0.008 && color.g <= 0.008 && color.b <= 0.008)) {
        color = vec3(0.133, 0.827, 0.933);
    }

    fragColor = vec4(max(color, vec3(0.0)), 1.0);
}
"""

    /**
     * Pass 2 (Final Screen / Tile Export Output):
     * Texture, Clarity, Dehaze, Edge-Aware Sharpening, Noise Reduction,
     * DSLR Optical Lens Blur (28-tap Fibonacci Disc Bokeh + Subject Depth Mask),
     * Vignette, Film Grain, and anti-banding 16-bit -> 8-bit Hash Dithering.
     */
    const val FRAGMENT_FINISH = """#version 300 es
precision highp float;

in vec2 vUv;
in vec2 vRawUv;
out vec4 fragColor;

uniform sampler2D uTexture;
uniform sampler2D uSubjectMaskTex;
uniform int uHasSubjectMask;
uniform vec2 uTexelSize;          // 1 texel dalam koordinat foto penuh
uniform vec4 uFboRect;            // bagian foto yang ada di FBO: xy=awal, zw=ukuran
uniform int uShowOriginal;

// Effects
uniform float uTextureAmt;       // -1..1
uniform float uClarity;          // -1..1
uniform float uDehaze;           // -1..1
uniform float uVignetteAmount;   // -1..1
uniform float uVignetteMid;      // 0..1
uniform float uVignetteRound;    // -1..1
uniform float uVignetteFeather;  // 0..1
uniform float uVignetteHigh;     // 0..1
uniform float uGrainAmount;      // 0..1
uniform float uGrainSize;        // 0..1
uniform float uGrainRough;       // 0..1

// Detail
uniform float uSharpenAmt;       // 0..1.5
uniform float uSharpenRadius;    // 0.5..3.0
uniform float uSharpenDetail;    // 0..1
uniform float uSharpenMask;      // 0..1
uniform float uNoiseLuma;        // 0..1
uniform float uNoiseColor;       // 0..1

// Lens Blur
uniform int uBlurMode;           // 0=off, 1=radial, 2=tilt-shift, 3=auto_subject
uniform float uBlurAmount;       // 0..1
uniform float uBokehBoost;       // 0..1
uniform float uBlurFeather;      // 0..1
uniform vec2 uFocusCenter;
uniform vec2 uFocusRadius;
uniform float uTiltAngleRad;
uniform int uBokehShape;         // 0=Round, 1=Pentagon, 2=Swirl Cat's Eye
uniform int uVisualizeDepth;     // 1=overlay depth focus map
uniform vec4 uCropViewBounds;    // (left, top, width, height) dari area potong di FBO
uniform float uSubjRotRad;
uniform vec2 uSubjFlip;
uniform vec2 uSubjPerspective;
uniform float uSubjSrcAspect;
uniform vec2 uSubjEffSize;
uniform float uSubjStraightenScale;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);

// p = koordinat foto penuh
vec3 sampleImage(vec2 p) {
    return texture(uTexture, (p - uFboRect.xy) / uFboRect.zw).rgb;
}

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

vec2 mapFboTopDownToSubjectUv(vec2 fullTopDown) {
    vec2 c = fullTopDown - 0.5;
    c *= uSubjFlip;
    float pz = 1.0 + c.y * uSubjPerspective.x * 0.45 + c.x * uSubjPerspective.y * 0.45;
    c /= max(pz, 0.25);
    vec2 q = vec2(c.x * max(uSubjEffSize.x, 0.001), c.y * max(uSubjEffSize.y, 0.001));
    float cs = cos(uSubjRotRad);
    float sn = sin(uSubjRotRad);
    vec2 s = vec2(q.x * cs + q.y * sn, -q.x * sn + q.y * cs) * clamp(uSubjStraightenScale, 0.2, 1.0);
    return vec2(s.x / max(uSubjSrcAspect, 0.001), s.y) + 0.5;
}

float evalBlurFactor(vec2 uv) {
    if (uBlurMode == 0 || uBlurAmount <= 0.001) return 0.0;
    vec2 fullTopDown = vec2(uv.x, 1.0 - uv.y);
    vec2 viewTopDown = (fullTopDown - uCropViewBounds.xy) / max(uCropViewBounds.zw, vec2(0.01));
    vec2 d = viewTopDown - uFocusCenter;
    float f = max(uBlurFeather, 0.08);
    if (uBlurMode == 3 && uHasSubjectMask == 1) {
        vec2 subjUv = mapFboTopDownToSubjectUv(fullTopDown);
        float subj = texture(uSubjectMaskTex, clamp(subjUv, 0.0, 1.0)).r;
        float edgeLow = max(0.05, 0.5 - f * 0.45);
        float edgeHigh = min(0.95, 0.5 + f * 0.45);
        return (1.0 - smoothstep(edgeLow, edgeHigh, subj)) * uBlurAmount;
    } else if (uBlurMode == 2) {
        float cs = cos(-uTiltAngleRad);
        float sn = sin(-uTiltAngleRad);
        float yDist = abs(d.x * sn + d.y * cs) / max(uFocusRadius.y, 0.05);
        return smoothstep(1.0 - f * 0.75, 1.0 + f * 0.95, yDist) * uBlurAmount;
    } else {
        float dist = length(d / max(uFocusRadius, vec2(0.05)));
        return smoothstep(1.0 - f * 0.75, 1.0 + f * 0.95, dist) * uBlurAmount;
    }
}

void main() {
    // Posisi efek dalam foto penuh (bawah ke atas, sama seperti di layar). vRawUv dipakai untuk sampling FBO;
    // saat ekspor, potongan tersusun terbalik vertikal di dalam FBO sehingga posisinya perlu digeser.
    vec2 pos = vec2(vRawUv.x, vRawUv.y + 1.0 - 2.0 * uFboRect.y - uFboRect.w);
    vec3 center = sampleImage(vRawUv);
    if (uShowOriginal == 1) {
        fragColor = vec4(center, 1.0);
        return;
    }

    // Multi-tap neighborhood for Texture / Clarity / Sharpening / Denoise
    float rad = max(uSharpenRadius, 0.6);
    vec2 t1 = uTexelSize * rad;
    vec2 t2 = uTexelSize * (rad * 3.0);

    vec3 n = sampleImage(vRawUv + vec2(0.0, t1.y));
    vec3 s = sampleImage(vRawUv - vec2(0.0, t1.y));
    vec3 e = sampleImage(vRawUv + vec2(t1.x, 0.0));
    vec3 w = sampleImage(vRawUv - vec2(t1.x, 0.0));
    vec3 blurFine = (n + s + e + w) * 0.25;

    vec3 nw = sampleImage(vRawUv + vec2(-t2.x, t2.y));
    vec3 ne = sampleImage(vRawUv + vec2(t2.x, t2.y));
    vec3 sw = sampleImage(vRawUv + vec2(-t2.x, -t2.y));
    vec3 se = sampleImage(vRawUv + vec2(t2.x, -t2.y));
    vec3 blurWide = (nw + ne + sw + se) * 0.25;

    vec3 outColor = center;

    // Color & Luminance Noise Reduction (edge-aware)
    float edgeMag = length(center - blurFine);
    if (uNoiseLuma > 0.01) {
        float flatW = 1.0 - smoothstep(0.02, 0.14, edgeMag);
        outColor = mix(outColor, blurFine, uNoiseLuma * 0.55 * flatW);
    }
    if (uNoiseColor > 0.01) {
        float l0 = dot(outColor, LUMA);
        vec3 chromaAvg = blurWide - vec3(dot(blurWide, LUMA));
        outColor = vec3(l0) + mix(outColor - vec3(l0), chromaAvg, uNoiseColor * 0.6);
    }

    // Dehaze
    if (abs(uDehaze) > 0.001) {
        float d = uDehaze * 0.28;
        outColor = clamp((outColor - d) / max(1.0 - d, 0.2), 0.0, 1.5);
        float dl = dot(outColor, LUMA);
        outColor = mix(vec3(dl), outColor, 1.0 + uDehaze * 0.22);
    }

    // Texture & Clarity
    float lum = dot(outColor, LUMA);
    float midMask = 1.0 - abs(lum - 0.5) * 1.4;
    outColor += (center - blurFine) * (uTextureAmt * 0.85);
    outColor += (center - blurWide) * (uClarity * 0.65 * max(midMask, 0.15));

    // Edge-aware Unsharp Mask Sharpening
    if (uSharpenAmt > 0.001) {
        vec3 high = center - blurFine;
        float maskW = smoothstep(uSharpenMask * 0.08, uSharpenMask * 0.08 + 0.06, edgeMag);
        float detailGain = 0.7 + uSharpenDetail * 0.9;
        outColor += high * (uSharpenAmt * 0.85 * detailGain * maskW);
    }

    // 48-Tap Golden-Angle Bokeh dengan penolakan halo subjek
    float blurF = evalBlurFactor(pos);
    if (blurF > 0.01) {
        vec3 acc = vec3(0.0);
        float wSum = 0.0;
        float spread = blurF * 34.0;
        vec2 edgeDir = normalize(pos - 0.5 + vec2(1e-4));
        float swirlFactor = length(pos - 0.5) * 1.2;
        for (int i = 0; i < 48; i++) {
            float fi = float(i) + 0.5;
            float r = sqrt(fi / 48.0);
            float angle = fi * 2.39996323; // Golden angle ~137.5 deg
            if (uBokehShape == 1) {
                // Pentagonal / 5-blade aperture modulation
                float poly = 1.0 / max(0.75, cos(mod(angle, 1.256637) - 0.628318));
                r *= mix(1.0, poly * 0.88, 0.85);
            }
            vec2 dir = vec2(cos(angle), sin(angle));
            if (uBokehShape == 2) {
                // Swirly Cat's-Eye compression along radial axis near corners
                vec2 tang = vec2(-edgeDir.y, edgeDir.x);
                float comp = dot(dir, edgeDir) * (0.48 * swirlFactor);
                dir = normalize(dir - edgeDir * comp + tang * (0.15 * swirlFactor));
            }
            vec2 offset = dir * (uTexelSize * spread * r);
            vec3 tap = sampleImage(clamp(vRawUv + offset, 0.0, 1.0));
            float tapLuma = dot(tap, LUMA);
            float bokehW = 1.0 + pow(max(tapLuma - 0.52, 0.0), 2.0) * (uBokehBoost * 14.0);
            // Sampel dari area tajam (subjek) hampir diabaikan agar tidak bocor jadi halo di latar
            float tapBlur = evalBlurFactor(pos + offset);
            bokehW *= clamp(tapBlur / blurF, 0.02, 1.0);
            acc += tap * bokehW;
            wSum += bokehW;
        }
        outColor = mix(outColor, acc / max(wSum, 0.0001), clamp(blurF * 1.2, 0.0, 1.0));
    }

    if (uVisualizeDepth == 1 && uBlurMode != 0) {
        float vis = clamp(blurF / max(uBlurAmount, 0.01), 0.0, 1.0);
        // Visualisasi fokus ala Lightroom: Hangat (oranye/emas) = area tajam, Ungu = area bokeh
        vec3 depthTint = mix(vec3(0.98, 0.62, 0.18), vec3(0.56, 0.36, 0.88), vis);
        outColor = mix(outColor, depthTint, 0.38);
    }

    // Vignette
    if (abs(uVignetteAmount) > 0.001) {
        vec2 vp = pos - 0.5;
        vp.x *= mix(1.35, 0.85, (uVignetteRound + 1.0) * 0.5);
        float dist = length(vp) * 1.45;
        float feather = max(uVignetteFeather, 0.12) * 0.65;
        float vig = smoothstep(uVignetteMid - feather * 0.5, uVignetteMid + feather, dist);
        float highProtect = 1.0 - smoothstep(0.65, 1.0, dot(outColor, LUMA)) * uVignetteHigh;
        outColor *= clamp(1.0 + uVignetteAmount * vig * 0.72 * highProtect, 0.08, 1.65);
    }

    // Film Grain
    if (uGrainAmount > 0.001) {
        float scale = mix(1.8, 0.55, uGrainSize);
        vec2 grainPos = gl_FragCoord.xy + uFboRect.xy / uTexelSize; // pola menyambung antar-potongan
        float g1 = hash12(floor(grainPos * scale)) - 0.5;
        float g2 = hash12(floor(grainPos * scale * 0.5) + 17.3) - 0.5;
        float grain = mix(g1, (g1 + g2) * 0.7, uGrainRough);
        outColor += vec3(grain * uGrainAmount * 0.14);
    }

    // Anti-banding triangular dither (16-bit GL_RGBA16F -> 8-bit display/export)
    float dither = (hash12(gl_FragCoord.xy) + hash12(gl_FragCoord.xy + 11.7) - 1.0) / 255.0;
    fragColor = vec4(clamp(outColor + dither, 0.0, 1.0), 1.0);
}
"""

    const val LENS_BLUR_VERTEX_SHADER = """#version 300 es
out vec2 vUv;
void main() {
    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    vUv = p;
    gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
}
"""

    const val LENS_BLUR_FRAGMENT_SHADER = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 fragColor;

uniform sampler2D uTexture;
uniform sampler2D uDepthMap;
uniform vec2 uTexelSize;
uniform float uBlurRadius;   // px pada tekstur ini (sudah diskalakan)
uniform float uFocalDepth;
uniform float uFocusRange;
uniform float uBokehBoost;
uniform int uHasDepthMap;
uniform float uGroundY;      // tepi bawah subjek (0..1), negatif = nonaktif

// Pemetaan potongan dan transformasi crop/rotasi ke koordinat mask
uniform vec4 uFboRect;
uniform vec4 uCropViewBounds;
uniform vec2 uFocusCenter;
uniform float uSubjRotRad;
uniform vec2 uSubjFlip;
uniform vec2 uSubjPerspective;
uniform float uSubjSrcAspect;
uniform vec2 uSubjEffSize;
uniform float uSubjStraightenScale;

const vec3 LUM = vec3(0.2126, 0.7152, 0.0722);

float depthAt(vec2 uv) {
    vec2 raw = uFboRect.xy + uv * uFboRect.zw;
    vec2 full = vec2(raw.x, 1.0 - (raw.y + 1.0 - 2.0 * uFboRect.y - uFboRect.w));
    if (uHasDepthMap == 0) {
        vec2 view = (full - uCropViewBounds.xy) / max(uCropViewBounds.zw, vec2(0.01));
        return 1.0 - smoothstep(0.1, 0.7, distance(view, uFocusCenter));
    }
    vec2 c = (full - 0.5) * uSubjFlip;
    c /= max(1.0 + c.y * uSubjPerspective.x * 0.45 + c.x * uSubjPerspective.y * 0.45, 0.25);
    vec2 q = c * max(uSubjEffSize, vec2(0.001));
    float cs = cos(uSubjRotRad);
    float sn = sin(uSubjRotRad);
    vec2 m = vec2(q.x * cs + q.y * sn, -q.x * sn + q.y * cs) * clamp(uSubjStraightenScale, 0.2, 1.0);
    m = vec2(m.x / max(uSubjSrcAspect, 0.001), m.y) + 0.5;
    float d = texture(uDepthMap, clamp(m, 0.0, 1.0)).r;
    // Bidang pijakan: area dari kaki subjek ke bawah dianggap sejarak dengan subjek
    if (uGroundY >= 0.0) d = max(d, smoothstep(uGroundY - 0.18, uGroundY - 0.02, full.y));
    return d;
}

float cocAt(vec2 uv) {
    return smoothstep(uFocusRange, uFocusRange + 0.25, abs(depthAt(uv) - uFocalDepth));
}

void main() {
    vec4 center = textureLod(uTexture, vUv, 0.0);
    float coc = cocAt(vUv);
    float radius = coc * uBlurRadius;
    if (radius < 0.5) {
        fragColor = center;
        return;
    }
    // Mipmap menutup celah antar sampel saat radius besar (ekspor resolusi penuh)
    float lod = clamp(log2(radius / 6.32) - 0.5, 0.0, 4.0);
    vec3 acc = vec3(0.0);
    float wSum = 0.0;
    for (int i = 0; i < 40; i++) {
        float fi = float(i) + 0.5;
        float a = fi * 2.39996323;
        vec2 uv = clamp(vUv + vec2(cos(a), sin(a)) * sqrt(fi / 40.0) * radius * uTexelSize, 0.0, 1.0);
        vec3 tap = textureLod(uTexture, uv, lod).rgb;
        // Anti-bleeding: sampel dari area tajam hampir diabaikan
        float w = clamp(cocAt(uv) / coc, 0.02, 1.0);
        float hi = max(dot(tap, LUM) - 0.55, 0.0);
        w *= 1.0 + hi * hi * uBokehBoost * 14.0;
        acc += tap * w;
        wSum += w;
    }
    vec3 blurred = acc / max(wSum, 0.0001);
    fragColor = vec4(mix(center.rgb, blurred, smoothstep(0.5, 2.0, radius)), center.a);
}
"""
}
