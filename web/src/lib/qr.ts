/**
 * Pure TypeScript ISO/IEC 18004 Byte-mode QR Code matrix generator (Versions 1..10, EC Level L).
 * Zero external network calls or dependencies.
 */

export interface QrMatrix {
  version: number;
  size: number;
  modules: boolean[][];
}

interface VersionSpec {
  version: number;
  ecPerBlock: number;
  g1Blocks: number;
  g1Data: number;
  g2Blocks: number;
  g2Data: number;
  alignment: number[];
}

// ISO/IEC 18004 Error Correction Level L table for Versions 1..10 (up to 271 payload bytes).
const VERSION_SPECS_L: readonly VersionSpec[] = [
  { version: 1, ecPerBlock: 7, g1Blocks: 1, g1Data: 19, g2Blocks: 0, g2Data: 0, alignment: [] },
  { version: 2, ecPerBlock: 10, g1Blocks: 1, g1Data: 34, g2Blocks: 0, g2Data: 0, alignment: [6, 18] },
  { version: 3, ecPerBlock: 15, g1Blocks: 1, g1Data: 55, g2Blocks: 0, g2Data: 0, alignment: [6, 22] },
  { version: 4, ecPerBlock: 20, g1Blocks: 1, g1Data: 80, g2Blocks: 0, g2Data: 0, alignment: [6, 26] },
  { version: 5, ecPerBlock: 26, g1Blocks: 1, g1Data: 108, g2Blocks: 0, g2Data: 0, alignment: [6, 30] },
  { version: 6, ecPerBlock: 18, g1Blocks: 2, g1Data: 68, g2Blocks: 0, g2Data: 0, alignment: [6, 34] },
  { version: 7, ecPerBlock: 20, g1Blocks: 2, g1Data: 78, g2Blocks: 0, g2Data: 0, alignment: [6, 22, 38] },
  { version: 8, ecPerBlock: 24, g1Blocks: 2, g1Data: 97, g2Blocks: 0, g2Data: 0, alignment: [6, 24, 42] },
  { version: 9, ecPerBlock: 30, g1Blocks: 2, g1Data: 116, g2Blocks: 0, g2Data: 0, alignment: [6, 26, 46] },
  { version: 10, ecPerBlock: 18, g1Blocks: 2, g1Data: 68, g2Blocks: 2, g2Data: 69, alignment: [6, 28, 50] },
];

const GF_EXP = new Uint8Array(512);
const GF_LOG = new Uint8Array(256);

(() => {
  let x = 1;
  for (let i = 0; i < 255; i++) {
    GF_EXP[i] = x;
    GF_LOG[x] = i;
    x <<= 1;
    if (x & 0x100) {
      x ^= 0x11d;
    }
  }
  for (let i = 255; i < 512; i++) {
    GF_EXP[i] = GF_EXP[i - 255];
  }
})();

function gfMul(a: number, b: number): number {
  if (a === 0 || b === 0) return 0;
  return GF_EXP[GF_LOG[a] + GF_LOG[b]];
}

function rsGeneratorPoly(degree: number): Uint8Array {
  let poly = new Uint8Array([1]);
  for (let i = 0; i < degree; i++) {
    const next = new Uint8Array(poly.length + 1);
    const root = GF_EXP[i];
    for (let j = 0; j < poly.length; j++) {
      next[j] ^= poly[j];
      next[j + 1] ^= gfMul(poly[j], root);
    }
    poly = next;
  }
  return poly;
}

function rsComputeRemainder(data: Uint8Array, ecCount: number): Uint8Array {
  const gen = rsGeneratorPoly(ecCount);
  const res = new Uint8Array(data.length + ecCount);
  res.set(data, 0);
  for (let i = 0; i < data.length; i++) {
    const factor = res[i];
    if (factor !== 0) {
      for (let j = 0; j < gen.length; j++) {
        res[i + j] ^= gfMul(gen[j], factor);
      }
    }
  }
  return res.slice(data.length);
}

function computeFormatBits(mask: number): number {
  // EC Level L indicator in ISO/IEC 18004 format string is 0b01
  const data = (0b01 << 3) | mask;
  let rem = data << 10;
  const gen = 0x537;
  for (let bit = 14; bit >= 10; bit--) {
    if ((rem >> bit) & 1) {
      rem ^= gen << (bit - 10);
    }
  }
  return ((data << 10) | rem) ^ 0x5412;
}

function computeVersionBits(version: number): number {
  let rem = version << 12;
  const gen = 0x1f25;
  for (let bit = 17; bit >= 12; bit--) {
    if ((rem >> bit) & 1) {
      rem ^= gen << (bit - 12);
    }
  }
  return (version << 12) | rem;
}

