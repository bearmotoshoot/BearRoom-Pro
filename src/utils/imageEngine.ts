import {
  ColorWheel,
  CornerQuad,
  CurvePoint,
  EditState,
  ParametricCurveState,
  TextLayer,
  WatermarkConfig,
} from '../types/editor';
import { CubeLut, sampleCubeLut } from './lutParser';

export interface HistogramData {
  r: Float32Array;
  g: Float32Array;
  b: Float32Array;
  l: Float32Array;
  clipHigh: boolean;
  clipLow: boolean;
}

const HSL_CENTERS = [0, 30, 58, 118, 180, 224, 276, 322];

function gauss(x: number, center: number, width: number): number {
  const d = (x - center) / width;
  return Math.exp(-d * d);
}

/**
 * Monotone Cubic Spline (Fritsch-Carlson) untuk Kurva Nada halus hingga 16 titik kontrol
 * tanpa overshoot berlebih. Mendukung zona Kurva Parametrik (Sorotan/Terang/Gelap/Bayangan).
 */
export function sampleCubicSplineLut(
  points: CurvePoint[],
  parametric?: ParametricCurveState
): Float32Array {
  const sorted = [...points].sort((a, b) => a.x - b.x);
  const out = new Float32Array(256);
  const n = sorted.length;

  if (n < 2) {
    for (let i = 0; i < 256; i++) out[i] = i / 255;
  } else {
    const xs = sorted.map((p) => p.x);
    const ys = sorted.map((p) => p.y);
    const dx: number[] = [];
    const sec: number[] = [];
    for (let i = 0; i < n - 1; i++) {
      const d = Math.max(1e-5, xs[i + 1] - xs[i]);
      dx.push(d);
      sec.push((ys[i + 1] - ys[i]) / d);
    }
    const m = new Array<number>(n).fill(0);
    m[0] = sec[0];
    m[n - 1] = sec[n - 2];
    for (let i = 1; i < n - 1; i++) {
      m[i] = sec[i - 1] * sec[i] <= 0 ? 0 : (sec[i - 1] + sec[i]) * 0.5;
    }

    for (let k = 0; k < 256; k++) {
      const x = k / 255;
      let y = x;
      if (x <= xs[0]) {
        y = ys[0];
      } else if (x >= xs[n - 1]) {
        y = ys[n - 1];
      } else {
        let seg = 0;
        for (let i = 0; i < n - 1; i++) {
          if (x >= xs[i] && x <= xs[i + 1]) {
            seg = i;
            break;
          }
        }
        const h = dx[seg];
        const t = Math.max(0, Math.min(1, (x - xs[seg]) / h));
        const t2 = t * t;
        const t3 = t2 * t;
        const h00 = 2 * t3 - 3 * t2 + 1;
        const h10 = t3 - 2 * t2 + t;
        const h01 = -2 * t3 + 3 * t2;
        const h11 = t3 - t2;
        y = h00 * ys[seg] + h10 * h * m[seg] + h01 * ys[seg + 1] + h11 * h * m[seg + 1];
      }
      if (parametric) {
        y +=
          (parametric.shadows / 100) * 0.16 * gauss(x, 0.18, 0.16) +
          (parametric.darks / 100) * 0.14 * gauss(x, 0.36, 0.16) +
          (parametric.lights / 100) * 0.14 * gauss(x, 0.64, 0.16) +
          (parametric.highlights / 100) * 0.16 * gauss(x, 0.84, 0.16);
      }
      out[k] = Math.max(0, Math.min(1, y));
    }
  }
  return out;
}

function toByteLut(arr: Float32Array): Uint8Array {
  const lut = new Uint8Array(256);
  for (let i = 0; i < 256; i++) lut[i] = Math.round(arr[i] * 255);
  return lut;
}

function wheelToRgb(w: ColorWheel): [number, number, number] {
  const sat = Math.max(0, Math.min(1, w.saturation / 100));
  const rad = (w.hue * Math.PI) / 180;
  return [
    Math.cos(rad) * sat,
    Math.cos(rad - (2 * Math.PI) / 3) * sat,
    Math.cos(rad + (2 * Math.PI) / 3) * sat,
  ];
}

function rgbToHsv(r: number, g: number, b: number): [number, number, number] {
  const max = Math.max(r, g, b);
  const min = Math.min(r, g, b);
  const d = max - min;
  let h = 0;
  if (d > 1e-5) {
    if (max === r) h = ((g - b) / d + (g < b ? 6 : 0)) / 6;
    else if (max === g) h = ((b - r) / d + 2) / 6;
    else h = ((r - g) / d + 4) / 6;
  }
  return [h, max > 1e-5 ? d / max : 0, max];
}

function hsvToRgb(h: number, s: number, v: number): [number, number, number] {
  const i = Math.floor(h * 6);
  const f = h * 6 - i;
  const p = v * (1 - s);
  const q = v * (1 - f * s);
  const t = v * (1 - (1 - f) * s);
  switch (i % 6) {
    case 0: return [v, t, p];
    case 1: return [q, v, p];
    case 2: return [p, v, t];
    case 3: return [p, q, v];
    case 4: return [t, p, v];
    default: return [v, p, q];
  }
}

function smoothstep(edge0: number, edge1: number, x: number): number {
  const t = Math.max(0, Math.min(1, (x - edge0) / (edge1 - edge0 || 1e-5)));
  return t * t * (3 - 2 * t);
}

