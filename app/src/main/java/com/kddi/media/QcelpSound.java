// SPDX-License-Identifier: GPL-3.0-only
package com.kddi.media;

import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaFormat;
import android.os.SystemClock;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Reads RFC 3625 QCELP packets for Android decoders that lack a QCP file extractor. */
final class QcelpSound {
    private static final int SAMPLE_RATE = 8000;
    private static final int[] BYTES_PER_PACKET = {1, 4, 8, 17, 35};
    private static final byte[] GUID_TAIL = {0x6d,0x7f,0x5e,0x15,(byte)0xb1,(byte)0xd0,0x11,
            (byte)0xba,(byte)0x91,0,(byte)0x80,0x5f,(byte)0xb4,(byte)0xb9,0x7e};

    private QcelpSound() {}

    static byte[] wave(byte[] resource) throws IOException {
        ByteBuffer in = ByteBuffer.wrap(resource).order(ByteOrder.LITTLE_ENDIAN);
        if (resource.length < 12) throw new IOException("Incomplete QCP header");
        long end = 8 + Integer.toUnsignedLong(in.getInt(4));
        if (end > resource.length) throw new IOException("Incomplete QCP file");
        int data = 0, size = 0;
        boolean qcelp = false;
        for (int pos = 12; pos + 8L <= end;) {
            int tag = in.getInt(pos), length = in.getInt(pos + 4);
            pos += 8;
            if (length < 0 || pos + (long)length > end) throw new IOException("Invalid QCP chunk");
            if (tag == 0x20746d66 && length >= 110) { // fmt
                int guid = pos + 2;
                qcelp = (resource[guid] == 0x41 || resource[guid] == 0x42)
                        && in.getShort(pos + 106) == SAMPLE_RATE;
                for (int i = 0; i < GUID_TAIL.length; i++) qcelp &= resource[guid + i + 1] == GUID_TAIL[i];
            } else if (tag == 0x61746164) { // data
                data = pos;
                size = length;
            }
            long next = pos + (long)length + (length & 1);
            if (next >= end) break;
            pos = (int)next;
        }
        if (!qcelp || size == 0) throw new IOException("Unsupported QCP recording");
        return decode(resource, data, data + size);
    }

    private static byte[] decode(byte[] input, int pos, int end) throws IOException {
        MediaCodec codec = MediaCodec.createDecoderByType("audio/qcelp");
        try {
            codec.configure(MediaFormat.createAudioFormat("audio/qcelp", SAMPLE_RATE, 1), null, null, 0);
            codec.start();
            ByteArrayOutputStream pcm = new ByteArrayOutputStream();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean eos = false;
            int packets = 0;
            long deadline = SystemClock.elapsedRealtime() + 2000;
            while (SystemClock.elapsedRealtime() < deadline) {
                int slot = eos ? -1 : codec.dequeueInputBuffer(10000);
                if (slot >= 0) {
                    eos = pos == end;
                    int length = 0;
                    if (!eos) {
                        int rate = input[pos] & 255;
                        if (rate >= BYTES_PER_PACKET.length || BYTES_PER_PACKET[rate] > end - pos)
                            throw new IOException("Invalid QCELP packet");
                        length = BYTES_PER_PACKET[rate];
                        codec.getInputBuffer(slot).put(input, pos, length);
                        pos += length;
                    }
                    codec.queueInputBuffer(slot, 0, length, packets * 20000L,
                            eos ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                    packets++;
                    deadline = SystemClock.elapsedRealtime() + 2000;
                }
                int out = codec.dequeueOutputBuffer(info, 10000);
                if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat f = codec.getOutputFormat();
                    if (f.getInteger(MediaFormat.KEY_CHANNEL_COUNT) != 1 || f.getInteger(MediaFormat.KEY_SAMPLE_RATE) != SAMPLE_RATE ||
                            (f.containsKey(MediaFormat.KEY_PCM_ENCODING) && f.getInteger(MediaFormat.KEY_PCM_ENCODING) != AudioFormat.ENCODING_PCM_16BIT))
                        throw new IOException("Unexpected QCELP output format");
                } else if (out >= 0) {
                    if (info.size > 0) {
                        if ((long)pcm.size() + info.size > 32 * 1024 * 1024) throw new IOException("QCELP sound is too large");
                        byte[] samples = new byte[info.size];
                        ByteBuffer decoded = codec.getOutputBuffer(out);
                        decoded.position(info.offset);
                        decoded.get(samples);
                        pcm.write(samples, 0, samples.length);
                    }
                    codec.releaseOutputBuffer(out, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 && pcm.size() > 0)
                        return wav(pcm.toByteArray());
                    deadline = SystemClock.elapsedRealtime() + 2000;
                }
            }
            throw new IOException("QCELP decoder timed out");
        } finally {
            codec.release();
        }
    }

    private static byte[] wav(byte[] pcm) {
        ByteBuffer b = ByteBuffer.allocate(44 + pcm.length).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(0x46464952).putInt(36 + pcm.length).putInt(0x45564157);
        b.putInt(0x20746d66).putInt(16).putShort((short)1).putShort((short)1);
        b.putInt(SAMPLE_RATE).putInt(SAMPLE_RATE * 2).putShort((short)2).putShort((short)16);
        b.putInt(0x61746164).putInt(pcm.length).put(pcm);
        return b.array();
    }
}