function selectVersion(byteLength: number): VersionSpec {
  for (const spec of VERSION_SPECS_L) {
    const totalDataCodewords =
      spec.g1Blocks * spec.g1Data + spec.g2Blocks * spec.g2Data;
    const cciBits = spec.version <= 9 ? 8 : 16;
    const neededBits = 4 + cciBits + byteLength * 8;
    if (neededBits <= totalDataCodewords * 8) {
      return spec;
    }
  }
  throw new Error(
    `Input exceeds supported QR payload capacity (${byteLength} bytes > 271 bytes).`
  );
}

function encodeDataCodewords(bytes: Uint8Array, spec: VersionSpec): number[] {
  const totalDataCodewords =
    spec.g1Blocks * spec.g1Data + spec.g2Blocks * spec.g2Data;
  const maxBits = totalDataCodewords * 8;
  const bits: number[] = [];

  const pushBits = (value: number, width: number) => {
    for (let i = width - 1; i >= 0; i--) {
      bits.push((value >> i) & 1);
    }
  };

  // Byte mode indicator (0100) + character count
  pushBits(0b0100, 4);
  pushBits(bytes.length, spec.version <= 9 ? 8 : 16);
  for (const b of bytes) {
    pushBits(b, 8);
  }

  // Terminator (up to 4 zero bits)
  for (let i = 0; i < 4 && bits.length < maxBits; i++) {
    bits.push(0);
  }
  // Pad to byte boundary
  while (bits.length % 8 !== 0) {
    bits.push(0);
  }

  const codewords: number[] = [];
  for (let i = 0; i < bits.length; i += 8) {
    let val = 0;
    for (let j = 0; j < 8; j++) {
      val = (val << 1) | bits[i + j];
    }
    codewords.push(val);
  }

  const padBytes = [0xec, 0x11];
  let padIdx = 0;
  while (codewords.length < totalDataCodewords) {
    codewords.push(padBytes[padIdx]);
    padIdx ^= 1;
  }
  return codewords;
}

function buildFinalBitStream(dataCodewords: number[], spec: VersionSpec): number[] {
  const dataBlocks: Uint8Array[] = [];
  const ecBlocks: Uint8Array[] = [];
  let offset = 0;

  for (let i = 0; i < spec.g1Blocks; i++) {
    const block = Uint8Array.from(dataCodewords.slice(offset, offset + spec.g1Data));
    offset += spec.g1Data;
    dataBlocks.push(block);
    ecBlocks.push(rsComputeRemainder(block, spec.ecPerBlock));
  }
  for (let i = 0; i < spec.g2Blocks; i++) {
    const block = Uint8Array.from(dataCodewords.slice(offset, offset + spec.g2Data));
    offset += spec.g2Data;
    dataBlocks.push(block);
    ecBlocks.push(rsComputeRemainder(block, spec.ecPerBlock));
  }

  const interleaved: number[] = [];
  const maxDataLen = Math.max(spec.g1Data, spec.g2Data);
  for (let col = 0; col < maxDataLen; col++) {
    for (const block of dataBlocks) {
      if (col < block.length) interleaved.push(block[col]);
    }
  }
  for (let col = 0; col < spec.ecPerBlock; col++) {
    for (const ec of ecBlocks) {
      interleaved.push(ec[col]);
    }
  }

  const bitStream: number[] = [];
  for (const cw of interleaved) {
    for (let b = 7; b >= 0; b--) {
      bitStream.push((cw >> b) & 1);
    }
  }
  return bitStream;
}

