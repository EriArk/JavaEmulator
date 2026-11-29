// SPDX-License-Identifier: GPL-3.0-only
// Packed mono decoder adapted from openDoJa 5fce986c84f27721e589fbbe7ed70f5a2907e4fc.
package opendoja.audio.mld.ma3;

final class PackedAdpcm {
    private PackedAdpcm() {}
    private static final int CODED_BITS_2 = 2;
    private static final int CODED_BITS_4 = 4;
    private static final int[] DQLN_4BIT = new int[] {
            2048, 4, 135, 213, 273, 323, 373, 425,
            425, 373, 323, 273, 213, 135, 4, 2048
    };
    private static final int[] DQLN_2BIT = new int[] { 116, 365, 365, 116 };
    private static final int[] WI_4BIT = new int[] { 4084, 18, 41, 64, 112, 198, 355, 1122 };
    private static final int[] WI_2BIT = new int[] { 4074, 439 };
    private static final int[] FI_4BIT = new int[] { 0, 0, 0, 1, 1, 1, 3, 7 };
    private static final int[] FI_2BIT = new int[] { 0, 7 };

    /** Decodes packed, low-bit-first codes without the output filter or gain. */
    public static short[] decodeMonoPcm(int codedBits, byte[] payload) {
        if (codedBits != CODED_BITS_2 && codedBits != CODED_BITS_4) {
            throw new IllegalArgumentException("Expected 2-bit or 4-bit ADPCM.");
        }
        short[] pcm = new short[Math.multiplyExact(payload.length, 8 / codedBits)];
        LaneState lane = new LaneState();
        int cursor = 0;
        for (byte packed : payload) {
            for (int shift = 0; shift < 8; shift += codedBits) {
                pcm[cursor++] = (short) stepUpdateCore(
                        (packed >>> shift) & ((1 << codedBits) - 1), codedBits, lane);
            }
        }
        return pcm;
    }

    private static int stepUpdateCore(int code, int codedBits, LaneState state) {
        int oldSr1Packed = state.sr1Packed;
        int oldSr2Packed = state.sr2Packed;
        int[] oldDqPacked = new int[] {
                state.dqPacked[0], state.dqPacked[1], state.dqPacked[2],
                state.dqPacked[3], state.dqPacked[4], state.dqPacked[5]
        };

        int zeroPredictorWord = predictorZeroWord(state, oldDqPacked);
        int polePredictorWord = predictorPoleWord(state, oldSr1Packed, oldSr2Packed);
        int sezWord = (zeroPredictorWord >>> 1) & 0xFFFF;
        int seWord = ((zeroPredictorWord + polePredictorWord) & 0xFFFF) >>> 1;

        int y = computeStepSize(state.ap, state.yu, state.yl);
        int signBit = 1 << (codedBits - 1);
        int dq = reconstructSignMagnitude((code & signBit) != 0, dqlnTable(codedBits)[code], y);
        int srWord = combineSignMagnitudeAndPredictor(dq, seWord);
        int dqsezWord = combineSignMagnitudeAndPredictor(dq, sezWord);
        int sr = sign16(srWord);
        int pk0 = (dqsezWord >>> 15) & 1;
        boolean dqsezZero = dqsezWord == 0;

        int fi = lookupFoldedTable(code, codedBits, fiTable(codedBits));
        state.dms = (state.dms + (((fi << 9) - state.dms) >> 5)) & 0x0FFF;
        state.dml = (state.dml + (((fi << 11) - state.dml) >> 7)) & 0x3FFF;

        int wi = lookupFoldedTable(code, codedBits, wiTable(codedBits));
        state.yu = updateYu(y, wi);
        state.yl = updateYl(state.yl, state.yu);

        int output = clamp(-8192, 8191, sr) * 4;

        int tr = computeTr(state.td, state.yl, dq);
        int oldPk1 = state.pk1;
        int oldPk2 = state.pk2;
        int oldA1 = state.a1;
        int oldA2 = state.a2;

        state.sr2Packed = oldSr1Packed;
        state.sr1Packed = packSr(sr);
        state.dqPacked[0] = oldDqPacked[1];
        state.dqPacked[1] = oldDqPacked[2];
        state.dqPacked[2] = oldDqPacked[3];
        state.dqPacked[3] = oldDqPacked[4];
        state.dqPacked[4] = oldDqPacked[5];
        state.dqPacked[5] = packDq(dq);
        state.pk2 = oldPk1;
        state.pk1 = pk0;

        int a2Candidate = updateA2Candidate(pk0, oldPk1, oldPk2, oldA2, oldA1, dqsezZero);
        int a2Clamped = clamp(-0x3000, 0x3000, a2Candidate);
        int a1Candidate = updateA1Candidate(pk0, oldPk1, oldA1, dqsezZero);
        int a1Clamped = clamp(oldA2BandMin(a2Clamped), oldA2BandMax(a2Clamped), a1Candidate);
        int tone = a2Clamped < -0x2E00 ? 1 : 0;
        int subtc = classifySubtc(state.dms, state.dml, tone, y);
        int apCandidate = updateAp(subtc, state.ap);

        state.a2 = tr != 0 ? 0 : sign16(a2Clamped);
        state.a1 = tr != 0 ? 0 : sign16(a1Clamped);
        state.td = tr != 0 ? 0 : tone;
        state.ap = tr != 0 ? 256 : apCandidate;

        state.b[0] = tr != 0 ? 0 : updateBCoefficient(state.b[0], oldDqPacked[5], dq);
        state.b[1] = tr != 0 ? 0 : updateBCoefficient(state.b[1], oldDqPacked[4], dq);
        state.b[2] = tr != 0 ? 0 : updateBCoefficient(state.b[2], oldDqPacked[3], dq);
        state.b[3] = tr != 0 ? 0 : updateBCoefficient(state.b[3], oldDqPacked[2], dq);
        state.b[4] = tr != 0 ? 0 : updateBCoefficient(state.b[4], oldDqPacked[1], dq);
        state.b[5] = tr != 0 ? 0 : updateBCoefficient(state.b[5], oldDqPacked[0], dq);

        return output;
    }

