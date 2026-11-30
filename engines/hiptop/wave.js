// SPDX-License-Identifier: GPL-3.0-only
// Convert IMA WAV blocks to PCM for Web Audio implementations without that codec.
const steps = [
  7,8,9,10,11,12,13,14,16,17,19,21,23,25,28,31,34,37,41,45,50,55,60,66,73,80,88,97,107,
  118,130,143,157,173,190,209,230,253,279,307,337,371,408,449,494,544,598,658,724,796,
  876,963,1060,1166,1282,1411,1552,1707,1878,2066,2272,2499,2749,3024,3327,3660,4026,
  4428,4871,5358,5894,6484,7132,7845,8630,9493,10442,11487,12635,13899,15289,16818,
  18500,20350,22385,24623,27086,29794,32767,
];
const adjust = [-1,-1,-1,-1,2,4,6,8];

export function playableWave(bytes) {
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  if (bytes.length < 12 || view.getUint32(0) !== 0x52494646 || view.getUint32(8) !== 0x57415645) return null;
  let format, channels, rate, block, start, end, frames;
  for (let pos = 12; pos + 8 <= bytes.length;) {
    const len = view.getUint32(pos + 4, true), data = pos + 8;
    if (len > bytes.length - data) {
      // Some SDK resource writers leave encoder padding after the final data chunk.
      if (format && end != null) break;
      return null;
    }
    switch (view.getUint32(pos)) {
      case 0x666d7420: // fmt
        if (len < 16) return null;
        format = view.getUint16(data, true);
        channels = view.getUint16(data + 2, true);
        rate = view.getUint32(data + 4, true);
        block = view.getUint16(data + 12, true);
        break;
      case 0x66616374: // fact
        if (len >= 4) frames = view.getUint32(data, true);
        break;
      case 0x64617461: // data
        start = data;
        end = data + len;
        break;
    }
    pos = data + len + (len & 1);
  }
  if (!format || !rate || !channels || start == null) return null;
  if (format !== 17) return { rate, bytes: Uint8Array.from(bytes) };
  if (channels > 2 || block < channels * 4 || start === end) return null;
  const capacity = Math.min(frames ?? Infinity, Math.floor((end - start) * 2 / channels));
  const pcm = new Int16Array(capacity * channels);
  let written = 0;
  for (let pos = start; pos + channels * 4 <= end && written < capacity; pos += block) {
    const stop = Math.min(pos + block, end);
    let cursor = pos;
    const sample = [], index = [];
    for (let c = 0; c < channels; c++, cursor += 4) {
      sample[c] = view.getInt16(cursor, true);
      index[c] = view.getUint8(cursor + 2);
      if (index[c] >= steps.length) return null;
      pcm[written * channels + c] = sample[c];
    }
    written++;
    while (cursor < stop && written < capacity) {
      const width = Math.min(4, Math.floor((stop - cursor) / channels));
      if (!width) break;
      const count = Math.min(capacity - written, width * 2);
      for (let c = 0; c < channels; c++, cursor += width) {
        for (let n = 0; n < count; n++) {
          const code = (bytes[cursor + (n >> 1)] >> ((n & 1) * 4)) & 15;
          const step = steps[index[c]];
          const delta = (step >> 3) + ((code & 1) ? step >> 2 : 0)
            + ((code & 2) ? step >> 1 : 0) + ((code & 4) ? step : 0);
          sample[c] = Math.max(-32768, Math.min(32767, sample[c] + (code & 8 ? -delta : delta)));
          index[c] = Math.max(0, Math.min(88, index[c] + adjust[code & 7]));
          pcm[(written + n) * channels + c] = sample[c];
        }
      }
      written += count;
    }
  }
  const size = written * channels * 2;
  const output = new Uint8Array(44 + size), header = new DataView(output.buffer);
  header.setUint32(0, 0x52494646);
  header.setUint32(4, 36 + size, true);
  header.setUint32(8, 0x57415645);
  header.setUint32(12, 0x666d7420);
  header.setUint32(16, 16, true);
  header.setUint16(20, 1, true);
  header.setUint16(22, channels, true);
  header.setUint32(24, rate, true);
  header.setUint32(28, rate * channels * 2, true);
  header.setUint16(32, channels * 2, true);
  header.setUint16(34, 16, true);
  header.setUint32(36, 0x64617461);
  header.setUint32(40, size, true);
  for (let n = 0; n < written * channels; n++) header.setInt16(44 + n * 2, pcm[n], true);
  return { rate, bytes: output };
}