function createTemplateGrid(spec: VersionSpec): {
  size: number;
  modules: boolean[][];
  isFunc: boolean[][];
} {
  const size = spec.version * 4 + 17;
  const modules = Array.from({ length: size }, () => Array<boolean>(size).fill(false));
  const isFunc = Array.from({ length: size }, () => Array<boolean>(size).fill(false));

  const setFn = (r: number, c: number, dark: boolean) => {
    if (r >= 0 && r < size && c >= 0 && c < size) {
      modules[r][c] = dark;
      isFunc[r][c] = true;
    }
  };

  const drawFinder = (top: number, left: number) => {
    for (let dr = -1; dr <= 7; dr++) {
      for (let dc = -1; dc <= 7; dc++) {
        const r = top + dr;
        const c = left + dc;
        if (r < 0 || r >= size || c < 0 || c >= size) continue;
        const inOuter = dr >= 0 && dr <= 6 && dc >= 0 && dc <= 6;
        const isBorder = dr === 0 || dr === 6 || dc === 0 || dc === 6;
        const isInner = dr >= 2 && dr <= 4 && dc >= 2 && dc <= 4;
        setFn(r, c, inOuter && (isBorder || isInner));
      }
    }
  };

  drawFinder(0, 0);
  drawFinder(0, size - 7);
  drawFinder(size - 7, 0);

  // Timing patterns
  for (let i = 8; i < size - 8; i++) {
    const dark = i % 2 === 0;
    setFn(6, i, dark);
    setFn(i, 6, dark);
  }

  // Alignment patterns
  const centers = spec.alignment;
  for (const rCenter of centers) {
    for (const cCenter of centers) {
      const overlapsTopLeft = rCenter <= 8 && cCenter <= 8;
      const overlapsTopRight = rCenter <= 8 && cCenter >= size - 8;
      const overlapsBottomLeft = rCenter >= size - 8 && cCenter <= 8;
      if (overlapsTopLeft || overlapsTopRight || overlapsBottomLeft) continue;

      for (let dr = -2; dr <= 2; dr++) {
        for (let dc = -2; dc <= 2; dc++) {
          const isEdge = Math.abs(dr) === 2 || Math.abs(dc) === 2;
          const isCenter = dr === 0 && dc === 0;
          setFn(rCenter + dr, cCenter + dc, isEdge || isCenter);
        }
      }
    }
  }

  // Reserve format info modules + fixed dark module
  for (let i = 0; i < 9; i++) {
    if (i !== 6) {
      setFn(8, i, false);
      setFn(i, 8, false);
    }
  }
  for (let i = 0; i < 8; i++) {
    setFn(8, size - 1 - i, false);
    if (i < 7) setFn(size - 1 - i, 8, false);
  }
  setFn(size - 8, 8, true);

  // Version info (Version >= 7)
  if (spec.version >= 7) {
    const vBits = computeVersionBits(spec.version);
    for (let i = 0; i < 18; i++) {
      const bit = ((vBits >> i) & 1) === 1;
      const a = Math.floor(i / 3);
      const b = (i % 3) + size - 11;
      setFn(b, a, bit);
      setFn(a, b, bit);
    }
  }

  return { size, modules, isFunc };
}

function applyMaskAndFormat(
  baseModules: boolean[][],
  isFunc: boolean[][],
  size: number,
  maskId: number
): boolean[][] {
  const grid = baseModules.map((row) => row.slice());

  const maskBit = (r: number, c: number): boolean => {
    switch (maskId) {
      case 0:
        return (r + c) % 2 === 0;
      case 1:
        return r % 2 === 0;
      case 2:
        return c % 3 === 0;
      case 3:
        return (r + c) % 3 === 0;
      case 4:
        return (Math.floor(r / 2) + Math.floor(c / 3)) % 2 === 0;
      case 5:
        return ((r * c) % 2) + ((r * c) % 3) === 0;
      case 6:
        return (((r * c) % 2) + ((r * c) % 3)) % 2 === 0;
      default:
        return (((r + c) % 2) + ((r * c) % 3)) % 2 === 0;
    }
  };

  for (let r = 0; r < size; r++) {
    for (let c = 0; c < size; c++) {
      if (!isFunc[r][c] && maskBit(r, c)) {
        grid[r][c] = !grid[r][c];
      }
    }
  }

  const fmt = computeFormatBits(maskId);
  // ISO/IEC 18004 Figure 19: bit 14 (MSB) starts at (8,0) and (size-1,8)
  for (let i = 0; i <= 5; i++) grid[8][i] = ((fmt >> (14 - i)) & 1) === 1;
  grid[8][7] = ((fmt >> 8) & 1) === 1;
  grid[8][8] = ((fmt >> 7) & 1) === 1;
  grid[7][8] = ((fmt >> 6) & 1) === 1;
  for (let i = 0; i <= 5; i++) grid[5 - i][8] = ((fmt >> (5 - i)) & 1) === 1;

  for (let i = 0; i < 8; i++) grid[8][size - 1 - i] = ((fmt >> i) & 1) === 1;
  for (let i = 0; i < 7; i++) grid[size - 1 - i][8] = ((fmt >> (14 - i)) & 1) === 1;
  grid[size - 8][8] = true;

  return grid;
}

