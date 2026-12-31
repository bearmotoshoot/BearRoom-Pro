/**
 * Parser & interpolator trilinear offline untuk file Color Grading 3D LUT `.cube` (Adobe/DaVinci).
 */
export interface CubeLut {
  name: string;
  size: number;
  data: Float32Array; // length = size^3 * 3 (RGB 0..1)
}

export function parseCubeLut(rawText: string, name: string): CubeLut | null {
  const lines = rawText.split(/\r?\n/);
  let size = 0;
  const values: number[] = [];

  for (const raw of lines) {
    const line = raw.trim();
    if (!line || line.startsWith('#')) continue;
    if (line.startsWith('LUT_3D_SIZE')) {
      const parts = line.split(/\s+/);
      size = parseInt(parts[1] ?? '0', 10);
      continue;
    }
    if (
      line.startsWith('TITLE') ||
      line.startsWith('DOMAIN_MIN') ||
      line.startsWith('DOMAIN_MAX') ||
      line.startsWith('LUT_1D_SIZE')
    ) {
      continue;
    }
    const nums = line.split(/\s+/);
    if (nums.length >= 3) {
      const r = parseFloat(nums[0]);
      const g = parseFloat(nums[1]);
      const b = parseFloat(nums[2]);
      if (Number.isFinite(r) && Number.isFinite(g) && Number.isFinite(b)) {
        values.push(r, g, b);
      }
    }
  }

  if (size < 2 || size > 65 || values.length < size * size * size * 3) {
    return null;
  }

  return {
    name: name.replace(/\.cube$/i, ''),
    size,
    data: new Float32Array(values.slice(0, size * size * size * 3)),
  };
}

export function sampleCubeLut(
  lut: CubeLut,
  r: number,
  g: number,
  b: number
): [number, number, number] {
  const s = lut.size;
  const d = lut.data;
  const maxIdx = s - 1;
  const rf = Math.max(0, Math.min(1, r)) * maxIdx;
  const gf = Math.max(0, Math.min(1, g)) * maxIdx;
  const bf = Math.max(0, Math.min(1, b)) * maxIdx;

  const r0 = Math.floor(rf);
  const g0 = Math.floor(gf);
  const b0 = Math.floor(bf);
  const r1 = Math.min(maxIdx, r0 + 1);
  const g1 = Math.min(maxIdx, g0 + 1);
  const b1 = Math.min(maxIdx, b0 + 1);
  const dr = rf - r0;
  const dg = gf - g0;
  const db = bf - b0;

  const idx = (ri: number, gi: number, bi: number) => (bi * s * s + gi * s + ri) * 3;
  const i000 = idx(r0, g0, b0);
  const i100 = idx(r1, g0, b0);
  const i010 = idx(r0, g1, b0);
  const i110 = idx(r1, g1, b0);
  const i001 = idx(r0, g0, b1);
  const i101 = idx(r1, g0, b1);
  const i011 = idx(r0, g1, b1);
  const i111 = idx(r1, g1, b1);

  const lerp = (a: number, bVal: number, t: number) => a + (bVal - a) * t;
  const tri = (ch: number) => {
    const c00 = lerp(d[i000 + ch], d[i100 + ch], dr);
    const c10 = lerp(d[i010 + ch], d[i110 + ch], dr);
    const c01 = lerp(d[i001 + ch], d[i101 + ch], dr);
    const c11 = lerp(d[i011 + ch], d[i111 + ch], dr);
    const c0 = lerp(c00, c10, dg);
    const c1 = lerp(c01, c11, dg);
    return lerp(c0, c1, db);
  };

  return [tri(0), tri(1), tri(2)];
}
