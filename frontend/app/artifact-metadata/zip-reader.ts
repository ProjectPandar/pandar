const EOCD_SIGNATURE = 0x06054b50;
const ZIP64_LOCATOR_SIGNATURE = 0x07064b50;
const ZIP64_EOCD_SIGNATURE = 0x06064b50;
const CD_SIGNATURE = 0x02014b50;
const LFH_SIGNATURE = 0x04034b50;
const ZIP64_EXTRA_ID = 0x0001;

const MAX_EOCD_SEARCH_BYTES = 22 + 65535;
const MAX_CD_BYTES = 16 * 1024 * 1024;
const COMPRESSION_STORED = 0;
const COMPRESSION_DEFLATE = 8;

const utf8Strict = new TextDecoder("utf-8", { fatal: true });

export type ZipEntry = {
  name: string;
  compressionMethod: number;
  compressedSize: number;
  uncompressedSize: number;
  localHeaderOffset: number;
};

export type ZipDirectory = {
  entries: ZipEntry[];
  truncated: boolean;
  readEntryText: (entry: ZipEntry, maxBytes: number) => Promise<string | null>;
};

export async function readZipDirectory(
  blob: Blob,
  maxEntries: number,
): Promise<ZipDirectory | null> {
  if (blob.size < 22) {
    return null;
  }

  const tailSize = Math.min(blob.size, MAX_EOCD_SEARCH_BYTES);
  const tailOffset = blob.size - tailSize;
  const tail = new Uint8Array(
    await blob.slice(tailOffset, blob.size).arrayBuffer(),
  );
  const eocdOffsetInTail = findEocdOffset(tail);
  if (eocdOffsetInTail < 0) {
    return null;
  }

  const tailView = new DataView(
    tail.buffer,
    tail.byteOffset,
    tail.byteLength,
  );
  let totalEntries = tailView.getUint16(eocdOffsetInTail + 10, true);
  let cdSize = tailView.getUint32(eocdOffsetInTail + 12, true);
  let cdOffset = tailView.getUint32(eocdOffsetInTail + 16, true);

  const needsZip64 =
    totalEntries === 0xffff ||
    cdSize === 0xffffffff ||
    cdOffset === 0xffffffff;
  if (needsZip64) {
    const zip64 = await readZip64Eocd(blob, tailOffset + eocdOffsetInTail);
    if (!zip64) {
      return null;
    }
    totalEntries = zip64.totalEntries;
    cdSize = zip64.cdSize;
    cdOffset = zip64.cdOffset;
  }

  if (
    cdSize > MAX_CD_BYTES ||
    cdOffset < 0 ||
    cdOffset + cdSize > blob.size
  ) {
    return null;
  }

  const cdBytes = new Uint8Array(
    await blob.slice(cdOffset, cdOffset + cdSize).arrayBuffer(),
  );
  const cdView = new DataView(
    cdBytes.buffer,
    cdBytes.byteOffset,
    cdBytes.byteLength,
  );

  const entries: ZipEntry[] = [];
  const limit = Math.min(totalEntries, maxEntries);
  let cursor = 0;

  for (let i = 0; i < limit; i++) {
    if (cursor + 46 > cdBytes.length) {
      return null;
    }
    if (cdView.getUint32(cursor, true) !== CD_SIGNATURE) {
      return null;
    }

    const compressionMethod = cdView.getUint16(cursor + 10, true);
    let compressedSize = cdView.getUint32(cursor + 20, true);
    let uncompressedSize = cdView.getUint32(cursor + 24, true);
    const nameLen = cdView.getUint16(cursor + 28, true);
    const extraLen = cdView.getUint16(cursor + 30, true);
    const commentLen = cdView.getUint16(cursor + 32, true);
    let localHeaderOffset = cdView.getUint32(cursor + 42, true);

    const nameStart = cursor + 46;
    const extraStart = nameStart + nameLen;
    const nextCursor = extraStart + extraLen + commentLen;
    if (nextCursor > cdBytes.length) {
      return null;
    }

    if (
      uncompressedSize === 0xffffffff ||
      compressedSize === 0xffffffff ||
      localHeaderOffset === 0xffffffff
    ) {
      const zip64Fields = readZip64ExtraField(
        cdView,
        extraStart,
        extraLen,
        uncompressedSize === 0xffffffff,
        compressedSize === 0xffffffff,
        localHeaderOffset === 0xffffffff,
      );
      if (!zip64Fields) {
        return null;
      }
      if (zip64Fields.uncompressedSize !== undefined) {
        uncompressedSize = zip64Fields.uncompressedSize;
      }
      if (zip64Fields.compressedSize !== undefined) {
        compressedSize = zip64Fields.compressedSize;
      }
      if (zip64Fields.localHeaderOffset !== undefined) {
        localHeaderOffset = zip64Fields.localHeaderOffset;
      }
    }

    const name = decodeUtf8(cdBytes.subarray(nameStart, extraStart));
    if (name !== null) {
      entries.push({
        name,
        compressionMethod,
        compressedSize,
        uncompressedSize,
        localHeaderOffset,
      });
    }

    cursor = nextCursor;
  }

  return {
    entries,
    truncated: totalEntries > maxEntries,
    readEntryText: (entry, maxBytes) => readEntryText(blob, entry, maxBytes),
  };
}

