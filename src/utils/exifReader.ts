export interface ExifQuickInfo {
  camera: string;
  shutter: string;
  aperture: string;
  iso: string;
  focal: string;
  resolution: string;
  fileSize: string;
  date: string;
}

/** Format ukuran byte ke KB/MB ringkas */
export function formatByteSize(bytes?: number): string {
  if (!bytes || bytes <= 0) return '–';
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1).replace('.', ',')} MB`;
}

/** Ekstrak ringkasan EXIF dari string yang sudah ada tanpa memanggil server */
export function parseQuickExifInfo(
  exifText: string,
  dimensions: string,
  fileSizeBytes?: number,
  capturedDate?: string
): ExifQuickInfo {
  const parts = exifText.split('·').map((s) => s.trim()).filter(Boolean);
  let camera = '';
  let focal = '';
  let aperture = '';
  let iso = '';
  let shutter = '';

  for (const part of parts) {
    if (!aperture && /^f\/[\d.]+$/i.test(part)) aperture = part;
    else if (!iso && /^ISO\s*\d+$/i.test(part)) iso = part;
    else if (!focal && /^\d+(\.\d+)?mm$/i.test(part)) focal = part;
    else if (!shutter && /^(1\/\d+|\d+(\.\d+)?s)$/i.test(part)) shutter = part;
    else if (!camera && !/berkas lokal|tanpa cloud/i.test(part)) camera = part;
  }

  return {
    camera: camera || 'Kamera / Berkas Lokal',
    shutter: shutter || '–',
    aperture: aperture || '–',
    iso: iso || '–',
    focal: focal || '–',
    resolution: dimensions || '–',
    fileSize: formatByteSize(fileSizeBytes),
    date: capturedDate || '–',
  };
}

/** Baca tag EXIF dasar langsung dari header JPEG APP1 di browser (100% offline). */
export async function readJpegExifQuick(file: File): Promise<string> {
  if (!/\.jpe?g$/i.test(file.name) && file.type !== 'image/jpeg') {
    return '';
  }
  try {
    const slice = file.slice(0, 128 * 1024);
    const buf = await slice.arrayBuffer();
    const view = new DataView(buf);
    if (view.byteLength < 4 || view.getUint16(0) !== 0xffd8) return '';

    let offset = 2;
    while (offset + 4 < view.byteLength) {
      const marker = view.getUint16(offset);
      offset += 2;
      if (marker === 0xffe1) {
        const len = view.getUint16(offset);
        if (offset + 8 > view.byteLength) return '';
        const header =
          String.fromCharCode(
            view.getUint8(offset + 2),
            view.getUint8(offset + 3),
            view.getUint8(offset + 4),
            view.getUint8(offset + 5)
          );
        if (header !== 'Exif') {
          offset += len;
          continue;
        }
        const tiffStart = offset + 8;
        const little = view.getUint16(tiffStart) === 0x4949;
        const getU16 = (pos: number) => view.getUint16(pos, little);
        const getU32 = (pos: number) => view.getUint32(pos, little);
        const getRational = (pos: number) => {
          const num = getU32(pos);
          const den = getU32(pos + 4);
          return den ? num / den : 0;
        };
        const readAscii = (pos: number, count: number) => {
          let s = '';
          const max = Math.min(view.byteLength, pos + count);
          for (let i = pos; i < max; i++) {
            const c = view.getUint8(i);
            if (c === 0) break;
            s += String.fromCharCode(c);
          }
          return s.trim();
        };

        let model = '';
        let shutter = '';
        let aperture = '';
        let iso = '';
        let focal = '';

        const readIfd = (ifdOffset: number) => {
          if (ifdOffset <= 0 || tiffStart + ifdOffset + 2 > view.byteLength) return;
          const entries = getU16(tiffStart + ifdOffset);
          for (let i = 0; i < entries; i++) {
            const ePos = tiffStart + ifdOffset + 2 + i * 12;
            if (ePos + 12 > view.byteLength) break;
            const tag = getU16(ePos);
            const count = getU32(ePos + 4);
            const valOffset = getU32(ePos + 8);
            const dataPos = tiffStart + valOffset;

            if (tag === 0x0110 && count > 1 && dataPos < view.byteLength) {
              model = readAscii(dataPos, count);
            } else if (tag === 0x8769) {
              readIfd(valOffset);
            } else if (tag === 0x829a && dataPos + 8 <= view.byteLength) {
              const t = getRational(dataPos);
              if (t > 0) {
                shutter = t >= 1 ? `${t.toFixed(1)}s` : `1/${Math.round(1 / t)}`;
              }
            } else if (tag === 0x829d && dataPos + 8 <= view.byteLength) {
              const f = getRational(dataPos);
              if (f > 0) aperture = `f/${Number.isInteger(f) ? f : f.toFixed(1)}`;
            } else if (tag === 0x8827) {
              const v = getU16(ePos + 8);
              if (v > 0) iso = `ISO ${v}`;
            } else if (tag === 0x920a && dataPos + 8 <= view.byteLength) {
              const fl = getRational(dataPos);
              if (fl > 0) focal = `${Math.round(fl)}mm`;
            }
          }
        };

        const firstIfd = getU32(tiffStart + 4);
        readIfd(firstIfd);

        return [model, focal, aperture, shutter, iso].filter(Boolean).join(' · ');
      }
      if ((marker & 0xff00) !== 0xff00) break;
      const segLen = view.getUint16(offset);
      offset += segLen;
    }
  } catch {
    return '';
  }
  return '';
}