    private static int reconstructSignMagnitude(boolean negative, int dqln, int y) {
        // lib002 0x10031680/0x100316a0 uses a signed 12-bit logarithm.
        // In particular table entry 0x800 means negative infinity (silence),
        // not the positive Java integer 2048.
        int dql = (dqln + (y >> 2)) & 0x0FFF;
        if ((dql & 0x0800) != 0) {
            return negative ? 0xFFFF8000 : 0;
        }
        int dex = (dql >> 7) & 0x0F;
        int dqt = 128 + (dql & 0x7F);
        int mag = (dqt << 7) >> (14 - dex);
        return negative ? (mag - 0x8000) : mag;
    }

    private static int combineSignMagnitudeAndPredictor(int dqSignMagnitude, int predictorWord) {
        int dqSignedWord = dqSignMagnitude & 0xFFFF;
        if ((dqSignedWord & 0x8000) != 0) {
            dqSignedWord = (-(dqSignedWord & 0x7FFF)) & 0xFFFF;
        }
        int predictorSigned = sign16(predictorWord);
        if ((predictorWord & 0xC000) != 0) {
            predictorSigned += 0x8000;
        }
        return (predictorSigned + dqSignedWord) & 0xFFFF;
    }

    private static int predictorZeroWord(LaneState state, int[] oldDqPacked) {
        return (predictorFmult(state.b[0], oldDqPacked[5])
                + predictorFmult(state.b[1], oldDqPacked[4])
                + predictorFmult(state.b[2], oldDqPacked[3])
                + predictorFmult(state.b[3], oldDqPacked[2])
                + predictorFmult(state.b[4], oldDqPacked[1])
                + predictorFmult(state.b[5], oldDqPacked[0])) & 0xFFFF;
    }

    private static int predictorPoleWord(LaneState state, int oldSr1Packed, int oldSr2Packed) {
        return (predictorFmult(state.a1, oldSr1Packed) + predictorFmult(state.a2, oldSr2Packed)) & 0xFFFF;
    }

    private static int[] dqlnTable(int codedBits) {
        return (codedBits == CODED_BITS_2 ? DQLN_2BIT : DQLN_4BIT);
    }

    private static int[] wiTable(int codedBits) {
        return (codedBits == CODED_BITS_2 ? WI_2BIT : WI_4BIT);
    }

    private static int[] fiTable(int codedBits) {
        return (codedBits == CODED_BITS_2 ? FI_2BIT : FI_4BIT);
    }

    private static int lookupFoldedTable(int code, int codedBits, int[] table) {
        int rankMask = (1 << (codedBits - 1)) - 1;
        int signBit = 1 << (codedBits - 1);
        int rank = code & rankMask;
        if ((code & signBit) != 0) {
            rank = rankMask - rank;
        }
        return table[rank];
    }

