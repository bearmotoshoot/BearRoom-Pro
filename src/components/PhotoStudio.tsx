import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertTriangle,
  Aperture,
  ArrowLeft,
  BarChart3,
  Calendar,
  Check,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  ChevronUp,
  ClipboardCopy,
  ClipboardPaste,
  Crop,
  Crosshair,
  Download,
  Eraser,
  Eye,
  Flag,
  FlipHorizontal2,
  FlipVertical2,
  FolderPlus,
  Grid3X3,
  Hand,
  History,
  Info,
  Layers,
  Maximize2,
  Minimize2,
  MinusCircle,
  MoreVertical,
  Move,
  Palette,
  Pipette,
  Play,
  PlusCircle,
  RefreshCw,
  RotateCcw,
  ScanSearch,
  Search,
  Settings,
  Share2,
  Sliders,
  Smartphone,
  Sparkles,
  SplitSquareHorizontal,
  Star,
  Sun,
  Trash2,
  Type,
  Undo2,
  Redo2,
  Upload,
  Wand2,
  X,
} from 'lucide-react';
import {
  AspectRatioOption,
  BUILT_IN_PRESETS,
  DETECTED_OBJECT_OPTIONS,
  DetectedObjectType,
  EditState,
  ExportSettings,
  ExportTargetMode,
  GridFitMode,
  HSL_CHANNELS,
  LensBlurMode,
  MaskLayer,
  MaskOperation,
  MaskType,
  PhotoFlag,
  PhotoItem,
  PresetItem,
  SyncSelection,
  WorkspaceFilter,
  WorkspaceSortBy,
  CornerQuad,
  TextLayer,
  applySyncSelection,
  blendPresetWithState,
  cloneEditState,
  createDefaultEditState,
  hasEditChanges,
  isTabModified,
  resetTabEditState,
} from '../types/editor';
import {
  HistogramData,
  MaskBoundsNorm,
  applyCloneStampDab,
  applyLensBlurComposite,
  computeAutoEnhance,
  computeMaskBoundsNorm,
  detectDistractionsMask,
  drawQuadTransformedImage,
  drawTextLayers,
  drawWatermark,
  estimateHorizonAngleDeg,
  processImageData,
  renderPresetThumbnail,
  runTeleaInpaint,
  sampleTargetHslChannel,
  selectObjectAtPointMask,
} from '../utils/imageEngine';
import { analyzeImageForCulling } from '../utils/cullingAnalyzer';
import { parseQuickExifInfo, readJpegExifQuick } from '../utils/exifReader';
import { CubeLut, parseCubeLut } from '../utils/lutParser';
import { parseXmpPreset } from '../utils/xmpParser';
import { triggerDownload } from '../utils/zipBuilder';
import { ColorWheelControl } from './ColorWheelControl';
import { ExportModal } from './ExportModal';
import { HistogramOverlay } from './HistogramOverlay';
import { PrecisionSlider } from './PrecisionSlider';
import { AppSettings, SettingsModal } from './SettingsModal';
import { SyncModal } from './SyncModal';
import { ToneCurveEditor } from './ToneCurveEditor';

type EditorTab =
  | 'light'
  | 'color'
  | 'effects'
  | 'detail'
  | 'masking'
  | 'blur'
  | 'heal'
  | 'text'
  | 'crop'
  | 'presets';

const INITIAL_PHOTOS: PhotoItem[] = [
  {
    id: 'alpine_01',
    name: 'DSC04812.JPG',
    src: '/src/assets/images/sample_alpine_sunrise_1798734057925.jpg',
    exif: 'Leica M11 · 35mm · f/5.6 · ISO 64',
    dimensions: '6000 × 4000 (24MP)',
    editState: createDefaultEditState(),
    undoStack: [],
    redoStack: [],
    selectedInWorkspace: false,
    capturedDate: '2026-12-31',
  },
  {
    id: 'street_02',
    name: 'DSC04839.JPG',
    src: '/src/assets/images/sample_street_twilight_1798734058456.jpg',
    exif: '50mm · f/1.8 · 1/60s · ISO 1250',
    dimensions: '6000 × 4000 (24MP)',
    editState: createDefaultEditState(),
    undoStack: [],
    redoStack: [],
    selectedInWorkspace: false,
    capturedDate: '2026-12-31',
  },
  {
    id: 'portrait_03',
    name: 'DSC04904.JPG',
    src: '/src/assets/images/sample_portrait_golden_1798734059065.jpg',
    exif: '85mm · f/1.4 · 1/1000s · ISO 100',
    dimensions: '4000 × 5333 (21MP)',
    editState: createDefaultEditState(),
    undoStack: [],
    redoStack: [],
    selectedInWorkspace: false,
    capturedDate: '2026-12-30',
  },
  {
    id: 'coastal_04',
    name: 'DSC04921.JPG',
    src: '/src/assets/images/sample_coastal_road_1798734058024.jpg',
    exif: '24mm · f/8.0 · 1/500s · ISO 100',
    dimensions: '6000 × 4000 (24MP)',
    editState: createDefaultEditState(),
    undoStack: [],
    redoStack: [],
    selectedInWorkspace: false,
    capturedDate: '2026-12-30',
  },
];

const CUSTOM_PRESETS_KEY = 'bearroom_custom_presets_v2';

const TABS: Array<{ id: EditorTab; label: string; icon: React.ComponentType<{ className?: string }> }> = [
  { id: 'crop', label: 'Potong', icon: Crop },
  { id: 'light', label: 'Cahaya', icon: Sun },
  { id: 'color', label: 'Warna', icon: Palette },
  { id: 'effects', label: 'Efek', icon: Sliders },
  { id: 'detail', label: 'Detail', icon: Sparkles },
  { id: 'masking', label: 'Masking', icon: Layers },
  { id: 'blur', label: 'Blur Lensa', icon: Aperture },
  { id: 'heal', label: 'Hapus AI', icon: Eraser },
  { id: 'text', label: 'Teks', icon: Type },
  { id: 'presets', label: 'Preset', icon: RefreshCw },
];

const ASPECT_RATIOS: AspectRatioOption[] = ['Asli', 'Bebas', '1:1', '4:5', '3:2', '16:9', '9:16'];

type CropHandle = 'nw' | 'ne' | 'sw' | 'se' | 'n' | 's' | 'w' | 'e' | 'move' | 'pan';

