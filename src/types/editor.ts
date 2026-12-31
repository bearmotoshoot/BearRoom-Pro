export interface CurvePoint {
  x: number;
  y: number;
}

export type CurveMode = 'point' | 'parametric';

export interface ParametricCurveState {
  highlights: number;
  lights: number;
  darks: number;
  shadows: number;
}

export interface ToneCurveState {
  mode: CurveMode;
  master: CurvePoint[];
  red: CurvePoint[];
  green: CurvePoint[];
  blue: CurvePoint[];
  parametric: ParametricCurveState;
}

export interface HslChannel {
  hue: number;
  saturation: number;
  luminance: number;
}

export interface ColorWheel {
  hue: number;
  saturation: number;
  luminance: number;
}

export type MaskType = 'radial' | 'linear' | 'brush' | 'object' | 'luma_range' | 'color_range';
export type MaskOperation = 'add' | 'subtract';
export type DetectedObjectType =
  | 'full_subject'
  | 'motorcycle'
  | 'person'
  | 'background'
  | 'sky'
  | 'tap_select';

export const DETECTED_OBJECT_OPTIONS: Array<{ id: DetectedObjectType; label: string }> = [
  { id: 'full_subject', label: 'Subjek Utuh' },
  { id: 'motorcycle', label: 'Sepeda Motor Saja' },
  { id: 'person', label: 'Pengendara / Orang' },
  { id: 'background', label: 'Latar Belakang' },
  { id: 'sky', label: 'Langit' },
  { id: 'tap_select', label: 'Pilih via Sentuhan' },
];

export interface MaskAdjustments {
  exposure: number;
  contrast: number;
  highlights: number;
  shadows: number;
  temp: number;
  tint: number;
  saturation: number;
  clarity: number;
  sharpness?: number;
}

export interface MaskLayer {
  id: string;
  name: string;
  type: MaskType;
  operation: MaskOperation;
  objectType?: DetectedObjectType;
  inverted: boolean;
  visible: boolean;
  centerX: number;
  centerY: number;
  radiusX: number;
  radiusY: number;
  feather: number;
  startX: number;
  startY: number;
  endX: number;
  endY: number;
  lumaMin?: number;    // 0..100 (untuk Luma Range)
  lumaMax?: number;    // 0..100
  colorHue?: number;   // 0..360 (untuk Color Range)
  colorRange?: number; // 5..90
  adjustments: MaskAdjustments;
}

export type LensBlurMode = 'off' | 'radial' | 'tilt_shift' | 'auto_subject';

export interface LensBlurState {
  mode: LensBlurMode;
  amount: number;
  bokehBoost: number;
  feather: number;
  focusX: number;
  focusY: number;
  focusRadiusX: number;
  focusRadiusY: number;
  subjectType?: DetectedObjectType;
}

export type AspectRatioOption = 'Asli' | 'Bebas' | '1:1' | '4:5' | '3:2' | '16:9' | '9:16';

export interface CornerQuad {
  tlX: number;
  tlY: number;
  trX: number;
  trY: number;
  brX: number;
  brY: number;
  blX: number;
  blY: number;
}

export interface CropState {
  rotationDeg: number;
  flipHorizontal: boolean;
  flipVertical: boolean;
  aspectRatio: AspectRatioOption;
  perspectiveVertical: number;
  perspectiveHorizontal: number;
  useQuadTransform?: boolean;
  quad?: CornerQuad;
  left: number;
  top: number;
  right: number;
  bottom: number;
  zoom: number;
  panX: number;
  panY: number;
}

export interface ColorCalibrationState {
  shadowTint: number; // -100..100 (hijau <-> magenta)
  redHue: number;     // -100..100
  redSat: number;     // -100..100
  greenHue: number;   // -100..100
  greenSat: number;   // -100..100
  blueHue: number;    // -100..100
  blueSat: number;    // -100..100
}