export function processImageData(
  source: ImageData,
  state: EditState,
  showMaskOverlay: boolean,
  showShadowClip = false,
  showHighlightClip = false,
  lut?: CubeLut | null,
  lutStrength = 100
): { imageData: ImageData; histogram: HistogramData } {
  const { width, height } = source;
  const src = source.data;
  const out = new Uint8ClampedArray(src.length);
  const lutMix = lut ? Math.max(0, Math.min(1, lutStrength / 100)) : 0;

  const rBins = new Uint32Array(64);
  const gBins = new Uint32Array(64);
  const bBins = new Uint32Array(64);
  const lBins = new Uint32Array(64);
  let clipHighCount = 0;
  let clipLowCount = 0;

  const lutM = toByteLut(
    sampleCubicSplineLut(
      state.toneCurve.master,
      state.toneCurve.mode === 'parametric' ? state.toneCurve.parametric : undefined
    )
  );
  const lutR = toByteLut(sampleCubicSplineLut(state.toneCurve.red));
  const lutG = toByteLut(sampleCubicSplineLut(state.toneCurve.green));
  const lutB = toByteLut(sampleCubicSplineLut(state.toneCurve.blue));

  const expMul = Math.pow(2, state.exposure);
  const contrast = state.contrast / 100;
  const highlights = state.highlights / 100;
  const shadows = state.shadows / 100;
  const whites = state.whites / 100;
  const blacks = state.blacks / 100;
  const temp = state.temp / 100;
  const tint = state.tint / 100;
  const vibrance = state.vibrance / 100;
  const saturation = state.saturation / 100;
  const dehaze = state.dehaze / 100;
  const clarity = state.clarity / 100;
  const texture = state.texture / 100;
  const vignetteAmt = state.vignetteAmount / 100;
  const vignetteMid = state.vignetteMidpoint / 100;
  const vignetteFeather = Math.max(0.12, state.vignetteFeather / 100) * 0.65;
  const grainAmt = state.grainAmount / 100;

  const hasHsl = state.colorMixer.some(
    (c) => Math.abs(c.hue) > 0.5 || Math.abs(c.saturation) > 0.5 || Math.abs(c.luminance) > 0.5
  );

  const shTint = wheelToRgb(state.colorGrading.shadows);
  const mdTint = wheelToRgb(state.colorGrading.midtones);
  const hiTint = wheelToRgb(state.colorGrading.highlights);
  const shLum = state.colorGrading.shadows.luminance / 100;
  const mdLum = state.colorGrading.midtones.luminance / 100;
  const hiLum = state.colorGrading.highlights.luminance / 100;
  const blendSpan = 0.2 + (state.colorGrading.blending / 100) * 0.35;
  const balance = state.colorGrading.balance / 100;
  const hasGrading =
    state.colorGrading.shadows.saturation > 0.5 ||
    state.colorGrading.midtones.saturation > 0.5 ||
    state.colorGrading.highlights.saturation > 0.5 ||
    Math.abs(shLum) > 0.01 ||
    Math.abs(mdLum) > 0.01 ||
    Math.abs(hiLum) > 0.01;

  const cal = state.colorCalibration;
  const hasCal = Boolean(
    cal &&
      (cal.shadowTint !== 0 ||
        cal.redHue !== 0 ||
        cal.redSat !== 0 ||
        cal.greenHue !== 0 ||
        cal.greenSat !== 0 ||
        cal.blueHue !== 0 ||
        cal.blueSat !== 0)
  );
  const calShTint = (cal?.shadowTint ?? 0) / 100;
  const calRH = (cal?.redHue ?? 0) / 100;
  const calRS = (cal?.redSat ?? 0) / 100;
  const calGH = (cal?.greenHue ?? 0) / 100;
  const calGS = (cal?.greenSat ?? 0) / 100;
  const calBH = (cal?.blueHue ?? 0) / 100;
  const calBS = (cal?.blueSat ?? 0) / 100;

  const visibleMasks = state.masks.filter((m) => m.visible);

  const wbR = 1 + temp * 0.24 - tint * 0.05;
  const wbG = 1 + tint * 0.16;
  const wbB = 1 - temp * 0.26 - tint * 0.05;

  const invW = 1 / Math.max(1, width);
  const invH = 1 / Math.max(1, height);

  for (let y = 0; y < height; y++) {
    const v = y * invH;
    const dy = v - 0.5;
    for (let x = 0; x < width; x++) {
      const idx = (y * width + x) * 4;
      const u = x * invW;
      const dx = u - 0.5;

      let r = (src[idx] / 255) * wbR * expMul;
      let g = (src[idx + 1] / 255) * wbG * expMul;
      let b = (src[idx + 2] / 255) * wbB * expMul;

      let luma = 0.2126 * r + 0.7152 * g + 0.0722 * b;

      const shW = smoothstep(0.55, 0.0, luma);
      const hiW = smoothstep(0.45, 1.0, luma);
      const bkW = smoothstep(0.24, 0.0, luma);
      const whW = smoothstep(0.76, 1.0, luma);

      const toneDelta =
        shadows * shW * 0.42 * (0.2 + Math.min(1, luma)) +
        highlights * hiW * 0.42 +
        blacks * bkW * 0.22 +
        whites * whW * 0.25;

      r += toneDelta;
      g += toneDelta;
      b += toneDelta;

      const cFac = 1 + contrast * 0.68 + clarity * 0.18 + texture * 0.1;
      r = (r - 0.5) * cFac + 0.5;
      g = (g - 0.5) * cFac + 0.5;
      b = (b - 0.5) * cFac + 0.5;

      if (Math.abs(dehaze) > 0.005) {
        const d = dehaze * 0.24;
        const denom = Math.max(0.25, 1 - d);
        r = (r - d) / denom;
        g = (g - d) / denom;
        b = (b - d) / denom;
      }

      const ri = Math.max(0, Math.min(255, Math.round(r * 255)));
      const gi = Math.max(0, Math.min(255, Math.round(g * 255)));
      const bi = Math.max(0, Math.min(255, Math.round(b * 255)));
      r = lutR[lutM[ri]] / 255;
      g = lutG[lutM[gi]] / 255;
      b = lutB[lutM[bi]] / 255;

      if (hasHsl) {
        let [h, s, val] = rgbToHsv(r, g, b);
        if (s > 0.03) {
          const deg = h * 360;
          const gate = smoothstep(0.03, 0.16, s);
          let dh = 0, ds = 0, dl = 0;
          for (let c = 0; c < 8; c++) {
            const ch = state.colorMixer[c];
            let dist = Math.abs(deg - HSL_CENTERS[c]);
            dist = Math.min(dist, 360 - dist);
            const w = Math.max(0, 1 - dist / 38) * gate;
            if (w > 0) {
              dh += (ch.hue / 100) * w;
              ds += (ch.saturation / 100) * w;
              dl += (ch.luminance / 100) * w;
            }
          }
          h = ((h + dh * 0.085) % 1 + 1) % 1;
          s = Math.max(0, Math.min(1, s * (1 + ds * 0.85)));
          [r, g, b] = hsvToRgb(h, s, val);
          const lumGain = 1 + dl * 0.45;
          r *= lumGain;
          g *= lumGain;
          b *= lumGain;
        }
      }

      if (hasGrading) {
        const lum = Math.max(0, Math.min(1, 0.2126 * r + 0.7152 * g + 0.0722 * b + balance * 0.25));
        const wS = 1 - smoothstep(0.12, 0.12 + blendSpan, lum);
        const wH = smoothstep(0.88 - blendSpan, 0.88, lum);
        const wM = Math.max(0, Math.min(1, 1 - Math.max(wS, wH) * 0.85));
        r += shTint[0] * wS * 0.3 + mdTint[0] * wM * 0.24 + hiTint[0] * wH * 0.3 + shLum * wS * 0.12 + mdLum * wM * 0.12 + hiLum * wH * 0.12;
        g += shTint[1] * wS * 0.3 + mdTint[1] * wM * 0.24 + hiTint[1] * wH * 0.3 + shLum * wS * 0.12 + mdLum * wM * 0.12 + hiLum * wH * 0.12;
        b += shTint[2] * wS * 0.3 + mdTint[2] * wM * 0.24 + hiTint[2] * wH * 0.3 + shLum * wS * 0.12 + mdLum * wM * 0.12 + hiLum * wH * 0.12;
      }

      // Color Calibration (Shadow Tint + RGB Primaries Hue & Saturation)
      if (hasCal) {
        const cLum = Math.max(0, Math.min(1, 0.2126 * r + 0.7152 * g + 0.0722 * b));
        const shMask = 1 - smoothstep(0.0, 0.45, cLum);
        g -= calShTint * 0.12 * shMask;
        r += calShTint * 0.06 * shMask;
        b += calShTint * 0.06 * shMask;

        const rBase = r;
        const gBase = g;
        const bBase = b;
        // Matriks pergeseran primary RGB ringan ala Lightroom Calibration
        const nr = rBase * (1 + calRS * 0.28) + gBase * (calGH * 0.24) + bBase * (calBH * 0.24);
        const ng = gBase * (1 + calGS * 0.28) + rBase * (calRH * 0.24) - bBase * (calBH * 0.12);
        const nb = bBase * (1 + calBS * 0.28) - rBase * (calRH * 0.14) - gBase * (calGH * 0.14);
        r = Math.max(0, nr);
        g = Math.max(0, ng);
        b = Math.max(0, nb);
      }

      luma = 0.2126 * r + 0.7152 * g + 0.0722 * b;
      const maxC = Math.max(r, g, b);
      const minC = Math.min(r, g, b);
      const sat = (maxC - minC) / (maxC + 1e-4);
      const satMul = Math.max(0, 1 + saturation + vibrance * (1 - sat * 0.72) * 0.65);
      r = luma + (r - luma) * satMul;
      g = luma + (g - luma) * satMul;
      b = luma + (b - luma) * satMul;

      // 3D LUT (.cube) opsional
      if (lut && lutMix > 0.005) {
        const [lr, lg, lb] = sampleCubeLut(lut, r, g, b);
        r = r + (lr - r) * lutMix;
        g = g + (lg - g) * lutMix;
        b = b + (lb - b) * lutMix;
      }

      // Multi-layer Boolean Masking: Tambahkan (+) / Kecualikan (-) + Luma Range & Color Range
      if (visibleMasks.length > 0) {
        let compositeW = 0;
        let primaryAdj = visibleMasks[0].adjustments;
        const curLum = Math.max(0, Math.min(1, 0.2126 * r + 0.7152 * g + 0.0722 * b));
        for (let mIdx = 0; mIdx < visibleMasks.length; mIdx++) {
          const m = visibleMasks[mIdx];
          let w = 0;
          const f = Math.max(0.06, m.feather / 100);
          if (m.type === 'linear') {
            const vx = m.endX - m.startX;
            const vy = m.endY - m.startY;
            const lenSq = Math.max(1e-4, vx * vx + vy * vy);
            const t = ((u - m.startX) * vx + (v - m.startY) * vy) / lenSq;
            w = 1 - smoothstep(0.5 - f * 0.5, 0.5 + f * 0.5, t);
          } else if (m.type === 'luma_range') {
            const lo = (m.lumaMin ?? 35) / 100;
            const hi = Math.max(lo + 0.04, (m.lumaMax ?? 90) / 100);
            const fe = Math.max(0.04, f * 0.22);
            const wLow = smoothstep(lo - fe, lo + fe, curLum);
            const wHigh = 1 - smoothstep(hi - fe, hi + fe, curLum);
            w = wLow * wHigh;
          } else if (m.type === 'color_range') {
            const [ch, cs] = rgbToHsv(Math.max(0, r), Math.max(0, g), Math.max(0, b));
            const targetDeg = m.colorHue ?? 205;
            const spanDeg = Math.max(8, m.colorRange ?? 36);
            let diff = Math.abs(ch * 360 - targetDeg);
            if (diff > 180) diff = 360 - diff;
            w = (1 - smoothstep(spanDeg * 0.4, spanDeg, diff)) * smoothstep(0.08, 0.25, cs);
          } else {
            const rx = Math.max(0.05, m.radiusX);
            const ry = Math.max(0.05, m.radiusY);
            const dist = Math.hypot((u - m.centerX) / rx, (v - m.centerY) / ry);
            w = 1 - smoothstep(Math.max(0, 1 - f), 1, dist);
          }
          if (m.inverted) w = 1 - w;
          if (m.operation === 'subtract') {
            compositeW = compositeW * (1 - w);
          } else {
            compositeW = Math.max(compositeW, w);
            primaryAdj = m.adjustments;
          }
        }
        if (compositeW > 0.002) {
          const mExp = Math.pow(2, primaryAdj.exposure * 0.6);
          let mr = r * mExp * (1 + primaryAdj.temp / 220);
          let mg = g * mExp * (1 + primaryAdj.tint / 260);
          let mb = b * mExp * (1 - primaryAdj.temp / 220);
          const mCon = 1 + (primaryAdj.contrast + primaryAdj.clarity * 0.55 + (primaryAdj.sharpness ?? 0) * 0.35) / 220;
          mr = (mr - 0.5) * mCon + 0.5;
          mg = (mg - 0.5) * mCon + 0.5;
          mb = (mb - 0.5) * mCon + 0.5;
          const ml = 0.2126 * mr + 0.7152 * mg + 0.0722 * mb;
          const mSat = Math.max(0, 1 + primaryAdj.saturation / 100);
          mr = ml + (mr - ml) * mSat;
          mg = ml + (mg - ml) * mSat;
          mb = ml + (mb - ml) * mSat;
          r = r + (mr - r) * compositeW;
          g = g + (mg - g) * compositeW;
          b = b + (mb - b) * compositeW;
          if (showMaskOverlay) {
            const ov = compositeW * 0.28;
            r = r * (1 - ov) + 0.133 * ov;
            g = g * (1 - ov) + 0.827 * ov;
            b = b * (1 - ov) + 0.933 * ov;
          }
        }
      }

      if (Math.abs(vignetteAmt) > 0.005) {
        const dist = Math.hypot(dx, dy) * 1.45;
        const vig = smoothstep(vignetteMid - vignetteFeather * 0.5, vignetteMid + vignetteFeather, dist);
        const vigMul = Math.max(0.08, Math.min(1.65, 1 + vignetteAmt * vig * 0.72));
        r *= vigMul;
        g *= vigMul;
        b *= vigMul;
      }

      if (grainAmt > 0.005) {
        const hash = Math.sin(x * 12.9898 + y * 78.233) * 43758.5453;
        const n = hash - Math.floor(hash) - 0.5;
        const gn = n * grainAmt * 0.15;
        r += gn;
        g += gn;
        b += gn;
      }

      let R = Math.max(0, Math.min(255, Math.round(r * 255)));
      let G = Math.max(0, Math.min(255, Math.round(g * 255)));
      let B = Math.max(0, Math.min(255, Math.round(b * 255)));
      const L = Math.max(0, Math.min(255, Math.round(0.2126 * R + 0.7152 * G + 0.0722 * B)));

      rBins[R >> 2]++;
      gBins[G >> 2]++;
      bBins[B >> 2]++;
      lBins[L >> 2]++;

      const isHighClip = R >= 253 && G >= 253 && B >= 253;
      const isLowClip = R <= 2 && G <= 2 && B <= 2;
      if (isHighClip) clipHighCount++;
      if (isLowClip) clipLowCount++;

      if (showHighlightClip && isHighClip) {
        R = 239; G = 68; B = 68;
      }
      if (showShadowClip && isLowClip) {
        R = 34; G = 211; B = 238;
      }

      out[idx] = R;
      out[idx + 1] = G;
      out[idx + 2] = B;
      out[idx + 3] = 255;
    }
  }

  let maxBin = 1;
  for (let i = 0; i < 64; i++) {
    maxBin = Math.max(maxBin, rBins[i], gBins[i], bBins[i], lBins[i]);
  }
  const rNorm = new Float32Array(64);
  const gNorm = new Float32Array(64);
  const bNorm = new Float32Array(64);
  const lNorm = new Float32Array(64);
  for (let i = 0; i < 64; i++) {
    rNorm[i] = rBins[i] / maxBin;
    gNorm[i] = gBins[i] / maxBin;
    bNorm[i] = bBins[i] / maxBin;
    lNorm[i] = lBins[i] / maxBin;
  }

  const totalPx = width * height;
  return {
    imageData: new ImageData(out, width, height),
    histogram: {
      r: rNorm,
      g: gNorm,
      b: bNorm,
      l: lNorm,
      clipHigh: clipHighCount > totalPx * 0.005,
      clipLow: clipLowCount > totalPx * 0.005,
    },
  };
}