    private static int updateA2Candidate(int pk0, int oldPk1, int oldPk2, int oldA2, int oldA1, boolean dqsezZero) {
        int a11 = oldA1 & 0xFFFF;
        int a21 = oldA2 & 0xFFFF;
        int pks1 = pk0 ^ oldPk1;
        int pks2 = pk0 ^ oldPk2;
        int uga2a = pks2 == 0 ? 16384 : 114688;
        int fa1;
        if ((oldA1 >> 15) == 0) {
            fa1 = a11 <= 8191 ? (a11 << 2) : (8191 << 2);
        } else {
            fa1 = a11 >= 57345 ? ((a11 << 2) & 131071) : (24577 << 2);
        }
        int fa = pks1 != 0 ? fa1 : ((131072 - fa1) & 131071);
        int uga2b = (uga2a + fa) & 131071;
        int uga2 = dqsezZero ? 0 : (((uga2b >> 16) != 0) ? ((uga2b >> 7) + 64512) : (uga2b >> 7));
        int ula2 = ((oldA2 >> 15) == 0)
                ? ((65536 - (a21 >> 7)) & 0xFFFF)
                : ((65536 - ((a21 >> 7) + 65024)) & 0xFFFF);
        int ua2 = (uga2 + ula2) & 0xFFFF;
        return sign16((a21 + ua2) & 0xFFFF);
    }

    private static int updateA1Candidate(int pk0, int oldPk1, int oldA1, boolean dqsezZero) {
        int a11 = oldA1 & 0xFFFF;
        int uga1 = dqsezZero ? 0 : (pk0 == oldPk1 ? 192 : 65344);
        int ash = a11 >> 8;
        int ula1 = ((oldA1 >> 15) == 0)
                ? ((65536 - ash) & 0xFFFF)
                : ((65536 - (ash + 65280)) & 0xFFFF);
        int ua1 = (uga1 + ula1) & 0xFFFF;
        return sign16((a11 + ua1) & 0xFFFF);
    }

    private static int updateAp(int subtc, int ap) {
        int raw = (subtc << 9) - ap;
        int delta11 = raw & 0x7FF;
        int result;
        if ((delta11 & 0x400) != 0) {
            result = (delta11 >> 4) + 896 + ap;
        } else {
            result = (delta11 >> 4) + ap;
        }
        return result & 0x3FF;
    }

    private static int classifySubtc(int dms, int dml, int tone, int y) {
        int delta = ((4 * dms) - dml) & 0x7FFF;
        if ((delta & 0x4000) != 0) {
            delta = (-delta) & 0x3FFF;
        }
        return (y < 1536 || delta >= (dml >> 3) || tone != 0) ? 1 : 0;
    }

    private static int updateBCoefficient(int oldB, int packedDqHistory, int dq) {
        int u = ((packedDqHistory >> 10) ^ ((dq >> 15) & 1)) & 1;
        int bb = oldB & 0xFFFF;
        int ugb = (dq & 0x7FFF) == 0 ? 0 : (u == 0 ? 128 : 65408);
        int ulb = ((oldB >> 15) == 0)
                ? ((65536 - (bb >> 8)) & 0xFFFF)
                : ((65536 - ((bb >> 8) + 65280)) & 0xFFFF);
        int ub = (ugb + ulb) & 0xFFFF;
        return sign16((bb + ub) & 0xFFFF);
    }

    private static int computeTr(int td, int yl, int dq) {
        int ylMag = (yl >> 15) <= 9
                ? ((((yl >> 10) & 0x1F) + 32) << (yl >> 15))
                : 31744;
        return td == 1 && (dq & 0x7FFF) > ((ylMag + (ylMag >> 1)) >> 1) ? 1 : 0;
    }

    private static int computeStepSize(int ap, int yu, int yl) {
        int al = ap >= 0x100 ? 0x40 : (ap >> 2);
        int base = yl >> 6;
        int delta = (yu - base) & 0x3FFF;
        int magnitude = (delta & 0x2000) != 0 ? ((-delta) & 0x1FFF) : delta;
        int scaled = (magnitude * al) >> 6;
        if ((delta & 0x2000) != 0) {
            scaled = (-scaled) & 0x3FFF;
        }
        return (base + scaled) & 0x1FFF;
    }

    private static int updateYu(int y, int wi) {
        int delta = ((wi << 5) - y) & 0x1FFFF;
        int candidate = (y + (((delta & 0x10000) != 0) ? (((delta >> 5) + 0x1000) & 0x1FFF) : ((delta >> 5) & 0x1FFF)))
                & 0x1FFF;
        return clamp(544, 5120, candidate);
    }

    private static int updateYl(int yl, int yu) {
        int delta = (yu + ((0x100000 - yl) >> 6)) & 0x3FFF;
        if ((delta & 0x2000) != 0) {
            delta = (delta + 0x7C000) & 0x7FFFF;
        }
        return (yl + delta) & 0x7FFFF;
    }