export interface TextLayer {
  id: string;
  text: string;
  x: number;          // 0..1 normalized
  y: number;          // 0..1 normalized
  fontSize: number;   // 14..120
  color: string;
  fontFamily: 'sans' | 'serif' | 'mono';
  bold: boolean;
  opacity: number;    // 10..100
  rotationDeg: number;
  shadow: boolean;
}

export interface EditState {
  exposure: number;
  contrast: number;
  highlights: number;
  shadows: number;
  whites: number;
  blacks: number;
  toneCurve: ToneCurveState;

  temp: number;
  tint: number;
  vibrance: number;
  saturation: number;
  colorMixer: HslChannel[];
  colorGrading: {
    shadows: ColorWheel;
    midtones: ColorWheel;
    highlights: ColorWheel;
    blending: number;
    balance: number;
  };
  colorCalibration?: ColorCalibrationState;

  texture: number;
  clarity: number;
  dehaze: number;
  vignetteAmount: number;
  vignetteMidpoint: number;
  vignetteRoundness: number;
  vignetteFeather: number;
  vignetteHighlights: number;
  grainAmount: number;
  grainSize: number;
  grainRoughness: number;

  lensDistortion: number;
  lensVignette: number;
  chromaticAberration: boolean;

  sharpenAmount: number;
  sharpenRadius: number;
  sharpenDetail: number;
  sharpenMasking: number;
  noiseLuminance: number;
  noiseColor: number;

  masks: MaskLayer[];
  lensBlur: LensBlurState;
  crop: CropState;
  textLayers?: TextLayer[];
}

export interface SyncSelection {
  light: boolean;
  toneCurve: boolean;
  color: boolean;
  colorMixerAndGrading: boolean;
  effects: boolean;
  detail: boolean;
  masking: boolean;
  lensBlur: boolean;
  opticsAndCrop: boolean;
}

export type ExportFormat = 'image/jpeg' | 'image/webp' | 'image/png';
export type ColorSpaceOption = 'sRGB' | 'Display P3';
export type WatermarkMode = 'none' | 'text' | 'logo' | 'text_logo';
export type WatermarkPosition =
  | 'top-left'
  | 'top-center'
  | 'top-right'
  | 'center-left'
  | 'center'
  | 'center-right'
  | 'bottom-left'
  | 'bottom-center'
  | 'bottom-right'
  | 'tile-diagonal';

export interface WatermarkConfig {
  mode: WatermarkMode;
  text: string;
  fontFamily: 'sans' | 'serif' | 'mono';
  textColor: string;
  dropShadow: boolean;
  logoDataUrl: string | null;
  position: WatermarkPosition;
  sizePercent: number;
  marginPercent: number;
  opacityPercent: number;
}

export type ExportSizePreset = 'master' | 'ig_4_5' | 'story_9_16' | 'wa_light' | 'custom';
export type ExportTargetMode = 'selected' | 'picked';
export type GridFitMode = 'crop' | 'fit';

export interface ExportSettings {
  originalResolution: boolean;
  customLongEdgePx: number;
  sizePreset?: ExportSizePreset;
  format: ExportFormat;
  quality: number;
  preserveExif: boolean;
  colorSpace: ColorSpaceOption;
  filenameTemplate: string;
  useAutoRename?: boolean;
  autoRenamePrefix?: string;
  autoRenameStart?: number;
  autoRenamePadding?: number;
  outputSubfolder?: string;
  thermalCooldownEnabled?: boolean;
  thermalCooldownEvery?: number;
  thermalCooldownMs?: number;
  watermark: WatermarkConfig;
}

export type PhotoFlag = 'none' | 'pick' | 'reject';
export type WorkspaceSortBy = 'import_desc' | 'import_asc' | 'name_asc' | 'name_desc' | 'rating_desc' | 'edited_first';
export type WorkspaceFilter =
  | 'all'
  | 'edited'
  | 'unedited'
  | 'picked'
  | 'rejected'
  | 'rated'
  | 'blurry'
  | 'cropped';

export interface HistoryEntry {
  label: string;
  state: EditState;
  timestamp: number;
}

