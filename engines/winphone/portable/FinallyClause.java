// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import static io.github.eriark.abyssme.wp7.runtime.Bytes.require;

import java.util.ArrayList;
import java.util.List;

/** ECMA-335 II.25.4.5 and III.1.7. Decode and check the supported exception regions before running IL. */
final class FinallyClause {
    static final FinallyClause[] NONE = new FinallyClause[0];
    private final int start, end, limit;
    final int handler;

    private FinallyClause(Bytes data, boolean fat, int size) {
        require(data.index(fat ? 4 : 2) == 2, "Only finally clauses are supported");
        start = data.index(fat ? 4 : 2);
        end = start + (fat ? data.i32() : data.u8());
        handler = data.index(fat ? 4 : 2);
        limit = handler + (fat ? data.i32() : data.u8());
        require(data.i32() == 0 && start >= 0 && start < end && end <= size &&
                handler > 0 && handler < limit && limit <= size && (end <= handler || limit <= start),
                "Invalid finally range");
    }

    private boolean protects(int pc) { return start <= pc && pc < end; }
    private boolean handles(int pc) { return handler <= pc && pc < limit; }

    private boolean encloses(FinallyClause other) {
        int first = Math.min(other.start, other.handler), last = Math.max(other.end, other.limit);
        return start <= first && last <= end || handler <= first && last <= limit;
    }

    private boolean overlaps(FinallyClause other) {
        return protects(other.start) || protects(other.handler) || handles(other.start) || handles(other.handler);
    }

    static FinallyClause[] read(Bytes data, int size) {
        List<FinallyClause> clauses = new ArrayList<>();
        boolean more;
        do {
            int kind = data.u8();
            require((kind & 63) == 1, "Unsupported CLI method section");
            more = (kind & 128) != 0;
            boolean fat = (kind & 64) != 0;
            int length = data.u8(), high = data.u16();
            if (fat) length |= high << 8;
            else require(high == 0, "Invalid small exception section");
            int stride = fat ? 24 : 12;
            require(length > 4 && (length - 4) % stride == 0 &&
                    clauses.size() + (length - 4) / stride <= 16, "Invalid exception section size");
            for (int i = 4; i < length; i += stride) {
                FinallyClause next = new FinallyClause(data, fat, size);
                for (FinallyClause c : clauses) {
                    require(c.encloses(next) || next.encloses(c) || !(c.overlaps(next) || next.overlaps(c)),
                            "Overlapping exception regions");
                }
                clauses.add(next);
            }
        } while (more);
        return clauses.toArray(NONE);
    }

    // An inner handler lies inside its enclosing try. Continue the search from endfinally.
    static FinallyClause next(FinallyClause[] clauses, int from, int to) {
        FinallyClause first = null;
        for (FinallyClause c : clauses) {
            if (c.protects(from) && !c.protects(to) && (first == null || first.encloses(c))) first = c;
        }
        return first;
    }

    private static void edge(FinallyClause[] clauses, boolean[] starts, int from, int to, boolean leave) {
        require(to >= 0 && to < starts.length - 1 && starts[to], "Invalid CIL branch target");
        for (FinallyClause c : clauses) {
            require(c.handles(from) == c.handles(to), "Transfer across finally boundary");
            if (leave && c.handles(from)) {
                FinallyClause inner = next(clauses, from, to);
                require(inner != null && c.encloses(inner), "Leave in finally without a nested try");
            }
            if (c.protects(from)) require(leave || c.protects(to), "Exit from try without leave");
            else require(!c.protects(to) || to == c.start, "Transfer into try body");
        }
    }

    static void verify(Bytes body, FinallyClause[] clauses) {
        require(body.size != 0, "Empty CLI method");
        boolean[] starts = new boolean[body.size + 1];
        starts[body.size] = true;
        scan(body.from(0), clauses, starts, false);
        for (FinallyClause c : clauses) {
            require(starts[c.start] && starts[c.end] && starts[c.handler] && starts[c.limit],
                    "Misaligned exception region");
        }
        scan(body.from(0), clauses, starts, true);
    }

    // Prefixes and their instruction have a single entry point. Check untaken edges as well.
    private static void scan(Bytes il, FinallyClause[] clauses, boolean[] starts, boolean verify) {
        while (il.position() < il.size) {
            int pc = il.position(), op = il.u8();
            starts[pc] = true;
            if (op >= 0x2b && op <= 0x44 || op == 0xdd || op == 0xde) {
                boolean leave = op == 0xdd || op == 0xde;
                int delta = op < 0x38 || op == 0xde ? (byte) il.u8() : il.i32();
                if (verify) edge(clauses, starts, pc, il.position() + delta, leave);
                if (leave || op == 0x2b || op == 0x38) continue;
            } else if (op == 0x45) {
                int count = il.i32();
                require(count >= 0 && count <= 4096, "Invalid CLI switch");
                int base = il.position() + 4 * count;
                for (int i = 0; i < count; i++) {
                    int target = base + il.i32();
                    if (verify) edge(clauses, starts, pc, target, false);
                }
            } else if (op == 0x2a || op == 0xdc) {
                FinallyClause inner = null;
                for (FinallyClause c : clauses) {
                    if ((c.protects(pc) || c.handles(pc)) && (inner == null || inner.encloses(c))) inner = c;
                }
                if (op == 0x2a) require(inner == null, "Return from protected region");
                else require(inner != null && inner.handles(pc), "Misplaced endfinally");
                continue;
            } else if (op == 0x7a) continue;
            else if (op >= 0x0e && op <= 0x13 || op == 0x1f) il.skip(1);
            else if (op == 0x21 || op == 0x23) il.skip(8);
            else if (op == 0x20 || op == 0x22 || op == 0x28 || op == 0x6f || op == 0x72 || op == 0x73 ||
                    op >= 0x7b && op <= 0x80 || op == 0x8c || op == 0x8d ||
                    op >= 0xa3 && op <= 0xa5 || op == 0xd0) il.skip(4);
            else if (op == 0xfe) {
                int sub = il.u8();
                if (sub == 0x16) {
                    il.skip(4);
                    require(il.u8() == 0x6f, "Expected constrained callvirt");
                    il.skip(4);
                } else if (sub == 0x15) il.skip(4);
                else require(sub >= 1 && sub <= 5, "Unsupported two-byte CIL opcode");
            } else if (!(op == 0 || op >= 2 && op <= 0x1e || op == 0x25 || op == 0x26 ||
                    op == 0x4a || op == 0x4e || op == 0x54 || op == 0x56 || op >= 0x58 && op <= 0x5b ||
                    op == 0x5d || op >= 0x5f && op <= 0x66 || op >= 0x69 && op <= 0x6d ||
                    op == 0x8e || op == 0x94 || op == 0x9e || op == 0xd2)) {
                throw new IllegalArgumentException("Unsupported CIL 0x" + Integer.toHexString(op) + " at " + pc);
            }
            if (verify) edge(clauses, starts, pc, il.position(), false);
        }
    }
}