function findEocdOffset(tail: Uint8Array): number {
  const view = new DataView(tail.buffer, tail.byteOffset, tail.byteLength);
  for (let offset = tail.length - 22; offset >= 0; offset--) {
    if (view.getUint32(offset, true) !== EOCD_SIGNATURE) {
      continue;
    }
    const commentLen = view.getUint16(offset + 20, true);
    if (offset + 22 + commentLen === tail.length) {
      return offset;
    }
  }
  return -1;
}

async function readZip64Eocd(
  blob: Blob,
  eocdAbsoluteOffset: number,
): Promise<{ totalEntries: number; cdSize: number; cdOffset: number } | null> {
  const locatorOffset = eocdAbsoluteOffset - 20;
  if (locatorOffset < 0) {
    return null;
  }
  const locatorBuf = await blob
    .slice(locatorOffset, locatorOffset + 20)
    .arrayBuffer();
  const locatorView = new DataView(locatorBuf);
  if (locatorView.getUint32(0, true) !== ZIP64_LOCATOR_SIGNATURE) {
    return null;
  }
  const zip64EocdOffset = readSafeUint64(locatorView, 8);
  if (zip64EocdOffset === null || zip64EocdOffset + 56 > blob.size) {
    return null;
  }
  const recordBuf = await blob
    .slice(zip64EocdOffset, zip64EocdOffset + 56)
    .arrayBuffer();
  const recordView = new DataView(recordBuf);
  if (recordView.getUint32(0, true) !== ZIP64_EOCD_SIGNATURE) {
    return null;
  }
  const totalEntries = readSafeUint64(recordView, 32);
  const cdSize = readSafeUint64(recordView, 40);
  const cdOffset = readSafeUint64(recordView, 48);
  if (totalEntries === null || cdSize === null || cdOffset === null) {
    return null;
  }
  return { totalEntries, cdSize, cdOffset };
}