export interface PhotoItem {
  id: string;
  name: string;
  src: string;
  exif: string;
  dimensions: string;
  editState: EditState;
  undoStack: EditState[];
  redoStack: EditState[];
  historyEntries?: HistoryEntry[];
  selectedInWorkspace: boolean;
  rating?: number; // 0..5
  flag?: PhotoFlag;
  importedAt?: number;
  capturedDate?: string; // YYYY-MM-DD
  fileSizeBytes?: number;
  isBlurry?: boolean;
  sharpnessScore?: number;
  isSubjectCropped?: boolean;
  croppedEdges?: string[];
  focusZoneLabel?: string;
}

export interface PresetItem {
  id: string;
  name: string;
  category: string;
  state: Partial<EditState>;
  isBuiltIn?: boolean;
}

export const HSL_CHANNELS = [
  { label: 'Merah', color: '#EF4444' },
  { label: 'Jingga', color: '#F97316' },
  { label: 'Kuning', color: '#EAB308' },
  { label: 'Hijau', color: '#22C55E' },
  { label: 'Aqua', color: '#06B6D4' },
  { label: 'Biru', color: '#3B82F6' },
  { label: 'Ungu', color: '#A855F7' },
  { label: 'Magenta', color: '#EC4899' },
] as const;

export const DEFAULT_CURVE = (): CurvePoint[] => [
  { x: 0, y: 0 },
  { x: 1, y: 1 },
];

export function createDefaultEditState(): EditState {
  return {
    exposure: 0,
    contrast: 0,
    highlights: 0,
    shadows: 0,
    whites: 0,
    blacks: 0,
    toneCurve: {
      mode: 'point',
      master: DEFAULT_CURVE(),
      red: DEFAULT_CURVE(),
      green: DEFAULT_CURVE(),
      blue: DEFAULT_CURVE(),
      parametric: { highlights: 0, lights: 0, darks: 0, shadows: 0 },
    },
    temp: 0,
    tint: 0,
    vibrance: 0,
    saturation: 0,
    colorMixer: Array.from({ length: 8 }, () => ({ hue: 0, saturation: 0, luminance: 0 })),
    colorGrading: {
      shadows: { hue: 0, saturation: 0, luminance: 0 },
      midtones: { hue: 0, saturation: 0, luminance: 0 },
      highlights: { hue: 0, saturation: 0, luminance: 0 },
      blending: 50,
      balance: 0,
    },
    colorCalibration: {
      shadowTint: 0,
      redHue: 0,
      redSat: 0,
      greenHue: 0,
      greenSat: 0,
      blueHue: 0,
      blueSat: 0,
    },
    texture: 0,
    clarity: 0,
    dehaze: 0,
    vignetteAmount: 0,
    vignetteMidpoint: 50,
    vignetteRoundness: 0,
    vignetteFeather: 55,
    vignetteHighlights: 0,
    grainAmount: 0,
    grainSize: 25,
    grainRoughness: 50,
    lensDistortion: 0,
    lensVignette: 0,
    chromaticAberration: false,
    sharpenAmount: 0,
    sharpenRadius: 1.0,
    sharpenDetail: 25,
    sharpenMasking: 0,
    noiseLuminance: 0,
    noiseColor: 0,
    masks: [],
    lensBlur: {
      mode: 'off',
      amount: 0,
      bokehBoost: 35,
      feather: 45,
      focusX: 0.5,
      focusY: 0.5,
      focusRadiusX: 0.28,
      focusRadiusY: 0.28,
      subjectType: 'full_subject',
    },
    crop: {
      rotationDeg: 0,
      flipHorizontal: false,
      flipVertical: false,
      aspectRatio: 'Asli',
      perspectiveVertical: 0,
      perspectiveHorizontal: 0,
      useQuadTransform: false,
      quad: { tlX: 0, tlY: 0, trX: 1, trY: 0, brX: 1, brY: 1, blX: 0, blY: 1 },
      left: 0,
      top: 0,
      right: 1,
      bottom: 1,
      zoom: 1,
      panX: 0,
      panY: 0,
    },
    textLayers: [],
  };
}

export function cloneEditState(state: EditState): EditState {
  return JSON.parse(JSON.stringify(state)) as EditState;
}