/**
 * Deteksi kandidat objek pengganggu kecil (tiang/orang pinggir/bintik gelap) untuk tab Hapus AI.
 */
export function detectDistractionsMask(source: ImageData): Uint8Array {
  const { width: w, height: h, data } = source;
  const mask = new Uint8Array(w * h);
  const step = Math.max(3, Math.floor(Math.min(w, h) / 72));
  for (let y = step; y < h - step; y += step) {
    for (let x = step; x < w - step; x += step) {
      const distCenter = Math.hypot(x / w - 0.5, y / h - 0.5);
      if (distCenter < 0.25) continue;
      const cIdx = (y * w + x) * 4;
      const lIdx = (y * w + (x - step)) * 4;
      const rIdx = (y * w + (x + step)) * 4;
      const lumC = 0.2126 * data[cIdx] + 0.7152 * data[cIdx + 1] + 0.0722 * data[cIdx + 2];
      const lumL = 0.2126 * data[lIdx] + 0.7152 * data[lIdx + 1] + 0.0722 * data[lIdx + 2];
      const lumR = 0.2126 * data[rIdx] + 0.7152 * data[rIdx + 1] + 0.0722 * data[rIdx + 2];
      if (Math.abs(lumR - lumL) > 54 && lumC < 96) {
        const rad = Math.round(step * 1.4);
        for (let dy = -rad; dy <= rad; dy++) {
          for (let dx = -rad; dx <= rad; dx++) {
            const yy = y + dy;
            const xx = x + dx;
            if (yy >= 0 && yy < h && xx >= 0 && xx < w && dx * dx + dy * dy <= rad * rad) {
              mask[yy * w + xx] = 1;
            }
          }
        }
      }
    }
  }
  return mask;
}