    private static int predictorFmult(int coefficient, int packedHistory) {
        int shifted = sign16(coefficient) >> 2;
        int coefficientSign = shifted < 0 ? 1 : 0;
        int coefficientMag = coefficientSign != 0 ? ((-shifted) & 0x1FFF) : (shifted & 0x1FFF);
        int coefficientExponent = coefficientMagnitudeExponent(coefficientMag);
        int coefficientMantissa = coefficientMag == 0 ? 0x20 : ((coefficientMag << 6) >> coefficientExponent);

        int historyMantissa = packedHistory & 0x3F;
        int historyExponent = (packedHistory >> 6) & 0x0F;
        int sumExponent = historyExponent + coefficientExponent;
        int productMantissa = ((historyMantissa * coefficientMantissa) + 0x30) >> 4;
        int magnitude;
        if (sumExponent > 0x1A) {
            magnitude = ((productMantissa << 7) << (sumExponent - 0x1A)) & 0x7FFF;
        } else {
            magnitude = (productMantissa << 7) >> (0x1A - sumExponent);
        }
        if ((((packedHistory >> 10) & 1) ^ coefficientSign) != 0) {
            magnitude = (-magnitude) & 0xFFFF;
        }
        return sign16(magnitude);
    }

    private static int coefficientMagnitudeExponent(int magnitude) {
        if (magnitude >= 0x1000) {
            return 0x0D;
        }
        if (magnitude >= 0x0800) {
            return 0x0C;
        }
        if (magnitude >= 0x0400) {
            return 0x0B;
        }
        if (magnitude >= 0x0200) {
            return 0x0A;
        }
        if (magnitude >= 0x0100) {
            return 0x09;
        }
        if (magnitude >= 0x0080) {
            return 0x08;
        }
        if (magnitude >= 0x0040) {
            return 0x07;
        }
        if (magnitude >= 0x0020) {
            return 0x06;
        }
        if (magnitude >= 0x0010) {
            return 0x05;
        }
        if (magnitude >= 0x0008) {
            return 0x04;
        }
        if (magnitude >= 0x0004) {
            return 0x03;
        }
        if (magnitude >= 0x0002) {
            return 0x02;
        }
        return magnitude == 0x0001 ? 0x01 : 0x00;
    }

    private static int packSr(int value) {
        int magnitude = sign16(value);
        int sign = magnitude < 0 ? 1 : 0;
        if (sign != 0) {
            magnitude = (-magnitude) & 0x7FFF;
        }
        int exponent = packExponent(magnitude);
        return packMantissa(sign, magnitude, exponent);
    }

    private static int packDq(int value) {
        int sign = (value >> 15) & 1;
        int magnitude = value & 0x7FFF;
        int exponent = packExponent(magnitude);
        return packMantissa(sign, magnitude, exponent);
    }

    private static int packExponent(int magnitude) {
        if (magnitude >= 0x4000) {
            return 15;
        }
        if (magnitude >= 0x2000) {
            return 14;
        }
        if (magnitude >= 0x1000) {
            return 13;
        }
        if (magnitude >= 0x0800) {
            return 12;
        }
        if (magnitude >= 0x0400) {
            return 11;
        }
        if (magnitude >= 0x0200) {
            return 10;
        }
        if (magnitude >= 0x0100) {
            return 9;
        }
        if (magnitude >= 0x0080) {
            return 8;
        }
        if (magnitude >= 0x0040) {
            return 7;
        }
        if (magnitude >= 0x0020) {
            return 6;
        }
        if (magnitude >= 0x0010) {
            return 5;
        }
        if (magnitude >= 0x0008) {
            return 4;
        }
        if (magnitude >= 0x0004) {
            return 3;
        }
        if (magnitude >= 0x0002) {
            return 2;
        }
        if (magnitude == 0x0001) {
            return 1;
        }
        return 0;
    }

    private static int packMantissa(int sign, int magnitude, int exponent) {
        int mantissa;
        if (magnitude != 0) {
            mantissa = (magnitude << 6) >> exponent;
        } else {
            mantissa = 0x20;
        }
        return ((sign << 10) + (exponent << 6) + mantissa) & 0xFFFF;
    }

    private static int oldA2BandMin(int a2) {
        return a2 - 0x3C00;
    }

    private static int oldA2BandMax(int a2) {
        return 0x3C00 - a2;
    }

    private static int sign16(int value) {
        return (short) value;
    }

    private static int clamp(int min, int max, int value) {
        return Math.max(min, Math.min(max, value));
    }

    private static final class LaneState {
        int sr1Packed = 32;
        int sr2Packed = 32;
        int a1 = 0;
        int a2 = 0;
        final int[] b = new int[] { 0, 0, 0, 0, 0, 0 };
        final int[] dqPacked = new int[] { 32, 32, 32, 32, 32, 32 };
        int dms = 0;
        int dml = 0;
        int ap = 0;
        int yu = 544;
        int td = 0;
        int pk1 = 0;
        int pk2 = 0;
        int yl = 34816;
    }

}