export function hasEditChanges(state: EditState): boolean {
  return JSON.stringify(state) !== JSON.stringify(createDefaultEditState());
}

/** Mengecek apakah tab editor tertentu memiliki perubahan aktif untuk titik indikator cyan. */
export function isTabModified(state: EditState, tabId: string): boolean {
  const def = createDefaultEditState();
  switch (tabId) {
    case 'crop':
      return JSON.stringify(state.crop) !== JSON.stringify(def.crop);
    case 'light':
      return (
        state.exposure !== 0 ||
        state.contrast !== 0 ||
        state.highlights !== 0 ||
        state.shadows !== 0 ||
        state.whites !== 0 ||
        state.blacks !== 0 ||
        JSON.stringify(state.toneCurve) !== JSON.stringify(def.toneCurve)
      );
    case 'color':
      return (
        state.temp !== 0 ||
        state.tint !== 0 ||
        state.vibrance !== 0 ||
        state.saturation !== 0 ||
        JSON.stringify(state.colorMixer) !== JSON.stringify(def.colorMixer) ||
        JSON.stringify(state.colorGrading) !== JSON.stringify(def.colorGrading) ||
        JSON.stringify(state.colorCalibration ?? def.colorCalibration) !== JSON.stringify(def.colorCalibration)
      );
    case 'effects':
      return (
        state.texture !== 0 ||
        state.clarity !== 0 ||
        state.dehaze !== 0 ||
        state.vignetteAmount !== 0 ||
        state.grainAmount !== 0 ||
        state.lensDistortion !== 0
      );
    case 'detail':
      return (
        state.sharpenAmount !== 0 ||
        state.noiseLuminance !== 0 ||
        state.noiseColor !== 0
      );
    case 'masking':
      return state.masks.length > 0;
    case 'blur':
      return state.lensBlur.mode !== 'off' && state.lensBlur.amount > 0;
    case 'text':
      return (state.textLayers?.length ?? 0) > 0;
    default:
      return false;
  }
}

/** Reset nilai hanya pada 1 tab tertentu tanpa menghapus edit tab lainnya. */
export function resetTabEditState(state: EditState, tabId: string): EditState {
  const def = createDefaultEditState();
  const next = cloneEditState(state);
  switch (tabId) {
    case 'crop':
      next.crop = def.crop;
      break;
    case 'light':
      next.exposure = 0;
      next.contrast = 0;
      next.highlights = 0;
      next.shadows = 0;
      next.whites = 0;
      next.blacks = 0;
      next.toneCurve = def.toneCurve;
      break;
    case 'color':
      next.temp = 0;
      next.tint = 0;
      next.vibrance = 0;
      next.saturation = 0;
      next.colorMixer = def.colorMixer;
      next.colorGrading = def.colorGrading;
      next.colorCalibration = def.colorCalibration;
      break;
    case 'effects':
      next.texture = 0;
      next.clarity = 0;
      next.dehaze = 0;
      next.vignetteAmount = 0;
      next.vignetteMidpoint = def.vignetteMidpoint;
      next.vignetteRoundness = 0;
      next.vignetteFeather = def.vignetteFeather;
      next.vignetteHighlights = 0;
      next.grainAmount = 0;
      next.grainSize = def.grainSize;
      next.grainRoughness = def.grainRoughness;
      next.lensDistortion = 0;
      break;
    case 'detail':
      next.sharpenAmount = 0;
      next.sharpenRadius = def.sharpenRadius;
      next.sharpenDetail = def.sharpenDetail;
      next.sharpenMasking = 0;
      next.noiseLuminance = 0;
      next.noiseColor = 0;
      break;
    case 'masking':
      next.masks = [];
      break;
    case 'blur':
      next.lensBlur = def.lensBlur;
      break;
    case 'text':
      next.textLayers = [];
      break;
  }
  return next;
}