export function applyLensBlurComposite(
  targetCtx: CanvasRenderingContext2D,
  sharpCanvas: HTMLCanvasElement,
  state: EditState
) {
  const { lensBlur } = state;
  if (lensBlur.mode === 'off' || lensBlur.amount <= 1) return;

  const w = sharpCanvas.width;
  const h = sharpCanvas.height;
  const blurCanvas = document.createElement('canvas');
  blurCanvas.width = w;
  blurCanvas.height = h;
  const bCtx = blurCanvas.getContext('2d');
  if (!bCtx) return;

  const pxBlur = (lensBlur.amount / 100) * Math.max(4, Math.min(w, h) * 0.022);
  const boost = 1 + (lensBlur.bokehBoost / 100) * 0.14;
  bCtx.filter = `blur(${pxBlur.toFixed(1)}px) brightness(${boost.toFixed(2)})`;
  bCtx.drawImage(sharpCanvas, 0, 0);
  bCtx.filter = 'none';

  bCtx.globalCompositeOperation = 'destination-out';
  if (lensBlur.mode === 'radial' || lensBlur.mode === 'auto_subject') {
    const cx = lensBlur.focusX * w;
    const cy = lensBlur.focusY * h;
    const rx = Math.max(24, lensBlur.focusRadiusX * w);
    const ry = Math.max(24, lensBlur.focusRadiusY * h);
    const feather = Math.max(0.15, lensBlur.feather / 100);
    bCtx.save();
    bCtx.translate(cx, cy);
    bCtx.scale(rx, ry);
    const grad = bCtx.createRadialGradient(0, 0, Math.max(0.05, 1 - feather), 0, 0, 1.35);
    grad.addColorStop(0, 'rgba(0,0,0,1)');
    grad.addColorStop(1, 'rgba(0,0,0,0)');
    bCtx.fillStyle = grad;
    bCtx.beginPath();
    bCtx.arc(0, 0, 1.35, 0, Math.PI * 2);
    bCtx.fill();
    bCtx.restore();
  } else {
    const cy = lensBlur.focusY * h;
    const band = Math.max(18, lensBlur.focusRadiusY * h * 0.9);
    const grad = bCtx.createLinearGradient(0, cy - band, 0, cy + band);
    grad.addColorStop(0, 'rgba(0,0,0,0)');
    grad.addColorStop(0.28, 'rgba(0,0,0,1)');
    grad.addColorStop(0.72, 'rgba(0,0,0,1)');
    grad.addColorStop(1, 'rgba(0,0,0,0)');
    bCtx.fillStyle = grad;
    bCtx.fillRect(0, cy - band, w, band * 2);
  }
  bCtx.globalCompositeOperation = 'source-over';
  targetCtx.drawImage(blurCanvas, 0, 0);
}

