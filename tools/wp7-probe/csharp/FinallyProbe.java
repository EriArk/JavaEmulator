// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;

/** Run compiled handlers and validate corrupt control flow without executing a host assembly. */
public final class FinallyProbe implements Xna.Host {
    private int posts, rejections;

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public boolean present(Screen screen) { posts++; return true; }
    public boolean play(Xap.Sound sound) { throw new AssertionError("Unexpected PCM"); }

    private void run(Path file, int mode, int trace, String error) throws IOException {
        posts = 0;
        try (Xna game = new Xna(file.toFile(), this)) {
            game.touches.event(1, 0, Touches.PRESSED, mode, 1);
            game.touches.event(1, 1, Touches.PRESSED, mode, 2);
            game.resume();
            try {
                check(game.frame() && error == null, "Missing error in mode " + mode);
            } catch (Interpreter.GuestFault | IllegalArgumentException e) {
                if (error == null || !e.getMessage().contains(error)) throw e;
                check((e instanceof Interpreter.GuestFault) == error.startsWith("System."), "fault class");
                check(!game.frame(), "failed Update restarted");
            }
            int observed = game.screen.pixels[0] & 0xffffff;
            check(observed == trace, "mode " + mode + " expected " + trace + " got " + observed);
            check(posts == (error == null ? 1 : 0), "posted failed frame");
        }
    }

    private static byte[] bytes(int... values) {
        byte[] data = new byte[values.length];
        for (int i = 0; i < values.length; i++) data[i] = (byte) values[i];
        return data;
    }

    private static byte[] section(boolean fat, int start, int length, int handler, int count) {
        int size = fat ? 28 : 16;
        ByteBuffer data = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        data.putInt((size << 8) | (fat ? 65 : 1));
        if (fat) data.putInt(2).putInt(start).putInt(length).putInt(handler).putInt(count);
        else data.putShort((short) 2).putShort((short) start).put((byte) length)
                .putShort((short) handler).put((byte) count);
        return data.array();
    }

    private static byte[] chain(byte[] first, byte[] second) {
        byte[] data = Arrays.copyOf(first, first.length + second.length);
        data[0] |= 128;
        System.arraycopy(second, 0, data, first.length, second.length);
        return data;
    }

    private static FinallyClause[] verify(byte[] code, byte[] table) {
        FinallyClause[] clauses = table == null ? FinallyClause.NONE :
                FinallyClause.read(new Bytes(table), code.length);
        FinallyClause.verify(new Bytes(code), clauses);
        return clauses;
    }

    private void reject(byte[] code, byte[] table, String message) {
        try {
            verify(code, table);
            throw new AssertionError("Accepted " + message);
        } catch (IllegalArgumentException e) {
            if (!e.getMessage().contains(message)) throw e;
            rejections++;
        }
    }

    private void controls() throws IOException {
        byte[] small = section(false, 0, 2, 2, 1);
        byte[] fat = section(true, 0, 3, 3, 1);
        byte[] nested = bytes(0xde, 2, 0xdc, 0xdc, 0x2a);
        for (byte[] table : new byte[][]{chain(small, fat), chain(fat, small)}) {
            FinallyClause[] clauses = verify(nested, table);
            check(FinallyClause.next(clauses, 0, 4).handler == 2, "inner");
            check(FinallyClause.next(clauses, 2, 4).handler == 3, "outer");
            check(FinallyClause.next(clauses, 3, 4) == null, "resume");
        }
        // Each transfer discards a value. A leaked value would trip the return stack check.
        byte[] il = bytes(0x17, 0xdd, 2, 0, 0, 0, 0x18, 0xdc, 0x2a);
        Assembly.Method method = new Assembly.Method("", "Stack", new Bytes(bytes(0, 0, 1)));
        method.body = new Bytes(il);
        method.stack = 1;
        method.clauses = verify(il, section(true, 0, 6, 6, 2));
        Interpreter vm = new Interpreter(null, null);
        vm.start();
        vm.invoke(method);

        byte[] basic = bytes(0xde, 1, 0xdc, 0x2a);
        reject(basic, bytes(1, 16, 0, 0), "Truncated");
        reject(basic, bytes(1, 15, 0, 0), "section size");
        reject(basic, bytes(65, 0, 2, 0), "section size");
        reject(basic, bytes(2, 16, 0, 0), "method section");
        for (int kind : new int[]{0, 1, 4}) {
            byte[] other = small.clone();
            other[4] = (byte) kind;
            reject(basic, other, "Only finally");
        }
        reject(basic, section(true, Integer.MAX_VALUE, 2, 2, 1), "range");
        reject(basic, section(false, 0, 2, 2, 0), "range");
        reject(basic, chain(small, small), "Overlapping");
        reject(nested, chain(small, section(true, 1, 2, 3, 1)), "Overlapping");
        reject(basic, section(false, 0, 1, 2, 1), "Misaligned");
        reject(bytes(0x2b, 1, 0xdc, 0x2a), small, "without leave");
        reject(bytes(0x2c, 1, 0xdc, 0x2a), small, "without leave");
        reject(bytes(0, 0, 0xdc, 0x2a), small, "boundary");
        reject(bytes(0xde, 0, 0xdc, 0x2a), small, "boundary");
        reject(bytes(0xde, 2, 0xde, 0, 0x2a), section(false, 0, 2, 2, 2), "boundary");
        reject(bytes(0xde, 3, 0xde, 0, 0xdc, 0x2a), section(false, 0, 2, 2, 3), "nested try");
        reject(bytes(0x2a, 0x2a, 0xdc, 0x2a), small, "Return");
        reject(bytes(0xde, 1, 0x2a, 0x2a), small, "Return");
        reject(bytes(0xdc, 0x2a), null, "Misplaced");
        reject(bytes(0xde, 255, 0xdc, 0x2a), small, "target");
        reject(bytes(0xde, 2, 0xdc, 0x2a), small, "target");
        reject(bytes(0x2b, 1, 0, 0xde, 1, 0xdc, 0x2a), section(false, 2, 3, 5, 1), "into try");
        reject(bytes(0x45, 1, 0, 0, 0, 3, 0, 0, 0, 0xde, 1, 0xdc, 0x2a),
                section(false, 0, 11, 11, 1), "without leave");
        reject(bytes(0x2b, 6, 0xfe, 0x16, 1, 0, 0, 1, 0x6f, 1, 0, 0, 10, 0x2a), null, "target");
        reject(bytes(0xfe, 0x16, 1, 0, 0, 1, 0x2a), null, "constrained");
    }

    public static void main(String[] args) throws IOException {
        FinallyProbe probe = new FinallyProbe();
        probe.controls();
        for (String variant : new String[]{"finally", "finally-unoptimized"}) {
            Path file = Paths.get(args[0], variant, "game.xap");
            probe.run(file, 0, 123457, null);
            probe.run(file, 1, 1324, null);
            probe.run(file, 2, 12345, "System.DivideByZeroException");
            probe.run(file, 3, 12345, "System.Exception");
            probe.run(file, 4, 1, "instruction limit");
            probe.run(file, 5, 2114, null);
            probe.run(file, 6, 12345, "System.NullReferenceException");
            probe.run(file, 7, 0, "call depth");
            probe.run(file, 8, 12345, "System.IndexOutOfRangeException");
            probe.run(file, 9, 12345, "System.OverflowException");
            System.out.println(variant + " passed all ten Update paths");
        }
        System.out.println("Chained sections and stack clearing passed, rejected " + probe.rejections + " invalid cases");
    }
}