/** Interpolasi kekuatan preset (0..100%) terhadap state netral sambil menjaga crop foto aktif. */
export function blendPresetWithState(
  current: EditState,
  presetState: Partial<EditState>,
  intensityPercent: number
): EditState {
  const t = Math.max(0, Math.min(1, intensityPercent / 100));
  const def = createDefaultEditState();
  const fullPreset: EditState = {
    ...def,
    ...JSON.parse(JSON.stringify(presetState)),
  };
  const lerp = (a: number, b: number) => a + (b - a) * t;
  const out = cloneEditState(def);
  out.crop = JSON.parse(JSON.stringify(current.crop)) as EditState['crop'];
  out.masks = JSON.parse(JSON.stringify(current.masks)) as EditState['masks'];
  out.lensBlur = JSON.parse(JSON.stringify(current.lensBlur)) as EditState['lensBlur'];

  out.exposure = lerp(0, fullPreset.exposure);
  out.contrast = lerp(0, fullPreset.contrast);
  out.highlights = lerp(0, fullPreset.highlights);
  out.shadows = lerp(0, fullPreset.shadows);
  out.whites = lerp(0, fullPreset.whites);
  out.blacks = lerp(0, fullPreset.blacks);
  out.temp = lerp(0, fullPreset.temp);
  out.tint = lerp(0, fullPreset.tint);
  out.vibrance = lerp(0, fullPreset.vibrance);
  out.saturation = lerp(0, fullPreset.saturation);
  out.texture = lerp(0, fullPreset.texture);
  out.clarity = lerp(0, fullPreset.clarity);
  out.dehaze = lerp(0, fullPreset.dehaze);
  out.vignetteAmount = lerp(0, fullPreset.vignetteAmount);
  out.grainAmount = lerp(0, fullPreset.grainAmount);
  out.grainSize = lerp(def.grainSize, fullPreset.grainSize);
  out.grainRoughness = lerp(def.grainRoughness, fullPreset.grainRoughness);
  out.sharpenAmount = lerp(0, fullPreset.sharpenAmount);
  out.noiseLuminance = lerp(0, fullPreset.noiseLuminance);
  out.noiseColor = lerp(0, fullPreset.noiseColor);

  out.colorMixer = fullPreset.colorMixer.map((ch) => ({
    hue: lerp(0, ch.hue),
    saturation: lerp(0, ch.saturation),
    luminance: lerp(0, ch.luminance),
  }));
  out.colorGrading = {
    shadows: {
      hue: fullPreset.colorGrading.shadows.hue,
      saturation: lerp(0, fullPreset.colorGrading.shadows.saturation),
      luminance: lerp(0, fullPreset.colorGrading.shadows.luminance),
    },
    midtones: {
      hue: fullPreset.colorGrading.midtones.hue,
      saturation: lerp(0, fullPreset.colorGrading.midtones.saturation),
      luminance: lerp(0, fullPreset.colorGrading.midtones.luminance),
    },
    highlights: {
      hue: fullPreset.colorGrading.highlights.hue,
      saturation: lerp(0, fullPreset.colorGrading.highlights.saturation),
      luminance: lerp(0, fullPreset.colorGrading.highlights.luminance),
    },
    blending: fullPreset.colorGrading.blending,
    balance: fullPreset.colorGrading.balance,
  };
  const cal = fullPreset.colorCalibration ?? def.colorCalibration!;
  out.colorCalibration = {
    shadowTint: lerp(0, cal.shadowTint),
    redHue: lerp(0, cal.redHue),
    redSat: lerp(0, cal.redSat),
    greenHue: lerp(0, cal.greenHue),
    greenSat: lerp(0, cal.greenSat),
    blueHue: lerp(0, cal.blueHue),
    blueSat: lerp(0, cal.blueSat),
  };
  out.textLayers = JSON.parse(JSON.stringify(current.textLayers ?? [])) as TextLayer[];
  if (t > 0.05) {
    out.toneCurve = {
      ...fullPreset.toneCurve,
      parametric: {
        highlights: lerp(0, fullPreset.toneCurve.parametric.highlights),
        lights: lerp(0, fullPreset.toneCurve.parametric.lights),
        darks: lerp(0, fullPreset.toneCurve.parametric.darks),
        shadows: lerp(0, fullPreset.toneCurve.parametric.shadows),
      },
      master: fullPreset.toneCurve.master.map((pt) => ({ x: pt.x, y: lerp(pt.x, pt.y) })),
      red: fullPreset.toneCurve.red.map((pt) => ({ x: pt.x, y: lerp(pt.x, pt.y) })),
      green: fullPreset.toneCurve.green.map((pt) => ({ x: pt.x, y: lerp(pt.x, pt.y) })),
      blue: fullPreset.toneCurve.blue.map((pt) => ({ x: pt.x, y: lerp(pt.x, pt.y) })),
    };
  }
  return out;
}