export interface MaskBoundsNorm {
  left: number;
  top: number;
  right: number;
  bottom: number;
}

export function computeMaskBoundsNorm(mask: Uint8Array, w: number, h: number): MaskBoundsNorm | null {
  let minX = w;
  let minY = h;
  let maxX = -1;
  let maxY = -1;
  for (let y = 0; y < h; y++) {
    const rowOffset = y * w;
    for (let x = 0; x < w; x++) {
      if (mask[rowOffset + x] > 0) {
        if (x < minX) minX = x;
        if (x > maxX) maxX = x;
        if (y < minY) minY = y;
        if (y > maxY) maxY = y;
      }
    }
  }
  if (maxX < minX || maxY < minY) return null;
  return {
    left: minX / w,
    top: minY / h,
    right: (maxX + 1) / w,
    bottom: (maxY + 1) / h,
  };
}

/**
 * Segmentasi objek cepat saat pengguna mengetuk satu titik (mode Ketuk Objek / Tap-to-Remove).
 * Di APK Android Native digantikan inferensi `yolov8n-seg.onnx`.
 */
export function selectObjectAtPointMask(
  source: ImageData,
  normX: number,
  normY: number
): Uint8Array {
  const { width: w, height: h, data } = source;
  const mask = new Uint8Array(w * h);
  const tx = Math.max(0, Math.min(w - 1, Math.round(normX * w)));
  const ty = Math.max(0, Math.min(h - 1, Math.round(normY * h)));
  const sIdx = (ty * w + tx) * 4;
  const sr = data[sIdx];
  const sg = data[sIdx + 1];
  const sb = data[sIdx + 2];

  // Flood/region similarity radius sekitar titik ketukan agar batas objek terseleksi rapi
  const maxR = Math.round(Math.min(w, h) * 0.16);
  const minX = Math.max(0, tx - maxR);
  const maxX = Math.min(w - 1, tx + maxR);
  const minY = Math.max(0, ty - maxR);
  const maxY = Math.min(h - 1, ty + maxR);

  for (let y = minY; y <= maxY; y++) {
    for (let x = minX; x <= maxX; x++) {
      const dx = (x - tx) / maxR;
      const dy = (y - ty) / maxR;
      const distSq = dx * dx + dy * dy;
      if (distSq > 1.0) continue;
      const i4 = (y * w + x) * 4;
      const dr = data[i4] - sr;
      const dg = data[i4 + 1] - sg;
      const db = data[i4 + 2] - sb;
      const colorDist = Math.sqrt(dr * dr + dg * dg + db * db);
      const coreHit = distSq < 0.08;
      if (coreHit || (colorDist < 58 && distSq < 0.85)) {
        mask[y * w + x] = 1;
      }
    }
  }
  return mask;
}

