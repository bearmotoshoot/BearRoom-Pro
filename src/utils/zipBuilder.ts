export interface ZipFileEntry {
  path: string;
  content: string | Uint8Array;
}

const CRC_TABLE = new Uint32Array(256);
for (let i = 0; i < 256; i++) {
  let c = i;
  for (let j = 0; j < 8; j++) {
    c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
  }
  CRC_TABLE[i] = c >>> 0;
}

function crc32(bytes: Uint8Array): number {
  let c = 0xffffffff;
  for (let i = 0; i < bytes.length; i++) {
    c = CRC_TABLE[(c ^ bytes[i]) & 0xff] ^ (c >>> 8);
  }
  return (c ^ 0xffffffff) >>> 0;
}

function writeUint16(arr: Uint8Array, offset: number, val: number) {
  arr[offset] = val & 0xff;
  arr[offset + 1] = (val >>> 8) & 0xff;
}

function writeUint32(arr: Uint8Array, offset: number, val: number) {
  arr[offset] = val & 0xff;
  arr[offset + 1] = (val >>> 8) & 0xff;
  arr[offset + 2] = (val >>> 16) & 0xff;
  arr[offset + 3] = (val >>> 24) & 0xff;
}

/**
 * Pure-TS zero-dependency ZIP (STORE) archive builder so users can download
 * the complete Android Studio project cleanly right from the browser.
 */
export function buildZipBlob(entries: ZipFileEntry[]): Blob {
  const encoder = new TextEncoder();
  const localParts: Uint8Array[] = [];
  const centralParts: Uint8Array[] = [];
  let offset = 0;

  for (const entry of entries) {
    const cleanPath = entry.path.replace(/^\/+/, '');
    const nameBytes = encoder.encode(cleanPath);
    const data = typeof entry.content === 'string' ? encoder.encode(entry.content) : entry.content;
    const crc = crc32(data);

    // Local File Header (30 + nameLen)
    const lfh = new Uint8Array(30 + nameBytes.length);
    writeUint32(lfh, 0, 0x04034b50);
    writeUint16(lfh, 4, 20);
    writeUint16(lfh, 6, 0x0800); // UTF-8
    writeUint16(lfh, 8, 0); // STORE
    writeUint16(lfh, 10, 0);
    writeUint16(lfh, 12, 0x5421);
    writeUint32(lfh, 14, crc);
    writeUint32(lfh, 18, data.length);
    writeUint32(lfh, 22, data.length);
    writeUint16(lfh, 26, nameBytes.length);
    writeUint16(lfh, 28, 0);
    lfh.set(nameBytes, 30);

    localParts.push(lfh, data);

    // Central Directory Header (46 + nameLen)
    const cdh = new Uint8Array(46 + nameBytes.length);
    writeUint32(cdh, 0, 0x02014b50);
    writeUint16(cdh, 4, 20);
    writeUint16(cdh, 6, 20);
    writeUint16(cdh, 8, 0x0800);
    writeUint16(cdh, 10, 0);
    writeUint16(cdh, 12, 0);
    writeUint16(cdh, 14, 0x5421);
    writeUint32(cdh, 16, crc);
    writeUint32(cdh, 20, data.length);
    writeUint32(cdh, 24, data.length);
    writeUint16(cdh, 28, nameBytes.length);
    writeUint16(cdh, 30, 0);
    writeUint16(cdh, 32, 0);
    writeUint16(cdh, 34, 0);
    writeUint16(cdh, 36, 0);
    writeUint32(cdh, 38, 0);
    writeUint32(cdh, 42, offset);
    cdh.set(nameBytes, 46);

    centralParts.push(cdh);
    offset += lfh.length + data.length;
  }

  let cdSize = 0;
  for (const p of centralParts) cdSize += p.length;

  const eocd = new Uint8Array(22);
  writeUint32(eocd, 0, 0x06054b50);
  writeUint16(eocd, 4, 0);
  writeUint16(eocd, 6, 0);
  writeUint16(eocd, 8, entries.length);
  writeUint16(eocd, 10, entries.length);
  writeUint32(eocd, 12, cdSize);
  writeUint32(eocd, 16, offset);
  writeUint16(eocd, 20, 0);

  const blobParts: BlobPart[] = [...localParts, ...centralParts, eocd].map(
    (u) => new Uint8Array(u) as BlobPart
  );
  return new Blob(blobParts, { type: 'application/zip' });
}

export function triggerDownload(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  setTimeout(() => URL.revokeObjectURL(url), 1500);
}