export function applySyncSelection(
  source: EditState,
  target: EditState,
  sel: SyncSelection
): EditState {
  const next = cloneEditState(target);
  if (sel.light) {
    next.exposure = source.exposure;
    next.contrast = source.contrast;
    next.highlights = source.highlights;
    next.shadows = source.shadows;
    next.whites = source.whites;
    next.blacks = source.blacks;
  }
  if (sel.toneCurve) {
    next.toneCurve = JSON.parse(JSON.stringify(source.toneCurve));
  }
  if (sel.color) {
    next.temp = source.temp;
    next.tint = source.tint;
    next.vibrance = source.vibrance;
    next.saturation = source.saturation;
  }
  if (sel.colorMixerAndGrading) {
    next.colorMixer = JSON.parse(JSON.stringify(source.colorMixer));
    next.colorGrading = JSON.parse(JSON.stringify(source.colorGrading));
    if (source.colorCalibration) {
      next.colorCalibration = JSON.parse(JSON.stringify(source.colorCalibration));
    }
  }
  if (sel.effects) {
    next.texture = source.texture;
    next.clarity = source.clarity;
    next.dehaze = source.dehaze;
    next.vignetteAmount = source.vignetteAmount;
    next.vignetteMidpoint = source.vignetteMidpoint;
    next.vignetteRoundness = source.vignetteRoundness;
    next.vignetteFeather = source.vignetteFeather;
    next.vignetteHighlights = source.vignetteHighlights;
    next.grainAmount = source.grainAmount;
    next.grainSize = source.grainSize;
    next.grainRoughness = source.grainRoughness;
  }
  if (sel.detail) {
    next.sharpenAmount = source.sharpenAmount;
    next.sharpenRadius = source.sharpenRadius;
    next.sharpenDetail = source.sharpenDetail;
    next.sharpenMasking = source.sharpenMasking;
    next.noiseLuminance = source.noiseLuminance;
    next.noiseColor = source.noiseColor;
  }
  if (sel.masking) {
    next.masks = JSON.parse(JSON.stringify(source.masks));
  }
  if (sel.lensBlur) {
    next.lensBlur = JSON.parse(JSON.stringify(source.lensBlur));
  }
  if (sel.opticsAndCrop) {
    next.lensDistortion = source.lensDistortion;
    next.lensVignette = source.lensVignette;
    next.chromaticAberration = source.chromaticAberration;
    next.crop = JSON.parse(JSON.stringify(source.crop));
  }
  return next;
}