export function runTeleaInpaint(
  source: ImageData,
  mask: Uint8Array,
  passes = 18,
  seed = 0
): ImageData {
  const { width: w, height: h, data } = source;
  const rBuf = new Float32Array(w * h);
  const gBuf = new Float32Array(w * h);
  const bBuf = new Float32Array(w * h);
  const unknown = new Uint8Array(w * h);

  let remaining = 0;
  for (let i = 0; i < w * h; i++) {
    rBuf[i] = data[i * 4];
    gBuf[i] = data[i * 4 + 1];
    bBuf[i] = data[i * 4 + 2];
    if (mask[i] > 0) {
      unknown[i] = 1;
      remaining++;
    }
  }
  if (remaining === 0) return source;

  // Bias arah berbasis seed agar tombol "Regenerasi" menghasilkan variasi tambalan alami
  const dirBias = seed % 4;
  const topBias = dirBias === 1 ? 1.65 : 1.0;
  const botBias = dirBias === 2 ? 1.65 : 1.0;
  const sideBias = dirBias === 3 ? 1.55 : 1.0;
  const relaxPasses = Math.min(44, passes + (seed % 3) * 8);

  const next = new Uint8Array(unknown);
  let safety = 0;
  while (remaining > 0 && safety < Math.max(w, h)) {
    safety++;
    let changed = false;
    for (let y = 1; y < h - 1; y++) {
      for (let x = 1; x < w - 1; x++) {
        const idx = y * w + x;
        if (!unknown[idx]) continue;
        let sr = 0, sg = 0, sb = 0, ws = 0;
        for (let dy = -1; dy <= 1; dy++) {
          for (let dx = -1; dx <= 1; dx++) {
            if (dx === 0 && dy === 0) continue;
            const n = (y + dy) * w + (x + dx);
            if (!unknown[n]) {
              let wt = dx === 0 || dy === 0 ? 1 : 0.707;
              if (dy < 0) wt *= topBias;
              if (dy > 0) wt *= botBias;
              if (dx !== 0) wt *= sideBias;
              sr += rBuf[n] * wt;
              sg += gBuf[n] * wt;
              sb += bBuf[n] * wt;
              ws += wt;
            }
          }
        }
        if (ws > 0) {
          rBuf[idx] = sr / ws;
          gBuf[idx] = sg / ws;
          bBuf[idx] = sb / ws;
          next[idx] = 0;
          changed = true;
          remaining--;
        }
      }
    }
    unknown.set(next);
    if (!changed) break;
  }

  for (let p = 0; p < relaxPasses; p++) {
    for (let y = 1; y < h - 1; y++) {
      for (let x = 1; x < w - 1; x++) {
        const idx = y * w + x;
        if (!mask[idx]) continue;
        rBuf[idx] = (rBuf[idx - w] + rBuf[idx + w] + rBuf[idx - 1] + rBuf[idx + 1]) * 0.25;
        gBuf[idx] = (gBuf[idx - w] + gBuf[idx + w] + gBuf[idx - 1] + gBuf[idx + 1]) * 0.25;
        bBuf[idx] = (bBuf[idx - w] + bBuf[idx + w] + bBuf[idx - 1] + bBuf[idx + 1]) * 0.25;
      }
    }
  }

  const grainAmp = seed > 0 ? 3.2 : 1.4;
  const out = new Uint8ClampedArray(data.length);
  for (let i = 0; i < w * h; i++) {
    let r = rBuf[i];
    let g = gBuf[i];
    let b = bBuf[i];
    if (mask[i] > 0) {
      const hVal = Math.sin((i + seed * 97) * 12.9898) * 43758.5453;
      const n = (hVal - Math.floor(hVal) - 0.5) * grainAmp;
      r += n;
      g += n;
      b += n;
    }
    out[i * 4] = Math.max(0, Math.min(255, Math.round(r)));
    out[i * 4 + 1] = Math.max(0, Math.min(255, Math.round(g)));
    out[i * 4 + 2] = Math.max(0, Math.min(255, Math.round(b)));
    out[i * 4 + 3] = 255;
  }
  return new ImageData(out, w, h);
}

export async function drawWatermark(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  config: WatermarkConfig
) {
  if (config.mode === 'none') return;
  const minSide = Math.min(w, h);
  const margin = minSide * (config.marginPercent / 100);
  const alpha = Math.max(0.1, Math.min(1, config.opacityPercent / 100));

  let logoImg: HTMLImageElement | null = null;
  if ((config.mode === 'logo' || config.mode === 'text_logo') && config.logoDataUrl) {
    logoImg = await new Promise<HTMLImageElement | null>((resolve) => {
      const img = new Image();
      img.onload = () => resolve(img);
      img.onerror = () => resolve(null);
      img.src = config.logoDataUrl!;
    });
  }

  const showText =
    (config.mode === 'text' || config.mode === 'text_logo') && config.text.trim().length > 0;
  const fontSize = Math.max(14, minSide * (config.sizePercent / 100) * 0.22);
  const fontCss =
    config.fontFamily === 'serif'
      ? `600 ${fontSize}px Georgia, serif`
      : config.fontFamily === 'mono'
        ? `600 ${fontSize}px "JetBrains Mono", monospace`
        : `700 ${fontSize}px "Plus Jakarta Sans", sans-serif`;

  ctx.save();
  ctx.globalAlpha = alpha;
  ctx.font = fontCss;
  ctx.textBaseline = 'middle';

  const logoH = logoImg ? Math.max(20, minSide * (config.sizePercent / 100) * 0.5) : 0;
  const logoW = logoImg ? logoH * (logoImg.width / Math.max(1, logoImg.height)) : 0;
  const textW = showText ? ctx.measureText(config.text).width : 0;
  const gap = logoImg && showText ? fontSize * 0.38 : 0;
  const totalW = logoW + gap + textW;
  const totalH = Math.max(logoH, fontSize * 1.2);

  const stamp = (x: number, y: number) => {
    let cx = x;
    if (logoImg) {
      ctx.drawImage(logoImg, cx, y + (totalH - logoH) / 2, logoW, logoH);
      cx += logoW + gap;
    }
    if (showText) {
      if (config.dropShadow) {
        ctx.shadowColor = 'rgba(0,0,0,0.75)';
        ctx.shadowBlur = fontSize * 0.22;
        ctx.shadowOffsetY = fontSize * 0.08;
      }
      ctx.fillStyle = config.textColor;
      ctx.fillText(config.text, cx, y + totalH / 2);
      ctx.shadowColor = 'transparent';
    }
  };

  if (config.position === 'tile-diagonal') {
    ctx.translate(w / 2, h / 2);
    ctx.rotate((-28 * Math.PI) / 180);
    const stepX = Math.max(totalW * 1.9, w * 0.24);
    const stepY = Math.max(totalH * 3.8, h * 0.18);
    let row = 0;
    for (let yy = -h * 0.85; yy < h * 0.85; yy += stepY) {
      const shift = row % 2 === 0 ? 0 : stepX * 0.5;
      for (let xx = -w * 0.85 + shift; xx < w * 0.85; xx += stepX) {
        stamp(xx, yy);
      }
      row++;
    }
  } else {
    const x =
      config.position.includes('left')
        ? margin
        : config.position.endsWith('center') || config.position === 'center'
          ? (w - totalW) / 2
          : w - totalW - margin;
    const y =
      config.position.startsWith('top')
        ? margin
        : config.position.startsWith('center')
          ? (h - totalH) / 2
          : h - totalH - margin;
    stamp(x, y);
  }
  ctx.restore();
}

/**
 * Koreksi Otomatis 1-Ketuk berbasis statistik luminansi & keseimbangan warna lokal.
 */