export const PhotoStudio: React.FC = () => {
  const [route, setRoute] = useState<'workspace' | 'editor'>('workspace');
  const [selectionMode, setSelectionMode] = useState(false);
  const [photos, setPhotos] = useState<PhotoItem[]>(INITIAL_PHOTOS);
  const [activeIndex, setActiveIndex] = useState(0);
  const [activeTab, setActiveTab] = useState<EditorTab>('light');
  const [lightSubTab, setLightSubTab] = useState<'dasar' | 'kurva'>('dasar');

  // Menu Ringkas •••, Konfirmasi Destruktif, & Organisasi 1.500+ foto
  const [editorMenuOpen, setEditorMenuOpen] = useState(false);
  const [workspaceMenuOpen, setWorkspaceMenuOpen] = useState(false);
  const [confirmClearWorkspace, setConfirmClearWorkspace] = useState(false);
  const [confirmPurgeRejected, setConfirmPurgeRejected] = useState(false);
  const [confirmResetAll, setConfirmResetAll] = useState(false);
  const [searchQuery, setSearchQuery] = useState('');
  const [sortBy, setSortBy] = useState<WorkspaceSortBy>('import_desc');
  const [workspaceFilter, setWorkspaceFilter] = useState<WorkspaceFilter>('all');
  const [dateFilter, setDateFilter] = useState<string>('');
  const [gridDensity, setGridDensity] = useState<3 | 4 | 6>(4);
  const [gridFitMode, setGridFitMode] = useState<GridFitMode>('crop');
  const [visibleLimit, setVisibleLimit] = useState(60);

  // Resume, Sortir Cepat (Culling), Deteksi Buram/Terpotong, Info EXIF & Riwayat Perubahan
  const LAST_PHOTO_KEY = 'bearroom_last_photo_v1';
  const [lastEditedPhotoId, setLastEditedPhotoId] = useState<string | null>(() => {
    try {
      return localStorage.getItem(LAST_PHOTO_KEY);
    } catch {
      return null;
    }
  });
  const [cullingOpen, setCullingOpen] = useState(false);
  const [cullingIndex, setCullingIndex] = useState(0);
  const [cullingSwipeDelta, setCullingSwipeDelta] = useState<{ x: number; y: number } | null>(null);
  const cullingSwipeStartRef = useRef<{ x: number; y: number } | null>(null);
  const [isAnalyzingCulling, setIsAnalyzingCulling] = useState(false);
  const [cullingProgressText, setCullingProgressText] = useState('');
  const [historyOpen, setHistoryOpen] = useState(false);
  const [infoOverlayOpen, setInfoOverlayOpen] = useState(false);
  const restoreInputRef = useRef<HTMLInputElement | null>(null);

  const [filmstripOpen, setFilmstripOpen] = useState(false); // Tersembunyi secara default agar kanvas lega
  const [showHistogram, setShowHistogram] = useState(true);
  const [showShadowClip, setShowShadowClip] = useState(false);
  const [showHighlightClip, setShowHighlightClip] = useState(false);
  const [phonePreview, setPhonePreview] = useState(false);
  const [showOriginal, setShowOriginal] = useState(false);
  const [hslIndex, setHslIndex] = useState(0);
  const [wbPickMode, setWbPickMode] = useState(false);
  const [targetColorPickMode, setTargetColorPickMode] = useState(false);
  const targetDragRef = useRef<{ channelIdx: number; startY: number; startSat: number; label: string } | null>(null);
  const cullingCancelRef = useRef(false);
  const [activeTextId, setActiveTextId] = useState<string | null>(null);
  const [quadCornerDrag, setQuadCornerDrag] = useState<'tl' | 'tr' | 'br' | 'bl' | null>(null);

  const [zoom, setZoom] = useState(1);
  const [pan, setPan] = useState({ x: 0, y: 0 });
  const [isPanning, setIsPanning] = useState(false);
  const panStartRef = useRef({ x: 0, y: 0, px: 0, py: 0 });

  // Masking & Object Detection state
  const [activeMaskIndex, setActiveMaskIndex] = useState(-1);
  const [showMaskOverlay, setShowMaskOverlay] = useState(true);
  const [objectPickerOp, setObjectPickerOp] = useState<MaskOperation | null>(null);
  const [tapSelectMode, setTapSelectMode] = useState<{ active: boolean; op: MaskOperation }>({
    active: false,
    op: 'add',
  });

  // Crop interaktif (Crop Geser + Zoom Geser)
  const [cropInteractMode, setCropInteractMode] = useState<'frame' | 'pan'>('frame');
  const cropDragRef = useRef<{
    handle: CropHandle;
    startX: number;
    startY: number;
    origLeft: number;
    origTop: number;
    origRight: number;
    origBottom: number;
    origPanX: number;
    origPanY: number;
    rectW: number;
    rectH: number;
  } | null>(null);

  // Auto-Generatif Hapus AI & Clone Stamp Manual state
  const [healMode, setHealMode] = useState<'brush' | 'tap_object' | 'clone_stamp'>('brush');
  const [cloneSourcePt, setCloneSourcePt] = useState<{ x: number; y: number } | null>(null);
  const [clonePickingSource, setClonePickingSource] = useState(true);
  const cloneOffsetRef = useRef<{ dx: number; dy: number } | null>(null);
  const [eraseBrushSize, setEraseBrushSize] = useState(28);
  const [isErasing, setIsErasing] = useState(false);
  const [isInpainting, setIsInpainting] = useState(false);
  const [activeEraseBounds, setActiveEraseBounds] = useState<MaskBoundsNorm | null>(null);
  const [canUndoErase, setCanUndoErase] = useState(false);
  const [canRegenerateErase, setCanRegenerateErase] = useState(false);
  const [eraseSeed, setEraseSeed] = useState(0);
  const lastBrushPtRef = useRef<{ x: number; y: number } | null>(null);
  const eraseUndoStackRef = useRef<ImageData[]>([]);
  const lastEraseActionRef = useRef<{ preImageData: ImageData; mask: Uint8Array } | null>(null);
  const eraseMaskCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const inpaintedSrcMapRef = useRef<Record<string, ImageData>>({});

  // Salin / Tempel / Sinkronkan
  const [clipboard, setClipboard] = useState<EditState | null>(null);
  const [syncSelection, setSyncSelection] = useState<SyncSelection>({
    light: true,
    toneCurve: true,
    color: true,
    colorMixerAndGrading: true,
    effects: true,
    detail: true,
    masking: false,
    lensBlur: false,
    opticsAndCrop: false,
  });
  const [syncModal, setSyncModal] = useState<'closed' | 'copy' | 'sync'>('closed');

  // Preset, Favorit, Intensitas, & LUT .cube
  const [customPresets, setCustomPresets] = useState<PresetItem[]>(() => {
    try {
      const raw = localStorage.getItem(CUSTOM_PRESETS_KEY);
      return raw ? (JSON.parse(raw) as PresetItem[]) : [];
    } catch {
      return [];
    }
  });
  const [favoritePresetIds, setFavoritePresetIds] = useState<string[]>(() => {
    try {
      const raw = localStorage.getItem('bearroom_fav_presets_v1');
      return raw ? (JSON.parse(raw) as string[]) : ['cine_teal', 'nordic_matte'];
    } catch {
      return [];
    }
  });
  const [presetCategory, setPresetCategory] = useState<string>('Semua');
  const [selectedPresetId, setSelectedPresetId] = useState<string | null>(null);
  const [presetIntensity, setPresetIntensity] = useState<number>(100);
  const [presetThumbs, setPresetThumbs] = useState<Record<string, string>>({});
  const [newPresetName, setNewPresetName] = useState('');
  const [activeLut, setActiveLut] = useState<CubeLut | null>(null);
  const [lutStrength, setLutStrength] = useState<number>(85);

  // Split Before/After, Crop Snapshot (Batal/Terapkan), Pengaturan
  const [splitCompare, setSplitCompare] = useState(false);
  const [splitPos, setSplitPos] = useState(50);
  const [isDraggingSplit, setIsDraggingSplit] = useState(false);
  const [cropBeforeSnapshot, setCropBeforeSnapshot] = useState<EditState['crop'] | null>(null);
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [appSettings, setAppSettings] = useState<AppSettings>({
    colorSpace: 'sRGB',
    hapticSnap: true,
    keepScreenOn: true,
  });

  // Ekspor Satuan (Editor) vs Ekspor Terpilih / Pick Batch (Ruang Kerja)
  const [exportOpen, setExportOpen] = useState(false);
  const [exportBatchMode, setExportBatchMode] = useState(false);
  const [exportTargetMode, setExportTargetMode] = useState<ExportTargetMode>('selected');
  const [isExporting, setIsExporting] = useState(false);
  const [isExportPaused, setIsExportPaused] = useState(false);
  const exportPausedRef = useRef(false);
  const exportCancelledRef = useRef(false);
  const [exportProgress, setExportProgress] = useState('');
  const [exportSettings, setExportSettings] = useState<ExportSettings>({
    originalResolution: true,
    customLongEdgePx: 2048,
    sizePreset: 'master',
    format: 'image/jpeg',
    quality: 100,
    preserveExif: true,
    colorSpace: 'sRGB',
    filenameTemplate: 'BearRoom_{NAMA}',
    useAutoRename: false,
    autoRenamePrefix: 'BearRoom',
    autoRenameStart: 1,
    autoRenamePadding: 3,
    outputSubfolder: 'BearRoomPro',
    thermalCooldownEnabled: false,
    thermalCooldownEvery: 25,
    thermalCooldownMs: 350,
    watermark: {
      mode: 'none',
      text: '© BearRoom Pro',
      fontFamily: 'sans',
      textColor: '#FFFFFF',
      dropShadow: true,
      logoDataUrl: null,
      position: 'bottom-right',
      sizePercent: 16,
      marginPercent: 4,
      opacityPercent: 82,
    },
  });

  const [toast, setToast] = useState<string | null>(null);
  const showToast = useCallback((msg: string) => {
    setToast(msg);
    setTimeout(() => setToast((prev) => (prev === msg ? null : prev)), 2800);
  }, []);

  const [histogram, setHistogram] = useState<HistogramData | null>(null);
  const sourceImageDataRef = useRef<ImageData | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const beforeCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const overlayCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const rafRef = useRef<number | null>(null);
  const dragSnapshotRef = useRef<EditState | null>(null);

  const activePhoto = photos[activeIndex] ?? photos[0] ?? null;
  const edit = activePhoto?.editState ?? createDefaultEditState();
  const selectedCount = photos.filter((p) => p.selectedInWorkspace).length;
  const rejectedCount = photos.filter((p) => p.flag === 'reject').length;

  useEffect(() => {
    if (route === 'editor' && !activePhoto) {
      setRoute('workspace');
    }
  }, [route, activePhoto]);

  // Simpan ID foto terakhir yang dibuka untuk fitur "Lanjutkan Foto Terakhir"
  useEffect(() => {
    if (route === 'editor' && activePhoto) {
      setLastEditedPhotoId(activePhoto.id);
      try {
        localStorage.setItem(LAST_PHOTO_KEY, activePhoto.id);
      } catch {
        // ignore storage errors
      }
    }
  }, [route, activePhoto?.id]);

  // Jaga layar tetap menyala (Screen Wake Lock API) saat mengedit / ekspor / sortir
  useEffect(() => {
    const shouldLock = appSettings.keepScreenOn && (route === 'editor' || isExporting || cullingOpen);
    if (!shouldLock || typeof navigator === 'undefined' || !('wakeLock' in navigator)) return;
    let sentinel: WakeLockSentinel | null = null;
    let cancelled = false;
    navigator.wakeLock
      .request('screen')
      .then((s) => {
        if (cancelled) {
          s.release().catch(() => {});
        } else {
          sentinel = s;
        }
      })
      .catch(() => {});
    return () => {
      cancelled = true;
      sentinel?.release().catch(() => {});
    };
  }, [appSettings.keepScreenOn, route, isExporting, cullingOpen]);

  const renderFrame = useCallback(() => {
    const base = sourceImageDataRef.current;
    const canvas = canvasRef.current;
    if (!base || !canvas || !activePhoto) return;

    if (canvas.width !== base.width || canvas.height !== base.height) {
      canvas.width = base.width;
      canvas.height = base.height;
    }
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    if (beforeCanvasRef.current) {
      if (beforeCanvasRef.current.width !== base.width || beforeCanvasRef.current.height !== base.height) {
        beforeCanvasRef.current.width = base.width;
        beforeCanvasRef.current.height = base.height;
      }
      beforeCanvasRef.current.getContext('2d')?.putImageData(base, 0, 0);
    }

    if (showOriginal) {
      ctx.putImageData(base, 0, 0);
      return;
    }

    const { imageData, histogram: hist } = processImageData(
      base,
      activePhoto.editState,
      activeTab === 'masking' && showMaskOverlay && activePhoto.editState.masks.length > 0,
      showShadowClip,
      showHighlightClip,
      activeLut,
      lutStrength
    );
    ctx.putImageData(imageData, 0, 0);
    setHistogram(hist);

    if (activePhoto.editState.crop.useQuadTransform && activePhoto.editState.crop.quad) {
      const snap = document.createElement('canvas');
      snap.width = canvas.width;
      snap.height = canvas.height;
      snap.getContext('2d')?.drawImage(canvas, 0, 0);
      ctx.fillStyle = '#09090B';
      ctx.fillRect(0, 0, canvas.width, canvas.height);
      drawQuadTransformedImage(ctx, snap, canvas.width, canvas.height, activePhoto.editState.crop.quad);
    }

    if (activePhoto.editState.lensBlur.mode !== 'off' && activePhoto.editState.lensBlur.amount > 1) {
      applyLensBlurComposite(ctx, canvas, activePhoto.editState);
    }

    if (activePhoto.editState.textLayers && activePhoto.editState.textLayers.length > 0) {
      drawTextLayers(ctx, canvas.width, canvas.height, activePhoto.editState.textLayers);
    }
  }, [activePhoto, activeTab, showMaskOverlay, showOriginal, showShadowClip, showHighlightClip, activeLut, lutStrength]);

  // Render Live Thumbnail untuk setiap kartu Preset saat tab Preset dibuka
  useEffect(() => {
    if (route !== 'editor' || activeTab !== 'presets' || !sourceImageDataRef.current) return;
    const base = sourceImageDataRef.current;
    const all = [...BUILT_IN_PRESETS, ...customPresets];
    const map: Record<string, string> = {};
    all.forEach((p) => {
      const merged: EditState = {
        ...createDefaultEditState(),
        ...JSON.parse(JSON.stringify(p.state)),
      };
      map[p.id] = renderPresetThumbnail(base, merged, 112);
    });
    setPresetThumbs(map);
  }, [route, activeTab, activePhoto?.id, customPresets]);

  // Load photo bytes only when entering Editor or switching photo in Filmstrip
  useEffect(() => {
    if (route !== 'editor' || !activePhoto) return;
    let cancelled = false;
    setZoom(1);
    setPan({ x: 0, y: 0 });
    eraseUndoStackRef.current = [];
    lastEraseActionRef.current = null;
    setCanUndoErase(false);
    setCanRegenerateErase(false);
    setActiveEraseBounds(null);
    setEraseSeed(0);

    const cachedErase = inpaintedSrcMapRef.current[activePhoto.id];
    if (cachedErase) {
      sourceImageDataRef.current = cachedErase;
      if (eraseMaskCanvasRef.current) {
        eraseMaskCanvasRef.current.width = cachedErase.width;
        eraseMaskCanvasRef.current.height = cachedErase.height;
      }
      renderFrame();
      return;
    }

    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.onload = () => {
      if (cancelled) return;
      const maxDim = 960;
      const scale = Math.min(1, maxDim / Math.max(img.naturalWidth, img.naturalHeight));
      const w = Math.max(1, Math.round(img.naturalWidth * scale));
      const h = Math.max(1, Math.round(img.naturalHeight * scale));
      const off = document.createElement('canvas');
      off.width = w;
      off.height = h;
      const ctx = off.getContext('2d');
      if (!ctx) return;
      ctx.drawImage(img, 0, 0, w, h);
      sourceImageDataRef.current = ctx.getImageData(0, 0, w, h);
      if (eraseMaskCanvasRef.current) {
        eraseMaskCanvasRef.current.width = w;
        eraseMaskCanvasRef.current.height = h;
      }
      renderFrame();
    };
    img.src = activePhoto.src;
    return () => {
      cancelled = true;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [route, activePhoto?.id]);

  useEffect(() => {
    if (route !== 'editor') return;
    if (rafRef.current) cancelAnimationFrame(rafRef.current);
    rafRef.current = requestAnimationFrame(() => renderFrame());
    return () => {
      if (rafRef.current) cancelAnimationFrame(rafRef.current);
    };
  }, [renderFrame, route]);

  const updateEdit = (updater: (prev: EditState) => EditState, recordHistory = false, historyLabel?: string) => {
    if (!activePhoto) return;
    setPhotos((prev) =>
      prev.map((p, i) => {
        if (i !== activeIndex) return p;
        const nextState = updater(p.editState);
        if (recordHistory) {
          const tabLabel = TABS.find((t) => t.id === activeTab)?.label ?? 'Edit';
          const entry = {
            label: historyLabel ?? `Perubahan ${tabLabel}`,
            state: cloneEditState(nextState),
            timestamp: Date.now(),
          };
          return {
            ...p,
            undoStack: [...p.undoStack.slice(-29), cloneEditState(p.editState)],
            redoStack: [],
            historyEntries: [...(p.historyEntries ?? []).slice(-29), entry],
            editState: nextState,
          };
        }
        return { ...p, editState: nextState };
      })
    );
  };

  const handleJumpToHistory = (entryIdx: number) => {
    if (!activePhoto) return;
    const entry = activePhoto.historyEntries?.[entryIdx];
    if (!entry) return;
    setPhotos((prev) =>
      prev.map((p, i) =>
        i === activeIndex
          ? {
              ...p,
              undoStack: [...p.undoStack.slice(-29), cloneEditState(p.editState)],
              redoStack: [],
              editState: cloneEditState(entry.state),
            }
          : p
      )
    );
    setHistoryOpen(false);
    showToast(`Kembali ke: ${entry.label}`);
  };

  const commitHistory = () => {
    if (!dragSnapshotRef.current) return;
    const snap = dragSnapshotRef.current;
    dragSnapshotRef.current = null;
    setPhotos((prev) =>
      prev.map((p, i) =>
        i === activeIndex
          ? { ...p, undoStack: [...p.undoStack.slice(-29), snap], redoStack: [] }
          : p
      )
    );
  };

  const captureBeforeDrag = () => {
    if (!dragSnapshotRef.current && activePhoto) {
      dragSnapshotRef.current = cloneEditState(activePhoto.editState);
    }
  };

  const handleUndo = () => {
    setPhotos((prev) =>
      prev.map((p, i) => {
        if (i !== activeIndex || p.undoStack.length === 0) return p;
        const previous = p.undoStack[p.undoStack.length - 1];
        return {
          ...p,
          undoStack: p.undoStack.slice(0, -1),
          redoStack: [...p.redoStack, cloneEditState(p.editState)],
          editState: previous,
        };
      })
    );
  };

  const handleRedo = () => {
    setPhotos((prev) =>
      prev.map((p, i) => {
        if (i !== activeIndex || p.redoStack.length === 0) return p;
        const next = p.redoStack[p.redoStack.length - 1];
        return {
          ...p,
          redoStack: p.redoStack.slice(0, -1),
          undoStack: [...p.undoStack, cloneEditState(p.editState)],
          editState: next,
        };
      })
    );
  };

  // Auto-save draft metadata ringan (tanpa gambar base64) agar aman untuk 1.500+ foto
  const DRAFT_KEY = 'bearroom_draft_meta_v1';
  useEffect(() => {
    try {
      const raw = localStorage.getItem(DRAFT_KEY);
      if (!raw) return;
      const saved = JSON.parse(raw) as Record<string, { editState?: EditState; rating?: number; flag?: PhotoFlag }>;
      setPhotos((prev) =>
        prev.map((p) => {
          const hit = saved[p.name];
          if (!hit) return p;
          return {
            ...p,
            editState: hit.editState ? { ...createDefaultEditState(), ...hit.editState } : p.editState,
            rating: hit.rating ?? p.rating ?? 0,
            flag: hit.flag ?? p.flag ?? 'none',
          };
        })
      );
    } catch {
      // ignore corrupted draft
    }
  }, []);

  useEffect(() => {
    const t = window.setTimeout(() => {
      try {
        const meta: Record<string, { editState?: EditState; rating?: number; flag?: PhotoFlag }> = {};
        for (const p of photos) {
          const edited = hasEditChanges(p.editState);
          if (edited || (p.rating ?? 0) > 0 || (p.flag ?? 'none') !== 'none') {
            meta[p.name] = {
              editState: edited ? p.editState : undefined,
              rating: p.rating ?? 0,
              flag: p.flag ?? 'none',
            };
          }
        }
        localStorage.setItem(DRAFT_KEY, JSON.stringify(meta));
      } catch {
        // quota full — skip silently
      }
    }, 500);
    return () => window.clearTimeout(t);
  }, [photos]);

  // Shortcut keyboard Lightroom: P (Pick), X (Tolak), 1–5 (Rating), ←/→ (Ganti Foto)
  useEffect(() => {
    if (route !== 'editor' && !cullingOpen) return;
    const onKey = (e: KeyboardEvent) => {
      const tag = (e.target as HTMLElement | null)?.tagName;
      if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') return;
      if (cullingOpen) {
        if (e.key === 'ArrowLeft') setCullingIndex((i) => Math.max(0, i - 1));
        else if (e.key === 'ArrowRight') setCullingIndex((i) => Math.min(Math.max(0, photos.length - 1), i + 1));
        else if (e.key === 'Escape') setCullingOpen(false);
        return;
      }
      if (e.key === 'ArrowLeft' && photos.length > 1) {
        setActiveIndex((i) => (i > 0 ? i - 1 : photos.length - 1));
      } else if (e.key === 'ArrowRight' && photos.length > 1) {
        setActiveIndex((i) => (i < photos.length - 1 ? i + 1 : 0));
      } else if (e.key.toLowerCase() === 'p') {
        setPhotos((prev) => prev.map((p, i) => (i === activeIndex ? { ...p, flag: p.flag === 'pick' ? 'none' : 'pick' } : p)));
        showToast('Status Pick diperbarui');
      } else if (e.key.toLowerCase() === 'x') {
        setPhotos((prev) => prev.map((p, i) => (i === activeIndex ? { ...p, flag: p.flag === 'reject' ? 'none' : 'reject' } : p)));
        showToast('Status Tolak diperbarui');
      } else if (['1', '2', '3', '4', '5'].includes(e.key)) {
        const r = Number(e.key);
        setPhotos((prev) => prev.map((p, i) => (i === activeIndex ? { ...p, rating: p.rating === r ? 0 : r } : p)));
        showToast(`Rating ${r}★ diperbarui`);
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [route, activeIndex, cullingOpen, photos.length, showToast]);

  const toIsoDay = (ms: number) => {
    const d = new Date(ms || Date.now());
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    return `${y}-${m}-${day}`;
  };

  const handleImportPhotos = (e: React.ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(e.target.files ?? [])
      .filter((f) => f.type.startsWith('image/') || /\.(jpe?g|png|webp|dng|raw|heic)$/i.test(f.name))
      .slice(0, 5000);
    if (files.length === 0) return;
    const baseTime = Date.now();
    const added: PhotoItem[] = files.map((file, idx) => ({
      id: `impor_${baseTime}_${idx}`,
      name: file.name,
      src: URL.createObjectURL(file),
      exif: 'Berkas lokal · Tanpa cloud',
      dimensions: `${(file.size / (1024 * 1024)).toFixed(1)} MB`,
      editState: createDefaultEditState(),
      undoStack: [],
      redoStack: [],
      selectedInWorkspace: false,
      rating: 0,
      flag: 'none',
      importedAt: baseTime + idx,
      capturedDate: toIsoDay(file.lastModified),
      fileSizeBytes: file.size,
    }));
    setPhotos((prev) => [...prev, ...added].slice(0, 5000));
    setVisibleLimit((lim) => Math.max(lim, 60));
    showToast(`${added.length} foto ditambahkan ke Ruang Kerja`);
    e.target.value = '';

    // Baca ringkasan EXIF JPEG ringan secara offline di latar belakang (hanya batch <= 120 agar impor ribuan tetap instan)
    if (files.length <= 120) {
      files.forEach((file, idx) => {
        const targetId = added[idx].id;
        void readJpegExifQuick(file).then((summary) => {
          if (!summary) return;
          setPhotos((prev) => prev.map((p) => (p.id === targetId ? { ...p, exif: summary } : p)));
        });
      });
    }
  };

  const handleAnalyzeCulling = async () => {
    if (photos.length === 0 || isAnalyzingCulling) return;
    cullingCancelRef.current = false;
    setIsAnalyzingCulling(true);
    setCullingProgressText(`Memeriksa 0 / ${photos.length}...`);
    const results: Record<
      string,
      { sharpnessScore: number; isBlurry: boolean; isSubjectCropped: boolean; croppedEdges: string[]; focusZoneLabel?: string }
    > = {};
    let blurCount = 0;
    let cropCount = 0;
    let done = 0;
    let cursor = 0;
    const workers = Math.min(3, photos.length);

    const runWorker = async () => {
      while (cursor < photos.length && !cullingCancelRef.current) {
        const i = cursor++;
        const p = photos[i];
        try {
          const res = await analyzeImageForCulling(p.src);
          results[p.id] = res;
          if (res.isBlurry) blurCount++;
          if (res.isSubjectCropped) cropCount++;
        } catch {
          // lewati foto yang gagal dibaca
        }
        done++;
        if (done === 1 || done % 3 === 0 || done === photos.length) {
          setCullingProgressText(`Memeriksa ${done} / ${photos.length}...`);
        }
      }
    };

    await Promise.all(Array.from({ length: workers }, () => runWorker()));

    setPhotos((prev) =>
      prev.map((p) => {
        const r = results[p.id];
        return r ? { ...p, ...r } : p;
      })
    );
    const wasCancelled = cullingCancelRef.current;
    setIsAnalyzingCulling(false);
    setCullingProgressText('');
    showToast(
      wasCancelled
        ? `Analisis dibatalkan (${done}/${photos.length})`
        : `Analisis subjek/wajah selesai: ${blurCount} buram · ${cropCount} terpotong`
    );
  };

  const handleBackupAll = () => {
    try {
      const draftMeta: Record<string, { editState?: EditState; rating?: number; flag?: PhotoFlag }> = {};
      for (const p of photos) {
        draftMeta[p.name] = {
          editState: p.editState,
          rating: p.rating ?? 0,
          flag: p.flag ?? 'none',
        };
      }
      const payload = {
        version: 1,
        exportedAt: new Date().toISOString(),
        customPresets,
        favoritePresetIds,
        draftMeta,
      };
      const blob = new Blob([JSON.stringify(payload, null, 2)], { type: 'application/json' });
      triggerDownload(blob, 'bearroom_backup.json');
      showToast('Cadangan JSON berhasil diunduh');
    } catch {
      showToast('Gagal membuat cadangan JSON');
    }
  };

  const handleRestoreFile = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      try {
        const parsed = JSON.parse(String(reader.result)) as {
          customPresets?: PresetItem[];
          favoritePresetIds?: string[];
          draftMeta?: Record<string, { editState?: EditState; rating?: number; flag?: PhotoFlag }>;
        };
        if (Array.isArray(parsed.customPresets)) {
          setCustomPresets(parsed.customPresets);
          localStorage.setItem(CUSTOM_PRESETS_KEY, JSON.stringify(parsed.customPresets));
        }
        if (Array.isArray(parsed.favoritePresetIds)) {
          setFavoritePresetIds(parsed.favoritePresetIds);
          localStorage.setItem('bearroom_fav_presets_v1', JSON.stringify(parsed.favoritePresetIds));
        }
        if (parsed.draftMeta) {
          setPhotos((prev) =>
            prev.map((p) => {
              const hit = parsed.draftMeta?.[p.name];
              if (!hit) return p;
              return {
                ...p,
                editState: hit.editState ? { ...createDefaultEditState(), ...hit.editState } : p.editState,
                rating: hit.rating ?? p.rating ?? 0,
                flag: hit.flag ?? p.flag ?? 'none',
              };
            })
          );
        }
        showToast('Cadangan JSON berhasil dipulihkan');
      } catch {
        showToast('Format file cadangan tidak valid');
      }
    };
    reader.readAsText(file);
    e.target.value = '';
  };

  const handleImportXmpPreset = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(e.target.files ?? []);
    if (files.length === 0) return;
    const imported: PresetItem[] = [];
    for (const file of files) {
      const text = await file.text();
      const parsed = parseXmpPreset(text, file.name);
      if (parsed) imported.push(parsed);
    }
    if (imported.length > 0) {
      const merged = [...customPresets, ...imported];
      setCustomPresets(merged);
      localStorage.setItem(CUSTOM_PRESETS_KEY, JSON.stringify(merged));
      setSelectedPresetId(imported[0].id);
      updateEdit((cur) => blendPresetWithState(cur, imported[0].state, 100), true, `Impor XMP: ${imported[0].name}`);
      showToast(`${imported.length} preset .xmp berhasil diimpor & diterapkan`);
    } else {
      showToast('File .xmp Lightroom tidak valid atau kosong');
    }
    e.target.value = '';
  };

  const addDetectedObjectMask = (type: DetectedObjectType, op: MaskOperation, tapX = 0.5, tapY = 0.5) => {
    const meta = DETECTED_OBJECT_OPTIONS.find((o) => o.id === type);
    const label = meta ? meta.label : 'Objek';
    let cx = 0.5, cy = 0.52, rx = 0.28, ry = 0.34, inverted = false;
    if (type === 'motorcycle') {
      cx = 0.5; cy = 0.66; rx = 0.30; ry = 0.22;
    } else if (type === 'person') {
      cx = 0.5; cy = 0.34; rx = 0.16; ry = 0.22;
    } else if (type === 'sky') {
      cx = 0.5; cy = 0.22; rx = 0.58; ry = 0.28;
    } else if (type === 'background') {
      cx = 0.5; cy = 0.52; rx = 0.28; ry = 0.34; inverted = true;
    } else if (type === 'tap_select') {
      cx = tapX; cy = tapY; rx = 0.20; ry = 0.20;
    }

    const layer: MaskLayer = {
      id: `obj_${Date.now()}`,
      name: `${op === 'subtract' ? '- ' : '+ '}${label}`,
      type: 'object',
      operation: op,
      objectType: type,
      inverted,
      visible: true,
      centerX: cx,
      centerY: cy,
      radiusX: rx,
      radiusY: ry,
      feather: 32,
      startX: 0.5,
      startY: 0.1,
      endX: 0.5,
      endY: 0.6,
      adjustments: {
        exposure: op === 'add' ? 0.45 : 0,
        contrast: 12,
        highlights: 0,
        shadows: 0,
        temp: type === 'sky' ? -12 : 0,
        tint: 0,
        saturation: type === 'sky' ? 18 : 8,
        clarity: 10,
      },
    };
    updateEdit((prev) => ({ ...prev, masks: [...prev.masks, layer] }), true);
    setActiveMaskIndex(edit.masks.length);
    setObjectPickerOp(null);
    setTapSelectMode({ active: false, op: 'add' });
    showToast(`${op === 'subtract' ? 'Dikecualikan' : 'Ditambahkan'}: ${label}`);
  };

  const handleCanvasClick = (e: React.MouseEvent<HTMLCanvasElement>) => {
    const rect = e.currentTarget.getBoundingClientRect();
    const nx = (e.clientX - rect.left) / rect.width;
    const ny = (e.clientY - rect.top) / rect.height;

    if (tapSelectMode.active) {
      addDetectedObjectMask('tap_select', tapSelectMode.op, nx, ny);
      return;
    }

    if (wbPickMode && sourceImageDataRef.current) {
      const base = sourceImageDataRef.current;
      const px = Math.floor(nx * base.width);
      const py = Math.floor(ny * base.height);
      const idx = (py * base.width + px) * 4;
      const r = base.data[idx];
      const g = base.data[idx + 1];
      const b = base.data[idx + 2];
      const avg = (r + g + b) / 3 || 1;
      const tempAdjust = Math.max(-100, Math.min(100, ((b - r) / avg) * 90));
      const tintAdjust = Math.max(-100, Math.min(100, (((r + b) / 2 - g) / avg) * 90));
      updateEdit((prev) => ({ ...prev, temp: tempAdjust, tint: tintAdjust }), true);
      setWbPickMode(false);
      showToast('Keseimbangan putih disesuaikan ke titik netral');
      return;
    }

    if (activeTab === 'blur' && edit.lensBlur.mode !== 'off') {
      updateEdit(
        (prev) => ({
          ...prev,
          lensBlur: { ...prev.lensBlur, focusX: nx, focusY: ny },
        }),
        true
      );
      showToast('Titik fokus Blur Lensa diperbarui');
    }
  };

  // ============================================================================
  // AUTO-GENERATIF HAPUS AI (Kuas langsung saat ACTION_UP & Ketuk Objek 1x)
  // ============================================================================
  const cloneImageData = (src: ImageData): ImageData =>
    new ImageData(new Uint8ClampedArray(src.data), src.width, src.height);

  const syncOverlayDimensions = () => {
    const base = sourceImageDataRef.current;
    const ov = overlayCanvasRef.current;
    const mc = eraseMaskCanvasRef.current;
    if (!base || !ov || !mc) return;
    if (ov.width !== base.width || ov.height !== base.height) {
      ov.width = base.width;
      ov.height = base.height;
    }
    if (mc.width !== base.width || mc.height !== base.height) {
      mc.width = base.width;
      mc.height = base.height;
    }
  };

  const paintMaskPreviewOnOverlay = (mask: Uint8Array, w: number, h: number) => {
    const ov = overlayCanvasRef.current;
    if (!ov) return;
    ov.width = w;
    ov.height = h;
    const oCtx = ov.getContext('2d');
    if (!oCtx) return;
    const ovImg = oCtx.createImageData(w, h);
    for (let i = 0; i < mask.length; i++) {
      if (mask[i]) {
        ovImg.data[i * 4] = 34;
        ovImg.data[i * 4 + 1] = 211;
        ovImg.data[i * 4 + 2] = 238;
        ovImg.data[i * 4 + 3] = 135;
      }
    }
    oCtx.putImageData(ovImg, 0, 0);
  };

  const drawEraseStrokePoint = (e: React.PointerEvent<HTMLCanvasElement>, isStart: boolean) => {
    const ov = overlayCanvasRef.current;
    const mc = eraseMaskCanvasRef.current;
    if (!ov || !mc) return;
    syncOverlayDimensions();
    const rect = ov.getBoundingClientRect();
    const x = ((e.clientX - rect.left) / rect.width) * ov.width;
    const y = ((e.clientY - rect.top) / rect.height) * ov.height;
    const oCtx = ov.getContext('2d');
    const mCtx = mc.getContext('2d');
    if (!oCtx || !mCtx) return;

    const scaledRadius = Math.max(6, eraseBrushSize * (ov.width / Math.max(1, rect.width)));
    const prev = lastBrushPtRef.current;

    const paint = (ctx: CanvasRenderingContext2D, color: string) => {
      ctx.strokeStyle = color;
      ctx.fillStyle = color;
      ctx.lineCap = 'round';
      ctx.lineJoin = 'round';
      ctx.lineWidth = scaledRadius * 2;
      if (isStart || !prev) {
        ctx.beginPath();
        ctx.arc(x, y, scaledRadius, 0, Math.PI * 2);
        ctx.fill();
      } else {
        ctx.beginPath();
        ctx.moveTo(prev.x, prev.y);
        ctx.lineTo(x, y);
        ctx.stroke();
      }
    };

    paint(oCtx, 'rgba(34, 211, 238, 0.52)');
    paint(mCtx, '#FFFFFF');
    lastBrushPtRef.current = { x, y };
  };

  const clearEraseOverlay = () => {
    const ov = overlayCanvasRef.current;
    const mc = eraseMaskCanvasRef.current;
    if (ov) ov.getContext('2d')?.clearRect(0, 0, ov.width, ov.height);
    if (mc) mc.getContext('2d')?.clearRect(0, 0, mc.width, mc.height);
    lastBrushPtRef.current = null;
  };

  const executeAutoGenerativeErase = (
    mask: Uint8Array,
    preImage: ImageData,
    seed: number,
    isRegenerate: boolean,
    labelMsg: string
  ) => {
    if (!activePhoto) return;
    const bounds = computeMaskBoundsNorm(mask, preImage.width, preImage.height);
    if (!bounds) {
      clearEraseOverlay();
      return;
    }

    if (!isRegenerate) {
      eraseUndoStackRef.current.push(cloneImageData(preImage));
      if (eraseUndoStackRef.current.length > 12) {
        eraseUndoStackRef.current.shift();
      }
      lastEraseActionRef.current = {
        preImageData: cloneImageData(preImage),
        mask: new Uint8Array(mask),
      };
    }

    setEraseSeed(seed);
    setActiveEraseBounds(bounds);
    setIsInpainting(true);

    // Beri jeda animasi kilau singkat agar efek Auto-Generatif terasa halus seperti Lightroom
    window.setTimeout(() => {
      const cleaned = runTeleaInpaint(preImage, mask, 22, seed);
      sourceImageDataRef.current = cleaned;
      inpaintedSrcMapRef.current[activePhoto.id] = cleaned;
      renderFrame();
      clearEraseOverlay();
      setActiveEraseBounds(null);
      setIsInpainting(false);
      setCanUndoErase(eraseUndoStackRef.current.length > 0);
      setCanRegenerateErase(lastEraseActionRef.current !== null);
      showToast(labelMsg);
    }, 420);
  };

  const finishBrushAndAutoErase = () => {
    const base = sourceImageDataRef.current;
    const mc = eraseMaskCanvasRef.current;
    if (!base || !mc || !activePhoto || isInpainting) return;
    const mCtx = mc.getContext('2d');
    if (!mCtx) return;
    const mImg = mCtx.getImageData(0, 0, base.width, base.height);
    const mask = new Uint8Array(base.width * base.height);
    let hits = 0;
    for (let i = 0; i < mask.length; i++) {
      if (mImg.data[i * 4 + 3] > 32) {
        mask[i] = 1;
        hits++;
      }
    }
    if (hits === 0) {
      clearEraseOverlay();
      return;
    }
    executeAutoGenerativeErase(
      mask,
      cloneImageData(base),
      0,
      false,
      'Objek dihapus otomatis'
    );
  };

  const handleTapToRemoveObject = (e: React.PointerEvent<HTMLCanvasElement>) => {
    const base = sourceImageDataRef.current;
    const ov = overlayCanvasRef.current;
    if (!base || !ov || !activePhoto || isInpainting) return;
    const rect = ov.getBoundingClientRect();
    const nx = Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width));
    const ny = Math.max(0, Math.min(1, (e.clientY - rect.top) / rect.height));
    const mask = selectObjectAtPointMask(base, nx, ny);
    paintMaskPreviewOnOverlay(mask, base.width, base.height);
    executeAutoGenerativeErase(
      mask,
      cloneImageData(base),
      0,
      false,
      'Objek terseleksi & dihapus sekali ketuk'
    );
  };

  const handleUndoLastErase = () => {
    if (!activePhoto || eraseUndoStackRef.current.length === 0) return;
    const prev = eraseUndoStackRef.current.pop()!;
    sourceImageDataRef.current = prev;
    inpaintedSrcMapRef.current[activePhoto.id] = prev;
    lastEraseActionRef.current = null;
    setCanUndoErase(eraseUndoStackRef.current.length > 0);
    setCanRegenerateErase(false);
    renderFrame();
    showToast('Penghapusan terakhir diurungkan');
  };

  const handleRegenerateLastErase = () => {
    const last = lastEraseActionRef.current;
    if (!last || isInpainting) return;
    const nextSeed = eraseSeed + 1;
    paintMaskPreviewOnOverlay(last.mask, last.preImageData.width, last.preImageData.height);
    executeAutoGenerativeErase(
      last.mask,
      last.preImageData,
      nextSeed,
      true,
      `Tambalan diregenerasi (variasi #${nextSeed})`
    );
  };

  const handleDetectDistractions = () => {
    const base = sourceImageDataRef.current;
    if (!base || !activePhoto || isInpainting) return;
    const mask = detectDistractionsMask(base);
    const bounds = computeMaskBoundsNorm(mask, base.width, base.height);
    if (!bounds) {
      showToast('Tidak ada objek pengganggu mencolok terdeteksi');
      return;
    }
    paintMaskPreviewOnOverlay(mask, base.width, base.height);
    executeAutoGenerativeErase(
      mask,
      cloneImageData(base),
      0,
      false,
      'Objek pengganggu dibersihkan otomatis'
    );
  };

  const handleResetCrop = () => {
    updateEdit(
      (p) => ({
        ...p,
        crop: {
          rotationDeg: 0,
          flipHorizontal: false,
          flipVertical: false,
          aspectRatio: 'Asli',
          perspectiveVertical: 0,
          perspectiveHorizontal: 0,
          left: 0,
          top: 0,
          right: 1,
          bottom: 1,
          zoom: 1,
          panX: 0,
          panY: 0,
        },
      }),
      true
    );
    showToast('Potong direset ke ukuran asli');
  };

  const applyAspectRatioToCropFrame = (ar: AspectRatioOption) => {
    const imgRatio =
      sourceImageDataRef.current
        ? sourceImageDataRef.current.width / Math.max(1, sourceImageDataRef.current.height)
        : 1.5;
    const targetMap: Record<AspectRatioOption, number | null> = {
      Asli: imgRatio,
      Bebas: null,
      '1:1': 1,
      '4:5': 4 / 5,
      '3:2': 3 / 2,
      '16:9': 16 / 9,
      '9:16': 9 / 16,
    };
    const target = targetMap[ar];
    updateEdit((p) => {
      if (!target || ar === 'Asli') {
        return {
          ...p,
          crop: {
            ...p.crop,
            aspectRatio: ar,
            ...(ar === 'Asli' ? { left: 0, top: 0, right: 1, bottom: 1 } : {}),
          },
        };
      }
      let wNorm = 1;
      let hNorm = 1;
      if (target > imgRatio) {
        hNorm = imgRatio / target;
      } else {
        wNorm = target / imgRatio;
      }
      const left = (1 - wNorm) / 2;
      const top = (1 - hNorm) / 2;
      return {
        ...p,
        crop: {
          ...p.crop,
          aspectRatio: ar,
          left,
          top,
          right: left + wNorm,
          bottom: top + hNorm,
        },
      };
    }, true);
  };

  const startCropDrag = (handle: CropHandle, e: React.PointerEvent<HTMLElement>) => {
    e.stopPropagation();
    const wrap = e.currentTarget.closest('[data-crop-surface]') as HTMLElement | null;
    if (!wrap) return;
    const rect = wrap.getBoundingClientRect();
    e.currentTarget.setPointerCapture(e.pointerId);
    cropDragRef.current = {
      handle,
      startX: e.clientX,
      startY: e.clientY,
      origLeft: edit.crop.left,
      origTop: edit.crop.top,
      origRight: edit.crop.right,
      origBottom: edit.crop.bottom,
      origPanX: edit.crop.panX,
      origPanY: edit.crop.panY,
      rectW: Math.max(1, rect.width),
      rectH: Math.max(1, rect.height),
    };
    captureBeforeDrag();
  };

  const moveCropDrag = (e: React.PointerEvent<HTMLElement>) => {
    const d = cropDragRef.current;
    if (!d) return;
    const dx = (e.clientX - d.startX) / d.rectW;
    const dy = (e.clientY - d.startY) / d.rectH;
    const minSize = 0.16;

    if (d.handle === 'pan') {
      const nextPanX = Math.max(-1, Math.min(1, d.origPanX + dx * 2));
      const nextPanY = Math.max(-1, Math.min(1, d.origPanY + dy * 2));
      updateEdit((p) => ({
        ...p,
        crop: { ...p.crop, panX: nextPanX, panY: nextPanY },
      }));
      return;
    }

    let l = d.origLeft;
    let t = d.origTop;
    let r = d.origRight;
    let b = d.origBottom;

    if (d.handle === 'move') {
      const w = r - l;
      const h = b - t;
      l = Math.max(0, Math.min(1 - w, l + dx));
      t = Math.max(0, Math.min(1 - h, t + dy));
      r = l + w;
      b = t + h;
    } else {
      if (d.handle.includes('w')) l = Math.max(0, Math.min(r - minSize, l + dx));
      if (d.handle.includes('e')) r = Math.min(1, Math.max(l + minSize, r + dx));
      if (d.handle.includes('n')) t = Math.max(0, Math.min(b - minSize, t + dy));
      if (d.handle.includes('s')) b = Math.min(1, Math.max(t + minSize, b + dy));
    }

    updateEdit((p) => ({
      ...p,
      crop: { ...p.crop, left: l, top: t, right: r, bottom: b },
    }));
  };

  const endCropDrag = () => {
    if (!cropDragRef.current) return;
    cropDragRef.current = null;
    commitHistory();
  };

  const handleResetPhotoErase = () => {
    if (!activePhoto) return;
    delete inpaintedSrcMapRef.current[activePhoto.id];
    eraseUndoStackRef.current = [];
    lastEraseActionRef.current = null;
    setCanUndoErase(false);
    setCanRegenerateErase(false);
    setActiveEraseBounds(null);
    setEraseSeed(0);
    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.onload = () => {
      const maxDim = 960;
      const scale = Math.min(1, maxDim / Math.max(img.naturalWidth, img.naturalHeight));
      const w = Math.round(img.naturalWidth * scale);
      const h = Math.round(img.naturalHeight * scale);
      const off = document.createElement('canvas');
      off.width = w;
      off.height = h;
      const ctx = off.getContext('2d')!;
      ctx.drawImage(img, 0, 0, w, h);
      sourceImageDataRef.current = ctx.getImageData(0, 0, w, h);
      renderFrame();
      showToast('Area Hapus AI dikembalikan ke foto asli');
    };
    img.src = activePhoto.src;
  };

  const handleConfirmSync = () => {
    if (syncModal === 'copy') {
      setClipboard(cloneEditState(edit));
      setSyncModal('closed');
      showToast('Setelan berhasil disalin ke papan klip');
    } else if (syncModal === 'sync') {
      setPhotos((prev) =>
        prev.map((p, idx) =>
          idx === activeIndex
            ? p
            : {
                ...p,
                undoStack: [...p.undoStack.slice(-29), cloneEditState(p.editState)],
                editState: applySyncSelection(edit, p.editState, syncSelection),
              }
        )
      );
      setSyncModal('closed');
      showToast(`Sinkronisasi diterapkan ke ${photos.length} foto`);
    }
  };

  const handlePasteToActive = () => {
    if (!clipboard) {
      showToast('Belum ada setelan yang disalin');
      return;
    }
    updateEdit((prev) => applySyncSelection(clipboard, prev, syncSelection), true);
    showToast('Setelan berhasil ditempel');
  };

  const handlePasteToSelectedWorkspace = () => {
    if (!clipboard) {
      showToast('Salin setelan dari 1 foto terlebih dahulu di layar editor');
      return;
    }
    setPhotos((prev) =>
      prev.map((p) =>
        p.selectedInWorkspace
          ? {
              ...p,
              undoStack: [...p.undoStack.slice(-29), cloneEditState(p.editState)],
              editState: applySyncSelection(clipboard, p.editState, syncSelection),
            }
          : p
      )
    );
    showToast(`Setelan ditempel ke ${selectedCount} foto terpilih`);
  };

  const handleSaveCustomPreset = () => {
    const trimmed = newPresetName.trim();
    if (!trimmed) return;
    const preset: PresetItem = {
      id: `custom_${Date.now()}`,
      name: trimmed,
      category: 'Kustom',
      isBuiltIn: false,
      state: cloneEditState(edit),
    };
    const next = [...customPresets, preset];
    setCustomPresets(next);
    localStorage.setItem(CUSTOM_PRESETS_KEY, JSON.stringify(next));
    setNewPresetName('');
    showToast(`Preset "${trimmed}" disimpan`);
  };

  const handleToggleExportPause = () => {
    exportPausedRef.current = !exportPausedRef.current;
    setIsExportPaused(exportPausedRef.current);
  };

  const handleCancelExport = () => {
    exportCancelledRef.current = true;
    exportPausedRef.current = false;
    setIsExportPaused(false);
  };

  const handleStartExport = async () => {
    const targets = exportBatchMode
      ? exportTargetMode === 'picked'
        ? photos.filter((p) => p.flag === 'pick')
        : photos.filter((p) => p.selectedInWorkspace)
      : activePhoto
        ? [activePhoto]
        : [];
    if (targets.length === 0) return;

    exportPausedRef.current = false;
    exportCancelledRef.current = false;
    setIsExportPaused(false);
    setIsExporting(true);
    const ext =
      exportSettings.format === 'image/png'
        ? 'png'
        : exportSettings.format === 'image/webp'
          ? 'webp'
          : 'jpg';
    const d = new Date();
    const dateStamp = `${d.getFullYear()}${String(d.getMonth() + 1).padStart(2, '0')}${String(d.getDate()).padStart(2, '0')}`;
    const useAuto = Boolean(exportSettings.useAutoRename);
    const prefix = (exportSettings.autoRenamePrefix?.trim() || 'BearRoom').replace(/[^a-zA-Z0-9._-]/g, '_');
    const startNum = Math.max(1, exportSettings.autoRenameStart ?? 1);
    const padLen = exportSettings.autoRenamePadding ?? 3;
    const subfolder = (exportSettings.outputSubfolder?.trim() || 'BearRoomPro').replace(/[^a-zA-Z0-9._-]/g, '_');

    let savedCount = 0;
    let skippedCount = 0;
    let cancelled = false;
    for (let i = 0; i < targets.length; i++) {
      while (exportPausedRef.current && !exportCancelledRef.current) {
        await new Promise((res) => setTimeout(res, 200));
      }
      if (exportCancelledRef.current) {
        cancelled = true;
        break;
      }
      const photo = targets[i];
      setExportProgress(`Mengekspor ${i + 1} / ${targets.length} foto · ${photo.name}`);
      try {
        const img = await new Promise<HTMLImageElement>((resolve, reject) => {
          const el = new Image();
          el.crossOrigin = 'anonymous';
          el.onload = () => resolve(el);
          el.onerror = () => reject(new Error('Gagal memuat gambar'));
          el.src = photo.src;
        });

        const longEdge = Math.max(img.naturalWidth, img.naturalHeight);
        const scale = exportSettings.originalResolution
          ? 1
          : Math.min(1, exportSettings.customLongEdgePx / longEdge);
        const w = Math.max(1, Math.round(img.naturalWidth * scale));
        const h = Math.max(1, Math.round(img.naturalHeight * scale));

        const gradedCanvas = document.createElement('canvas');
        gradedCanvas.width = w;
        gradedCanvas.height = h;
        const gCtx = gradedCanvas.getContext('2d')!;
        gCtx.drawImage(img, 0, 0, w, h);
        const baseData = gCtx.getImageData(0, 0, w, h);
        const { imageData } = processImageData(baseData, photo.editState, false, false, false, activeLut, lutStrength);
        gCtx.putImageData(imageData, 0, 0);

        if (photo.editState.lensBlur.mode !== 'off' && photo.editState.lensBlur.amount > 1) {
          applyLensBlurComposite(gCtx, gradedCanvas, photo.editState);
        }

        // Terapkan frame Potong (Crop Geser + Zoom Geser) non-destruktif saat ekspor
        const crop = photo.editState.crop;
        const cw = Math.max(16, Math.round((crop.right - crop.left) * w));
        const ch = Math.max(16, Math.round((crop.bottom - crop.top) * h));
        const outCanvas = document.createElement('canvas');
        outCanvas.width = cw;
        outCanvas.height = ch;
        const ctx = outCanvas.getContext('2d')!;
        ctx.save();
        ctx.translate(cw / 2, ch / 2);
        ctx.scale(crop.zoom, crop.zoom);
        ctx.translate(crop.panX * (w * 0.35), crop.panY * (h * 0.35));
        ctx.rotate((crop.rotationDeg * Math.PI) / 180);
        ctx.scale(crop.flipHorizontal ? -1 : 1, crop.flipVertical ? -1 : 1);
        const centerOffsetX = (crop.left + crop.right - 1) * 0.5 * w;
        const centerOffsetY = (crop.top + crop.bottom - 1) * 0.5 * h;
        if (crop.useQuadTransform && crop.quad) {
          drawQuadTransformedImage(ctx, gradedCanvas, w, h, crop.quad);
        } else {
          ctx.drawImage(gradedCanvas, -w / 2 - centerOffsetX, -h / 2 - centerOffsetY, w, h);
        }
        ctx.restore();

        if (photo.editState.textLayers && photo.editState.textLayers.length > 0) {
          drawTextLayers(ctx, cw, ch, photo.editState.textLayers);
        }
        await drawWatermark(ctx, cw, ch, exportSettings.watermark);

        const blob = await new Promise<Blob | null>((resolve) =>
          outCanvas.toBlob(resolve, exportSettings.format, exportSettings.quality / 100)
        );
        if (blob) {
          const baseName = photo.name.replace(/\.[^.]+$/, '');
          const seq = String(startNum + i).padStart(padLen, '0');
          const fileName = useAuto
            ? `${prefix}_${dateStamp}_${seq}`
            : (exportSettings.filenameTemplate || 'BearRoom_{NAMA}')
                .trim()
                .replace('{NAMA}', baseName)
                .replace('{URUT}', seq)
                .replace('{TANGGAL}', dateStamp)
                .replace(/[^a-zA-Z0-9._-]/g, '_');
          triggerDownload(blob, `${fileName}.${ext}`);
          savedCount++;
        } else {
          skippedCount++;
        }

        // Jeda dingin suhu opsional saat ekspor batch besar
        if (exportSettings.thermalCooldownEnabled && i + 1 < targets.length) {
          const every = Math.max(5, exportSettings.thermalCooldownEvery ?? 25);
          if ((i + 1) % every === 0) {
            setExportProgress(`Jeda dingin suhu... (${i + 1}/${targets.length})`);
            await new Promise((res) => setTimeout(res, Math.max(100, exportSettings.thermalCooldownMs ?? 350)));
          }
        }
      } catch {
        skippedCount++;
      }
    }

    setIsExporting(false);
    setIsExportPaused(false);
    setExportProgress('');
    setExportOpen(false);
    if (exportBatchMode && exportTargetMode === 'selected') setSelectionMode(false);
    showToast(
      cancelled
        ? `Dibatalkan · ${savedCount} foto sempat diekspor`
        : skippedCount > 0
          ? `Berhasil ${savedCount} · Dilewati ${skippedCount} foto`
          : `${savedCount} foto diekspor (Folder: Pictures/${subfolder})`
    );
  };

  const handleAutoEnhance = () => {
    const base = sourceImageDataRef.current;
    if (!base) return;
    const auto = computeAutoEnhance(base);
    updateEdit((p) => ({ ...p, ...auto }), true);
    showToast('Koreksi Otomatis diterapkan dari analisis histogram');
  };

  const handleAutoStraighten = () => {
    const base = sourceImageDataRef.current;
    if (!base) return;
    const angle = estimateHorizonAngleDeg(base);
    updateEdit((p) => ({ ...p, crop: { ...p.crop, rotationDeg: angle } }), true);
    showToast(angle === 0 ? 'Cakrawala sudah lurus' : `Horizon diluruskan (${angle.toFixed(1)}°)`);
  };

  const handleToggleFavoritePreset = (id: string) => {
    setFavoritePresetIds((prev) => {
      const next = prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id];
      localStorage.setItem('bearroom_fav_presets_v1', JSON.stringify(next));
      return next;
    });
  };

  const handleExportPresetsJson = () => {
    const payload = JSON.stringify(customPresets, null, 2);
    const blob = new Blob([payload], { type: 'application/json' });
    triggerDownload(blob, 'BearRoom_Preset_Kustom.json');
    showToast('Preset kustom diekspor ke JSON');
  };

  const handleImportPresetsJson = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      try {
        const parsed = JSON.parse(String(reader.result)) as PresetItem[];
        if (Array.isArray(parsed) && parsed.length > 0) {
          const cleaned = parsed.map((p, idx) => ({
            ...p,
            id: p.id || `imp_${Date.now()}_${idx}`,
            isBuiltIn: false,
          }));
          const merged = [...customPresets, ...cleaned];
          setCustomPresets(merged);
          localStorage.setItem(CUSTOM_PRESETS_KEY, JSON.stringify(merged));
          showToast(`${cleaned.length} preset berhasil diimpor`);
        }
      } catch {
        showToast('File JSON preset tidak valid');
      }
    };
    reader.readAsText(file);
    e.target.value = '';
  };

  const handleImportCubeLut = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      const parsed = parseCubeLut(String(reader.result), file.name);
      if (parsed) {
        setActiveLut(parsed);
        setLutStrength(85);
        showToast(`LUT "${parsed.name}" dimuat (${parsed.size}³)`);
      } else {
        showToast('File LUT .cube tidak valid');
      }
    };
    reader.readAsText(file);
    e.target.value = '';
  };

  const addManualMask = (type: MaskType, op: MaskOperation) => {
    const labelMap: Record<MaskType, string> = {
      radial: 'Radial',
      linear: 'Linear',
      brush: 'Kuas',
      object: 'Objek',
      luma_range: 'Luma Range',
      color_range: 'Color Range',
    };
    const layer: MaskLayer = {
      id: `mask_${Date.now()}`,
      name: `${op === 'subtract' ? '- ' : '+ '}${labelMap[type]} ${edit.masks.length + 1}`,
      type,
      operation: op,
      inverted: false,
      visible: true,
      centerX: 0.5,
      centerY: 0.48,
      radiusX: 0.28,
      radiusY: 0.24,
      feather: 55,
      startX: 0.5,
      startY: 0.15,
      endX: 0.5,
      endY: 0.65,
      lumaMin: 40,
      lumaMax: 95,
      colorHue: 205,
      colorRange: 38,
      adjustments: {
        exposure: op === 'add' ? (type === 'linear' ? -0.6 : 0.45) : 0,
        contrast: 10,
        highlights: 0,
        shadows: 0,
        temp: 0,
        tint: 0,
        saturation: 8,
        clarity: 0,
      },
    };
    updateEdit((prev) => ({ ...prev, masks: [...prev.masks, layer] }), true);
    setActiveMaskIndex(edit.masks.length);
  };

  const aspectStyle = (() => {
    const r = edit.crop.aspectRatio;
    if (r === '1:1') return 'aspect-square';
    if (r === '4:5') return 'aspect-[4/5]';
    if (r === '3:2') return 'aspect-[3/2]';
    if (r === '16:9') return 'aspect-video';
    if (r === '9:16') return 'aspect-[9/16]';
    return '';
  })();

  const allPresets = [...BUILT_IN_PRESETS, ...customPresets];

  /* ============================================================================
   * 1. HALAMAN AWAL — RUANG KERJA IMPOR SELEKTIF (LIGHTROOM MOBILE WORKFLOW)
   * ========================================================================== */
  if (route === 'workspace') {
    const editedCount = photos.filter((p) => hasEditChanges(p.editState)).length;
    const pickedCount = photos.filter((p) => p.flag === 'pick').length;
    const ratedCount = photos.filter((p) => (p.rating ?? 0) > 0).length;
    const blurryCount = photos.filter((p) => p.isBlurry === true).length;
    const croppedCount = photos.filter((p) => p.isSubjectCropped === true).length;
    const availableDates = Array.from(new Set(photos.map((p) => p.capturedDate).filter((d): d is string => Boolean(d)))).sort((a, b) => b.localeCompare(a));
    const resumeIdx = lastEditedPhotoId ? photos.findIndex((p) => p.id === lastEditedPhotoId) : -1;
    const resumePhoto = resumeIdx >= 0 ? photos[resumeIdx] : null;

    const q = searchQuery.trim().toLowerCase();
    const filteredIndexed = photos
      .map((photo, idx) => ({ photo, idx }))
      .filter(({ photo }) => {
        if (q && !photo.name.toLowerCase().includes(q)) return false;
        if (dateFilter && photo.capturedDate !== dateFilter) return false;
        if (workspaceFilter === 'edited') return hasEditChanges(photo.editState);
        if (workspaceFilter === 'unedited') return !hasEditChanges(photo.editState);
        if (workspaceFilter === 'picked') return photo.flag === 'pick';
        if (workspaceFilter === 'rejected') return photo.flag === 'reject';
        if (workspaceFilter === 'rated') return (photo.rating ?? 0) > 0;
        if (workspaceFilter === 'blurry') return photo.isBlurry === true;
        if (workspaceFilter === 'cropped') return photo.isSubjectCropped === true;
        return true;
      })
      .sort((a, b) => {
        if (sortBy === 'import_desc') return (b.photo.importedAt ?? 0) - (a.photo.importedAt ?? 0);
        if (sortBy === 'import_asc') return (a.photo.importedAt ?? 0) - (b.photo.importedAt ?? 0);
        if (sortBy === 'name_asc') return a.photo.name.localeCompare(b.photo.name);
        if (sortBy === 'name_desc') return b.photo.name.localeCompare(a.photo.name);
        if (sortBy === 'rating_desc') return (b.photo.rating ?? 0) - (a.photo.rating ?? 0);
        return Number(hasEditChanges(b.photo.editState)) - Number(hasEditChanges(a.photo.editState));
      });

    const visibleItems = filteredIndexed.slice(0, visibleLimit);
    const gridClass =
      gridDensity === 6
        ? 'grid-cols-3 sm:grid-cols-5 lg:grid-cols-6 gap-2'
        : gridDensity === 4
          ? 'grid-cols-2 sm:grid-cols-3 md:grid-cols-4 gap-3'
          : 'grid-cols-2 sm:grid-cols-3 gap-4';

    const filterChips: Array<{ id: WorkspaceFilter; label: string }> = [
      { id: 'all', label: 'Semua' },
      { id: 'edited', label: 'Diedit' },
      { id: 'unedited', label: 'Belum' },
      { id: 'picked', label: 'Pick' },
      { id: 'rejected', label: 'Ditolak' },
      { id: 'rated', label: 'Berbintang' },
      { id: 'blurry', label: blurryCount > 0 ? `Buram (${blurryCount})` : 'Buram' },
      { id: 'cropped', label: croppedCount > 0 ? `Terpotong (${croppedCount})` : 'Terpotong' },
    ];

    return (
      <div className="flex-1 flex flex-col min-h-0 bg-[#09090B]">
        {/* Header Ruang Kerja Ringkas */}
        <div className="px-4 sm:px-6 py-3 border-b border-[#27272A] bg-[#121215]/95 shrink-0 space-y-2.5">
          <div className="flex items-center justify-between gap-3">
            <div className="min-w-0">
              <h1 className="text-[16px] font-semibold text-[#F4F4F5] truncate">Ruang Kerja Foto</h1>
              <p className="text-[11.5px] text-[#A1A1AA] tabular-nums truncate">
                {photos.length.toLocaleString('id-ID')} foto · {editedCount} diedit · {ratedCount} ★ · {pickedCount} pick
              </p>
            </div>
            <div className="flex items-center gap-1.5 shrink-0">
              {photos.length > 0 && (
                <>
                  <button
                    type="button"
                    onClick={() => {
                      setSelectionMode((v) => {
                        if (v) {
                          setPhotos((prev) => prev.map((p) => ({ ...p, selectedInWorkspace: false })));
                        }
                        return !v;
                      });
                    }}
                    className={`px-3 py-1.5 rounded-lg text-[12px] font-medium border transition-colors whitespace-nowrap ${
                      selectionMode
                        ? 'bg-[#082F38] border-[#22D3EE] text-[#22D3EE]'
                        : 'bg-[#18181B] border-[#27272A] text-[#F4F4F5] hover:border-[#3F3F46]'
                    }`}
                  >
                    {selectionMode ? 'Selesai' : 'Pilih'}
                  </button>
                  {selectionMode && (
                    <button
                      type="button"
                      onClick={() => {
                        const visibleSet = new Set(filteredIndexed.map((x) => x.idx));
                        const allSel = filteredIndexed.every((x) => photos[x.idx].selectedInWorkspace);
                        setPhotos((prev) =>
                          prev.map((p, i) => (visibleSet.has(i) ? { ...p, selectedInWorkspace: !allSel } : p))
                        );
                      }}
                      className="px-2.5 py-1.5 rounded-lg text-[12px] font-medium border border-[#27272A] bg-[#18181B] text-[#F4F4F5] hover:border-[#22D3EE] whitespace-nowrap"
                    >
                      Semua
                    </button>
                  )}
                </>
              )}
              <label className="flex items-center gap-1.5 px-3.5 py-1.5 rounded-lg bg-[#22D3EE] hover:bg-[#67E8F9] text-[#09090B] text-[12px] font-bold cursor-pointer transition-colors whitespace-nowrap">
                <FolderPlus className="w-3.5 h-3.5" />
                <span>+ Impor</span>
                <input type="file" accept="image/*" multiple className="hidden" onChange={handleImportPhotos} />
              </label>
              <div className="relative">
                <button
                  type="button"
                  onClick={() => setWorkspaceMenuOpen((v) => !v)}
                  className="p-1.5 rounded-lg border border-[#27272A] bg-[#18181B] text-[#A1A1AA] hover:text-[#F4F4F5]"
                  title="Menu Ruang Kerja"
                >
                  <MoreVertical className="w-4 h-4" />
                </button>
                {workspaceMenuOpen && (
                  <>
                    <div className="fixed inset-0 z-30" onClick={() => setWorkspaceMenuOpen(false)} />
                    <div className="absolute right-0 mt-1.5 w-56 z-40 rounded-xl border border-[#27272A] bg-[#18181B] shadow-2xl py-1.5 text-[12px]">
                      <button
                        type="button"
                        onClick={() => {
                          setWorkspaceMenuOpen(false);
                          if (filteredIndexed.length > 0) {
                            setCullingIndex(0);
                            setCullingOpen(true);
                          }
                        }}
                        className="w-full flex items-center gap-2 px-3 py-2 text-[#22D3EE] hover:bg-[#27272A]/60 text-left font-medium"
                      >
                        <Play className="w-3.5 h-3.5" />
                        <span>Sortir Cepat (Culling)</span>
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          setWorkspaceMenuOpen(false);
                          void handleAnalyzeCulling();
                        }}
                        className="w-full flex items-center gap-2 px-3 py-2 text-[#F4F4F5] hover:bg-[#27272A]/60 text-left"
                      >
                        <AlertTriangle className="w-3.5 h-3.5 text-amber-400" />
                        <span>Cek Buram &amp; Terpotong</span>
                      </button>
                      <label className="flex items-center gap-2 px-3 py-2 text-[#F4F4F5] hover:bg-[#27272A]/60 cursor-pointer">
                        <FolderPlus className="w-3.5 h-3.5 text-[#22D3EE]" />
                        <span>Impor 1 Folder Penuh</span>
                        <input
                          type="file"
                          webkitdirectory=""
                          multiple
                          className="hidden"
                          onChange={(e) => {
                            setWorkspaceMenuOpen(false);
                            handleImportPhotos(e);
                          }}
                        />
                      </label>
                      <button
                        type="button"
                        onClick={() => {
                          setWorkspaceMenuOpen(false);
                          if (pickedCount === 0) {
                            showToast('Belum ada foto berstatus Pick');
                            return;
                          }
                          setExportTargetMode('picked');
                          setExportBatchMode(true);
                          setExportOpen(true);
                        }}
                        className="w-full flex items-center gap-2 px-3 py-2 text-emerald-300 hover:bg-[#27272A]/60 text-left font-medium"
                      >
                        <Download className="w-3.5 h-3.5 text-emerald-400" />
                        <span>Ekspor Hanya Pick ({pickedCount})</span>
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          setGridDensity((d) => (d === 3 ? 4 : d === 4 ? 6 : 3));
                          setWorkspaceMenuOpen(false);
                        }}
                        className="w-full flex items-center gap-2 px-3 py-2 text-[#F4F4F5] hover:bg-[#27272A]/60 text-left"
                      >
                        <Grid3X3 className="w-3.5 h-3.5 text-[#A1A1AA]" />
                        <span>Kepadatan Grid ({gridDensity} kolom)</span>
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          setGridFitMode((m) => (m === 'crop' ? 'fit' : 'crop'));
                          setWorkspaceMenuOpen(false);
                        }}
                        className="w-full flex items-center gap-2 px-3 py-2 text-[#F4F4F5] hover:bg-[#27272A]/60 text-left"
                      >
                        {gridFitMode === 'fit' ? (
                          <Minimize2 className="w-3.5 h-3.5 text-[#22D3EE]" />
                        ) : (
                          <Maximize2 className="w-3.5 h-3.5 text-[#A1A1AA]" />
                        )}
                        <span>Rasio Grid: {gridFitMode === 'fit' ? 'Fit (Rasio Asli)' : 'Crop (Penuh)'}</span>
                      </button>
                      {rejectedCount > 0 && (
                        <button
                          type="button"
                          onClick={() => {
                            setWorkspaceMenuOpen(false);
                            setConfirmPurgeRejected(true);
                          }}
                          className="w-full flex items-center gap-2 px-3 py-2 text-amber-300 hover:bg-[#27272A]/60 text-left"
                        >
                          <Trash2 className="w-3.5 h-3.5 text-amber-400" />
                          <span>Keluarkan Ditolak ({rejectedCount})</span>
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={() => {
                          setWorkspaceMenuOpen(false);
                          setSettingsOpen(true);
                        }}
                        className="w-full flex items-center gap-2 px-3 py-2 text-[#F4F4F5] hover:bg-[#27272A]/60 text-left"
                      >
                        <Settings className="w-3.5 h-3.5 text-[#A1A1AA]" />
                        <span>Pengaturan</span>
                      </button>
                      {photos.length > 0 && (
                        <button
                          type="button"
                          onClick={() => {
                            setWorkspaceMenuOpen(false);
                            setConfirmClearWorkspace(true);
                          }}
                          className="w-full flex items-center gap-2 px-3 py-2 text-[#EF4444] hover:bg-[#27272A]/60 text-left"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                          <span>Bersihkan Ruang Kerja</span>
                        </button>
                      )}
                    </div>
                  </>
                )}
              </div>
            </div>
          </div>

          {/* Bilah Lanjutkan Foto Terakhir (Quick Resume) */}
          {resumePhoto && (
            <button
              type="button"
              onClick={() => {
                setActiveIndex(resumeIdx);
                setRoute('editor');
              }}
              className="w-full flex items-center justify-between gap-2 px-3 py-1.5 rounded-lg bg-[#082F38]/80 border border-[#22D3EE]/40 hover:border-[#22D3EE] transition-colors text-left"
            >
              <span className="flex items-center gap-2 text-[12px] text-[#F4F4F5] truncate">
                <History className="w-3.5 h-3.5 text-[#22D3EE] shrink-0" />
                <span className="truncate">
                  Lanjutkan: <strong className="font-mono">{resumePhoto.name}</strong>
                </span>
              </span>
              <span className="text-[11px] font-semibold text-[#22D3EE] shrink-0">Buka →</span>
            </button>
          )}

          {/* Bilah Pencarian, Urutkan, Filter Hari & Filter Kualitas ala Lightroom */}
          {photos.length > 0 && (
            <div className="flex flex-wrap items-center gap-2">
              <div className="relative flex-1 min-w-[160px] max-w-xs">
                <Search className="w-3.5 h-3.5 text-[#71717A] absolute left-2.5 top-1/2 -translate-y-1/2 pointer-events-none" />
                <input
                  type="text"
                  value={searchQuery}
                  onChange={(e) => {
                    setSearchQuery(e.target.value);
                    setVisibleLimit(60);
                  }}
                  placeholder="Cari nama file..."
                  className="w-full pl-8 pr-7 py-1.5 rounded-lg bg-[#09090B] border border-[#27272A] text-[12px] text-[#F4F4F5] focus:outline-none focus:border-[#22D3EE]"
                />
                {searchQuery && (
                  <button
                    type="button"
                    onClick={() => setSearchQuery('')}
                    className="absolute right-2 top-1/2 -translate-y-1/2 text-[#71717A] hover:text-[#F4F4F5]"
                  >
                    <X className="w-3 h-3" />
                  </button>
                )}
              </div>
              <select
                value={sortBy}
                onChange={(e) => setSortBy(e.target.value as WorkspaceSortBy)}
                className="px-2.5 py-1.5 rounded-lg bg-[#09090B] border border-[#27272A] text-[11.5px] text-[#F4F4F5] focus:outline-none focus:border-[#22D3EE]"
              >
                <option value="import_desc">Urut: Terbaru</option>
                <option value="import_asc">Urut: Terlama</option>
                <option value="name_asc">Urut: Nama A–Z</option>
                <option value="name_desc">Urut: Nama Z–A</option>
                <option value="rating_desc">Urut: Bintang Tertinggi</option>
                <option value="edited_first">Urut: Sudah Diedit</option>
              </select>
              {availableDates.length > 0 && (
                <div className="relative flex items-center">
                  <Calendar className="w-3.5 h-3.5 text-[#22D3EE] absolute left-2 pointer-events-none" />
                  <select
                    value={dateFilter}
                    onChange={(e) => {
                      setDateFilter(e.target.value);
                      setVisibleLimit(60);
                    }}
                    className="pl-7 pr-2.5 py-1.5 rounded-lg bg-[#09090B] border border-[#27272A] text-[11.5px] text-[#F4F4F5] focus:outline-none focus:border-[#22D3EE]"
                  >
                    <option value="">Semua Hari</option>
                    {availableDates.map((d) => (
                      <option key={d} value={d}>{d}</option>
                    ))}
                  </select>
                </div>
              )}
              <button
                type="button"
                onClick={() => {
                  if (filteredIndexed.length > 0) {
                    setCullingIndex(0);
                    setCullingOpen(true);
                  }
                }}
                className="flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-[#082F38] border border-[#22D3EE]/50 text-[#22D3EE] text-[11.5px] font-semibold hover:bg-[#0c4350] whitespace-nowrap"
              >
                <Play className="w-3 h-3" />
                Sortir Cepat
              </button>
              <div className="flex items-center gap-1 overflow-x-auto br-scroll">
                {filterChips.map((chip) => (
                  <button
                    key={chip.id}
                    type="button"
                    onClick={() => {
                      setWorkspaceFilter(chip.id);
                      setVisibleLimit(60);
                    }}
                    className={`px-2.5 py-1 rounded-full text-[11px] font-medium border transition-colors whitespace-nowrap ${
                      workspaceFilter === chip.id
                        ? 'bg-[#082F38] border-[#22D3EE] text-[#22D3EE]'
                        : 'bg-[#18181B] border-[#27272A] text-[#A1A1AA] hover:text-[#F4F4F5]'
                    }`}
                  >
                    {chip.label}
                  </button>
                ))}
              </div>
            </div>
          )}
          {isAnalyzingCulling && (
            <div className="flex items-center justify-between gap-2 text-[11px] text-[#22D3EE] font-mono">
              <span className="animate-pulse">{cullingProgressText}</span>
              <button
                type="button"
                onClick={() => { cullingCancelRef.current = true; }}
                className="px-2 py-0.5 rounded border border-[#EF4444]/60 text-[#FCA5A5] text-[10px] hover:bg-[#450A0A]"
              >
                Batal
              </button>
            </div>
          )}
        </div>

        {/* Grid Foto Cepat dengan Windowed Rendering (ringan untuk 1.500–5.000+ foto) */}
        <div
          className="flex-1 overflow-y-auto br-scroll p-3 sm:p-5"
          onScroll={(e) => {
            const el = e.currentTarget;
            if (el.scrollHeight - el.scrollTop - el.clientHeight < 420 && visibleLimit < filteredIndexed.length) {
              setVisibleLimit((lim) => Math.min(filteredIndexed.length, lim + 60));
            }
          }}
        >
          {photos.length === 0 ? (
            <div className="h-full min-h-[340px] flex flex-col items-center justify-center text-center max-w-md mx-auto">
              <div className="w-14 h-14 rounded-2xl bg-[#121215] border border-[#27272A] flex items-center justify-center mb-4">
                <FolderPlus className="w-6 h-6 text-[#22D3EE]" />
              </div>
              <h2 className="text-[18px] font-semibold text-[#F4F4F5]">Ruang Kerja Masih Kosong</h2>
              <p className="text-[13px] text-[#A1A1AA] mt-2 leading-relaxed">
                Mendukung 1.500–5.000+ foto per sesi tanpa menyalin file asli. Pilih foto atau impor 1 folder penuh sekaligus.
              </p>
              <div className="mt-5 flex flex-wrap items-center justify-center gap-2.5">
                <label className="inline-flex items-center gap-2 px-5 py-2.5 rounded-lg bg-[#22D3EE] hover:bg-[#67E8F9] text-[#09090B] text-[13px] font-bold cursor-pointer transition-colors">
                  <FolderPlus className="w-4 h-4" />
                  <span>+ Impor Foto</span>
                  <input type="file" accept="image/*" multiple className="hidden" onChange={handleImportPhotos} />
                </label>
                <label className="inline-flex items-center gap-2 px-4 py-2.5 rounded-lg bg-[#082F38] border border-[#22D3EE]/50 text-[#22D3EE] text-[13px] font-semibold cursor-pointer hover:bg-[#0c4350]">
                  <FolderPlus className="w-4 h-4" />
                  <span>Impor Folder</span>
                  <input
                    type="file"
                    webkitdirectory=""
                    multiple
                    className="hidden"
                    onChange={handleImportPhotos}
                  />
                </label>
              </div>
            </div>
          ) : filteredIndexed.length === 0 ? (
            <div className="py-20 text-center text-[13px] text-[#A1A1AA]">
              Tidak ada foto yang cocok dengan pencarian atau filter saat ini.
            </div>
          ) : (
            <div className="max-w-7xl mx-auto space-y-4">
              <div className={`grid ${gridClass}`}>
                {visibleItems.map(({ photo, idx }) => {
                  const edited = hasEditChanges(photo.editState);
                  const isRejected = photo.flag === 'reject';
                  return (
                    <div
                      key={photo.id}
                      onClick={() => {
                        if (selectionMode) {
                          setPhotos((prev) =>
                            prev.map((p, i) => (i === idx ? { ...p, selectedInWorkspace: !p.selectedInWorkspace } : p))
                          );
                        } else {
                          setActiveIndex(idx);
                          setRoute('editor');
                        }
                      }}
                      className={`group relative aspect-[4/3] rounded-xl overflow-hidden border bg-[#121215] cursor-pointer transition-all ${
                        photo.selectedInWorkspace
                          ? 'border-[#22D3EE] ring-2 ring-[#22D3EE]/40'
                          : 'border-[#27272A] hover:border-[#3F3F46]'
                      }`}
                    >
                      <img
                        src={photo.src}
                        alt={photo.name}
                        loading="lazy"
                        decoding="async"
                        referrerPolicy="no-referrer"
                        className={`w-full h-full ${gridFitMode === 'fit' ? 'object-contain bg-[#09090B]' : 'object-cover'} transition-transform duration-200 group-hover:scale-[1.02] ${
                          isRejected ? 'opacity-40 grayscale-[40%]' : ''
                        }`}
                      />
                      <div className="absolute inset-x-0 bottom-0 bg-gradient-to-t from-black/85 via-black/35 to-transparent p-2 flex items-end justify-between gap-1.5">
                        <span className="text-[10.5px] font-mono text-[#F4F4F5] truncate">{photo.name}</span>
                        <div className="shrink-0 flex items-center gap-1">
                          {edited && <Sliders className="w-3 h-3 text-[#22D3EE]" />}
                          {photo.flag === 'pick' && <Flag className="w-3 h-3 text-[#4ADE80]" />}
                          {photo.flag === 'reject' && <X className="w-3 h-3 text-[#EF4444]" />}
                          {(photo.rating ?? 0) > 0 && (
                            <span className="text-[10px] font-bold text-[#FACC15] tabular-nums">{photo.rating}★</span>
                          )}
                        </div>
                      </div>
                      {(photo.isBlurry || photo.isSubjectCropped) && (
                        <div className="absolute top-2 right-2 flex items-center gap-1 px-1.5 py-0.5 rounded bg-amber-950/90 border border-amber-500/60 text-[9.5px] font-semibold text-amber-200 pointer-events-none">
                          <AlertTriangle className="w-2.5 h-2.5 text-amber-400" />
                          <span>{photo.isBlurry ? 'Buram' : 'Potong'}</span>
                        </div>
                      )}
                      {!selectionMode && gridDensity <= 4 && (
                        <div className="absolute top-2 left-2 opacity-0 group-hover:opacity-100 transition-opacity flex items-center gap-1 bg-[#09090B]/80 rounded-md px-1 py-0.5 border border-[#27272A]">
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              setPhotos((prev) =>
                                prev.map((p, i) => (i === idx ? { ...p, flag: p.flag === 'pick' ? 'none' : 'pick' } : p))
                              );
                            }}
                            className={`p-0.5 rounded ${photo.flag === 'pick' ? 'text-[#4ADE80]' : 'text-[#A1A1AA] hover:text-[#4ADE80]'}`}
                            title="Pick (P)"
                          >
                            <Flag className="w-3 h-3" />
                          </button>
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              setPhotos((prev) =>
                                prev.map((p, i) => (i === idx ? { ...p, rating: (p.rating ?? 0) >= 5 ? 0 : (p.rating ?? 0) + 1 } : p))
                              );
                            }}
                            className={`p-0.5 rounded ${(photo.rating ?? 0) > 0 ? 'text-[#FACC15]' : 'text-[#A1A1AA] hover:text-[#FACC15]'}`}
                            title="Tambah Bintang"
                          >
                            <Star className="w-3 h-3" />
                          </button>
                        </div>
                      )}
                      {selectionMode && (
                        <div
                          className={`absolute top-2 right-2 w-5 h-5 rounded-full flex items-center justify-center border transition-colors ${
                            photo.selectedInWorkspace
                              ? 'bg-[#22D3EE] border-[#22D3EE] text-[#09090B]'
                              : 'bg-[#09090B]/75 border-[#F4F4F5]/70 text-transparent'
                          }`}
                        >
                          <Check className="w-3 h-3 stroke-[3]" />
                        </div>
                      )}
                    </div>
                  );
                })}
              </div>
              {visibleLimit < filteredIndexed.length && (
                <div className="flex justify-center pt-2">
                  <button
                    type="button"
                    onClick={() => setVisibleLimit((lim) => lim + 60)}
                    className="px-4 py-2 rounded-lg border border-[#27272A] bg-[#18181B] text-[12px] text-[#22D3EE] hover:border-[#22D3EE]"
                  >
                    Muat Lebih Banyak ({filteredIndexed.length - visibleLimit} foto tersisa)
                  </button>
                </div>
              )}
            </div>
          )}
        </div>

        {/* Bilah Aksi Bawah saat Mode Pilih Banyak aktif */}
        {selectionMode && (
          <div className="shrink-0 border-t border-[#27272A] bg-[#18181B] px-4 sm:px-6 py-3 flex flex-wrap items-center justify-between gap-2.5">
            <div className="flex items-center gap-2">
              <span className="text-[12px] font-medium text-[#F4F4F5] tabular-nums">{selectedCount} dipilih</span>
              <button
                type="button"
                disabled={selectedCount === 0}
                onClick={() => {
                  setPhotos((prev) => prev.map((p) => (p.selectedInWorkspace ? { ...p, flag: 'pick' } : p)));
                  showToast(`Pick diterapkan ke ${selectedCount} foto`);
                }}
                className="px-2.5 py-1 rounded-md border border-[#27272A] bg-[#121215] text-[11px] text-[#4ADE80] disabled:opacity-40"
              >
                Pick
              </button>
              <button
                type="button"
                disabled={selectedCount === 0}
                onClick={() => {
                  setPhotos((prev) => prev.map((p) => (p.selectedInWorkspace ? { ...p, flag: 'reject' } : p)));
                  showToast(`Tolak diterapkan ke ${selectedCount} foto`);
                }}
                className="px-2.5 py-1 rounded-md border border-[#27272A] bg-[#121215] text-[11px] text-[#EF4444] disabled:opacity-40"
              >
                Tolak
              </button>
              <button
                type="button"
                disabled={selectedCount === 0}
                onClick={() => {
                  setPhotos((prev) => prev.map((p) => (p.selectedInWorkspace ? { ...p, rating: 5 } : p)));
                  showToast(`5★ diterapkan ke ${selectedCount} foto`);
                }}
                className="px-2.5 py-1 rounded-md border border-[#27272A] bg-[#121215] text-[11px] text-[#FACC15] disabled:opacity-40"
              >
                5★
              </button>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                disabled={selectedCount === 0}
                onClick={handlePasteToSelectedWorkspace}
                className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-[#27272A] bg-[#121215] hover:border-[#22D3EE] disabled:opacity-40 text-[12px] font-medium text-[#F4F4F5] whitespace-nowrap"
              >
                <ClipboardPaste className="w-3.5 h-3.5" />
                Tempel
              </button>
              <button
                type="button"
                disabled={selectedCount === 0}
                onClick={() => {
                  setExportTargetMode('selected');
                  setExportBatchMode(true);
                  setExportOpen(true);
                }}
                className="flex items-center gap-1.5 px-4 py-1.5 rounded-lg bg-[#22D3EE] hover:bg-[#67E8F9] disabled:opacity-40 text-[#09090B] text-[12px] font-bold whitespace-nowrap"
              >
                <Download className="w-3.5 h-3.5" />
                Ekspor ({selectedCount})
              </button>
              <button
                type="button"
                disabled={selectedCount === 0}
                onClick={() => {
                  setPhotos((prev) => prev.filter((p) => !p.selectedInWorkspace));
                  setSelectionMode(false);
                  setActiveIndex(0);
                  showToast('Foto dikeluarkan dari daftar (file asli aman)');
                }}
                className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-[#27272A] bg-[#121215] hover:border-[#EF4444] disabled:opacity-40 text-[12px] font-medium text-[#EF4444] whitespace-nowrap"
              >
                <Trash2 className="w-3.5 h-3.5" />
                Keluarkan
              </button>
            </div>
          </div>
        )}

        {toast && (
          <div className="absolute top-16 left-1/2 -translate-x-1/2 z-40 px-4 py-1.5 rounded-lg bg-[#18181B]/95 border border-[#22D3EE]/50 text-[12px] text-[#F4F4F5] shadow-lg whitespace-nowrap">
            {toast}
          </div>
        )}

        {confirmPurgeRejected && (
          <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
            <div className="w-full max-w-sm rounded-2xl border border-[#27272A] bg-[#18181B] p-5 space-y-4">
              <h3 className="text-[16px] font-semibold text-[#F4F4F5]">Keluarkan Foto Ditolak?</h3>
              <p className="text-[12.5px] text-[#A1A1AA] leading-relaxed">
                {rejectedCount} foto berstatus Tolak akan dikeluarkan dari sesi Ruang Kerja ini. File asli di galeri perangkat tetap aman.
              </p>
              <div className="flex justify-end gap-2">
                <button
                  type="button"
                  onClick={() => setConfirmPurgeRejected(false)}
                  className="px-3.5 py-1.5 rounded-lg border border-[#27272A] text-[12px] text-[#A1A1AA] hover:text-[#F4F4F5]"
                >
                  Batal
                </button>
                <button
                  type="button"
                  onClick={() => {
                    const count = rejectedCount;
                    setConfirmPurgeRejected(false);
                    setPhotos((prev) => prev.filter((p) => p.flag !== 'reject'));
                    setActiveIndex(0);
                    showToast(`${count} foto ditolak dikeluarkan (file asli aman)`);
                  }}
                  className="px-3.5 py-1.5 rounded-lg bg-amber-500 text-[#09090B] text-[12px] font-bold"
                >
                  Keluarkan ({rejectedCount})
                </button>
              </div>
            </div>
          </div>
        )}

        {confirmClearWorkspace && (
          <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
            <div className="w-full max-w-sm rounded-2xl border border-[#27272A] bg-[#18181B] p-5 space-y-4">
              <h3 className="text-[16px] font-semibold text-[#F4F4F5]">Bersihkan Ruang Kerja?</h3>
              <p className="text-[12.5px] text-[#A1A1AA] leading-relaxed">
                Daftar {photos.length} foto beserta draft edit sementara akan dikosongkan. File asli di perangkat tetap aman.
              </p>
              <div className="flex justify-end gap-2">
                <button
                  type="button"
                  onClick={() => setConfirmClearWorkspace(false)}
                  className="px-3.5 py-1.5 rounded-lg border border-[#27272A] text-[12px] text-[#A1A1AA] hover:text-[#F4F4F5]"
                >
                  Batal
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setConfirmClearWorkspace(false);
                    setPhotos([]);
                    setSelectionMode(false);
                    localStorage.removeItem(DRAFT_KEY);
                    showToast('Ruang kerja dibersihkan');
                  }}
                  className="px-3.5 py-1.5 rounded-lg bg-[#EF4444] text-white text-[12px] font-semibold"
                >
                  Bersihkan
                </button>
              </div>
            </div>
          </div>
        )}

        {/* Mode Seleksi Cepat (Culling Mode) Layar Penuh */}
        {cullingOpen && filteredIndexed.length > 0 && (() => {
          const safeIdx = Math.max(0, Math.min(filteredIndexed.length - 1, cullingIndex));
          const { photo: cp, idx: origIdx } = filteredIndexed[safeIdx];
          return (
            <div className="fixed inset-0 z-50 bg-[#09090B] flex flex-col">
              <div className="px-4 py-2.5 border-b border-[#27272A] bg-[#121215] flex items-center justify-between gap-3">
                <div className="min-w-0">
                  <div className="text-[14px] font-semibold text-[#F4F4F5] truncate">{cp.name}</div>
                  <div className="text-[11px] text-[#A1A1AA] font-mono tabular-nums">
                    {safeIdx + 1} / {filteredIndexed.length} · Skor Tajam: {cp.sharpnessScore ?? '–'}
                  </div>
                </div>
                <div className="flex items-center gap-2 shrink-0">
                  <button
                    type="button"
                    onClick={() => {
                      setCullingOpen(false);
                      setActiveIndex(origIdx);
                      setRoute('editor');
                    }}
                    className="px-3 py-1.5 rounded-lg bg-[#22D3EE] text-[#09090B] text-[12px] font-bold"
                  >
                    Edit Foto
                  </button>
                  <button
                    type="button"
                    onClick={() => setCullingOpen(false)}
                    className="p-1.5 rounded-lg border border-[#27272A] text-[#A1A1AA] hover:text-[#F4F4F5]"
                    aria-label="Tutup sortir"
                  >
                    <X className="w-4 h-4" />
                  </button>
                </div>
              </div>
              <div
                className="flex-1 relative flex items-center justify-center p-4 min-h-0 touch-none select-none overflow-hidden"
                onPointerDown={(e) => {
                  cullingSwipeStartRef.current = { x: e.clientX, y: e.clientY };
                  setCullingSwipeDelta({ x: 0, y: 0 });
                }}
                onPointerMove={(e) => {
                  if (!cullingSwipeStartRef.current) return;
                  setCullingSwipeDelta({
                    x: e.clientX - cullingSwipeStartRef.current.x,
                    y: e.clientY - cullingSwipeStartRef.current.y,
                  });
                }}
                onPointerUp={(e) => {
                  const start = cullingSwipeStartRef.current;
                  cullingSwipeStartRef.current = null;
                  setCullingSwipeDelta(null);
                  if (!start) return;
                  const dx = e.clientX - start.x;
                  const dy = e.clientY - start.y;
                  if (Math.abs(dx) > 70 && Math.abs(dx) > Math.abs(dy)) {
                    if (dx < 0) setCullingIndex((i) => Math.min(filteredIndexed.length - 1, i + 1));
                    else setCullingIndex((i) => Math.max(0, i - 1));
                  } else if (Math.abs(dy) > 70 && Math.abs(dy) > Math.abs(dx)) {
                    if (dy < 0) {
                      setPhotos((prev) =>
                        prev.map((p, i) => (i === origIdx ? { ...p, flag: 'pick' } : p))
                      );
                      showToast(`Pick: ${cp.name}`);
                    } else {
                      setPhotos((prev) =>
                        prev.map((p, i) => (i === origIdx ? { ...p, flag: 'reject' } : p))
                      );
                      showToast(`Ditolak: ${cp.name}`);
                    }
                  }
                }}
                onPointerCancel={() => {
                  cullingSwipeStartRef.current = null;
                  setCullingSwipeDelta(null);
                }}
              >
                <img
                  src={cp.src}
                  alt={cp.name}
                  draggable={false}
                  referrerPolicy="no-referrer"
                  style={
                    cullingSwipeDelta
                      ? { transform: `translate(${cullingSwipeDelta.x * 0.28}px, ${cullingSwipeDelta.y * 0.28}px)` }
                      : undefined
                  }
                  className="max-w-full max-h-full object-contain rounded-lg transition-transform duration-75"
                />
                {cullingSwipeDelta && (Math.abs(cullingSwipeDelta.x) > 32 || Math.abs(cullingSwipeDelta.y) > 32) && (() => {
                  const isHoriz = Math.abs(cullingSwipeDelta.x) >= Math.abs(cullingSwipeDelta.y);
                  const hint = isHoriz
                    ? cullingSwipeDelta.x < 0 ? 'Berikutnya →' : '← Sebelumnya'
                    : cullingSwipeDelta.y < 0 ? '↑ Pick' : '↓ Tolak';
                  const colorCls = !isHoriz && cullingSwipeDelta.y < 0
                    ? 'border-emerald-500 text-emerald-300 bg-emerald-950/90'
                    : !isHoriz && cullingSwipeDelta.y > 0
                      ? 'border-red-500 text-red-300 bg-red-950/90'
                      : 'border-[#22D3EE] text-[#22D3EE] bg-[#082F38]/90';
                  return (
                    <div className={`absolute bottom-6 left-1/2 -translate-x-1/2 px-3.5 py-1 rounded-full border text-[12px] font-bold pointer-events-none ${colorCls}`}>
                      {hint}
                    </div>
                  );
                })()}
                {(cp.isBlurry || cp.isSubjectCropped) && (
                  <div className="absolute top-4 left-4 flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-amber-950/90 border border-amber-500/60 text-[11.5px] font-medium text-amber-200 pointer-events-none">
                    <AlertTriangle className="w-3.5 h-3.5 text-amber-400" />
                    <span>
                      {cp.isBlurry ? 'Terdeteksi Buram' : ''}
                      {cp.isBlurry && cp.isSubjectCropped ? ' · ' : ''}
                      {cp.isSubjectCropped ? `Objek Terpotong (${(cp.croppedEdges ?? []).join('/')})` : ''}
                    </span>
                  </div>
                )}
                <button
                  type="button"
                  onClick={() => setCullingIndex((i) => Math.max(0, i - 1))}
                  className="absolute left-3 top-1/2 -translate-y-1/2 p-2.5 rounded-full bg-[#09090B]/80 border border-[#27272A] text-[#F4F4F5] hover:border-[#22D3EE]"
                >
                  <ChevronLeft className="w-5 h-5" />
                </button>
                <button
                  type="button"
                  onClick={() => setCullingIndex((i) => Math.min(filteredIndexed.length - 1, i + 1))}
                  className="absolute right-3 top-1/2 -translate-y-1/2 p-2.5 rounded-full bg-[#09090B]/80 border border-[#27272A] text-[#F4F4F5] hover:border-[#22D3EE]"
                >
                  <ChevronRight className="w-5 h-5" />
                </button>
              </div>
              <div className="px-4 py-3 border-t border-[#27272A] bg-[#121215] flex flex-wrap items-center justify-center gap-3">
                <button
                  type="button"
                  onClick={() =>
                    setPhotos((prev) =>
                      prev.map((p, i) => (i === origIdx ? { ...p, flag: p.flag === 'pick' ? 'none' : 'pick' } : p))
                    )
                  }
                  className={`flex items-center gap-1.5 px-3.5 py-1.5 rounded-lg border text-[12px] font-medium ${
                    cp.flag === 'pick'
                      ? 'bg-emerald-950 border-emerald-500 text-emerald-300'
                      : 'bg-[#18181B] border-[#27272A] text-[#A1A1AA] hover:text-[#F4F4F5]'
                  }`}
                >
                  <Flag className="w-3.5 h-3.5" />
                  Pick (P)
                </button>
                <button
                  type="button"
                  onClick={() =>
                    setPhotos((prev) =>
                      prev.map((p, i) => (i === origIdx ? { ...p, flag: p.flag === 'reject' ? 'none' : 'reject' } : p))
                    )
                  }
                  className={`flex items-center gap-1.5 px-3.5 py-1.5 rounded-lg border text-[12px] font-medium ${
                    cp.flag === 'reject'
                      ? 'bg-red-950 border-red-500 text-red-300'
                      : 'bg-[#18181B] border-[#27272A] text-[#A1A1AA] hover:text-[#F4F4F5]'
                  }`}
                >
                  <X className="w-3.5 h-3.5" />
                  Tolak (X)
                </button>
                <div className="flex items-center gap-1 px-2">
                  {[1, 2, 3, 4, 5].map((star) => (
                    <button
                      key={star}
                      type="button"
                      onClick={() =>
                        setPhotos((prev) =>
                          prev.map((p, i) => (i === origIdx ? { ...p, rating: p.rating === star ? 0 : star } : p))
                        )
                      }
                      className={`text-[20px] leading-none px-0.5 ${(cp.rating ?? 0) >= star ? 'text-[#FACC15]' : 'text-[#3F3F46] hover:text-[#FACC15]/70'}`}
                    >
                      ★
                    </button>
                  ))}
                </div>
              </div>
            </div>
          );
        })()}

        <input
          ref={restoreInputRef}
          type="file"
          accept="application/json"
          className="hidden"
          onChange={handleRestoreFile}
        />

        <SettingsModal
          open={settingsOpen}
          settings={appSettings}
          activeLutName={activeLut?.name ?? null}
          onChange={(next) => {
            setAppSettings(next);
            setExportSettings((prev) => ({ ...prev, colorSpace: next.colorSpace }));
          }}
          onBackupAll={handleBackupAll}
          onRestoreBackup={() => restoreInputRef.current?.click()}
          onClearCache={() => {
            inpaintedSrcMapRef.current = {};
            setPresetThumbs({});
            showToast('Cache pratinjau lokal dibersihkan');
          }}
          onClose={() => setSettingsOpen(false)}
        />

        <ExportModal
          open={exportOpen}
          isBatchMode={true}
          batchLabel={exportTargetMode === 'picked' ? 'Ekspor Pick' : 'Ekspor Terpilih'}
          photoCount={exportTargetMode === 'picked' ? pickedCount : selectedCount}
          settings={exportSettings}
          isExporting={isExporting}
          isPaused={isExportPaused}
          progressText={exportProgress}
          onChange={setExportSettings}
          onStartExport={handleStartExport}
          onTogglePause={handleToggleExportPause}
          onCancelExport={handleCancelExport}
          onClose={() => setExportOpen(false)}
        />
      </div>
    );
  }

  /* ============================================================================
   * 2. LAYAR EDITOR PENUH — EKSPOR SATUAN (1 FOTO AKTIF)
   * ========================================================================== */
  if (!activePhoto) {
    return null;
  }

  return (
    <div className="flex-1 flex flex-col min-h-0 bg-[#09090B]">
      <canvas ref={eraseMaskCanvasRef} className="hidden" />

      {/* Bilah Alat Editor Bersih (5 Kontrol Inti + Menu •••) */}
      <div className="flex items-center justify-between gap-2 px-3 sm:px-4 h-12 border-b border-[#27272A] bg-[#121215]/95 shrink-0">
        <div className="flex items-center gap-1">
          <button
            type="button"
            onClick={() => setRoute('workspace')}
            className="flex items-center gap-1.5 px-2.5 py-1.5 rounded-md text-[12px] font-medium text-[#F4F4F5] hover:bg-[#18181B] whitespace-nowrap transition-colors"
            title="Kembali ke Ruang Kerja"
          >
            <ArrowLeft className="w-4 h-4 text-[#22D3EE]" />
            <span className="hidden sm:inline">Ruang Kerja</span>
          </button>
          <span className="h-4 w-px bg-[#27272A] mx-1" />
          <button
            type="button"
            onClick={handleUndo}
            disabled={activePhoto.undoStack.length === 0}
            className="p-1.5 rounded-md text-[#A1A1AA] hover:text-[#F4F4F5] hover:bg-[#18181B] disabled:opacity-35"
            title="Urungkan"
          >
            <Undo2 className="w-4 h-4" />
          </button>
          <button
            type="button"
            onClick={handleRedo}
            disabled={activePhoto.redoStack.length === 0}
            className="p-1.5 rounded-md text-[#A1A1AA] hover:text-[#F4F4F5] hover:bg-[#18181B] disabled:opacity-35"
            title="Ulangi"
          >
            <Redo2 className="w-4 h-4" />
          </button>
        </div>

        <div className="flex items-center gap-1.5 shrink-0">
          <div className="relative">
            <button
              type="button"
              onClick={() => setEditorMenuOpen((v) => !v)}
              className="p-1.5 rounded-md text-[#A1A1AA] hover:text-[#F4F4F5] hover:bg-[#18181B]"
              title="Menu Lainnya"
            >
              <MoreVertical className="w-4 h-4" />
            </button>
            {editorMenuOpen && (
              <>
                <div className="fixed inset-0 z-30" onClick={() => setEditorMenuOpen(false)} />
                <div className="absolute right-0 mt-1.5 w-56 z-40 rounded-xl border border-[#27272A] bg-[#18181B] shadow-2xl py-1.5 text-[12px]">
                  <button type="button" onClick={() => { setEditorMenuOpen(false); setSyncModal('copy'); }} className="w-full flex items-center gap-2.5 px-3 py-2 text-[#F4F4F5] hover:bg-[#27272A]/60 text-left">
                    <ClipboardCopy className="w-3.5 h-3.5 text-[#A1A1AA]" />
                    <span>Salin Setelan</span>
                  </button>
                  <button type="button" onClick={() => { setEditorMenuOpen(false); handlePasteToActive(); }} className="w-full flex items-center gap-2.5 px-3 py-2 text-[#F4F4F5] hover:bg-[#27272A]/60 text-left">
                    <ClipboardPaste className="w-3.5 h-3.5 text-[#A1A1AA]" />
                    <span>Tempel Setelan</span>
                  </button>
                  <button type="button" onClick={() => { setEditorMenuOpen(false); setSyncModal('sync'); }} className="w-full flex items-center gap-2.5 px-3 py-2 text-[#F4F4F5] hover:bg-[#27272A]/60 text-left">
                    <Share2 className="w-3.5 h-3.5 text-[#22D3EE]" />
                    <span>Sinkronkan Semua</span>
                  </button>
                  <div className="my-1 border-t border-[#27272A]" />
                  <button type="button" onClick={() => { setEditorMenuOpen(false); setFilmstripOpen((v) => !v); }} className="w-full flex items-center gap-2.5 px-3 py-2 text-[#F4F4F5] hover:bg-[#27272A]/60 text-left">
                    {filmstripOpen ? <ChevronDown className="w-3.5 h-3.5 text-[#22D3EE]" /> : <ChevronUp className="w-3.5 h-3.5 text-[#A1A1AA]" />}
                    <span>{filmstripOpen ? 'Sembunyikan Filmstrip' : 'Tampilkan Filmstrip'}</span>
                  </button>
                  <button type="button" onClick={() => { setEditorMenuOpen(false); setHistoryOpen(true); }} className="w-full flex items-center gap-2.5 px-3 py-2 text-[#F4F4F5] hover:bg-[#27272A]/60 text-left">
                    <History className="w-3.5 h-3.5 text-[#A1A1AA]" />
                    <span>Riwayat Perubahan</span>
                  </button>
                  <button type="button" onClick={() => { setEditorMenuOpen(false); setShowHistogram((v) => !v); }} className="w-full flex items-center gap-2.5 px-3 py-2 text-[#F4F4F5] hover:bg-[#27272A]/60 text-left">
                    <BarChart3 className={`w-3.5 h-3.5 ${showHistogram ? 'text-[#22D3EE]' : 'text-[#A1A1AA]'}`} />
                    <span>{showHistogram ? 'Sembunyikan Histogram' : 'Tampilkan Histogram'}</span>
                  </button>
                  <button type="button" onClick={() => { setEditorMenuOpen(false); setPhonePreview((v) => !v); }} className="hidden md:flex w-full items-center gap-2.5 px-3 py-2 text-[#F4F4F5] hover:bg-[#27272A]/60 text-left">
                    <Smartphone className={`w-3.5 h-3.5 ${phonePreview ? 'text-[#22D3EE]' : 'text-[#A1A1AA]'}`} />
                    <span>{phonePreview ? 'Matikan Pratinjau 20:9' : 'Pratinjau 20:9'}</span>
                  </button>
                  <div className="my-1 border-t border-[#27272A]" />
                  <button type="button" onClick={() => { setEditorMenuOpen(false); setPhotos((prev) => prev.map((p, i) => (i === activeIndex ? { ...p, flag: p.flag === 'pick' ? 'none' : 'pick' } : p))); showToast('Status Pick diperbarui'); }} className="w-full flex items-center gap-2.5 px-3 py-2 text-[#4ADE80] hover:bg-[#27272A]/60 text-left">
                    <Flag className="w-3.5 h-3.5" />
                    <span>Tandai Pilihan (P)</span>
                  </button>
                  <button type="button" onClick={() => { setEditorMenuOpen(false); setPhotos((prev) => prev.map((p, i) => (i === activeIndex ? { ...p, rating: p.rating === 5 ? 0 : 5 } : p))); showToast('Rating 5★ diperbarui'); }} className="w-full flex items-center gap-2.5 px-3 py-2 text-[#FACC15] hover:bg-[#27272A]/60 text-left">
                    <Star className="w-3.5 h-3.5" />
                    <span>Beri Rating 5★ (1–5)</span>
                  </button>
                  <button type="button" onClick={() => { setEditorMenuOpen(false); setSettingsOpen(true); }} className="w-full flex items-center gap-2.5 px-3 py-2 text-[#F4F4F5] hover:bg-[#27272A]/60 text-left">
                    <Settings className="w-3.5 h-3.5 text-[#A1A1AA]" />
                    <span>Pengaturan</span>
                  </button>
                  <div className="my-1 border-t border-[#27272A]" />
                  <button type="button" onClick={() => { setEditorMenuOpen(false); setConfirmResetAll(true); }} className="w-full flex items-center gap-2.5 px-3 py-2 text-[#EF4444] hover:bg-[#27272A]/60 text-left">
                    <RotateCcw className="w-3.5 h-3.5" />
                    <span>Reset Semua Setelan</span>
                  </button>
                </div>
              </>
            )}
          </div>
          <button
            type="button"
            onClick={() => {
              setExportBatchMode(false);
              setExportOpen(true);
            }}
            className="flex items-center gap-1.5 px-3.5 py-1.5 rounded-md bg-[#22D3EE] hover:bg-[#67E8F9] text-[#09090B] text-[12px] font-bold transition-colors whitespace-nowrap"
          >
            <Download className="w-3.5 h-3.5" />
            Ekspor
          </button>
        </div>
      </div>

      {confirmResetAll && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <div className="w-full max-w-sm rounded-2xl border border-[#27272A] bg-[#18181B] p-5 space-y-4">
            <h3 className="text-[16px] font-semibold text-[#F4F4F5]">Reset Semua Setelan?</h3>
            <p className="text-[12.5px] text-[#A1A1AA] leading-relaxed">
              Seluruh koreksi cahaya, warna, efek, masking, dan potong pada foto ini akan dikembalikan ke awal.
            </p>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setConfirmResetAll(false)}
                className="px-3.5 py-1.5 rounded-lg border border-[#27272A] text-[12px] text-[#A1A1AA] hover:text-[#F4F4F5]"
              >
                Batal
              </button>
              <button
                type="button"
                onClick={() => {
                  setConfirmResetAll(false);
                  updateEdit(() => createDefaultEditState(), true);
                  setSelectedPresetId(null);
                  setActiveLut(null);
                  showToast('Semua setelan direset ke awal');
                }}
                className="px-3.5 py-1.5 rounded-lg bg-[#EF4444] text-white text-[12px] font-semibold"
              >
                Reset
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Area Utama Editor */}
      <div className="flex-1 flex flex-col lg:flex-row min-h-0 overflow-hidden">
        <div className="flex-1 flex flex-col min-w-0 min-h-0 bg-[#09090B]">
          <div
            className="flex-1 relative flex items-center justify-center overflow-hidden p-3 sm:p-5 select-none"
            onWheel={(e) => {
              if (activeTab === 'heal') return;
              const delta = e.deltaY < 0 ? 1.1 : 0.91;
              if (activeTab === 'crop') {
                updateEdit((p) => ({
                  ...p,
                  crop: {
                    ...p.crop,
                    zoom: Math.max(1, Math.min(5, Number((p.crop.zoom * delta).toFixed(2)))),
                  },
                }));
              } else {
                setZoom((z) => Math.max(1, Math.min(10, z * delta)));
              }
            }}
            onMouseDown={(e) => {
              if (activeTab === 'crop' || activeTab === 'heal') return;
              if (zoom > 1.05 && e.button === 0) {
                setIsPanning(true);
                panStartRef.current = { x: e.clientX, y: e.clientY, px: pan.x, py: pan.y };
              }
            }}
            onMouseMove={(e) => {
              if (!isPanning) return;
              setPan({
                x: panStartRef.current.px + (e.clientX - panStartRef.current.x),
                y: panStartRef.current.py + (e.clientY - panStartRef.current.y),
              });
            }}
            onMouseUp={() => setIsPanning(false)}
            onMouseLeave={() => setIsPanning(false)}
          >
            <div
              className={`relative flex items-center justify-center overflow-hidden transition-all duration-200 ${
                phonePreview
                  ? 'w-[310px] h-[640px] rounded-[28px] border-[6px] border-[#27272A] bg-[#09090B] shadow-2xl p-2'
                  : 'w-full h-full'
              }`}
            >
              <div
                data-crop-surface="true"
                className={`relative max-w-full max-h-full overflow-hidden flex items-center justify-center ${
                  activeTab === 'crop' ? '' : aspectStyle
                }`}
                onDoubleClick={() => {
                  if (activeTab === 'heal' || activeTab === 'crop') return;
                  if (zoom > 1.2) {
                    setZoom(1);
                    setPan({ x: 0, y: 0 });
                  } else {
                    setZoom(2.4);
                  }
                }}
              >
                <div
                  className="relative flex items-center justify-center"
                  style={{
                    transform:
                      activeTab === 'crop'
                        ? `translate(${edit.crop.panX * 35}%, ${edit.crop.panY * 35}%) scale(${edit.crop.zoom}) rotate(${edit.crop.rotationDeg}deg) scaleX(${
                            edit.crop.flipHorizontal ? -1 : 1
                          }) scaleY(${edit.crop.flipVertical ? -1 : 1}) perspective(900px) rotateX(${
                            edit.crop.perspectiveVertical * 0.22
                          }deg) rotateY(${edit.crop.perspectiveHorizontal * 0.22}deg)`
                        : `translate(${pan.x}px, ${pan.y}px) scale(${zoom}) rotate(${edit.crop.rotationDeg}deg) scaleX(${
                            edit.crop.flipHorizontal ? -1 : 1
                          }) scaleY(${edit.crop.flipVertical ? -1 : 1}) perspective(900px) rotateX(${
                            edit.crop.perspectiveVertical * 0.22
                          }deg) rotateY(${edit.crop.perspectiveHorizontal * 0.22}deg)`,
                    clipPath:
                      activeTab !== 'crop' &&
                      (edit.crop.left > 0.002 ||
                        edit.crop.top > 0.002 ||
                        edit.crop.right < 0.998 ||
                        edit.crop.bottom < 0.998)
                        ? `inset(${edit.crop.top * 100}% ${(1 - edit.crop.right) * 100}% ${(1 - edit.crop.bottom) * 100}% ${edit.crop.left * 100}%)`
                        : undefined,
                    transition: isPanning || cropDragRef.current || isDraggingSplit ? 'none' : 'transform 120ms cubic-bezier(0.16, 1, 0.3, 1)',
                  }}
                >
                  <canvas
                    ref={canvasRef}
                    onClick={handleCanvasClick}
                    onPointerDown={(e) => {
                      if (targetColorPickMode && sourceImageDataRef.current) {
                        e.stopPropagation();
                        e.currentTarget.setPointerCapture(e.pointerId);
                        const rect = e.currentTarget.getBoundingClientRect();
                        const nx = Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width));
                        const ny = Math.max(0, Math.min(1, (e.clientY - rect.top) / rect.height));
                        const picked = sampleTargetHslChannel(sourceImageDataRef.current, nx, ny);
                        setHslIndex(picked.channelIndex);
                        captureBeforeDrag();
                        targetDragRef.current = {
                          channelIdx: picked.channelIndex,
                          startY: e.clientY,
                          startSat: edit.colorMixer[picked.channelIndex].saturation,
                          label: picked.label,
                        };
                        showToast(`Geser atas/bawah: Saturasi ${picked.label}`);
                      }
                    }}
                    onPointerMove={(e) => {
                      if (targetDragRef.current) {
                        e.stopPropagation();
                        const { channelIdx, startY, startSat } = targetDragRef.current;
                        const delta = Math.round((startY - e.clientY) * 0.75);
                        const nextSat = Math.max(-100, Math.min(100, startSat + delta));
                        updateEdit((p) => {
                          const m = [...p.colorMixer];
                          m[channelIdx] = { ...m[channelIdx], saturation: nextSat };
                          return { ...p, colorMixer: m };
                        });
                      }
                    }}
                    onPointerUp={() => {
                      if (targetDragRef.current) {
                        commitHistory();
                        targetDragRef.current = null;
                      }
                    }}
                    className={`max-w-full max-h-[62vh] lg:max-h-[70vh] w-auto h-auto block rounded-sm ${
                      tapSelectMode.active || wbPickMode || targetColorPickMode || (activeTab === 'blur' && edit.lensBlur.mode !== 'off')
                        ? 'cursor-crosshair'
                        : zoom > 1.05
                          ? 'cursor-grab'
                          : ''
                    }`}
                  />

                  {/* Split Before/After Overlay */}
                  <canvas
                    ref={beforeCanvasRef}
                    className={`absolute inset-0 w-full h-full pointer-events-none rounded-sm ${
                      splitCompare && !showOriginal && activeTab !== 'heal' && activeTab !== 'crop' ? 'block' : 'hidden'
                    }`}
                    style={{
                      clipPath: `inset(0 ${100 - splitPos}% 0 0)`,
                    }}
                  />

                  {splitCompare && !showOriginal && activeTab !== 'heal' && activeTab !== 'crop' && (
                    <div className="absolute inset-0 pointer-events-none">
                      <div
                        className="absolute top-0 bottom-0 w-0.5 bg-[#22D3EE] shadow-[0_0_12px_rgba(34,211,238,0.65)] pointer-events-auto cursor-ew-resize touch-none"
                        style={{ left: `${splitPos}%`, transform: 'translateX(-50%)' }}
                        onPointerDown={(e) => {
                          e.stopPropagation();
                          e.currentTarget.setPointerCapture(e.pointerId);
                          setIsDraggingSplit(true);
                        }}
                        onPointerMove={(e) => {
                          if (!isDraggingSplit) return;
                          const rect = e.currentTarget.parentElement?.getBoundingClientRect();
                          if (!rect || rect.width <= 0) return;
                          const pct = ((e.clientX - rect.left) / rect.width) * 100;
                          setSplitPos(Math.max(5, Math.min(95, pct)));
                        }}
                        onPointerUp={() => setIsDraggingSplit(false)}
                        onPointerCancel={() => setIsDraggingSplit(false)}
                      >
                        <div className="absolute top-1/2 left-1/2 -translate-x-1/2 -translate-y-1/2 w-7 h-7 rounded-full bg-[#09090B]/90 border-2 border-[#22D3EE] flex items-center justify-center shadow-lg">
                          <SplitSquareHorizontal className="w-3.5 h-3.5 text-[#22D3EE]" />
                        </div>
                      </div>
                      <span className="absolute bottom-2.5 left-2.5 px-2 py-0.5 rounded bg-[#09090B]/80 border border-[#27272A] text-[10px] font-medium text-[#F4F4F5]">
                        Sebelum
                      </span>
                      <span className="absolute bottom-2.5 right-2.5 px-2 py-0.5 rounded bg-[#082F38]/90 border border-[#22D3EE]/40 text-[10px] font-medium text-[#22D3EE]">
                        Sesudah
                      </span>
                    </div>
                  )}

                  {/* OVERLAY HAPUS AI AUTO-GENERATIF (Kuas ACTION_UP & Ketuk Objek) */}
                  {activeTab === 'heal' && (
                    <>
                      <canvas
                        ref={overlayCanvasRef}
                        width={canvasRef.current?.width || 800}
                        height={canvasRef.current?.height || 600}
                        className="absolute inset-0 w-full h-full cursor-crosshair touch-none"
                        onPointerDown={(e) => {
                          if (isInpainting) return;
                          if (healMode === 'tap_object') {
                            handleTapToRemoveObject(e);
                            return;
                          }
                          if (healMode === 'clone_stamp' && sourceImageDataRef.current) {
                            const rect = e.currentTarget.getBoundingClientRect();
                            const sx = Math.max(0, Math.min(sourceImageDataRef.current.width - 1, ((e.clientX - rect.left) / rect.width) * sourceImageDataRef.current.width));
                            const sy = Math.max(0, Math.min(sourceImageDataRef.current.height - 1, ((e.clientY - rect.top) / rect.height) * sourceImageDataRef.current.height));
                            if (clonePickingSource || !cloneSourcePt) {
                              setCloneSourcePt({ x: sx, y: sy });
                              setClonePickingSource(false);
                              showToast('Titik sumber Clone Stamp dipilih — sekarang sapu area tujuan');
                              return;
                            }
                            eraseUndoStackRef.current.push(cloneImageData(sourceImageDataRef.current));
                            if (eraseUndoStackRef.current.length > 12) eraseUndoStackRef.current.shift();
                            setCanUndoErase(true);
                            cloneOffsetRef.current = { dx: cloneSourcePt.x - sx, dy: cloneSourcePt.y - sy };
                            e.currentTarget.setPointerCapture(e.pointerId);
                            setIsErasing(true);
                            const rPx = Math.max(6, eraseBrushSize * (sourceImageDataRef.current.width / Math.max(1, rect.width)));
                            const nextData = applyCloneStampDab(sourceImageDataRef.current, cloneSourcePt.x, cloneSourcePt.y, sx, sy, rPx);
                            sourceImageDataRef.current = nextData;
                            if (activePhoto) inpaintedSrcMapRef.current[activePhoto.id] = nextData;
                            renderFrame();
                            return;
                          }
                          e.currentTarget.setPointerCapture(e.pointerId);
                          setIsErasing(true);
                          drawEraseStrokePoint(e, true);
                        }}
                        onPointerMove={(e) => {
                          if (healMode === 'brush' && isErasing && !isInpainting) {
                            drawEraseStrokePoint(e, false);
                          } else if (healMode === 'clone_stamp' && isErasing && sourceImageDataRef.current && cloneOffsetRef.current) {
                            const rect = e.currentTarget.getBoundingClientRect();
                            const dx = Math.max(0, Math.min(sourceImageDataRef.current.width - 1, ((e.clientX - rect.left) / rect.width) * sourceImageDataRef.current.width));
                            const dy = Math.max(0, Math.min(sourceImageDataRef.current.height - 1, ((e.clientY - rect.top) / rect.height) * sourceImageDataRef.current.height));
                            const sx = dx + cloneOffsetRef.current.dx;
                            const sy = dy + cloneOffsetRef.current.dy;
                            const rPx = Math.max(6, eraseBrushSize * (sourceImageDataRef.current.width / Math.max(1, rect.width)));
                            const nextData = applyCloneStampDab(sourceImageDataRef.current, sx, sy, dx, dy, rPx);
                            sourceImageDataRef.current = nextData;
                            if (activePhoto) inpaintedSrcMapRef.current[activePhoto.id] = nextData;
                            renderFrame();
                          }
                        }}
                        onPointerUp={() => {
                          if (healMode === 'brush' && isErasing) {
                            setIsErasing(false);
                            finishBrushAndAutoErase();
                          } else if (healMode === 'clone_stamp' && isErasing) {
                            setIsErasing(false);
                            cloneOffsetRef.current = null;
                          }
                        }}
                        onPointerCancel={() => {
                          setIsErasing(false);
                          lastBrushPtRef.current = null;
                          cloneOffsetRef.current = null;
                        }}
                      />
                      {healMode === 'clone_stamp' && cloneSourcePt && sourceImageDataRef.current && (
                        <div
                          className="absolute pointer-events-none -translate-x-1/2 -translate-y-1/2 w-6 h-6 rounded-full border-2 border-[#22D3EE] flex items-center justify-center shadow-[0_0_8px_rgba(34,211,238,0.65)]"
                          style={{
                            left: `${(cloneSourcePt.x / sourceImageDataRef.current.width) * 100}%`,
                            top: `${(cloneSourcePt.y / sourceImageDataRef.current.height) * 100}%`,
                          }}
                        >
                          <div className="w-1.5 h-1.5 rounded-full bg-[#22D3EE]" />
                        </div>
                      )}
                      {/* Animasi kilau/loading singkat di atas area coretan atau objek terseleksi */}
                      {isInpainting && activeEraseBounds && (
                        <div
                          className="absolute pointer-events-none rounded-md border border-[#22D3EE] br-ai-shimmer shadow-[0_0_24px_rgba(34,211,238,0.45)] flex items-center justify-center"
                          style={{
                            left: `${activeEraseBounds.left * 100}%`,
                            top: `${activeEraseBounds.top * 100}%`,
                            width: `${Math.max(5, (activeEraseBounds.right - activeEraseBounds.left) * 100)}%`,
                            height: `${Math.max(5, (activeEraseBounds.bottom - activeEraseBounds.top) * 100)}%`,
                          }}
                        >
                          <span className="px-2 py-0.5 rounded-full bg-[#09090B]/80 text-[10px] font-medium text-[#22D3EE] whitespace-nowrap">
                            AI...
                          </span>
                        </div>
                      )}
                    </>
                  )}
                </div>

                {/* OVERLAY POTONG INTERAKTIF (Crop Geser + Zoom Geser + Perspektif 4 Sudut) */}
                {activeTab === 'crop' && (
                  <div className="absolute inset-0 select-none touch-none">
                    {edit.crop.useQuadTransform && edit.crop.quad && (
                      <div
                        className="absolute inset-0 z-30"
                        onPointerMove={(e) => {
                          if (!quadCornerDrag || !edit.crop.quad) return;
                          const rect = e.currentTarget.getBoundingClientRect();
                          const nx = Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width));
                          const ny = Math.max(0, Math.min(1, (e.clientY - rect.top) / rect.height));
                          const q: CornerQuad = { ...edit.crop.quad };
                          if (quadCornerDrag === 'tl') { q.tlX = nx; q.tlY = ny; }
                          if (quadCornerDrag === 'tr') { q.trX = nx; q.trY = ny; }
                          if (quadCornerDrag === 'br') { q.brX = nx; q.brY = ny; }
                          if (quadCornerDrag === 'bl') { q.blX = nx; q.blY = ny; }
                          updateEdit((p) => ({ ...p, crop: { ...p.crop, quad: q } }));
                        }}
                        onPointerUp={() => setQuadCornerDrag(null)}
                        onPointerCancel={() => setQuadCornerDrag(null)}
                      >
                        <svg className="absolute inset-0 w-full h-full pointer-events-none" viewBox="0 0 100 100" preserveAspectRatio="none">
                          <polygon
                            points={`${edit.crop.quad.tlX * 100},${edit.crop.quad.tlY * 100} ${edit.crop.quad.trX * 100},${edit.crop.quad.trY * 100} ${edit.crop.quad.brX * 100},${edit.crop.quad.brY * 100} ${edit.crop.quad.blX * 100},${edit.crop.quad.blY * 100}`}
                            fill="none"
                            stroke="#22D3EE"
                            strokeWidth="0.6"
                            strokeDasharray="2 1"
                          />
                        </svg>
                        {([
                          ['tl', edit.crop.quad.tlX, edit.crop.quad.tlY],
                          ['tr', edit.crop.quad.trX, edit.crop.quad.trY],
                          ['br', edit.crop.quad.brX, edit.crop.quad.brY],
                          ['bl', edit.crop.quad.blX, edit.crop.quad.blY],
                        ] as const).map(([key, x, y]) => (
                          <button
                            key={key}
                            type="button"
                            onPointerDown={(e) => {
                              e.stopPropagation();
                              e.currentTarget.setPointerCapture(e.pointerId);
                              setQuadCornerDrag(key);
                            }}
                            style={{ left: `${x * 100}%`, top: `${y * 100}%` }}
                            className="absolute -translate-x-1/2 -translate-y-1/2 w-6 h-6 rounded-full bg-[#09090B]/90 border-2 border-[#22D3EE] cursor-move shadow-lg"
                            aria-label={`Sudut ${key}`}
                          />
                        ))}
                      </div>
                    )}
                    {/* Scrim gelap di luar bingkai potong */}
                    <div className="absolute bg-black/60 pointer-events-none" style={{ left: 0, right: 0, top: 0, height: `${edit.crop.top * 100}%` }} />
                    <div className="absolute bg-black/60 pointer-events-none" style={{ left: 0, right: 0, bottom: 0, height: `${(1 - edit.crop.bottom) * 100}%` }} />
                    <div className="absolute bg-black/60 pointer-events-none" style={{ left: 0, top: `${edit.crop.top * 100}%`, width: `${edit.crop.left * 100}%`, height: `${(edit.crop.bottom - edit.crop.top) * 100}%` }} />
                    <div className="absolute bg-black/60 pointer-events-none" style={{ right: 0, top: `${edit.crop.top * 100}%`, width: `${(1 - edit.crop.right) * 100}%`, height: `${(edit.crop.bottom - edit.crop.top) * 100}%` }} />

                    {/* Area geser foto (Zoom & Geser) saat mode pan */}
                    {cropInteractMode === 'pan' && (
                      <div
                        className="absolute inset-0 cursor-grab active:cursor-grabbing"
                        onPointerDown={(e) => startCropDrag('pan', e)}
                        onPointerMove={moveCropDrag}
                        onPointerUp={endCropDrag}
                        onPointerCancel={endCropDrag}
                      />
                    )}

                    {/* Bingkai potong utama */}
                    <div
                      className={`absolute border-2 border-[#22D3EE] ${cropInteractMode === 'frame' ? 'cursor-move' : 'pointer-events-none'}`}
                      style={{
                        left: `${edit.crop.left * 100}%`,
                        top: `${edit.crop.top * 100}%`,
                        width: `${(edit.crop.right - edit.crop.left) * 100}%`,
                        height: `${(edit.crop.bottom - edit.crop.top) * 100}%`,
                      }}
                      onPointerDown={cropInteractMode === 'frame' ? (e) => startCropDrag('move', e) : undefined}
                      onPointerMove={cropInteractMode === 'frame' ? moveCropDrag : undefined}
                      onPointerUp={cropInteractMode === 'frame' ? endCropDrag : undefined}
                      onPointerCancel={cropInteractMode === 'frame' ? endCropDrag : undefined}
                    >
                      {/* Rule of Thirds Grid */}
                      <div className="absolute inset-0 pointer-events-none">
                        <div className="absolute top-0 bottom-0 left-1/3 w-px bg-white/35" />
                        <div className="absolute top-0 bottom-0 left-2/3 w-px bg-white/35" />
                        <div className="absolute left-0 right-0 top-1/3 h-px bg-white/35" />
                        <div className="absolute left-0 right-0 top-2/3 h-px bg-white/35" />
                      </div>

                      {/* 4 Corner Handles + 4 Edge Handles (aktif saat mode Geser Kotak) */}
                      {cropInteractMode === 'frame' && (
                        <>
                          {(['nw', 'ne', 'sw', 'se'] as CropHandle[]).map((h) => {
                            const pos =
                              h === 'nw' ? '-top-2 -left-2 cursor-nwse-resize' :
                              h === 'ne' ? '-top-2 -right-2 cursor-nesw-resize' :
                              h === 'sw' ? '-bottom-2 -left-2 cursor-nesw-resize' :
                              '-bottom-2 -right-2 cursor-nwse-resize';
                            return (
                              <div
                                key={h}
                                onPointerDown={(e) => startCropDrag(h, e)}
                                onPointerMove={moveCropDrag}
                                onPointerUp={endCropDrag}
                                onPointerCancel={endCropDrag}
                                className={`absolute w-4 h-4 rounded-sm bg-[#22D3EE] border-2 border-[#09090B] shadow ${pos}`}
                              />
                            );
                          })}
                          <div onPointerDown={(e) => startCropDrag('n', e)} onPointerMove={moveCropDrag} onPointerUp={endCropDrag} className="absolute -top-1.5 left-1/2 -translate-x-1/2 w-8 h-2.5 rounded-full bg-[#22D3EE]/90 cursor-ns-resize" />
                          <div onPointerDown={(e) => startCropDrag('s', e)} onPointerMove={moveCropDrag} onPointerUp={endCropDrag} className="absolute -bottom-1.5 left-1/2 -translate-x-1/2 w-8 h-2.5 rounded-full bg-[#22D3EE]/90 cursor-ns-resize" />
                          <div onPointerDown={(e) => startCropDrag('w', e)} onPointerMove={moveCropDrag} onPointerUp={endCropDrag} className="absolute top-1/2 -translate-y-1/2 -left-1.5 h-8 w-2.5 rounded-full bg-[#22D3EE]/90 cursor-ew-resize" />
                          <div onPointerDown={(e) => startCropDrag('e', e)} onPointerMove={moveCropDrag} onPointerUp={endCropDrag} className="absolute top-1/2 -translate-y-1/2 -right-1.5 h-8 w-2.5 rounded-full bg-[#22D3EE]/90 cursor-ew-resize" />
                        </>
                      )}
                    </div>
                  </div>
                )}
              </div>
            </div>

            {/* Nama File + Tombol Info Foto Ringkas (i) di Pojok Kiri Atas */}
            <div className="absolute top-3 left-3 z-20 flex flex-col items-start gap-1.5 max-w-[60vw]">
              <div className="flex items-center gap-1.5">
                <div className="px-3 py-1 rounded-full bg-[#09090B]/80 border border-[#27272A]/80 backdrop-blur-sm max-w-[48vw]">
                  <span className="block truncate text-[11px] font-mono text-[#F4F4F5]">
                    {activePhoto.name}
                  </span>
                </div>
                <button
                  type="button"
                  onClick={() => setInfoOverlayOpen((v) => !v)}
                  className={`p-1.5 rounded-full border backdrop-blur-sm transition-colors ${
                    infoOverlayOpen
                      ? 'bg-[#082F38] border-[#22D3EE] text-[#22D3EE]'
                      : 'bg-[#09090B]/80 border-[#27272A]/80 text-[#A1A1AA] hover:text-[#F4F4F5]'
                  }`}
                  title="Info Foto Ringkas (EXIF)"
                  aria-label="Tampilkan info foto"
                >
                  <Info className="w-3.5 h-3.5" />
                </button>
              </div>
              {infoOverlayOpen && (() => {
                const info = parseQuickExifInfo(
                  activePhoto.exif,
                  activePhoto.dimensions,
                  activePhoto.fileSizeBytes,
                  activePhoto.capturedDate
                );
                return (
                  <div className="w-60 rounded-xl bg-[#09090B]/92 border border-[#27272A] backdrop-blur-md p-3 text-[11px] shadow-2xl space-y-1.5">
                    <div className="flex items-center justify-between gap-2 border-b border-[#27272A] pb-1">
                      <span className="font-semibold text-[#F4F4F5] truncate">{info.camera}</span>
                      <button type="button" onClick={() => setInfoOverlayOpen(false)} className="text-[#71717A] hover:text-[#F4F4F5]">
                        <X className="w-3 h-3" />
                      </button>
                    </div>
                    <div className="grid grid-cols-2 gap-x-2 gap-y-1 font-mono text-[10.5px]">
                      <span className="text-[#A1A1AA]">Shutter</span>
                      <span className="text-[#F4F4F5] text-right">{info.shutter}</span>
                      <span className="text-[#A1A1AA]">Aperture</span>
                      <span className="text-[#F4F4F5] text-right">{info.aperture}</span>
                      <span className="text-[#A1A1AA]">ISO</span>
                      <span className="text-[#F4F4F5] text-right">{info.iso}</span>
                      <span className="text-[#A1A1AA]">Lensa</span>
                      <span className="text-[#F4F4F5] text-right">{info.focal}</span>
                      <span className="text-[#A1A1AA]">Dimensi</span>
                      <span className="text-[#22D3EE] text-right">{info.resolution}</span>
                      <span className="text-[#A1A1AA]">Ukuran</span>
                      <span className="text-[#F4F4F5] text-right">{info.fileSize}</span>
                      <span className="text-[#A1A1AA]">Tanggal</span>
                      <span className="text-[#F4F4F5] text-right">{info.date}</span>
                    </div>
                  </div>
                );
              })()}
            </div>

            {/* Histogram RGB + Luminansi Lengkap di Pojok Kanan Atas + Segitiga Clipping */}
            {showHistogram && (
              <div className="absolute top-3 right-3 z-10">
                <HistogramOverlay
                  histogram={histogram}
                  showShadowClip={showShadowClip}
                  showHighlightClip={showHighlightClip}
                  onToggleShadowClip={() => setShowShadowClip((v) => !v)}
                  onToggleHighlightClip={() => setShowHighlightClip((v) => !v)}
                />
              </div>
            )}

            {/* Tombol Mengambang Bandingkan & Split di pojok kiri bawah (di luar Hapus AI / Potong) */}
            {activeTab !== 'heal' && activeTab !== 'crop' && (
              <div className="absolute bottom-3 left-3 z-20 flex items-center gap-1 p-1 rounded-full bg-[#09090B]/85 border border-[#27272A] backdrop-blur-sm shadow-lg">
                <button
                  type="button"
                  onMouseDown={() => setShowOriginal(true)}
                  onMouseUp={() => setShowOriginal(false)}
                  onMouseLeave={() => setShowOriginal(false)}
                  onTouchStart={() => setShowOriginal(true)}
                  onTouchEnd={() => setShowOriginal(false)}
                  className={`p-1.5 rounded-full transition-colors ${
                    showOriginal ? 'bg-[#22D3EE] text-[#09090B]' : 'text-[#A1A1AA] hover:text-[#F4F4F5] hover:bg-[#18181B]'
                  }`}
                  title="Tahan untuk melihat foto asli"
                >
                  <Eye className="w-3.5 h-3.5" />
                </button>
                <button
                  type="button"
                  onClick={() => setSplitCompare((v) => !v)}
                  className={`p-1.5 rounded-full transition-colors ${
                    splitCompare ? 'bg-[#082F38] text-[#22D3EE]' : 'text-[#A1A1AA] hover:text-[#F4F4F5] hover:bg-[#18181B]'
                  }`}
                  title="Split Before/After (Garis Geser)"
                >
                  <SplitSquareHorizontal className="w-3.5 h-3.5" />
                </button>
              </div>
            )}

            {/* Tombol Mengambang Kecil Urungkan & Regenerasi setelah penghapusan otomatis */}
            {activeTab === 'heal' && (canUndoErase || canRegenerateErase) && !isInpainting && (
              <div className="absolute bottom-3 left-3 z-20 flex items-center gap-1 p-1 rounded-full bg-[#09090B]/88 border border-[#27272A] backdrop-blur-sm shadow-lg">
                {canUndoErase && (
                  <button
                    type="button"
                    onClick={handleUndoLastErase}
                    className="flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-medium text-[#F4F4F5] hover:bg-[#18181B] transition-colors whitespace-nowrap"
                  >
                    <Undo2 className="w-3.5 h-3.5" />
                    Urungkan
                  </button>
                )}
                {canRegenerateErase && (
                  <button
                    type="button"
                    onClick={handleRegenerateLastErase}
                    className="flex items-center gap-1 px-2.5 py-1 rounded-full bg-[#082F38] hover:bg-[#0c4350] text-[11px] font-semibold text-[#22D3EE] transition-colors whitespace-nowrap"
                  >
                    <RefreshCw className="w-3 h-3" />
                    Regenerasi
                  </button>
                )}
              </div>
            )}

            {/* Minimap Navigasi Saat Zoom >= 250% */}
            {zoom >= 2.5 && activeTab !== 'crop' && activeTab !== 'heal' && (
              <div
                className="absolute bottom-12 left-3 z-20 w-28 h-20 rounded-md overflow-hidden border border-[#22D3EE]/70 bg-[#09090B]/90 shadow-xl cursor-crosshair"
                title="Klik untuk pindah area fokus zoom"
                onClick={(e) => {
                  const r = e.currentTarget.getBoundingClientRect();
                  const nx = (e.clientX - r.left) / r.width - 0.5;
                  const ny = (e.clientY - r.top) / r.height - 0.5;
                  setPan({ x: -nx * 360 * (zoom / 3), y: -ny * 260 * (zoom / 3) });
                }}
              >
                <img
                  src={activePhoto.src}
                  alt="Minimap"
                  referrerPolicy="no-referrer"
                  className="w-full h-full object-cover opacity-75 pointer-events-none"
                />
                <div
                  className="absolute border-2 border-[#22D3EE] bg-[#22D3EE]/10 pointer-events-none"
                  style={{
                    width: `${Math.min(100, 100 / zoom)}%`,
                    height: `${Math.min(100, 100 / zoom)}%`,
                    left: `${Math.max(0, Math.min(100 - 100 / zoom, 50 - 50 / zoom - pan.x / 10))}%`,
                    top: `${Math.max(0, Math.min(100 - 100 / zoom, 50 - 50 / zoom - pan.y / 10))}%`,
                  }}
                />
              </div>
            )}

            {/* Navigasi Prev / Next mengambang agar mudah berpindah foto meski Filmstrip tersembunyi */}
            {photos.length > 1 && activeTab !== 'heal' && activeTab !== 'crop' && (
              <>
                <button
                  type="button"
                  onClick={() => setActiveIndex((i) => (i > 0 ? i - 1 : photos.length - 1))}
                  className="absolute left-2.5 top-1/2 -translate-y-1/2 z-20 p-2 rounded-full bg-[#09090B]/70 border border-[#27272A]/80 text-[#F4F4F5] hover:border-[#22D3EE] transition-colors"
                  title="Foto Sebelumnya (←)"
                >
                  <ChevronLeft className="w-4 h-4" />
                </button>
                <button
                  type="button"
                  onClick={() => setActiveIndex((i) => (i < photos.length - 1 ? i + 1 : 0))}
                  className="absolute right-2.5 top-1/2 -translate-y-1/2 z-20 p-2 rounded-full bg-[#09090B]/70 border border-[#27272A]/80 text-[#F4F4F5] hover:border-[#22D3EE] transition-colors"
                  title="Foto Berikutnya (→)"
                >
                  <ChevronRight className="w-4 h-4" />
                </button>
              </>
            )}

            {/* Zoom % Interaktif di Pojok Kanan Bawah (klik untuk siklus 100% -> 200% -> 300%) */}
            <button
              type="button"
              onClick={() => {
                if (activeTab === 'crop') return;
                const next = zoom < 1.5 ? 2 : zoom < 2.5 ? 3 : 1;
                setZoom(next);
                if (next === 1) setPan({ x: 0, y: 0 });
              }}
              className="absolute bottom-3 right-3 z-10 px-2.5 py-1 rounded-md bg-[#09090B]/80 border border-[#27272A]/70 hover:border-[#22D3EE] text-[11px] font-mono tabular-nums text-[#22D3EE] transition-colors"
              title="Klik untuk ubah level zoom (100% / 200% / 300%)"
            >
              {showOriginal
                ? 'Sebelum'
                : `${Math.round((activeTab === 'crop' ? edit.crop.zoom : zoom) * 100)}%`}
            </button>

            {toast && !(activeTab === 'heal' && (canUndoErase || canRegenerateErase) && !isInpainting) && (
              <div className="absolute bottom-3 left-3 z-30 px-3.5 py-1.5 rounded-md bg-[#18181B]/95 border border-[#22D3EE]/50 text-[12px] text-[#F4F4F5] shadow-lg max-w-[65vw] truncate">
                {toast}
              </div>
            )}
          </div>

          {/* Filmstrip (tersembunyi secara default, bisa ditampilkan dari menu •••) */}
          {filmstripOpen && (
            <div className="border-t border-[#27272A] bg-[#121215] shrink-0">
              <div className="flex items-center justify-between px-3 py-1">
                <span className="text-[11px] text-[#A1A1AA] font-mono tabular-nums">
                  Filmstrip · {activePhoto.exif}
                </span>
                <button
                  type="button"
                  onClick={() => setFilmstripOpen(false)}
                  className="flex items-center gap-1 text-[11px] text-[#A1A1AA] hover:text-[#F4F4F5]"
                >
                  <ChevronDown className="w-3.5 h-3.5" />
                  Sembunyikan
                </button>
              </div>
              <div className="flex items-center gap-2 px-3 pb-2.5 overflow-x-auto br-scroll">
                {photos.map((photo, idx) => (
                  <button
                    key={photo.id}
                    type="button"
                    onClick={() => setActiveIndex(idx)}
                    className={`relative shrink-0 w-14 h-14 rounded-md overflow-hidden border-2 transition-colors ${
                      idx === activeIndex ? 'border-[#22D3EE]' : 'border-[#27272A] hover:border-[#3F3F46]'
                    }`}
                  >
                    <img
                      src={photo.src}
                      alt={photo.name}
                      referrerPolicy="no-referrer"
                      className="w-full h-full object-cover"
                    />
                  </button>
                ))}
              </div>
            </div>
          )}
        </div>

        {/* Panel Kontrol Kanan (Desktop) / Bawah (Mobile) */}
        <aside className="w-full lg:w-[356px] shrink-0 flex flex-col border-t lg:border-t-0 lg:border-l border-[#27272A] bg-[#121215] max-h-[40vh] lg:max-h-none min-h-0">
          <div className="flex items-center gap-1 px-2 py-2 border-b border-[#27272A] overflow-x-auto br-scroll shrink-0">
            {TABS.map((tab) => {
              const Icon = tab.icon;
              const active = activeTab === tab.id;
              const modified = isTabModified(edit, tab.id);
              return (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => {
                    if (tab.id === 'crop' && activeTab !== 'crop') {
                      setCropBeforeSnapshot({ ...edit.crop });
                    }
                    setActiveTab(tab.id);
                    setTapSelectMode({ active: false, op: 'add' });
                  }}
                  className={`relative flex flex-col items-center gap-1 px-2.5 py-1.5 rounded-lg text-[10.5px] font-medium shrink-0 transition-colors whitespace-nowrap ${
                    active
                      ? 'bg-[#082F38] text-[#22D3EE]'
                      : 'text-[#A1A1AA] hover:text-[#F4F4F5] hover:bg-[#18181B]'
                  }`}
                >
                  {modified && (
                    <span className="absolute top-1 right-1.5 w-1.5 h-1.5 rounded-full bg-[#22D3EE]" />
                  )}
                  <Icon className="w-3.5 h-3.5" />
                  <span>{tab.label}</span>
                </button>
              );
            })}
          </div>

          <div className="flex-1 overflow-y-auto br-scroll p-4 space-y-4">
            {/* Bar Reset Khusus Per Tab Aktif */}
            {isTabModified(edit, activeTab) && activeTab !== 'presets' && activeTab !== 'heal' && (
              <div className="flex items-center justify-between px-2.5 py-1.5 rounded-md bg-[#18181B]/70 border border-[#27272A]">
                <span className="text-[11px] text-[#A1A1AA]">
                  Perubahan aktif di <span className="text-[#F4F4F5] font-medium">{TABS.find((t) => t.id === activeTab)?.label}</span>
                </span>
                <button
                  type="button"
                  onClick={() => {
                    updateEdit((prev) => resetTabEditState(prev, activeTab), true);
                    showToast(`Tab ${TABS.find((t) => t.id === activeTab)?.label} direset`);
                  }}
                  className="text-[11px] font-medium text-[#22D3EE] hover:underline"
                >
                  Reset Tab
                </button>
              </div>
            )}
            {/* TAB CAHAYA + SUB-TAB KURVA + OTOMATIS 1-KETUK */}
            {activeTab === 'light' && (
              <div className="space-y-3">
                <div className="flex items-center gap-2">
                  <div className="flex-1 grid grid-cols-2 gap-1 p-1 bg-[#09090B] rounded-lg border border-[#27272A]">
                    <button
                      type="button"
                      onClick={() => setLightSubTab('dasar')}
                      className={`py-1.5 text-[12px] font-medium rounded-md transition-colors ${
                        lightSubTab === 'dasar' ? 'bg-[#18181B] text-[#22D3EE]' : 'text-[#A1A1AA]'
                      }`}
                    >
                      Dasar
                    </button>
                    <button
                      type="button"
                      onClick={() => setLightSubTab('kurva')}
                      className={`py-1.5 text-[12px] font-medium rounded-md transition-colors ${
                        lightSubTab === 'kurva' ? 'bg-[#18181B] text-[#22D3EE]' : 'text-[#A1A1AA]'
                      }`}
                    >
                      Kurva
                    </button>
                  </div>
                  <button
                    type="button"
                    onClick={handleAutoEnhance}
                    className="flex items-center gap-1 px-3 py-2 rounded-lg border border-[#22D3EE]/40 bg-[#082F38] hover:bg-[#0c4350] text-[#22D3EE] text-[12px] font-medium whitespace-nowrap"
                    title="Koreksi Otomatis 1-Ketuk"
                  >
                    <Wand2 className="w-3.5 h-3.5" />
                    <span>Otomatis</span>
                  </button>
                </div>

                {lightSubTab === 'dasar' ? (
                  <div className="space-y-3 pt-1">
                    <PrecisionSlider label="Pencahayaan" value={edit.exposure} min={-5} max={5} step={0.05} unit=" EV" decimals={2} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, exposure: v })); }} onCommit={commitHistory} />
                    <PrecisionSlider label="Kontras" value={edit.contrast} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, contrast: v })); }} onCommit={commitHistory} />
                    <PrecisionSlider label="Sorotan" value={edit.highlights} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, highlights: v })); }} onCommit={commitHistory} />
                    <PrecisionSlider label="Bayangan" value={edit.shadows} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, shadows: v })); }} onCommit={commitHistory} />
                    <PrecisionSlider label="Putih" value={edit.whites} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, whites: v })); }} onCommit={commitHistory} />
                    <PrecisionSlider label="Hitam" value={edit.blacks} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, blacks: v })); }} onCommit={commitHistory} />
                  </div>
                ) : (
                  <ToneCurveEditor
                    toneCurve={edit.toneCurve}
                    onChange={(tc) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, toneCurve: tc })); }}
                    onCommit={commitHistory}
                  />
                )}
              </div>
            )}

            {/* TAB WARNA */}
            {activeTab === 'color' && (
              <div className="space-y-4">
                <div className="space-y-3">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[12px] font-medium text-[#F4F4F5]">Keseimbangan Putih</span>
                    <div className="flex items-center gap-1.5">
                      <button
                        type="button"
                        onClick={() => {
                          setTargetColorPickMode((v) => !v);
                          setWbPickMode(false);
                        }}
                        className={`flex items-center gap-1 px-2 py-1 rounded text-[10.5px] border transition-colors ${
                          targetColorPickMode
                            ? 'bg-[#22D3EE] border-[#22D3EE] text-[#09090B] font-semibold'
                            : 'border-[#27272A] text-[#A1A1AA] hover:text-[#F4F4F5]'
                        }`}
                        title="Ketuk warna di foto lalu geser atas/bawah"
                      >
                        <Crosshair className="w-3 h-3" />
                        {targetColorPickMode ? 'Geser di Foto' : 'Pilih Warna'}
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          setWbPickMode((v) => !v);
                          setTargetColorPickMode(false);
                        }}
                        className={`flex items-center gap-1 px-2 py-1 rounded text-[10.5px] border transition-colors ${
                          wbPickMode
                            ? 'bg-[#22D3EE] border-[#22D3EE] text-[#09090B] font-semibold'
                            : 'border-[#27272A] text-[#A1A1AA] hover:text-[#F4F4F5]'
                        }`}
                      >
                        <Pipette className="w-3 h-3" />
                        {wbPickMode ? 'Ketuk Netral' : 'Pipet WB'}
                      </button>
                    </div>
                  </div>
                  <PrecisionSlider label="Suhu (Temp)" value={edit.temp} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, temp: v })); }} onCommit={commitHistory} />
                  <PrecisionSlider label="Corak (Tint)" value={edit.tint} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, tint: v })); }} onCommit={commitHistory} />
                  <PrecisionSlider label="Getaran" value={edit.vibrance} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, vibrance: v })); }} onCommit={commitHistory} />
                  <PrecisionSlider label="Saturasi" value={edit.saturation} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, saturation: v })); }} onCommit={commitHistory} />
                </div>

                <div className="pt-3 border-t border-[#27272A] space-y-2.5">
                  <div className="flex items-center justify-between">
                    <div className="text-[12px] font-medium text-[#F4F4F5]">Pencampur Warna (HSL)</div>
                    {targetColorPickMode && (
                      <span className="text-[10px] text-[#22D3EE]">Mode sentuh aktif</span>
                    )}
                  </div>
                  <div className="flex items-center justify-between gap-1">
                    {HSL_CHANNELS.map((ch, idx) => (
                      <button
                        key={ch.label}
                        type="button"
                        onClick={() => setHslIndex(idx)}
                        title={ch.label}
                        className={`w-6 h-6 rounded-full border-2 transition-transform ${
                          hslIndex === idx ? 'border-white scale-110' : 'border-transparent opacity-70 hover:opacity-100'
                        }`}
                        style={{ backgroundColor: ch.color }}
                      />
                    ))}
                  </div>
                  <div className="text-[11px] text-[#A1A1AA]">{HSL_CHANNELS[hslIndex].label}</div>
                  <PrecisionSlider label="Rona (Hue)" value={edit.colorMixer[hslIndex].hue} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => { const n = [...p.colorMixer]; n[hslIndex] = { ...n[hslIndex], hue: v }; return { ...p, colorMixer: n }; }); }} onCommit={commitHistory} />
                  <PrecisionSlider label="Saturasi" value={edit.colorMixer[hslIndex].saturation} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => { const n = [...p.colorMixer]; n[hslIndex] = { ...n[hslIndex], saturation: v }; return { ...p, colorMixer: n }; }); }} onCommit={commitHistory} />
                  <PrecisionSlider label="Luminansi" value={edit.colorMixer[hslIndex].luminance} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => { const n = [...p.colorMixer]; n[hslIndex] = { ...n[hslIndex], luminance: v }; return { ...p, colorMixer: n }; }); }} onCommit={commitHistory} />
                </div>

                <div className="pt-3 border-t border-[#27272A] space-y-3">
                  <div className="text-[12px] font-medium text-[#F4F4F5]">Roda Gradasi Warna</div>
                  <div className="grid grid-cols-3 gap-2">
                    <ColorWheelControl label="Bayangan" wheel={edit.colorGrading.shadows} onChange={(w) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, colorGrading: { ...p.colorGrading, shadows: w } })); }} onCommit={commitHistory} />
                    <ColorWheelControl label="Midtone" wheel={edit.colorGrading.midtones} onChange={(w) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, colorGrading: { ...p.colorGrading, midtones: w } })); }} onCommit={commitHistory} />
                    <ColorWheelControl label="Sorotan" wheel={edit.colorGrading.highlights} onChange={(w) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, colorGrading: { ...p.colorGrading, highlights: w } })); }} onCommit={commitHistory} />
                  </div>
                  <PrecisionSlider label="Pencampuran" value={edit.colorGrading.blending} min={0} max={100} defaultValue={50} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, colorGrading: { ...p.colorGrading, blending: v } })); }} onCommit={commitHistory} />
                  <PrecisionSlider label="Keseimbangan" value={edit.colorGrading.balance} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, colorGrading: { ...p.colorGrading, balance: v } })); }} onCommit={commitHistory} />
                </div>

                {/* Color Calibration (RGB Primaries) */}
                <div className="pt-3 border-t border-[#27272A] space-y-2.5">
                  <div className="text-[12px] font-medium text-[#F4F4F5]">Kalibrasi Warna (RGB Primaries)</div>
                  <PrecisionSlider label="Bayangan Tint" value={edit.colorCalibration?.shadowTint ?? 0} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, colorCalibration: { ...(p.colorCalibration ?? { shadowTint: 0, redHue: 0, redSat: 0, greenHue: 0, greenSat: 0, blueHue: 0, blueSat: 0 }), shadowTint: v } })); }} onCommit={commitHistory} />
                  <PrecisionSlider label="Merah Hue" value={edit.colorCalibration?.redHue ?? 0} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, colorCalibration: { ...(p.colorCalibration ?? { shadowTint: 0, redHue: 0, redSat: 0, greenHue: 0, greenSat: 0, blueHue: 0, blueSat: 0 }), redHue: v } })); }} onCommit={commitHistory} />
                  <PrecisionSlider label="Merah Saturasi" value={edit.colorCalibration?.redSat ?? 0} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, colorCalibration: { ...(p.colorCalibration ?? { shadowTint: 0, redHue: 0, redSat: 0, greenHue: 0, greenSat: 0, blueHue: 0, blueSat: 0 }), redSat: v } })); }} onCommit={commitHistory} />
                  <PrecisionSlider label="Hijau Hue" value={edit.colorCalibration?.greenHue ?? 0} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, colorCalibration: { ...(p.colorCalibration ?? { shadowTint: 0, redHue: 0, redSat: 0, greenHue: 0, greenSat: 0, blueHue: 0, blueSat: 0 }), greenHue: v } })); }} onCommit={commitHistory} />
                  <PrecisionSlider label="Hijau Saturasi" value={edit.colorCalibration?.greenSat ?? 0} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, colorCalibration: { ...(p.colorCalibration ?? { shadowTint: 0, redHue: 0, redSat: 0, greenHue: 0, greenSat: 0, blueHue: 0, blueSat: 0 }), greenSat: v } })); }} onCommit={commitHistory} />
                  <PrecisionSlider label="Biru Hue" value={edit.colorCalibration?.blueHue ?? 0} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, colorCalibration: { ...(p.colorCalibration ?? { shadowTint: 0, redHue: 0, redSat: 0, greenHue: 0, greenSat: 0, blueHue: 0, blueSat: 0 }), blueHue: v } })); }} onCommit={commitHistory} />
                  <PrecisionSlider label="Biru Saturasi" value={edit.colorCalibration?.blueSat ?? 0} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, colorCalibration: { ...(p.colorCalibration ?? { shadowTint: 0, redHue: 0, redSat: 0, greenHue: 0, greenSat: 0, blueHue: 0, blueSat: 0 }), blueSat: v } })); }} onCommit={commitHistory} />
                </div>
              </div>
            )}

            {/* TAB EFEK */}
            {activeTab === 'effects' && (
              <div className="space-y-3">
                <PrecisionSlider label="Tekstur" value={edit.texture} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, texture: v })); }} onCommit={commitHistory} />
                <PrecisionSlider label="Kejernihan" value={edit.clarity} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, clarity: v })); }} onCommit={commitHistory} />
                <PrecisionSlider label="Hilangkan Kabut" value={edit.dehaze} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, dehaze: v })); }} onCommit={commitHistory} />
                <div className="pt-2 border-t border-[#27272A] space-y-3">
                  <PrecisionSlider label="Vinyet" value={edit.vignetteAmount} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, vignetteAmount: v })); }} onCommit={commitHistory} />
                  <PrecisionSlider label="Titik Tengah" value={edit.vignetteMidpoint} min={0} max={100} defaultValue={50} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, vignetteMidpoint: v })); }} onCommit={commitHistory} />
                  <PrecisionSlider label="Kelembutan Tepi" value={edit.vignetteFeather} min={0} max={100} defaultValue={55} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, vignetteFeather: v })); }} onCommit={commitHistory} />
                </div>
                <div className="pt-2 border-t border-[#27272A] space-y-3">
                  <PrecisionSlider label="Butiran Film" value={edit.grainAmount} min={0} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, grainAmount: v })); }} onCommit={commitHistory} />
                  <PrecisionSlider label="Distorsi Lensa" value={edit.lensDistortion} min={-100} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, lensDistortion: v })); }} onCommit={commitHistory} />
                </div>
              </div>
            )}

            {/* TAB DETAIL */}
            {activeTab === 'detail' && (
              <div className="space-y-3">
                <PrecisionSlider label="Penajaman" value={edit.sharpenAmount} min={0} max={150} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, sharpenAmount: v })); }} onCommit={commitHistory} />
                <PrecisionSlider label="Radius" value={edit.sharpenRadius} min={0.5} max={3} step={0.1} defaultValue={1} decimals={1} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, sharpenRadius: v })); }} onCommit={commitHistory} />
                <PrecisionSlider label="Detail" value={edit.sharpenDetail} min={0} max={100} defaultValue={25} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, sharpenDetail: v })); }} onCommit={commitHistory} />
                <PrecisionSlider label="Masking Tepi" value={edit.sharpenMasking} min={0} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, sharpenMasking: v })); }} onCommit={commitHistory} />
                <div className="pt-2 border-t border-[#27272A] space-y-3">
                  <PrecisionSlider label="Pengurangan Noise" value={edit.noiseLuminance} min={0} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, noiseLuminance: v })); }} onCommit={commitHistory} />
                  <PrecisionSlider label="Noise Warna" value={edit.noiseColor} min={0} max={100} onChange={(v) => { captureBeforeDrag(); updateEdit((p) => ({ ...p, noiseColor: v })); }} onCommit={commitHistory} />
                </div>
              </div>
            )}

            {/* TAB MASKING — DETEKSI DETAIL OBJEK + TAMBAHKAN (+) / KECUALIKAN (-) */}
            {activeTab === 'masking' && (
              <div className="space-y-3">
                <button
                  type="button"
                  onClick={() => setObjectPickerOp('add')}
                  className="w-full flex items-center justify-center gap-2 py-2.5 rounded-lg bg-[#22D3EE] hover:bg-[#67E8F9] text-[#09090B] text-[12px] font-bold transition-colors"
                >
                  <ScanSearch className="w-4 h-4" />
                  Deteksi Detail Objek
                </button>

                <div className="grid grid-cols-2 gap-1.5">
                  <button
                    type="button"
                    onClick={() => setObjectPickerOp('add')}
                    className="flex items-center justify-center gap-1 py-1.5 rounded-md border border-[#27272A] bg-[#18181B] hover:border-[#22D3EE] text-[11px] text-[#F4F4F5]"
                  >
                    <PlusCircle className="w-3.5 h-3.5 text-[#22D3EE]" /> Tambahkan (+)
                  </button>
                  <button
                    type="button"
                    onClick={() => setObjectPickerOp('subtract')}
                    className="flex items-center justify-center gap-1 py-1.5 rounded-md border border-[#27272A] bg-[#18181B] hover:border-[#EF4444] text-[11px] text-[#F4F4F5]"
                  >
                    <MinusCircle className="w-3.5 h-3.5 text-[#EF4444]" /> Kecualikan (-)
                  </button>
                </div>

                <div className="grid grid-cols-3 gap-1.5">
                  <button type="button" onClick={() => addManualMask('radial', 'add')} className="py-1.5 text-[11px] rounded-md border border-[#27272A] bg-[#18181B] text-[#A1A1AA] hover:text-[#F4F4F5]">+ Radial</button>
                  <button type="button" onClick={() => addManualMask('linear', 'add')} className="py-1.5 text-[11px] rounded-md border border-[#27272A] bg-[#18181B] text-[#A1A1AA] hover:text-[#F4F4F5]">+ Linear</button>
                  <button type="button" onClick={() => addManualMask('brush', 'subtract')} className="py-1.5 text-[11px] rounded-md border border-[#27272A] bg-[#18181B] text-[#A1A1AA] hover:text-[#F4F4F5]">- Kuas</button>
                </div>
                <div className="grid grid-cols-2 gap-1.5">
                  <button type="button" onClick={() => addManualMask('luma_range', 'add')} className="py-1.5 text-[11px] rounded-md border border-[#27272A] bg-[#18181B] text-[#A1A1AA] hover:border-[#22D3EE] hover:text-[#22D3EE]">+ Luma Range</button>
                  <button type="button" onClick={() => addManualMask('color_range', 'add')} className="py-1.5 text-[11px] rounded-md border border-[#27272A] bg-[#18181B] text-[#A1A1AA] hover:border-[#22D3EE] hover:text-[#22D3EE]">+ Color Range</button>
                </div>

                <div className="flex items-center justify-between text-[12px]">
                  <span className="text-[#A1A1AA]">Overlay Seleksi Cyan</span>
                  <button
                    type="button"
                    onClick={() => setShowMaskOverlay((v) => !v)}
                    className={`px-2 py-0.5 rounded text-[11px] border ${
                      showMaskOverlay ? 'border-[#22D3EE] text-[#22D3EE]' : 'border-[#27272A] text-[#A1A1AA]'
                    }`}
                  >
                    {showMaskOverlay ? 'Aktif' : 'Mati'}
                  </button>
                </div>

                {edit.masks.length === 0 ? (
                  <p className="text-[11.5px] text-[#A1A1AA] py-3 text-center">
                    Contoh: pilih <strong className="text-[#F4F4F5]">Subjek Utuh</strong> lalu tekan{' '}
                    <strong className="text-[#F4F4F5]">Kecualikan (-)</strong> → Pengendara agar hanya sepeda motornya yang terseleksi.
                  </p>
                ) : (
                  <div className="space-y-1.5">
                    {edit.masks.map((m, idx) => (
                      <div
                        key={m.id}
                        onClick={() => setActiveMaskIndex(idx)}
                        className={`flex items-center justify-between px-3 py-2 rounded-lg border cursor-pointer ${
                          activeMaskIndex === idx ? 'bg-[#082F38] border-[#22D3EE]' : 'bg-[#18181B] border-[#27272A]'
                        }`}
                      >
                        <span className="text-[12px] font-medium text-[#F4F4F5] truncate">
                          {m.name}
                        </span>
                        <div className="flex items-center gap-2 shrink-0">
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              updateEdit((prev) => ({
                                ...prev,
                                masks: prev.masks.map((mm, ii) =>
                                  ii === idx
                                    ? { ...mm, operation: mm.operation === 'add' ? 'subtract' : 'add', name: `${mm.operation === 'add' ? '- ' : '+ '}${mm.name.replace(/^[+-]\s*/, '')}` }
                                    : mm
                                ),
                              }), true);
                            }}
                            className={`text-[10.5px] font-mono ${m.operation === 'subtract' ? 'text-[#EF4444]' : 'text-[#22D3EE]'}`}
                          >
                            {m.operation === 'subtract' ? 'Kurangi (-)' : 'Tambah (+)'}
                          </button>
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              updateEdit((prev) => ({ ...prev, masks: prev.masks.filter((_, ii) => ii !== idx) }), true);
                              setActiveMaskIndex(-1);
                            }}
                            className="text-[#A1A1AA] hover:text-[#EF4444]"
                          >
                            <Trash2 className="w-3.5 h-3.5" />
                          </button>
                        </div>
                      </div>
                    ))}
                  </div>
                )}

                {edit.masks[activeMaskIndex] && (
                  <div className="pt-3 border-t border-[#27272A] space-y-2.5">
                    {edit.masks[activeMaskIndex].type === 'luma_range' && (
                      <>
                        <PrecisionSlider label="Batas Gelap (Min)" value={edit.masks[activeMaskIndex].lumaMin ?? 40} min={0} max={95} defaultValue={40} unit="%" onChange={(v) => updateEdit((prev) => ({ ...prev, masks: prev.masks.map((mm, ii) => ii === activeMaskIndex ? { ...mm, lumaMin: v } : mm) }))} />
                        <PrecisionSlider label="Batas Terang (Max)" value={edit.masks[activeMaskIndex].lumaMax ?? 95} min={5} max={100} defaultValue={95} unit="%" onChange={(v) => updateEdit((prev) => ({ ...prev, masks: prev.masks.map((mm, ii) => ii === activeMaskIndex ? { ...mm, lumaMax: v } : mm) }))} />
                      </>
                    )}
                    {edit.masks[activeMaskIndex].type === 'color_range' && (
                      <>
                        <PrecisionSlider label="Target Hue Warna" value={edit.masks[activeMaskIndex].colorHue ?? 205} min={0} max={360} defaultValue={205} unit="°" onChange={(v) => updateEdit((prev) => ({ ...prev, masks: prev.masks.map((mm, ii) => ii === activeMaskIndex ? { ...mm, colorHue: v } : mm) }))} />
                        <PrecisionSlider label="Toleransi Warna" value={edit.masks[activeMaskIndex].colorRange ?? 38} min={8} max={90} defaultValue={38} unit="°" onChange={(v) => updateEdit((prev) => ({ ...prev, masks: prev.masks.map((mm, ii) => ii === activeMaskIndex ? { ...mm, colorRange: v } : mm) }))} />
                      </>
                    )}
                    <PrecisionSlider label="Pencahayaan Mask" value={edit.masks[activeMaskIndex].adjustments.exposure} min={-3} max={3} step={0.05} decimals={2} onChange={(v) => updateEdit((prev) => ({ ...prev, masks: prev.masks.map((mm, ii) => ii === activeMaskIndex ? { ...mm, adjustments: { ...mm.adjustments, exposure: v } } : mm) }))} />
                    <PrecisionSlider label="Suhu Mask" value={edit.masks[activeMaskIndex].adjustments.temp} min={-100} max={100} onChange={(v) => updateEdit((prev) => ({ ...prev, masks: prev.masks.map((mm, ii) => ii === activeMaskIndex ? { ...mm, adjustments: { ...mm.adjustments, temp: v } } : mm) }))} />
                    <PrecisionSlider label="Saturasi Mask" value={edit.masks[activeMaskIndex].adjustments.saturation} min={-100} max={100} onChange={(v) => updateEdit((prev) => ({ ...prev, masks: prev.masks.map((mm, ii) => ii === activeMaskIndex ? { ...mm, adjustments: { ...mm.adjustments, saturation: v } } : mm) }))} />
                    <PrecisionSlider label="Clarity Mask" value={edit.masks[activeMaskIndex].adjustments.clarity} min={-100} max={100} onChange={(v) => updateEdit((prev) => ({ ...prev, masks: prev.masks.map((mm, ii) => ii === activeMaskIndex ? { ...mm, adjustments: { ...mm.adjustments, clarity: v } } : mm) }))} />
                    <PrecisionSlider label="Ketajaman Mask" value={edit.masks[activeMaskIndex].adjustments.sharpness ?? 0} min={0} max={100} onChange={(v) => updateEdit((prev) => ({ ...prev, masks: prev.masks.map((mm, ii) => ii === activeMaskIndex ? { ...mm, adjustments: { ...mm.adjustments, sharpness: v } } : mm) }))} />
                    <PrecisionSlider label="Feather" value={edit.masks[activeMaskIndex].feather} min={5} max={100} defaultValue={55} onChange={(v) => updateEdit((prev) => ({ ...prev, masks: prev.masks.map((mm, ii) => ii === activeMaskIndex ? { ...mm, feather: v } : mm) }))} />
                  </div>
                )}
              </div>
            )}

            {/* TAB BLUR LENSA + DETEKSI DETAIL OBJEK */}
            {activeTab === 'blur' && (
              <div className="space-y-3">
                <div className="grid grid-cols-2 gap-1.5">
                  {([
                    { id: 'off', label: 'Mati' },
                    { id: 'radial', label: 'Radial Bokeh' },
                    { id: 'tilt_shift', label: 'Tilt-Shift' },
                    { id: 'auto_subject', label: 'Subjek Otomatis' },
                  ] as Array<{ id: LensBlurMode; label: string }>).map((m) => (
                    <button
                      key={m.id}
                      type="button"
                      onClick={() => updateEdit((p) => ({ ...p, lensBlur: { ...p.lensBlur, mode: m.id, amount: m.id === 'off' ? 0 : Math.max(p.lensBlur.amount, 48) } }), true)}
                      className={`py-1.5 text-[11px] font-medium rounded-md border transition-colors ${
                        edit.lensBlur.mode === m.id
                          ? 'bg-[#082F38] border-[#22D3EE] text-[#22D3EE]'
                          : 'bg-[#18181B] border-[#27272A] text-[#A1A1AA]'
                      }`}
                    >
                      {m.label}
                    </button>
                  ))}
                </div>
                <button
                  type="button"
                  onClick={() => setObjectPickerOp('add')}
                  className="w-full flex items-center justify-center gap-1.5 py-2 rounded-lg border border-[#22D3EE]/50 bg-[#082F38] text-[#22D3EE] text-[12px] font-medium"
                >
                  <ScanSearch className="w-3.5 h-3.5" />
                  Deteksi Detail Objek
                </button>
                <PrecisionSlider label="Kekuatan Blur" value={edit.lensBlur.amount} min={0} max={100} onChange={(v) => updateEdit((p) => ({ ...p, lensBlur: { ...p.lensBlur, amount: v } }))} />
                <PrecisionSlider label="Sorotan Bokeh" value={edit.lensBlur.bokehBoost} min={0} max={100} defaultValue={35} onChange={(v) => updateEdit((p) => ({ ...p, lensBlur: { ...p.lensBlur, bokehBoost: v } }))} />
                <PrecisionSlider label="Feather" value={edit.lensBlur.feather} min={10} max={100} defaultValue={45} onChange={(v) => updateEdit((p) => ({ ...p, lensBlur: { ...p.lensBlur, feather: v } }))} />
                <PrecisionSlider label="Radius Fokus" value={Math.round(edit.lensBlur.focusRadiusX * 100)} min={10} max={60} defaultValue={28} unit="%" onChange={(v) => updateEdit((p) => ({ ...p, lensBlur: { ...p.lensBlur, focusRadiusX: v / 100, focusRadiusY: v / 100 } }))} />
                <p className="text-[11px] text-[#A1A1AA]">
                  Ketuk langsung foto untuk memindahkan titik fokus tajam.
                </p>
              </div>
            )}

            {/* TAB HAPUS AI — AUTO-GENERATIF LANGSUNG */}
            {activeTab === 'heal' && (
              <div className="space-y-3.5">
                <div className="grid grid-cols-3 gap-1 p-1 rounded-lg bg-[#09090B] border border-[#27272A]">
                  <button
                    type="button"
                    onClick={() => setHealMode('brush')}
                    className={`py-1.5 rounded-md text-[11px] font-medium transition-colors ${
                      healMode === 'brush'
                        ? 'bg-[#082F38] text-[#22D3EE] border border-[#22D3EE]/60'
                        : 'text-[#A1A1AA] hover:text-[#F4F4F5]'
                    }`}
                  >
                    Kuas AI
                  </button>
                  <button
                    type="button"
                    onClick={() => setHealMode('tap_object')}
                    className={`py-1.5 rounded-md text-[11px] font-medium transition-colors ${
                      healMode === 'tap_object'
                        ? 'bg-[#082F38] text-[#22D3EE] border border-[#22D3EE]/60'
                        : 'text-[#A1A1AA] hover:text-[#F4F4F5]'
                    }`}
                  >
                    Ketuk Objek
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setHealMode('clone_stamp');
                      setClonePickingSource(true);
                    }}
                    className={`py-1.5 rounded-md text-[11px] font-medium transition-colors ${
                      healMode === 'clone_stamp'
                        ? 'bg-[#082F38] text-[#22D3EE] border border-[#22D3EE]/60'
                        : 'text-[#A1A1AA] hover:text-[#F4F4F5]'
                    }`}
                  >
                    Clone Stamp
                  </button>
                </div>

                {healMode === 'brush' && (
                  <>
                    <PrecisionSlider
                      label="Ukuran Kuas"
                      value={eraseBrushSize}
                      min={8}
                      max={72}
                      defaultValue={28}
                      unit=" px"
                      onChange={setEraseBrushSize}
                    />
                    <p className="text-[11.5px] text-[#A1A1AA] leading-relaxed">
                      Coret objek lalu <span className="text-[#F4F4F5] font-medium">angkat jari</span> —
                      AI Generatif langsung menghapus otomatis tanpa perlu tombol Hapus tambahan.
                    </p>
                  </>
                )}

                {healMode === 'tap_object' && (
                  <p className="text-[11.5px] text-[#A1A1AA] leading-relaxed">
                    Ketuk sekali objek pengganggu (orang lewat, tiang, motor jauh) — sistem otomatis
                    menyeleksi batasnya (<span className="font-mono text-[#F4F4F5]">yolov8n-seg.onnx</span>)
                    dan langsung menghapus dengan <span className="font-mono text-[#F4F4F5]">lama_fp32.onnx</span>.
                  </p>
                )}

                {healMode === 'clone_stamp' && (
                  <div className="space-y-2.5">
                    <PrecisionSlider
                      label="Ukuran Kuas Clone"
                      value={eraseBrushSize}
                      min={8}
                      max={72}
                      defaultValue={28}
                      unit=" px"
                      onChange={setEraseBrushSize}
                    />
                    <button
                      type="button"
                      onClick={() => setClonePickingSource(true)}
                      className={`w-full py-2 rounded-lg border text-[11.5px] font-medium transition-colors ${
                        clonePickingSource
                          ? 'bg-[#082F38] border-[#22D3EE] text-[#22D3EE]'
                          : 'bg-[#18181B] border-[#27272A] text-[#F4F4F5]'
                      }`}
                    >
                      {clonePickingSource ? 'Ketuk Titik Sumber di Foto...' : 'Ganti Titik Sumber Clone'}
                    </button>
                    <p className="text-[11px] text-[#A1A1AA] leading-relaxed">
                      Salin tekstur manual dari area bersih (aspal/tembok/langit) tanpa mengubah detail sekitarnya.
                    </p>
                  </div>
                )}

                <button
                  type="button"
                  disabled={isInpainting}
                  onClick={handleDetectDistractions}
                  className="w-full flex items-center justify-center gap-2 py-2.5 rounded-lg border border-[#22D3EE]/60 bg-[#082F38] hover:bg-[#0c4350] disabled:opacity-45 text-[#22D3EE] text-[12px] font-semibold transition-colors"
                >
                  <Wand2 className="w-4 h-4" />
                  {isInpainting ? 'Menghapus Otomatis...' : 'Deteksi & Hapus Pengganggu'}
                </button>

                <button
                  type="button"
                  onClick={handleResetPhotoErase}
                  className="w-full py-2 rounded-lg border border-[#27272A] bg-[#18181B] text-[12px] text-[#A1A1AA] hover:text-[#F4F4F5]"
                >
                  Reset Foto Asli
                </button>
              </div>
            )}

            {/* TAB LAPISAN TEKS BEBAS (Terpisah dari Watermark Ekspor) */}
            {activeTab === 'text' && (
              <div className="space-y-3">
                <div className="flex items-center justify-between">
                  <span className="text-[12px] font-medium text-[#F4F4F5]">Lapisan Teks Bebas</span>
                  <button
                    type="button"
                    onClick={() => {
                      const newLayer: TextLayer = {
                        id: `txt_${Date.now()}`,
                        text: 'Sunmori 2026',
                        x: 0.5,
                        y: 0.82,
                        fontSize: 42,
                        color: '#F4F4F5',
                        fontFamily: 'sans',
                        bold: true,
                        opacity: 95,
                        rotationDeg: 0,
                        shadow: true,
                      };
                      updateEdit((p) => ({ ...p, textLayers: [...(p.textLayers ?? []), newLayer] }), true, 'Tambah Teks');
                      setActiveTextId(newLayer.id);
                    }}
                    className="px-2.5 py-1 rounded-md bg-[#22D3EE] text-[#09090B] text-[11px] font-bold"
                  >
                    + Tambah Teks
                  </button>
                </div>
                <p className="text-[11px] text-[#A1A1AA]">
                  Judul/caption kreatif di kanvas. Terpisah dari watermark hak cipta di menu Ekspor.
                </p>
                {(edit.textLayers ?? []).length > 0 && (
                  <div className="flex gap-1.5 overflow-x-auto br-scroll pb-1">
                    {(edit.textLayers ?? []).map((tl, idx) => (
                      <button
                        key={tl.id}
                        type="button"
                        onClick={() => setActiveTextId(tl.id)}
                        className={`px-2.5 py-1 rounded border text-[11px] whitespace-nowrap ${
                          (activeTextId ?? edit.textLayers?.[0]?.id) === tl.id
                            ? 'bg-[#082F38] border-[#22D3EE] text-[#22D3EE]'
                            : 'bg-[#18181B] border-[#27272A] text-[#A1A1AA]'
                        }`}
                      >
                        {tl.text.trim() || `Teks ${idx + 1}`}
                      </button>
                    ))}
                  </div>
                )}
                {(() => {
                  const layers = edit.textLayers ?? [];
                  const cur = layers.find((l) => l.id === activeTextId) ?? layers[0];
                  if (!cur) return null;
                  const patch = (partial: Partial<TextLayer>) =>
                    updateEdit((p) => ({
                      ...p,
                      textLayers: (p.textLayers ?? []).map((l) => (l.id === cur.id ? { ...l, ...partial } : l)),
                    }));
                  return (
                    <div className="space-y-2.5 p-2.5 rounded-lg bg-[#18181B] border border-[#27272A]">
                      <input
                        type="text"
                        value={cur.text}
                        onChange={(e) => patch({ text: e.target.value })}
                        placeholder="Tulis teks..."
                        className="w-full px-2.5 py-1.5 rounded bg-[#09090B] border border-[#27272A] text-[12px] text-[#F4F4F5] focus:outline-none focus:border-[#22D3EE]"
                      />
                      <div className="grid grid-cols-3 gap-1">
                        {(['sans', 'serif', 'mono'] as const).map((fam) => (
                          <button
                            key={fam}
                            type="button"
                            onClick={() => patch({ fontFamily: fam })}
                            className={`py-1 rounded text-[11px] border uppercase ${
                              cur.fontFamily === fam
                                ? 'bg-[#082F38] border-[#22D3EE] text-[#22D3EE]'
                                : 'bg-[#09090B] border-[#27272A] text-[#A1A1AA]'
                            }`}
                          >
                            {fam}
                          </button>
                        ))}
                      </div>
                      <div className="flex items-center gap-2">
                        <label className="flex items-center gap-1 text-[11px] text-[#A1A1AA]">
                          <input type="checkbox" checked={cur.bold} onChange={(e) => patch({ bold: e.target.checked })} />
                          Tebal
                        </label>
                        <label className="flex items-center gap-1 text-[11px] text-[#A1A1AA]">
                          <input type="checkbox" checked={cur.shadow} onChange={(e) => patch({ shadow: e.target.checked })} />
                          Bayangan
                        </label>
                        <input
                          type="color"
                          value={cur.color}
                          onChange={(e) => patch({ color: e.target.value })}
                          className="ml-auto w-6 h-6 rounded border border-[#27272A] bg-transparent cursor-pointer"
                          title="Warna teks"
                        />
                      </div>
                      <PrecisionSlider label="Ukuran" value={cur.fontSize} min={14} max={120} defaultValue={42} unit=" px" onChange={(v) => patch({ fontSize: v })} />
                      <PrecisionSlider label="Posisi X" value={Math.round(cur.x * 100)} min={5} max={95} defaultValue={50} unit="%" onChange={(v) => patch({ x: v / 100 })} />
                      <PrecisionSlider label="Posisi Y" value={Math.round(cur.y * 100)} min={5} max={95} defaultValue={82} unit="%" onChange={(v) => patch({ y: v / 100 })} />
                      <PrecisionSlider label="Opasitas" value={cur.opacity} min={10} max={100} defaultValue={95} unit="%" onChange={(v) => patch({ opacity: v })} />
                      <PrecisionSlider label="Rotasi" value={cur.rotationDeg} min={-45} max={45} defaultValue={0} unit="°" onChange={(v) => patch({ rotationDeg: v })} />
                      <button
                        type="button"
                        onClick={() => {
                          updateEdit((p) => ({ ...p, textLayers: (p.textLayers ?? []).filter((l) => l.id !== cur.id) }), true, 'Hapus Teks');
                          setActiveTextId(null);
                        }}
                        className="w-full py-1.5 rounded border border-[#EF4444]/40 text-[#FCA5A5] text-[11px] hover:bg-[#450A0A]"
                      >
                        Hapus Lapisan Teks
                      </button>
                    </div>
                  );
                })()}
              </div>
            )}

            {/* TAB POTONG — INTERAKTIF CROP GESER & ZOOM GESER */}
            {activeTab === 'crop' && (
              <div className="space-y-3">
                <div className="grid grid-cols-2 gap-1.5 p-1 rounded-lg bg-[#09090B] border border-[#27272A]">
                  <button
                    type="button"
                    onClick={() => setCropInteractMode('frame')}
                    className={`flex items-center justify-center gap-1.5 py-1.5 rounded-md text-[11.5px] font-medium transition-colors ${
                      cropInteractMode === 'frame'
                        ? 'bg-[#082F38] text-[#22D3EE] border border-[#22D3EE]/60'
                        : 'text-[#A1A1AA] hover:text-[#F4F4F5]'
                    }`}
                  >
                    <Move className="w-3.5 h-3.5" />
                    Geser Kotak
                  </button>
                  <button
                    type="button"
                    onClick={() => setCropInteractMode('pan')}
                    className={`flex items-center justify-center gap-1.5 py-1.5 rounded-md text-[11.5px] font-medium transition-colors ${
                      cropInteractMode === 'pan'
                        ? 'bg-[#082F38] text-[#22D3EE] border border-[#22D3EE]/60'
                        : 'text-[#A1A1AA] hover:text-[#F4F4F5]'
                    }`}
                  >
                    <Hand className="w-3.5 h-3.5" />
                    Zoom &amp; Geser
                  </button>
                </div>

                <PrecisionSlider
                  label="Zoom Potong"
                  value={edit.crop.zoom}
                  min={1}
                  max={5}
                  step={0.05}
                  decimals={2}
                  defaultValue={1}
                  unit="×"
                  onChange={(v) => {
                    captureBeforeDrag();
                    updateEdit((p) => ({ ...p, crop: { ...p.crop, zoom: v } }));
                  }}
                  onCommit={commitHistory}
                />
                <PrecisionSlider
                  label="Geser Horizontal"
                  value={Math.round(edit.crop.panX * 100)}
                  min={-100}
                  max={100}
                  unit="%"
                  onChange={(v) => {
                    captureBeforeDrag();
                    updateEdit((p) => ({ ...p, crop: { ...p.crop, panX: v / 100 } }));
                  }}
                  onCommit={commitHistory}
                />
                <PrecisionSlider
                  label="Geser Vertikal"
                  value={Math.round(edit.crop.panY * 100)}
                  min={-100}
                  max={100}
                  unit="%"
                  onChange={(v) => {
                    captureBeforeDrag();
                    updateEdit((p) => ({ ...p, crop: { ...p.crop, panY: v / 100 } }));
                  }}
                  onCommit={commitHistory}
                />
                <PrecisionSlider
                  label="Putar"
                  value={edit.crop.rotationDeg}
                  min={-45}
                  max={45}
                  step={0.5}
                  decimals={1}
                  unit="°"
                  onChange={(v) => {
                    captureBeforeDrag();
                    updateEdit((p) => ({ ...p, crop: { ...p.crop, rotationDeg: v } }));
                  }}
                  onCommit={commitHistory}
                />
                <PrecisionSlider
                  label="Perspektif Vertikal"
                  value={edit.crop.perspectiveVertical}
                  min={-100}
                  max={100}
                  onChange={(v) => {
                    captureBeforeDrag();
                    updateEdit((p) => ({ ...p, crop: { ...p.crop, perspectiveVertical: v } }));
                  }}
                  onCommit={commitHistory}
                />
                <PrecisionSlider
                  label="Perspektif Horizontal"
                  value={edit.crop.perspectiveHorizontal}
                  min={-100}
                  max={100}
                  onChange={(v) => {
                    captureBeforeDrag();
                    updateEdit((p) => ({ ...p, crop: { ...p.crop, perspectiveHorizontal: v } }));
                  }}
                  onCommit={commitHistory}
                />
                <div className="grid grid-cols-2 gap-2 pt-1">
                  <button
                    type="button"
                    onClick={() => updateEdit((p) => ({ ...p, crop: { ...p.crop, flipHorizontal: !p.crop.flipHorizontal } }), true)}
                    className="flex items-center justify-center gap-1.5 py-2 rounded-md border border-[#27272A] bg-[#18181B] text-[12px] text-[#F4F4F5] hover:border-[#22D3EE]"
                  >
                    <FlipHorizontal2 className="w-3.5 h-3.5" /> Balik H
                  </button>
                  <button
                    type="button"
                    onClick={() => updateEdit((p) => ({ ...p, crop: { ...p.crop, flipVertical: !p.crop.flipVertical } }), true)}
                    className="flex items-center justify-center gap-1.5 py-2 rounded-md border border-[#27272A] bg-[#18181B] text-[12px] text-[#F4F4F5] hover:border-[#22D3EE]"
                  >
                    <FlipVertical2 className="w-3.5 h-3.5" /> Balik V
                  </button>
                </div>
                <div className="grid grid-cols-4 gap-1.5 pt-1">
                  {ASPECT_RATIOS.map((ar) => (
                    <button
                      key={ar}
                      type="button"
                      onClick={() => applyAspectRatioToCropFrame(ar)}
                      className={`py-1.5 text-[11px] font-mono rounded-md border transition-colors ${
                        edit.crop.aspectRatio === ar
                          ? 'bg-[#082F38] border-[#22D3EE] text-[#22D3EE]'
                          : 'bg-[#18181B] border-[#27272A] text-[#A1A1AA]'
                      }`}
                    >
                      {ar}
                    </button>
                  ))}
                </div>
                <div className="p-2.5 rounded-lg bg-[#18181B] border border-[#27272A] flex items-center justify-between gap-2">
                  <div>
                    <div className="text-[11.5px] font-medium text-[#F4F4F5]">Transform Perspektif 4 Sudut</div>
                    <div className="text-[10px] text-[#A1A1AA]">Geser 4 sudut cyan untuk koreksi miring/keystone</div>
                  </div>
                  <button
                    type="button"
                    onClick={() =>
                      updateEdit((p) => ({
                        ...p,
                        crop: {
                          ...p.crop,
                          useQuadTransform: !p.crop.useQuadTransform,
                          quad: p.crop.quad ?? { tlX: 0, tlY: 0, trX: 1, trY: 0, brX: 1, brY: 1, blX: 0, blY: 1 },
                        },
                      }), true, 'Toggle Transform 4 Sudut')
                    }
                    className={`px-2.5 py-1 rounded text-[11px] font-semibold border transition-colors ${
                      edit.crop.useQuadTransform
                        ? 'bg-[#22D3EE] border-[#22D3EE] text-[#09090B]'
                        : 'bg-[#09090B] border-[#27272A] text-[#A1A1AA]'
                    }`}
                  >
                    {edit.crop.useQuadTransform ? 'Aktif' : 'Mati'}
                  </button>
                </div>
                <div className="grid grid-cols-2 gap-2">
                  <button
                    type="button"
                    onClick={handleAutoStraighten}
                    className="py-2 rounded-lg border border-[#22D3EE]/50 bg-[#082F38] hover:bg-[#0c4350] text-[#22D3EE] text-[12px] font-medium"
                  >
                    Luruskan Otomatis
                  </button>
                  <button
                    type="button"
                    onClick={handleResetCrop}
                    className="py-2 rounded-lg border border-[#27272A] bg-[#18181B] text-[12px] text-[#A1A1AA] hover:text-[#F4F4F5]"
                  >
                    Reset Potong
                  </button>
                </div>
                <div className="grid grid-cols-2 gap-2 pt-1">
                  <button
                    type="button"
                    onClick={() => {
                      if (cropBeforeSnapshot) {
                        updateEdit((p) => ({ ...p, crop: { ...cropBeforeSnapshot } }));
                      }
                      setActiveTab('light');
                      showToast('Perubahan potong dibatalkan');
                    }}
                    className="py-2 rounded-lg border border-[#27272A] bg-[#121215] text-[12px] font-medium text-[#A1A1AA] hover:text-[#F4F4F5]"
                  >
                    Batal
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setCropBeforeSnapshot({ ...edit.crop });
                      setActiveTab('light');
                      showToast('Hasil potong diterapkan');
                    }}
                    className="py-2 rounded-lg bg-[#22D3EE] hover:bg-[#67E8F9] text-[#09090B] text-[12px] font-bold"
                  >
                    Terapkan Potong
                  </button>
                </div>
              </div>
            )}

            {/* TAB PRESET — LIVE THUMBNAIL, INTENSITAS, FAVORIT, JSON & LUT .CUBE */}
            {activeTab === 'presets' && (
              <div className="space-y-3">
                {/* Impor LUT .cube */}
                <div className="p-2.5 rounded-lg bg-[#18181B] border border-[#27272A] space-y-2">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[11.5px] font-medium text-[#F4F4F5] truncate">
                      {activeLut ? `LUT: ${activeLut.name}` : 'Color LUT 3D (.cube)'}
                    </span>
                    <div className="flex items-center gap-1.5 shrink-0">
                      <label className="px-2.5 py-1 rounded-md bg-[#082F38] border border-[#22D3EE]/50 text-[#22D3EE] text-[11px] font-medium cursor-pointer hover:bg-[#0c4350]">
                        Impor .cube
                        <input type="file" accept=".cube" className="hidden" onChange={handleImportCubeLut} />
                      </label>
                      {activeLut && (
                        <button
                          type="button"
                          onClick={() => {
                            setActiveLut(null);
                            showToast('LUT .cube dinonaktifkan');
                          }}
                          className="p-1 text-[#A1A1AA] hover:text-[#EF4444]"
                          title="Hapus LUT"
                        >
                          <X className="w-3.5 h-3.5" />
                        </button>
                      )}
                    </div>
                  </div>
                  {activeLut && (
                    <PrecisionSlider
                      label="Kekuatan LUT"
                      value={lutStrength}
                      min={0}
                      max={100}
                      defaultValue={85}
                      unit="%"
                      onChange={setLutStrength}
                    />
                  )}
                </div>

                {/* Simpan & Backup JSON */}
                <div className="flex gap-1.5">
                  <input
                    type="text"
                    value={newPresetName}
                    onChange={(e) => setNewPresetName(e.target.value)}
                    placeholder="Nama preset baru..."
                    className="flex-1 min-w-0 px-2.5 py-1.5 rounded-lg bg-[#09090B] border border-[#27272A] text-[12px] text-[#F4F4F5] focus:outline-none focus:border-[#22D3EE]"
                  />
                  <button
                    type="button"
                    onClick={handleSaveCustomPreset}
                    className="px-3 py-1.5 rounded-lg bg-[#22D3EE] text-[#09090B] text-[12px] font-semibold whitespace-nowrap"
                  >
                    Simpan
                  </button>
                </div>
                <div className="grid grid-cols-3 gap-1.5">
                  <button
                    type="button"
                    onClick={handleExportPresetsJson}
                    className="flex items-center justify-center gap-1 py-1.5 rounded-md border border-[#27272A] bg-[#18181B] text-[10.5px] text-[#A1A1AA] hover:text-[#F4F4F5]"
                  >
                    <Download className="w-3 h-3" /> Ekspor JSON
                  </button>
                  <label className="flex items-center justify-center gap-1 py-1.5 rounded-md border border-[#27272A] bg-[#18181B] text-[10.5px] text-[#A1A1AA] hover:text-[#F4F4F5] cursor-pointer">
                    <Upload className="w-3 h-3" /> Impor JSON
                    <input type="file" accept="application/json,.json" className="hidden" onChange={handleImportPresetsJson} />
                  </label>
                  <label className="flex items-center justify-center gap-1 py-1.5 rounded-md border border-[#22D3EE]/50 bg-[#082F38] text-[10.5px] text-[#22D3EE] font-medium hover:bg-[#0c4350] cursor-pointer">
                    <Upload className="w-3 h-3" /> Impor .xmp
                    <input type="file" accept=".xmp,text/xml,application/xml" multiple className="hidden" onChange={(e) => { void handleImportXmpPreset(e); }} />
                  </label>
                </div>

                {/* Intensitas Preset */}
                {selectedPresetId && (
                  <div className="p-2.5 rounded-lg bg-[#082F38]/55 border border-[#22D3EE]/40">
                    <PrecisionSlider
                      label="Intensitas Preset"
                      value={presetIntensity}
                      min={0}
                      max={100}
                      defaultValue={100}
                      unit="%"
                      hapticSnap={appSettings.hapticSnap}
                      onChange={(v) => {
                        setPresetIntensity(v);
                        const target = allPresets.find((p) => p.id === selectedPresetId);
                        if (target) {
                          updateEdit((cur) => blendPresetWithState(cur, target.state, v));
                        }
                      }}
                      onCommit={commitHistory}
                    />
                  </div>
                )}

                {/* Filter Kategori Preset */}
                <div className="flex items-center gap-1 overflow-x-auto br-scroll pb-0.5">
                  {['Semua', 'Favorit', ...Array.from(new Set(allPresets.map((p) => p.category)))].map((cat) => (
                    <button
                      key={cat}
                      type="button"
                      onClick={() => setPresetCategory(cat)}
                      className={`px-2.5 py-1 rounded-full text-[10.5px] font-medium whitespace-nowrap border transition-colors ${
                        presetCategory === cat
                          ? 'bg-[#082F38] border-[#22D3EE] text-[#22D3EE]'
                          : 'bg-[#18181B] border-[#27272A] text-[#A1A1AA]'
                      }`}
                    >
                      {cat}
                    </button>
                  ))}
                </div>

                {/* Grid Live Thumbnail Preset */}
                <div className="grid grid-cols-2 gap-2">
                  {allPresets
                    .filter((p) => {
                      if (presetCategory === 'Semua') return true;
                      if (presetCategory === 'Favorit') return favoritePresetIds.includes(p.id);
                      return p.category === presetCategory;
                    })
                    .map((preset) => {
                      const isFav = favoritePresetIds.includes(preset.id);
                      const isSelected = selectedPresetId === preset.id;
                      return (
                        <div
                          key={preset.id}
                          onClick={() => {
                            setSelectedPresetId(preset.id);
                            setPresetIntensity(100);
                            updateEdit((cur) => blendPresetWithState(cur, preset.state, 100), true);
                            showToast(`Preset "${preset.name}" diterapkan`);
                          }}
                          className={`group relative rounded-lg border overflow-hidden cursor-pointer bg-[#18181B] transition-colors ${
                            isSelected ? 'border-[#22D3EE]' : 'border-[#27272A] hover:border-[#22D3EE]/60'
                          }`}
                        >
                          <div className="relative h-16 bg-[#09090B] overflow-hidden">
                            {presetThumbs[preset.id] && (
                              <img
                                src={presetThumbs[preset.id]}
                                alt={preset.name}
                                className="w-full h-full object-cover"
                              />
                            )}
                            <button
                              type="button"
                              onClick={(e) => {
                                e.stopPropagation();
                                handleToggleFavoritePreset(preset.id);
                              }}
                              className={`absolute top-1 right-1 p-1 rounded-full bg-black/60 transition-colors ${
                                isFav ? 'text-[#FBBF24]' : 'text-[#A1A1AA] hover:text-white'
                              }`}
                              aria-label="Favorit preset"
                            >
                              <Star className="w-3 h-3" fill={isFav ? 'currentColor' : 'none'} />
                            </button>
                          </div>
                          <div className="p-2">
                            <div className="text-[11.5px] font-medium text-[#F4F4F5] truncate">{preset.name}</div>
                            <div className="text-[10px] text-[#A1A1AA]">{preset.category}</div>
                          </div>
                        </div>
                      );
                    })}
                </div>
              </div>
            )}
          </div>
        </aside>
      </div>

      {/* Modal Pilihan Deteksi Detail Objek (+ / -) */}
      {objectPickerOp !== null && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4">
          <div className="w-full max-w-sm rounded-xl bg-[#18181B] border border-[#27272A] shadow-2xl overflow-hidden">
            <div className="flex items-center justify-between px-4 py-3.5 border-b border-[#27272A]">
              <div>
                <h3 className="text-[14px] font-semibold text-[#F4F4F5]">
                  {objectPickerOp === 'subtract' ? 'Kecualikan Objek (-)' : 'Deteksi Detail Objek (+)'}
                </h3>
                <p className="text-[11px] text-[#A1A1AA]">
                  Segmentasi offline (YOLOv8n-Seg ONNX di APK)
                </p>
              </div>
              <button type="button" onClick={() => setObjectPickerOp(null)} className="text-[#A1A1AA] hover:text-[#F4F4F5]">
                <X className="w-4 h-4" />
              </button>
            </div>
            <div className="p-3 space-y-1.5">
              {DETECTED_OBJECT_OPTIONS.map((opt) => (
                <button
                  key={opt.id}
                  type="button"
                  onClick={() => {
                    if (opt.id === 'tap_select') {
                      setTapSelectMode({ active: true, op: objectPickerOp });
                      setObjectPickerOp(null);
                      showToast('Ketuk langsung objek pada foto untuk memilih');
                    } else {
                      addDetectedObjectMask(opt.id, objectPickerOp);
                    }
                  }}
                  className="w-full text-left px-3.5 py-2.5 rounded-lg bg-[#121215] hover:bg-[#082F38] border border-[#27272A] hover:border-[#22D3EE] text-[13px] font-medium text-[#F4F4F5] transition-colors"
                >
                  {opt.label}
                </button>
              ))}
            </div>
          </div>
        </div>
      )}

      <SyncModal
        open={syncModal !== 'closed'}
        mode={syncModal === 'copy' ? 'copy' : 'sync'}
        photoCount={photos.length}
        selection={syncSelection}
        onChange={setSyncSelection}
        onConfirm={handleConfirmSync}
        onClose={() => setSyncModal('closed')}
      />

      {historyOpen && (
        <div className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-4">
          <div className="w-full max-w-sm rounded-2xl border border-[#27272A] bg-[#18181B] shadow-2xl overflow-hidden flex flex-col max-h-[75vh]">
            <div className="flex items-center justify-between px-4 py-3 border-b border-[#27272A]">
              <h3 className="text-[15px] font-semibold text-[#F4F4F5]">Riwayat Perubahan</h3>
              <button
                type="button"
                onClick={() => setHistoryOpen(false)}
                className="p-1 text-[#A1A1AA] hover:text-[#F4F4F5]"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <div className="p-3 overflow-y-auto br-scroll space-y-1.5">
              {(!activePhoto.historyEntries || activePhoto.historyEntries.length === 0) ? (
                <div className="py-8 text-center text-[12px] text-[#A1A1AA]">
                  Belum ada riwayat perubahan pada foto ini.
                </div>
              ) : (
                [...activePhoto.historyEntries].reverse().map((entry, revIdx) => {
                  const origIdx = activePhoto.historyEntries!.length - 1 - revIdx;
                  return (
                    <button
                      key={`${entry.timestamp}_${origIdx}`}
                      type="button"
                      onClick={() => handleJumpToHistory(origIdx)}
                      className="w-full flex items-center justify-between px-3 py-2 rounded-lg bg-[#121215] border border-[#27272A] hover:border-[#22D3EE] text-left transition-colors"
                    >
                      <span className="text-[12px] text-[#F4F4F5] truncate">{entry.label}</span>
                      <span className="text-[11px] font-mono text-[#22D3EE] shrink-0 ml-2">#{origIdx + 1}</span>
                    </button>
                  );
                })
              )}
            </div>
          </div>
        </div>
      )}

      <input
        ref={restoreInputRef}
        type="file"
        accept="application/json"
        className="hidden"
        onChange={handleRestoreFile}
      />

      <SettingsModal
        open={settingsOpen}
        settings={appSettings}
        activeLutName={activeLut?.name ?? null}
        onChange={(next) => {
          setAppSettings(next);
          setExportSettings((prev) => ({ ...prev, colorSpace: next.colorSpace }));
        }}
        onBackupAll={handleBackupAll}
        onRestoreBackup={() => restoreInputRef.current?.click()}
        onClearCache={() => {
          inpaintedSrcMapRef.current = {};
          setPresetThumbs({});
          showToast('Cache pratinjau lokal dibersihkan');
        }}
        onClose={() => setSettingsOpen(false)}
      />

      <ExportModal
        open={exportOpen}
        isBatchMode={false}
        photoCount={1}
        settings={exportSettings}
        isExporting={isExporting}
        isPaused={isExportPaused}
        progressText={exportProgress}
        onChange={setExportSettings}
        onStartExport={handleStartExport}
        onTogglePause={handleToggleExportPause}
        onCancelExport={handleCancelExport}
        onClose={() => setExportOpen(false)}
      />
    </div>
  );
};
