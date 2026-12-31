import {
  ColorCalibrationState,
  CurvePoint,
  DEFAULT_CURVE,
  EditState,
  HslChannel,
  PresetItem,
} from '../types/editor';

const HSL_KEYS = ['Red', 'Orange', 'Yellow', 'Green', 'Aqua', 'Blue', 'Purple', 'Magenta'] as const;

function readAttr(xml: string, key: string): number | null {
  // Mendukung format atribut crs:Key="+0.50" atau tag <crs:Key>+0.50</crs:Key>
  const attrRe = new RegExp(`crs:${key}\\s*=\\s*"([^"]+)"`, 'i');
  const m1 = xml.match(attrRe);
  if (m1) {
    const n = parseFloat(m1[1]);
    return Number.isFinite(n) ? n : null;
  }
  const tagRe = new RegExp(`<crs:${key}>([^<]+)</crs:${key}>`, 'i');
  const m2 = xml.match(tagRe);
  if (m2) {
    const n = parseFloat(m2[1]);
    return Number.isFinite(n) ? n : null;
  }
  return null;
}

function readCurve(xml: string, tag: string): CurvePoint[] | null {
  const re = new RegExp(`<crs:${tag}>([\\s\\S]*?)</crs:${tag}>`, 'i');
  const match = xml.match(re);
  if (!match) return null;
  const pts: CurvePoint[] = [];
  const liRe = /<rdf:li>\s*([0-9.]+)\s*,\s*([0-9.]+)\s*<\/rdf:li>/gi;
  let m: RegExpExecArray | null;
  while ((m = liRe.exec(match[1])) !== null) {
    const x = parseFloat(m[1]) / 255;
    const y = parseFloat(m[2]) / 255;
    if (Number.isFinite(x) && Number.isFinite(y)) {
      pts.push({ x: Math.max(0, Math.min(1, x)), y: Math.max(0, Math.min(1, y)) });
    }
  }
  if (pts.length < 2) return null;
  pts.sort((a, b) => a.x - b.x);
  return pts.slice(0, 16);
}

function readPresetName(xml: string, fallback: string): string {
  const nameTag = xml.match(/<crs:Name>[\s\S]*?<rdf:li[^>]*>([^<]+)<\/rdf:li>/i);
  if (nameTag && nameTag[1].trim()) return nameTag[1].trim();
  const attr = xml.match(/crs:Name="([^"]+)"/i);
  if (attr && attr[1].trim()) return attr[1].trim();
  return fallback.replace(/\.xmp$/i, '').trim() || 'Preset XMP';
}

function clamp(v: number, lo: number, hi: number): number {
  return Math.max(lo, Math.min(hi, v));
}

/**
 * Parser 100% offline untuk preset Lightroom `.xmp` (XML/RDF Camera Raw Settings).
 * Memetakan parameter Cahaya, Warna, WB, HSL 8 kanal, Efek, Detail, Kurva Nada, dan Color Calibration.
 */