export function computeAutoEnhance(source: ImageData): Partial<EditState> {
  const { width, height, data } = source;
  const step = Math.max(1, Math.floor(Math.min(width, height) / 140));
  let sumR = 0, sumG = 0, sumB = 0, sumL = 0, count = 0;
  const hist = new Uint32Array(64);
  for (let y = 0; y < height; y += step) {
    for (let x = 0; x < width; x += step) {
      const i = (y * width + x) * 4;
      const r = data[i];
      const g = data[i + 1];
      const b = data[i + 2];
      const l = 0.2126 * r + 0.7152 * g + 0.0722 * b;
      sumR += r; sumG += g; sumB += b; sumL += l; count++;
      hist[Math.min(63, Math.floor(l / 4))]++;
    }
  }
  if (count === 0) return {};
  const meanL = sumL / count / 255;
  const meanR = sumR / count;
  const meanG = sumG / count;
  const meanB = sumB / count;
  const gray = (meanR + meanG + meanB) / 3 || 1;

  // Hitung persentil bayangan (p5) & sorotan (p95)
  let acc = 0;
  let p5 = 0.05;
  let p95 = 0.95;
  for (let k = 0; k < 64; k++) {
    acc += hist[k];
    if (acc >= count * 0.05 && p5 === 0.05) p5 = k / 63;
    if (acc >= count * 0.95) {
      p95 = k / 63;
      break;
    }
  }

  const exposure = Math.max(-0.9, Math.min(1.1, (0.48 - meanL) * 2.1));
  const shadows = Math.max(-10, Math.min(48, Math.round((0.28 - p5) * 140)));
  const highlights = Math.max(-48, Math.min(10, Math.round((0.76 - p95) * 120)));
  const contrast = Math.max(4, Math.min(26, Math.round(24 - (p95 - p5) * 16)));
  const whites = Math.max(-12, Math.min(22, Math.round((0.92 - p95) * 90)));
  const blacks = Math.max(-22, Math.min(8, Math.round((0.06 - p5) * 90)));
  const temp = Math.max(-22, Math.min(22, Math.round(((meanB - meanR) / gray) * 32)));
  const tint = Math.max(-14, Math.min(14, Math.round(((meanG - gray) / gray) * 24)));

  return {
    exposure: Number(exposure.toFixed(2)),
    contrast,
    highlights,
    shadows,
    whites,
    blacks,
    temp,
    tint,
    vibrance: 16,
    clarity: 8,
  };
}

/**
 * Estimasi sudut kemiringan cakrawala (Auto-Straighten) memakai histogram gradien Sobel lokal.
 */
export function estimateHorizonAngleDeg(source: ImageData): number {
  const { width: w, height: h, data } = source;
  const step = Math.max(2, Math.floor(Math.min(w, h) / 110));
  const bins = new Float32Array(37); // -18..+18 deg
  for (let y = step; y < h - step; y += step) {
    for (let x = step; x < w - step; x += step) {
      const l = (xx: number, yy: number) => {
        const i = (yy * w + xx) * 4;
        return 0.2126 * data[i] + 0.7152 * data[i + 1] + 0.0722 * data[i + 2];
      };
      const gx = l(x + step, y) - l(x - step, y);
      const gy = l(x, y + step) - l(x, y - step);
      const mag = Math.hypot(gx, gy);
      if (mag < 26) continue;
      // Garis horizontal punya gradien mendekati vertikal (gx kecil, gy besar)
      const angle = (Math.atan2(gx, gy) * 180) / Math.PI;
      const wrapped = ((angle + 180) % 180) - 90;
      if (Math.abs(wrapped) <= 18) {
        const bIdx = Math.round(wrapped) + 18;
        if (bIdx >= 0 && bIdx < 37) bins[bIdx] += mag;
      }
    }
  }
  let bestIdx = 18;
  let bestScore = -1;
  for (let i = 0; i < 37; i++) {
    if (bins[i] > bestScore) {
      bestScore = bins[i];
      bestIdx = i;
    }
  }
  const detected = bestIdx - 18;
  return Math.abs(detected) <= 1 ? 0 : Math.max(-15, Math.min(15, -detected * 0.65));
}

/**
 * Render mini DataURL thumbnail live untuk kartu Preset (ukuran kecil agar super cepat & enteng).
 */
export function renderPresetThumbnail(
  source: ImageData,
  presetState: EditState,
  targetW = 112
): string {
  const aspect = source.height / Math.max(1, source.width);
  const w = targetW;
  const h = Math.max(48, Math.round(targetW * aspect));
  const srcCanvas = document.createElement('canvas');
  srcCanvas.width = source.width;
  srcCanvas.height = source.height;
  srcCanvas.getContext('2d')!.putImageData(source, 0, 0);

  const mini = document.createElement('canvas');
  mini.width = w;
  mini.height = h;
  const mCtx = mini.getContext('2d')!;
  mCtx.drawImage(srcCanvas, 0, 0, w, h);
  const miniData = mCtx.getImageData(0, 0, w, h);
  const { imageData } = processImageData(miniData, presetState, false, false, false);
  mCtx.putImageData(imageData, 0, 0);
  return mini.toDataURL('image/jpeg', 0.72);
}

/**
 * Render lapisan teks bebas langsung di atas foto (terpisah dari watermark Ekspor).
 */
export function drawTextLayers(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  layers?: TextLayer[]
) {
  if (!layers || layers.length === 0) return;
  const minSide = Math.min(w, h);
  for (const layer of layers) {
    if (!layer.text.trim()) continue;
    const pxSize = Math.max(12, (layer.fontSize / 720) * minSide);
    const fam =
      layer.fontFamily === 'serif'
        ? 'Georgia, serif'
        : layer.fontFamily === 'mono'
          ? '"JetBrains Mono", monospace'
          : '"Plus Jakarta Sans", sans-serif';
    ctx.save();
    ctx.translate(layer.x * w, layer.y * h);
    ctx.rotate(((layer.rotationDeg || 0) * Math.PI) / 180);
    ctx.globalAlpha = Math.max(0.1, Math.min(1, layer.opacity / 100));
    ctx.font = `${layer.bold ? 700 : 500} ${pxSize.toFixed(1)}px ${fam}`;
    ctx.textAlign = 'center';
    ctx.textBaseline = 'middle';
    if (layer.shadow) {
      ctx.shadowColor = 'rgba(0,0,0,0.72)';
      ctx.shadowBlur = pxSize * 0.25;
      ctx.shadowOffsetY = pxSize * 0.08;
    }
    ctx.fillStyle = layer.color || '#F4F4F5';
    ctx.fillText(layer.text, 0, 0);
    ctx.restore();
  }
}

