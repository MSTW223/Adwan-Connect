export interface ZipFileEntry {
  path: string;
  content: string;
}

const CRC_TABLE = (() => {
  const table = new Uint32Array(256);
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) {
      c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    }
    table[n] = c >>> 0;
  }
  return table;
})();

function crc32(bytes: Uint8Array): number {
  let crc = 0xffffffff;
  for (let i = 0; i < bytes.length; i++) {
    crc = CRC_TABLE[(crc ^ bytes[i]) & 0xff] ^ (crc >>> 8);
  }
  return (crc ^ 0xffffffff) >>> 0;
}

function writeUint16LE(view: DataView, offset: number, val: number) {
  view.setUint16(offset, val & 0xffff, true);
}

function writeUint32LE(view: DataView, offset: number, val: number) {
  view.setUint32(offset, val >>> 0, true);
}

export function buildZipBlob(entries: ZipFileEntry[]): Blob {
  const encoder = new TextEncoder();
  const localRecords: Uint8Array[] = [];
  const centralRecords: Uint8Array[] = [];
  let offset = 0;

  for (const entry of entries) {
    const cleanPath = entry.path.replace(/^\/+/, '');
    const nameBytes = encoder.encode(cleanPath);
    const dataBytes = encoder.encode(entry.content);
    const checksum = crc32(dataBytes);

    const localHeader = new Uint8Array(30 + nameBytes.length);
    const lhView = new DataView(localHeader.buffer);
    writeUint32LE(lhView, 0, 0x04034b50);
    writeUint16LE(lhView, 4, 20);
    writeUint16LE(lhView, 6, 0x0800);
    writeUint16LE(lhView, 8, 0);
    writeUint16LE(lhView, 10, 0);
    writeUint16LE(lhView, 12, 0x5421);
    writeUint32LE(lhView, 14, checksum);
    writeUint32LE(lhView, 18, dataBytes.length);
    writeUint32LE(lhView, 22, dataBytes.length);
    writeUint16LE(lhView, 26, nameBytes.length);
    writeUint16LE(lhView, 28, 0);
    localHeader.set(nameBytes, 30);

    localRecords.push(localHeader, dataBytes);

    const centralHeader = new Uint8Array(46 + nameBytes.length);
    const chView = new DataView(centralHeader.buffer);
    writeUint32LE(chView, 0, 0x02014b50);
    writeUint16LE(chView, 4, 20);
    writeUint16LE(chView, 6, 20);
    writeUint16LE(chView, 8, 0x0800);
    writeUint16LE(chView, 10, 0);
    writeUint16LE(chView, 12, 0);
    writeUint16LE(chView, 14, 0x5421);
    writeUint32LE(chView, 16, checksum);
    writeUint32LE(chView, 20, dataBytes.length);
    writeUint32LE(chView, 24, dataBytes.length);
    writeUint16LE(chView, 28, nameBytes.length);
    writeUint16LE(chView, 30, 0);
    writeUint16LE(chView, 32, 0);
    writeUint16LE(chView, 34, 0);
    writeUint16LE(chView, 36, 0);
    writeUint32LE(chView, 38, 0);
    writeUint32LE(chView, 42, offset);
    centralHeader.set(nameBytes, 46);

    centralRecords.push(centralHeader);
    offset += localHeader.length + dataBytes.length;
  }

  let centralSize = 0;
  for (const c of centralRecords) {
    centralSize += c.length;
  }

  const endRecord = new Uint8Array(22);
  const endView = new DataView(endRecord.buffer);
  writeUint32LE(endView, 0, 0x06054b50);
  writeUint16LE(endView, 4, 0);
  writeUint16LE(endView, 6, 0);
  writeUint16LE(endView, 8, entries.length);
  writeUint16LE(endView, 10, entries.length);
  writeUint32LE(endView, 12, centralSize);
  writeUint32LE(endView, 16, offset);
  writeUint16LE(endView, 20, 0);

  const totalLen = offset + centralSize + endRecord.length;
  const merged = new Uint8Array(new ArrayBuffer(totalLen));
  let cursor = 0;

  for (const part of localRecords) {
    merged.set(part, cursor);
    cursor += part.length;
  }
  for (const part of centralRecords) {
    merged.set(part, cursor);
    cursor += part.length;
  }
  merged.set(endRecord, cursor);

  return new Blob([merged.buffer], { type: 'application/zip' });
}

export function triggerZipDownload(filename: string, entries: ZipFileEntry[]) {
  const blob = buildZipBlob(entries);
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = filename;
  document.body.appendChild(anchor);
  anchor.click();
  document.body.removeChild(anchor);
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
