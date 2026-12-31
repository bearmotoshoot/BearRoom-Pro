export interface CullingAnalysisResult {
  sharpnessScore: number;
  isBlurry: boolean;
  isSubjectCropped: boolean;
  croppedEdges: string[];
  focusZoneLabel: string;
}

function loadImage(src: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.onload = () => resolve(img);
    img.onerror = () => reject(new Error('Gagal memuat foto untuk analisis'));
    img.src = src;
  });
}

/**
 * 100% offline image quality & framing analyzer:
 * - Downscales image to ~160px on long edge.
 * - Computes Laplacian variance on luminance for blur detection.
 * - Checks edge-band gradient/contrast energy relative to interior to flag large cropped subjects.
 */
export async function analyzeImageForCulling(src: string): Promise<CullingAnalysisResult> {
  const img = await loadImage(src);
  const maxDim = 160;
  const srcW = img.naturalWidth || img.width;
  const srcH = img.naturalHeight || img.height;
  if (srcW < 8 || srcH < 8) {
    return {
      sharpnessScore: 100,
      isBlurry: false,
      isSubjectCropped: false,
      croppedEdges: [],
      focusZoneLabel: 'Subjek',
    };
  }

  const scale = Math.min(1, maxDim / Math.max(srcW, srcH));
  const w = Math.max(16, Math.round(srcW * scale));
  const h = Math.max(16, Math.round(srcH * scale));

  const canvas = document.createElement('canvas');
  canvas.width = w;
  canvas.height = h;
  const ctx = canvas.getContext('2d', { willReadFrequently: true });
  if (!ctx) {
    return {
      sharpnessScore: 100,
      isBlurry: false,
      isSubjectCropped: false,
      croppedEdges: [],
      focusZoneLabel: 'Subjek',
    };
  }

  ctx.drawImage(img, 0, 0, w, h);
  const data = ctx.getImageData(0, 0, w, h).data;
  const luma = new Float32Array(w * h);

  for (let i = 0; i < w * h; i++) {
    const o = i * 4;
    luma[i] = 0.2126 * data[o] + 0.7152 * data[o + 1] + 0.0722 * data[o + 2];
  }

  // 1) Laplacian variance — fokus pada area subjek / wajah (fallback tengah untuk helm/visor gelap)
  let lapSum = 0;
  let lapSqSum = 0;
  let lapCount = 0;
  const gradMap = new Float32Array(w * h);
  const lapMap = new Float32Array(w * h);

  // Deteksi piksel bernuansa kulit / helm-wajah di bagian atas-tengah (15%..62% Y, 20%..80% X)
  let skinCount = 0;
  let faceMinX = w, faceMaxX = 0, faceMinY = h, faceMaxY = 0;
  for (let y = 1; y < h - 1; y++) {
    const row = y * w;
    for (let x = 1; x < w - 1; x++) {
      const idx = row + x;
      const c = luma[idx];
      const l = luma[idx - 1];
      const r = luma[idx + 1];
      const t = luma[idx - w];
      const b = luma[idx + w];

      const lap = l + r + t + b - 4 * c;
      lapMap[idx] = lap;
      lapSum += lap;
      lapSqSum += lap * lap;
      lapCount++;

      gradMap[idx] = Math.abs(r - l) + Math.abs(b - t);

      if (x >= w * 0.2 && x <= w * 0.8 && y >= h * 0.12 && y <= h * 0.62) {
        const o = idx * 4;
        const crR = data[o];
        const crG = data[o + 1];
        const crB = data[o + 2];
        const cb = 128 - 0.168736 * crR - 0.331264 * crG + 0.5 * crB;
        const cr = 128 + 0.5 * crR - 0.418688 * crG - 0.081312 * crB;
        if (cb >= 77 && cb <= 127 && cr >= 133 && cr <= 173 && c > 35) {
          skinCount++;
          if (x < faceMinX) faceMinX = x;
          if (x > faceMaxX) faceMaxX = x;
          if (y < faceMinY) faceMinY = y;
          if (y > faceMaxY) faceMaxY = y;
        }
      }
    }
  }

  let focusX0 = Math.floor(w * 0.25);
  let focusX1 = Math.floor(w * 0.75);
  let focusY0 = Math.floor(h * 0.22);
  let focusY1 = Math.floor(h * 0.78);
  let focusZoneLabel = 'Subjek Tengah';
  if (skinCount >= Math.max(18, (w * h) * 0.008) && faceMaxX > faceMinX + 6 && faceMaxY > faceMinY + 6) {
    focusX0 = Math.max(1, faceMinX - 4);
    focusX1 = Math.min(w - 1, faceMaxX + 4);
    focusY0 = Math.max(1, faceMinY - 4);
    focusY1 = Math.min(h - 1, faceMaxY + 4);
    focusZoneLabel = 'Wajah/Subjek';
  }

  let subjSum = 0;
  let subjSq = 0;
  let subjCount = 0;
  for (let y = focusY0; y < focusY1; y++) {
    const row = y * w;
    for (let x = focusX0; x < focusX1; x++) {
      const v = lapMap[row + x];
      subjSum += v;
      subjSq += v * v;
      subjCount++;
    }
  }

  const globalMean = lapCount > 0 ? lapSum / lapCount : 0;
  const globalVar = lapCount > 0 ? Math.max(0, lapSqSum / lapCount - globalMean * globalMean) : 0;
  const subjMean = subjCount > 0 ? subjSum / subjCount : 0;
  const subjVar = subjCount > 0 ? Math.max(0, subjSq / subjCount - subjMean * subjMean) : globalVar;

  // Bobot 70% area subjek/wajah + 30% frame penuh agar bokeh halus tidak dianggap foto buram
  const lapVariance = subjVar * 0.7 + globalVar * 0.3;
  const sharpnessScore = Math.round(Math.min(100, (lapVariance / 22) * 10));
  const isBlurry = lapVariance < 75;

  // 2) Edge-band salience/contrast density to detect large objects cut off at frame borders
  const band = Math.max(3, Math.round(Math.min(w, h) * 0.055));
  let centerSum = 0;
  let centerCount = 0;
  const cx0 = Math.floor(w * 0.25);
  const cx1 = Math.floor(w * 0.75);
  const cy0 = Math.floor(h * 0.25);
  const cy1 = Math.floor(h * 0.75);
  for (let y = cy0; y < cy1; y++) {
    const row = y * w;
    for (let x = cx0; x < cx1; x++) {
      centerSum += gradMap[row + x];
      centerCount++;
    }
  }
  const centerAvg = centerCount > 0 ? centerSum / centerCount : 1;

  // Measure high-energy fraction & mean gradient along each edge band
  const calcEdgeActivity = (x0: number, x1: number, y0: number, y1: number) => {
    let sum = 0;
    let strong = 0;
    let count = 0;
    const thresh = Math.max(18, centerAvg * 1.15);
    for (let y = y0; y < y1; y++) {
      const row = y * w;
      for (let x = x0; x < x1; x++) {
        const g = gradMap[row + x];
        sum += g;
        if (g >= thresh) strong++;
        count++;
      }
    }
    const mean = count > 0 ? sum / count : 0;
    const strongRatio = count > 0 ? strong / count : 0;
    return { mean, strongRatio };
  };

  const top = calcEdgeActivity(band, w - band, 1, band + 1);
  const bottom = calcEdgeActivity(band, w - band, h - band - 1, h - 1);
  const left = calcEdgeActivity(1, band + 1, band, h - band);
  const right = calcEdgeActivity(w - band - 1, w - 1, band, h - band);

  const croppedEdges: string[] = [];
  const checkEdge = (label: string, stats: { mean: number; strongRatio: number }) => {
    if (centerAvg > 8 && stats.mean > centerAvg * 1.12 && stats.strongRatio > 0.22) {
      croppedEdges.push(label);
    }
  };

  checkEdge('Atas', top);
  checkEdge('Bawah', bottom);
  checkEdge('Kiri', left);
  checkEdge('Kanan', right);

  return {
    sharpnessScore,
    isBlurry,
    isSubjectCropped: croppedEdges.length > 0,
    croppedEdges,
    focusZoneLabel,
  };
}