export function parseXmpPreset(xmlText: string, fileName = 'Preset.xmp'): PresetItem | null {
  if (!xmlText || !xmlText.includes('crs:')) return null;

  const state: Partial<EditState> = {};

  const exp = readAttr(xmlText, 'Exposure2012') ?? readAttr(xmlText, 'Exposure');
  if (exp !== null) state.exposure = clamp(exp, -5, 5);

  const contrast = readAttr(xmlText, 'Contrast2012') ?? readAttr(xmlText, 'Contrast');
  if (contrast !== null) state.contrast = clamp(contrast, -100, 100);

  const highlights = readAttr(xmlText, 'Highlights2012');
  if (highlights !== null) state.highlights = clamp(highlights, -100, 100);

  const shadows = readAttr(xmlText, 'Shadows2012');
  if (shadows !== null) state.shadows = clamp(shadows, -100, 100);

  const whites = readAttr(xmlText, 'Whites2012');
  if (whites !== null) state.whites = clamp(whites, -100, 100);

  const blacks = readAttr(xmlText, 'Blacks2012');
  if (blacks !== null) state.blacks = clamp(blacks, -100, 100);

  // Temperature: Lightroom bisa Kelvin (2000..50000) atau Incremental (-100..100)
  const incTemp = readAttr(xmlText, 'IncrementalTemperature');
  const rawTemp = readAttr(xmlText, 'Temperature');
  if (incTemp !== null) {
    state.temp = clamp(incTemp, -100, 100);
  } else if (rawTemp !== null) {
    state.temp = rawTemp > 1000 ? clamp(((rawTemp - 5500) / 4500) * 100, -100, 100) : clamp(rawTemp, -100, 100);
  }

  const incTint = readAttr(xmlText, 'IncrementalTint') ?? readAttr(xmlText, 'Tint');
  if (incTint !== null) state.tint = clamp(incTint, -100, 100);

  const vibrance = readAttr(xmlText, 'Vibrance');
  if (vibrance !== null) state.vibrance = clamp(vibrance, -100, 100);

  const saturation = readAttr(xmlText, 'Saturation');
  if (saturation !== null) state.saturation = clamp(saturation, -100, 100);

  const texture = readAttr(xmlText, 'Texture');
  if (texture !== null) state.texture = clamp(texture, -100, 100);

  const clarity = readAttr(xmlText, 'Clarity2012') ?? readAttr(xmlText, 'Clarity');
  if (clarity !== null) state.clarity = clamp(clarity, -100, 100);

  const dehaze = readAttr(xmlText, 'Dehaze');
  if (dehaze !== null) state.dehaze = clamp(dehaze, -100, 100);

  const grain = readAttr(xmlText, 'GrainAmount');
  if (grain !== null) state.grainAmount = clamp(grain, 0, 100);
  const grainSize = readAttr(xmlText, 'GrainSize');
  if (grainSize !== null) state.grainSize = clamp(grainSize, 0, 100);
  const grainRough = readAttr(xmlText, 'GrainFrequency');
  if (grainRough !== null) state.grainRoughness = clamp(grainRough, 0, 100);

  const vig = readAttr(xmlText, 'PostCropVignetteAmount');
  if (vig !== null) state.vignetteAmount = clamp(vig, -100, 100);
  const vigMid = readAttr(xmlText, 'PostCropVignetteMidpoint');
  if (vigMid !== null) state.vignetteMidpoint = clamp(vigMid, 0, 100);
  const vigFeather = readAttr(xmlText, 'PostCropVignetteFeather');
  if (vigFeather !== null) state.vignetteFeather = clamp(vigFeather, 0, 100);

  const sharpen = readAttr(xmlText, 'Sharpness');
  if (sharpen !== null) state.sharpenAmount = clamp(sharpen, 0, 150);
  const sharpenRad = readAttr(xmlText, 'SharpenRadius');
  if (sharpenRad !== null) state.sharpenRadius = clamp(sharpenRad, 0.5, 3);
  const sharpenDet = readAttr(xmlText, 'SharpenDetail');
  if (sharpenDet !== null) state.sharpenDetail = clamp(sharpenDet, 0, 100);
  const sharpenMask = readAttr(xmlText, 'SharpenEdgeMasking');
  if (sharpenMask !== null) state.sharpenMasking = clamp(sharpenMask, 0, 100);

  const nrLuma = readAttr(xmlText, 'LuminanceSmoothing');
  if (nrLuma !== null) state.noiseLuminance = clamp(nrLuma, 0, 100);
  const nrColor = readAttr(xmlText, 'ColorNoiseReduction');
  if (nrColor !== null) state.noiseColor = clamp(nrColor, 0, 100);

  // HSL Mixer 8 kanal
  const hsl: HslChannel[] = HSL_KEYS.map((key) => ({
    hue: clamp(readAttr(xmlText, `HueAdjustment${key}`) ?? 0, -100, 100),
    saturation: clamp(readAttr(xmlText, `SaturationAdjustment${key}`) ?? 0, -100, 100),
    luminance: clamp(readAttr(xmlText, `LuminanceAdjustment${key}`) ?? 0, -100, 100),
  }));
  if (hsl.some((c) => c.hue !== 0 || c.saturation !== 0 || c.luminance !== 0)) {
    state.colorMixer = hsl;
  }

  // Color Calibration (RGB Primaries + Shadow Tint)
  const cal: ColorCalibrationState = {
    shadowTint: clamp(readAttr(xmlText, 'ShadowTint') ?? 0, -100, 100),
    redHue: clamp(readAttr(xmlText, 'RedHue') ?? 0, -100, 100),
    redSat: clamp(readAttr(xmlText, 'RedSaturation') ?? 0, -100, 100),
    greenHue: clamp(readAttr(xmlText, 'GreenHue') ?? 0, -100, 100),
    greenSat: clamp(readAttr(xmlText, 'GreenSaturation') ?? 0, -100, 100),
    blueHue: clamp(readAttr(xmlText, 'BlueHue') ?? 0, -100, 100),
    blueSat: clamp(readAttr(xmlText, 'BlueSaturation') ?? 0, -100, 100),
  };
  if (Object.values(cal).some((v) => v !== 0)) {
    state.colorCalibration = cal;
  }

  // Tone Curve (Point & Parametric)
  const master = readCurve(xmlText, 'ToneCurvePV2012') ?? readCurve(xmlText, 'ToneCurve');
  const red = readCurve(xmlText, 'ToneCurvePV2012Red');
  const green = readCurve(xmlText, 'ToneCurvePV2012Green');
  const blue = readCurve(xmlText, 'ToneCurvePV2012Blue');
  const pHi = readAttr(xmlText, 'ParametricHighlights') ?? 0;
  const pLi = readAttr(xmlText, 'ParametricLights') ?? 0;
  const pDa = readAttr(xmlText, 'ParametricDarks') ?? 0;
  const pSh = readAttr(xmlText, 'ParametricShadows') ?? 0;
  const hasParam = pHi !== 0 || pLi !== 0 || pDa !== 0 || pSh !== 0;

  if (master || red || green || blue || hasParam) {
    state.toneCurve = {
      mode: master || red || green || blue ? 'point' : 'parametric',
      master: master ?? DEFAULT_CURVE(),
      red: red ?? DEFAULT_CURVE(),
      green: green ?? DEFAULT_CURVE(),
      blue: blue ?? DEFAULT_CURVE(),
      parametric: {
        highlights: clamp(pHi, -100, 100),
        lights: clamp(pLi, -100, 100),
        darks: clamp(pDa, -100, 100),
        shadows: clamp(pSh, -100, 100),
      },
    };
  }

  return {
    id: `xmp_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
    name: readPresetName(xmlText, fileName),
    category: 'XMP Impor',
    state,
    isBuiltIn: false,
  };
}