function readZip64ExtraField(
  view: DataView,
  extraStart: number,
  extraLen: number,
  needUncompressed: boolean,
  needCompressed: boolean,
  needOffset: boolean,
): {
  uncompressedSize?: number;
  compressedSize?: number;
  localHeaderOffset?: number;
} | null {
  const end = extraStart + extraLen;
  let pos = extraStart;
  while (pos + 4 <= end) {
    const id = view.getUint16(pos, true);
    const size = view.getUint16(pos + 2, true);
    const dataStart = pos + 4;
    const dataEnd = dataStart + size;
    if (dataEnd > end) {
      return null;
    }
    if (id === ZIP64_EXTRA_ID) {
      let fieldPos = dataStart;
      const result: {
        uncompressedSize?: number;
        compressedSize?: number;
        localHeaderOffset?: number;
      } = {};
      if (needUncompressed) {
        if (fieldPos + 8 > dataEnd) return null;
        const val = readSafeUint64(view, fieldPos);
        if (val === null) return null;
        result.uncompressedSize = val;
        fieldPos += 8;
      }
      if (needCompressed) {
        if (fieldPos + 8 > dataEnd) return null;
        const val = readSafeUint64(view, fieldPos);
        if (val === null) return null;
        result.compressedSize = val;
        fieldPos += 8;
      }
      if (needOffset) {
        if (fieldPos + 8 > dataEnd) return null;
        const val = readSafeUint64(view, fieldPos);
        if (val === null) return null;
        result.localHeaderOffset = val;
      }
      return result;
    }
    pos = dataEnd;
  }
  return null;
}

function readSafeUint64(view: DataView, offset: number): number | null {
  const low = view.getUint32(offset, true);
  const high = view.getUint32(offset + 4, true);
  if (high > 0x1fffff) {
    return null;
  }
  return high * 0x100000000 + low;
}

async function readEntryText(
  blob: Blob,
  entry: ZipEntry,
  maxBytes: number,
): Promise<string | null> {
  if (entry.uncompressedSize > maxBytes) {
    return null;
  }
  if (entry.localHeaderOffset + 30 > blob.size) {
    return null;
  }
  const lfhBuf = await blob
    .slice(entry.localHeaderOffset, entry.localHeaderOffset + 30)
    .arrayBuffer();
  const lfhView = new DataView(lfhBuf);
  if (lfhView.getUint32(0, true) !== LFH_SIGNATURE) {
    return null;
  }
  const nameLen = lfhView.getUint16(26, true);
  const extraLen = lfhView.getUint16(28, true);
  const dataStart = entry.localHeaderOffset + 30 + nameLen + extraLen;
  const dataEnd = dataStart + entry.compressedSize;
  if (dataEnd > blob.size) {
    return null;
  }

  const rawBytes = new Uint8Array(
    await blob.slice(dataStart, dataEnd).arrayBuffer(),
  );
  if (entry.compressionMethod === COMPRESSION_STORED) {
    if (rawBytes.byteLength > maxBytes) {
      return null;
    }
    return decodeUtf8(rawBytes);
  }
  if (entry.compressionMethod === COMPRESSION_DEFLATE) {
    const inflated = await inflateRawBounded(rawBytes, maxBytes);
    if (!inflated) {
      return null;
    }
    return decodeUtf8(inflated);
  }
  return null;
}

async function inflateRawBounded(
  compressed: Uint8Array<ArrayBuffer>,
  maxBytes: number,
): Promise<Uint8Array | null> {
  try {
    const stream = new ReadableStream<Uint8Array<ArrayBuffer>>({
      start(controller) {
        controller.enqueue(compressed);
        controller.close();
      },
    }).pipeThrough(new DecompressionStream("deflate-raw"));

    const reader = stream.getReader();
    const chunks: Uint8Array[] = [];
    let total = 0;
    while (true) {
      const { done, value } = await reader.read();
      if (done) {
        break;
      }
      total += value.byteLength;
      if (total > maxBytes) {
        await reader.cancel();
        return null;
      }
      chunks.push(value);
    }

    const combined = new Uint8Array(total);
    let offset = 0;
    for (const chunk of chunks) {
      combined.set(chunk, offset);
      offset += chunk.byteLength;
    }
    return combined;
  } catch {
    return null;
  }
}

function decodeUtf8(bytes: Uint8Array): string | null {
  try {
    return utf8Strict.decode(bytes);
  } catch {
    return null;
  }
}