/**
 * Clone Stamp Manual: salin tekstur dari titik sumber (srcX, srcY) ke titik sapuan (dstX, dstY)
 * dengan feather halus agar menyatu alami.
 */
export function applyCloneStampDab(
  imageData: ImageData,
  srcX: number,
  srcY: number,
  dstX: number,
  dstY: number,
  radius: number
): ImageData {
  const { width: w, height: h, data } = imageData;
  const out = new Uint8ClampedArray(data);
  const r = Math.max(4, Math.round(radius));
  const r2 = r * r;
  const softStart = r * 0.48;

  for (let dy = -r; dy <= r; dy++) {
    const py = Math.round(dstY + dy);
    const sy = Math.round(srcY + dy);
    if (py < 0 || py >= h || sy < 0 || sy >= h) continue;
    for (let dx = -r; dx <= r; dx++) {
      const dist2 = dx * dx + dy * dy;
      if (dist2 > r2) continue;
      const px = Math.round(dstX + dx);
      const sx = Math.round(srcX + dx);
      if (px < 0 || px >= w || sx < 0 || sx >= w) continue;
      const dist = Math.sqrt(dist2);
      const alpha = dist <= softStart ? 1 : Math.max(0, 1 - (dist - softStart) / (r - softStart));
      const dIdx = (py * w + px) * 4;
      const sIdx = (sy * w + sx) * 4;
      out[dIdx] = Math.round(data[dIdx] * (1 - alpha) + data[sIdx] * alpha);
      out[dIdx + 1] = Math.round(data[dIdx + 1] * (1 - alpha) + data[sIdx + 1] * alpha);
      out[dIdx + 2] = Math.round(data[dIdx + 2] * (1 - alpha) + data[sIdx + 2] * alpha);
      out[dIdx + 3] = 255;
    }
  }
  return new ImageData(out, w, h);
}

/**
 * Render transformasi perspektif 4 sudut opsional di tab Potong memakai mesh grid bilinear halus.
 */
export function drawQuadTransformedImage(
  ctx: CanvasRenderingContext2D,
  source: HTMLCanvasElement,
  dstW: number,
  dstH: number,
  quad: CornerQuad
) {
  const sw = source.width;
  const sh = source.height;
  const grid = 12;

  const bilinear = (u: number, v: number): [number, number] => {
    const x0 = quad.tlX + (quad.trX - quad.tlX) * u;
    const y0 = quad.tlY + (quad.trY - quad.tlY) * u;
    const x1 = quad.blX + (quad.brX - quad.blX) * u;
    const y1 = quad.blY + (quad.brY - quad.blY) * u;
    return [(x0 + (x1 - x0) * v) * dstW, (y0 + (y1 - y0) * v) * dstH];
  };

  ctx.save();
  for (let j = 0; j < grid; j++) {
    const v0 = j / grid;
    const v1 = (j + 1) / grid;
    for (let i = 0; i < grid; i++) {
      const u0 = i / grid;
      const u1 = (i + 1) / grid;
      const [x00, y00] = bilinear(u0, v0);
      const [x10, y10] = bilinear(u1, v0);
      const [x01, y01] = bilinear(u0, v1);

      const sx0 = u0 * sw;
      const sy0 = v0 * sh;
      const scw = (u1 - u0) * sw;
      const sch = (v1 - v0) * sh;

      // Affine triangle pair approximation per cell
      const a = (x10 - x00) / Math.max(1e-4, scw);
      const b = (y10 - y00) / Math.max(1e-4, scw);
      const c = (x01 - x00) / Math.max(1e-4, sch);
      const d = (y01 - y00) / Math.max(1e-4, sch);
      const e = x00 - a * sx0 - c * sy0;
      const f = y00 - b * sx0 - d * sy0;

      ctx.save();
      ctx.beginPath();
      ctx.moveTo(x00, y00);
      ctx.lineTo(x10, y10);
      const [x11, y11] = bilinear(u1, v1);
      ctx.lineTo(x11, y11);
      ctx.lineTo(x01, y01);
      ctx.closePath();
      ctx.clip();
      ctx.setTransform(a, b, c, d, e, f);
      ctx.drawImage(source, 0, 0);
      ctx.restore();
    }
  }
  ctx.restore();
}

/**
 * Hitung indeks kanal HSL (0..7) terdekat berdasarkan hue RGB untuk Targeted Color Picker.
 */
export function sampleTargetHslChannel(
  imageData: ImageData,
  normX: number,
  normY: number
): { channelIndex: number; label: string; hueDeg: number } {
  const { width, height, data } = imageData;
  const cx = Math.max(0, Math.min(width - 1, Math.round(normX * width)));
  const cy = Math.max(0, Math.min(height - 1, Math.round(normY * height)));
  let sr = 0, sg = 0, sb = 0, cnt = 0;
  for (let dy = -2; dy <= 2; dy++) {
    for (let dx = -2; dx <= 2; dx++) {
      const px = cx + dx;
      const py = cy + dy;
      if (px >= 0 && px < width && py >= 0 && py < height) {
        const i = (py * width + px) * 4;
        sr += data[i];
        sg += data[i + 1];
        sb += data[i + 2];
        cnt++;
      }
    }
  }
  const [h] = rgbToHsv(sr / cnt / 255, sg / cnt / 255, sb / cnt / 255);
  const hueDeg = h * 360;
  const labels = ['Merah', 'Jingga', 'Kuning', 'Hijau', 'Aqua', 'Biru', 'Ungu', 'Magenta'];
  let bestIdx = 0;
  let bestDist = 999;
  for (let i = 0; i < HSL_CENTERS.length; i++) {
    let dist = Math.abs(hueDeg - HSL_CENTERS[i]);
    dist = Math.min(dist, 360 - dist);
    if (dist < bestDist) {
      bestDist = dist;
      bestIdx = i;
    }
  }
  return { channelIndex: bestIdx, label: labels[bestIdx], hueDeg: Math.round(hueDeg) };
}