function penaltyScore(grid: boolean[][], size: number): number {
  let score = 0;

  // Rule 1: 5+ consecutive same-color modules
  for (let r = 0; r < size; r++) {
    let runRow = 1;
    let runCol = 1;
    for (let c = 1; c < size; c++) {
      if (grid[r][c] === grid[r][c - 1]) {
        runRow++;
      } else {
        if (runRow >= 5) score += 3 + (runRow - 5);
        runRow = 1;
      }
      if (grid[c][r] === grid[c - 1][r]) {
        runCol++;
      } else {
        if (runCol >= 5) score += 3 + (runCol - 5);
        runCol = 1;
      }
    }
    if (runRow >= 5) score += 3 + (runRow - 5);
    if (runCol >= 5) score += 3 + (runCol - 5);
  }

  // Rule 2: 2x2 blocks
  for (let r = 0; r < size - 1; r++) {
    for (let c = 0; c < size - 1; c++) {
      const v = grid[r][c];
      if (grid[r][c + 1] === v && grid[r + 1][c] === v && grid[r + 1][c + 1] === v) {
        score += 3;
      }
    }
  }

  // Rule 3: Finder-like 1:1:3:1:1 patterns
  const hasFinderLike = (line: boolean[]) => {
    let count = 0;
    for (let i = 0; i <= line.length - 11; i++) {
      const a =
        line[i] &&
        !line[i + 1] &&
        line[i + 2] &&
        line[i + 3] &&
        line[i + 4] &&
        !line[i + 5] &&
        line[i + 6] &&
        !line[i + 7] &&
        !line[i + 8] &&
        !line[i + 9] &&
        !line[i + 10];
      const b =
        !line[i] &&
        !line[i + 1] &&
        !line[i + 2] &&
        !line[i + 3] &&
        line[i + 4] &&
        !line[i + 5] &&
        line[i + 6] &&
        line[i + 7] &&
        line[i + 8] &&
        !line[i + 9] &&
        line[i + 10];
      if (a || b) count += 40;
    }
    return count;
  };

  for (let i = 0; i < size; i++) {
    score += hasFinderLike(grid[i]);
    const col = grid.map((row) => row[i]);
    score += hasFinderLike(col);
  }

  // Rule 4: Balance of dark modules
  let darkCount = 0;
  for (let r = 0; r < size; r++) {
    for (let c = 0; c < size; c++) {
      if (grid[r][c]) darkCount++;
    }
  }
  const percent = (darkCount * 100) / (size * size);
  const k = Math.floor(Math.abs(percent - 50) / 5);
  score += k * 10;

  return score;
}

export function encodeQrMatrix(text: string): QrMatrix {
  const bytes = new TextEncoder().encode(text);
  const spec = selectVersion(bytes.length);
  const dataCodewords = encodeDataCodewords(bytes, spec);
  const bitStream = buildFinalBitStream(dataCodewords, spec);
  const { size, modules, isFunc } = createTemplateGrid(spec);

  // Zigzag placement bottom-up then top-down
  let bitIdx = 0;
  let upward = true;
  for (let rightCol = size - 1; rightCol >= 1; rightCol -= 2) {
    if (rightCol === 6) rightCol = 5;
    for (let step = 0; step < size; step++) {
      const r = upward ? size - 1 - step : step;
      for (let dc = 0; dc < 2; dc++) {
        const c = rightCol - dc;
        if (!isFunc[r][c]) {
          modules[r][c] = bitIdx < bitStream.length ? bitStream[bitIdx] === 1 : false;
          bitIdx++;
        }
      }
    }
    upward = !upward;
  }

  let bestMask = 0;
  let bestScore = Number.POSITIVE_INFINITY;
  let bestGrid = modules;

  for (let maskId = 0; maskId < 8; maskId++) {
    const masked = applyMaskAndFormat(modules, isFunc, size, maskId);
    const s = penaltyScore(masked, size);
    if (s < bestScore) {
      bestScore = s;
      bestMask = maskId;
      bestGrid = masked;
    }
  }

  void bestMask;

  return {
    version: spec.version,
    size,
    modules: bestGrid,
  };
}

/**
 * Collapses dark modules into a compact single SVG path string for crisp DOM rendering.
 */
export function buildQrSvgPath(matrix: QrMatrix): string {
  const parts: string[] = [];
  for (let r = 0; r < matrix.size; r++) {
    let runStart = -1;
    for (let c = 0; c <= matrix.size; c++) {
      const isDark = c < matrix.size ? matrix.modules[r][c] : false;
      if (isDark && runStart === -1) {
        runStart = c;
      } else if (!isDark && runStart !== -1) {
        const width = c - runStart;
        parts.push(`M${runStart} ${r}h${width}v1h-${width}z`);
        runStart = -1;
      }
    }
  }
  return parts.join("");
}