export const BUILT_IN_PRESETS: PresetItem[] = [
  {
    id: 'cine_teal',
    name: 'Sinema Teal & Amber',
    category: 'Sinema',
    isBuiltIn: true,
    state: {
      exposure: 0.1,
      contrast: 18,
      highlights: -28,
      shadows: 24,
      blacks: -12,
      temp: -6,
      vibrance: 14,
      clarity: 16,
      dehaze: 12,
      vignetteAmount: -18,
      colorGrading: {
        shadows: { hue: 192, saturation: 28, luminance: -6 },
        midtones: { hue: 0, saturation: 0, luminance: 0 },
        highlights: { hue: 38, saturation: 22, luminance: 4 },
        blending: 55,
        balance: -8,
      },
    },
  },
  {
    id: 'nordic_matte',
    name: 'Nordik Matte',
    category: 'Editorial',
    isBuiltIn: true,
    state: {
      exposure: 0.15,
      contrast: -12,
      highlights: -34,
      shadows: 32,
      whites: -10,
      blacks: 24,
      temp: -10,
      saturation: -18,
      vibrance: 8,
      grainAmount: 14,
      toneCurve: {
        mode: 'point',
        master: [
          { x: 0, y: 0.08 },
          { x: 0.25, y: 0.24 },
          { x: 0.75, y: 0.78 },
          { x: 1, y: 0.94 },
        ],
        red: DEFAULT_CURVE(),
        green: DEFAULT_CURVE(),
        blue: DEFAULT_CURVE(),
        parametric: { highlights: 0, lights: 0, darks: 0, shadows: 0 },
      },
    },
  },
  {
    id: 'golden_editorial',
    name: 'Senja Emas',
    category: 'Potret',
    isBuiltIn: true,
    state: {
      exposure: 0.2,
      contrast: 8,
      highlights: -22,
      shadows: 18,
      temp: 16,
      tint: 4,
      vibrance: 16,
      texture: -8,
      clarity: -6,
    },
  },
  {
    id: 'leica_mono',
    name: 'Monokrom Klasik',
    category: 'Hitam Putih',
    isBuiltIn: true,
    state: {
      contrast: 34,
      highlights: -24,
      shadows: 16,
      whites: 18,
      blacks: -20,
      saturation: -100,
      clarity: 28,
      grainAmount: 22,
      grainSize: 32,
      vignetteAmount: -22,
    },
  },
  {
    id: 'tropical_crisp',
    name: 'Tropis Tajam',
    category: 'Lanskap',
    isBuiltIn: true,
    state: {
      exposure: 0.05,
      contrast: 14,
      highlights: -30,
      shadows: 28,
      temp: 6,
      vibrance: 26,
      dehaze: 22,
      clarity: 18,
      sharpenAmount: 32,
    },
  },
  {
    id: 'midnight_street',
    name: 'Malam Karbon',
    category: 'Jalanan',
    isBuiltIn: true,
    state: {
      exposure: -0.25,
      contrast: 28,
      highlights: -40,
      shadows: 30,
      blacks: -18,
      temp: -14,
      vibrance: 18,
      clarity: 24,
      dehaze: 18,
      vignetteAmount: -28,
      colorGrading: {
        shadows: { hue: 205, saturation: 24, luminance: -8 },
        midtones: { hue: 190, saturation: 8, luminance: 0 },
        highlights: { hue: 0, saturation: 0, luminance: 0 },
        blending: 50,
        balance: 0,
      },
    },
  },
  {
    id: 'kodak_warm',
    name: 'Film Hangat 400',
    category: 'Film',
    isBuiltIn: true,
    state: {
      exposure: 0.12,
      contrast: 10,
      highlights: -20,
      shadows: 22,
      blacks: 10,
      temp: 12,
      tint: 8,
      saturation: -8,
      vibrance: 18,
      grainAmount: 26,
      grainRoughness: 62,
    },
  },
  {
    id: 'alpine_hdr',
    name: 'Dinamika Pegunungan',
    category: 'Lanskap',
    isBuiltIn: true,
    state: {
      highlights: -48,
      shadows: 44,
      whites: 14,
      blacks: -14,
      clarity: 22,
      dehaze: 26,
      vibrance: 20,
      sharpenAmount: 38,
    },
  },
  {
    id: 'pastel_skin',
    name: 'Potret Lembut',
    category: 'Potret',
    isBuiltIn: true,
    state: {
      exposure: 0.25,
      contrast: -8,
      highlights: -18,
      shadows: 26,
      whites: 6,
      temp: 4,
      vibrance: 12,
      texture: -16,
      clarity: -10,
      vignetteAmount: 8,
    },
  },
  {
    id: 'clean_raw',
    name: 'Master Netral',
    category: 'Dasar',
    isBuiltIn: true,
    state: {
      highlights: -12,
      shadows: 12,
      sharpenAmount: 18,
      noiseColor: 15,
    },
  },
];
