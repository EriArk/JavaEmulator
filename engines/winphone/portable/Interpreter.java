// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import static io.github.eriark.abyssme.wp7.runtime.Bytes.require;

import java.io.IOException;

/** Small CIL stack machine. There is no native, runtime or Java method lookup. */
final class Interpreter {
    private final Assembly assembly;
    private final Xna xna;
    private int instructions;
    private int arrayElements = 1048576;
    private int transfers;

    Interpreter(Assembly assembly, Xna xna) {
        this.assembly = assembly;
        this.xna = xna;
    }

    void start() {
        instructions = 50000;
        transfers = 1048576;
    }

    static final class Values {
        final String type;
        final int[] data;

        Values(String type, int length) {
            this.type = type;
            data = new int[length];
        }

        int[] contents(String expected) {
            require(type.equals(expected), "Incorrect CIL array element type");
            return data;
        }
    }

    void transfer(int count) {
        transfers -= count;
        require(transfers >= 0, "XNA array transfer limit reached");
    }

    private void initializeArray(Values array, Bytes source) {
        int[] data = array.contents("System.Int32");
        require(source.size == data.length * 4, "Incorrect CLI initializer size");
        transfer(data.length);
        Bytes bytes = source.from(0);
        for (int i = 0; i < data.length; i++) data[i] = bytes.i32();
    }

    void invoke(Assembly.Method method) throws IOException {
        if (method == null) return;
        Object[] args = new Object[method.args + (method.instance ? 1 : 0)];
        if (method.instance) args[0] = xna;
        if (method.args == 1) args[1] = xna.time;
        run(method, args, 0);
    }

    /** Managed addresses only point at slots in this VM. */
    private static final class Address {
        final Object[] array;
        final int index;
        final String component;
        Address(Object[] array, int index) { this(array, index, null); }
        Address(Object[] array, int index, String component) {
            this.array = array;
            this.index = index;
            this.component = component;
        }
    }

    private Object value(Object obj) {
        if (!(obj instanceof Address)) return obj;
        Address ref = (Address) obj;
        Object item = ref.array[ref.index];
        return ref.component == null ? item : xna.field(ref.component, item);
    }

    private static Address component(Object obj, String name) {
        require(obj instanceof Address && ((Address) obj).component == null, "Expected an XNA value address");
        Address owner = (Address) obj;
        return new Address(owner.array, owner.index, name);
    }

    private void assign(Object obj, Object replacement) {
        require(obj instanceof Address && !(replacement instanceof Address), "Invalid managed address");
        Address ref = (Address) obj;
        ref.array[ref.index] = ref.component == null ? replacement :
                xna.withField(ref.component, ref.array[ref.index], replacement);
    }

    /** Only modeled guest exceptions unwind guest frames. VM limits and host errors abort immediately. */
    static final class GuestFault extends RuntimeException {
        private static final long serialVersionUID = 1L;
        GuestFault(String name) { super(name); }
    }

    private static Values array(Object ref) {
        if (ref == null) throw new GuestFault("System.NullReferenceException");
        return (Values) ref;
    }

    private static int[] elements(Object ref, String type, int index) {
        int[] data = array(ref).contents(type);
        if (index < 0 || index >= data.length) throw new GuestFault("System.IndexOutOfRangeException");
        return data;
    }

    private static final class Continuation {
        final int destination;
        final GuestFault fault;
        final Continuation outer;

        Continuation(int destination, GuestFault fault, Continuation outer) {
            this.destination = destination;
            this.fault = fault;
            this.outer = outer;
        }
    }

    private Object run(Assembly.Method method, Object[] args, int depth) throws IOException {
        require(depth < 32, "XNA call depth exceeded");
        Object[] locals = method.locals.clone(), stack = new Object[method.stack];
        int sp = 0;
        Bytes il = method.body.from(0);
        Continuation pending = null;
        while (--instructions >= 0) {
            int offset = il.position(), op = il.u8();
            int destination = -1;
            GuestFault fault = null;
            try {
                switch (op) {
                    case 0x00: break;
                    case 0x02: case 0x03: case 0x04: case 0x05: stack[sp++] = args[op - 2]; break;
                    case 0x06: case 0x07: case 0x08: case 0x09: stack[sp++] = locals[op - 6]; break;
                    case 0x0a: case 0x0b: case 0x0c: case 0x0d: locals[op - 10] = stack[--sp]; break;
                    case 0x0e: stack[sp++] = args[il.u8()]; break;
                    case 0x0f: stack[sp++] = new Address(args, il.u8()); break;
                    case 0x10: args[il.u8()] = stack[--sp]; break;
                    case 0x11: stack[sp++] = locals[il.u8()]; break;
                    case 0x12: stack[sp++] = new Address(locals, il.u8()); break;
                    case 0x13: locals[il.u8()] = stack[--sp]; break;
                    case 0x14: stack[sp++] = null; break;
                    case 0x15: case 0x16: case 0x17: case 0x18: case 0x19:
                    case 0x1a: case 0x1b: case 0x1c: case 0x1d: case 0x1e:
                        stack[sp++] = op - 0x16;
                        break;
                    case 0x1f: stack[sp++] = (int) (byte) il.u8(); break;
                    case 0x20: stack[sp++] = il.i32(); break;
                    case 0x21: stack[sp++] = il.i64(); break;
                    case 0x22: stack[sp++] = Float.intBitsToFloat(il.i32()); break;
                    case 0x23: stack[sp++] = Double.longBitsToDouble(il.i64()); break;
                    case 0x25: stack[sp] = stack[sp - 1]; sp++; break;
                    case 0x26: sp--; break;
                    case 0x28: case 0x6f: case 0x73: { // call, callvirt, newobj
                        Assembly.Method target = assembly.method(il.i32());
                        boolean create = op == 0x73;
                        require(!create || (target.instance && target.name.equals(".ctor") && target.body == null),
                                "Only framework constructors are supported");
                        boolean self = target.instance && !create;
                        int count = target.args + (self ? 1 : 0);
                        sp -= count;
                        Object receiver = self ? stack[sp] : null;
                        if (op == 0x6f) {
                            require(self, "Invalid virtual call");
                            if (value(receiver) == null) throw new GuestFault("System.NullReferenceException");
                        }
                        Object result;
                        if (target.body != null) {
                            require(!self || receiver == xna, "Invalid game receiver");
                            Object[] params = new Object[count];
                            System.arraycopy(stack, sp, params, 0, count);
                            result = run(target, params, depth + 1);
                        } else {
                            Object[] params = new Object[target.args];
                            System.arraycopy(stack, sp + (self ? 1 : 0), params, 0, target.args);
                            if (target.owner.equals("System.Runtime.CompilerServices.RuntimeHelpers") &&
                                    target.name.equals("InitializeArray") && !target.instance && params.length == 2) {
                                initializeArray((Values) params[0], (Bytes) params[1]);
                                result = null;
                            } else if (target.owner.equals(Assembly.ENUMERATOR) && target.name.equals("Dispose") &&
                                    self && target.args == 0 && !target.result) {
                                assign(receiver, ((Touches.Enumerator) value(receiver)).dispose());
                                result = null;
                            } else if (target.owner.equals(Assembly.ENUMERATOR) && target.name.equals("MoveNext") &&
                                    self && target.args == 0 && target.result) {
                                Touches.Enumerator next = ((Touches.Enumerator) value(receiver)).advance();
                                assign(receiver, next);
                                result = next.valid() ? 1 : 0;
                            } else result = xna.call(target, value(receiver), params);
                            if (!create && target.name.equals(".ctor") && receiver instanceof Address)
                                assign(receiver, result);
                        }
                        if (create || target.result) stack[sp++] = result;
                        break;
                    }
                    case 0x2a:
                        require(sp == (method.result ? 1 : 0), "Unbalanced stack in " + method.name);
                        return method.result ? stack[0] : null;
                    case 0x2b: case 0x2c: case 0x2d: case 0x2e: case 0x2f: case 0x30: case 0x31:
                    case 0x32: case 0x33: case 0x34: case 0x35: case 0x36: case 0x37:
                    case 0x38: case 0x39: case 0x3a: case 0x3b: case 0x3c: case 0x3d: case 0x3e:
                    case 0x3f: case 0x40: case 0x41: case 0x42: case 0x43: case 0x44: {
                        int delta = op < 0x38 ? (byte) il.u8() : il.i32();
                        int branch = op < 0x38 ? op : op - 13;
                        boolean take = true;
                        if (branch == 0x2c || branch == 0x2d) {
                            Object test = stack[--sp];
                            boolean truth = test instanceof Number ? ((Number) test).longValue() != 0 : test != null;
                            take = truth == (branch == 0x2d);
                        } else if (branch >= 0x2e) {
                            sp -= 2;
                            take = compare(branch, stack[sp], stack[sp + 1]);
                        }
                        if (take) il.seek(il.position() + delta);
                        break;
                    }
                    case 0x45: {
                        int count = il.i32(), index = (Integer) stack[--sp];
                        require(count >= 0 && count <= 4096, "Invalid CLI switch");
                        int delta = index >= 0 && index < count ? il.from(il.position() + index * 4).i32() : 0;
                        il.skip(4 * count);
                        il.seek(il.position() + delta);
                        break;
                    }
                    case 0x4a: case 0x4e: // ldind.i4 / ldind.r4
                        require(stack[sp - 1] instanceof Address, "Invalid indirect read");
                        stack[sp - 1] = value(stack[sp - 1]);
                        break;
                    case 0x54: case 0x56: // stind.i4 / stind.r4
                        sp -= 2;
                        assign(stack[sp], stack[sp + 1]);
                        break;
                    case 0x58: case 0x59: case 0x5a: case 0x5b: case 0x5d: case 0x5f: case 0x60:
                    case 0x61: case 0x62: case 0x63: case 0x64:
                        sp--;
                        stack[sp - 1] = arithmetic(op, (Number) stack[sp - 1], (Number) stack[sp]);
                        break;
                    case 0x65: stack[sp - 1] = arithmetic(0x59, 0, (Number) stack[sp - 1]); break;
                    case 0x66: stack[sp - 1] = ~(Integer) stack[sp - 1]; break;
                    case 0x69: case 0x6d: stack[sp - 1] = ((Number) stack[sp - 1]).intValue(); break;
                    case 0x6a: stack[sp - 1] = ((Number) stack[sp - 1]).longValue(); break;
                    case 0x6b: stack[sp - 1] = ((Number) stack[sp - 1]).floatValue(); break;
                    case 0x6c: stack[sp - 1] = ((Number) stack[sp - 1]).doubleValue(); break;
                    case 0x72: stack[sp++] = assembly.literal(il.i32()); break;
                    case 0x7a: {
                        Object exception = stack[--sp];
                        if (exception == null) throw new GuestFault("System.NullReferenceException");
                        require(exception instanceof GuestFault, "Expected a guest exception");
                        throw (GuestFault) exception;
                    }
                    case 0x7b: case 0x7c: case 0x7e: case 0x7f: {
                        int token = il.i32();
                        boolean instance = op < 0x7e;
                        Object receiver = instance ? stack[--sp] : null;
                        if (op == 0x7e && token >>> 24 == 10) {
                            stack[sp++] = xna.staticField(assembly.externalField(token));
                        } else if (instance && token >>> 24 == 10) {
                            String name = assembly.externalField(token);
                            stack[sp++] = op == 0x7b ? xna.field(name, value(receiver)) : component(receiver, name);
                        } else {
                            require(!instance || receiver == xna, "Unsupported object field");
                            int index = assembly.field(token);
                            stack[sp++] = (op == 0x7c || op == 0x7f) ?
                                    new Address(assembly.fields, index) : assembly.fields[index];
                        }
                        break;
                    }
                    case 0x7d: case 0x80: {
                        int token = il.i32();
                        Object obj = stack[--sp];
                        if (op == 0x7d && token >>> 24 == 10) {
                            assign(component(stack[--sp], assembly.externalField(token)), obj);
                            break;
                        }
                        require(op == 0x80 || stack[--sp] == xna, "Unsupported field assignment");
                        require(!(obj instanceof Address), "Cannot retain a managed address");
                        assembly.fields[assembly.field(token)] = obj;
                        break;
                    }
                    case 0x8c: case 0xa5: // box / unbox.any, values are already boxed
                        il.skip(4);
                        break;
                    case 0x8d: { // newarr
                        int count = (Integer) stack[sp - 1];
                        if (count < 0) throw new GuestFault("System.OverflowException");
                        require(count <= 262144 && count <= arrayElements, "XNA array limit reached");
                        arrayElements -= count;
                        stack[sp - 1] = new Values(assembly.arrayType(il.i32()), count);
                        break;
                    }
                    case 0x8e: stack[sp - 1] = array(stack[sp - 1]).data.length; break;
                    case 0x94: case 0xa3: { // ldelem.i4 / ldelem
                        String type = op == 0x94 ? "System.Int32" : assembly.arrayType(il.i32());
                        int index = (Integer) stack[--sp];
                        stack[sp - 1] = elements(stack[sp - 1], type, index)[index];
                        break;
                    }
                    case 0x9e: case 0xa4: { // stelem.i4 / stelem
                        String type = op == 0x9e ? "System.Int32" : assembly.arrayType(il.i32());
                        sp -= 3;
                        int index = (Integer) stack[sp + 1];
                        elements(stack[sp], type, index)[index] = (Integer) stack[sp + 2];
                        break;
                    }
                    case 0xd0: stack[sp++] = assembly.initializer(il.i32()); break;
                    case 0xd2: stack[sp - 1] = ((Number) stack[sp - 1]).intValue() & 255; break;
                    case 0xdd: case 0xde: { // leave, leave.s
                        int delta = op == 0xdd ? il.i32() : (byte) il.u8();
                        destination = il.position() + delta;
                        break;
                    }
                    case 0xdc: // endfinally
                        require(pending != null, "Missing finally continuation");
                        destination = pending.destination;
                        fault = pending.fault;
                        pending = pending.outer;
                        break;
                    case 0xfe: {
                        int extended = il.u8();
                        if (extended == 0x15) {
                            assign(stack[--sp], Xna.zero(assembly.valueType(il.i32())));
                            break;
                        }
                        if (extended == 0x16) {
                            String type = assembly.valueType(il.i32());
                            require(type.equals(Assembly.ENUMERATOR) && il.u8() == 0x6f, "Unsupported constrained call");
                            Assembly.Method target = assembly.method(il.i32());
                            Object address = stack[--sp];
                            require(target.owner.equals("System.IDisposable") && target.name.equals("Dispose") &&
                                    target.instance && target.args == 0 && !target.result && address instanceof Address &&
                                    value(address) instanceof Touches.Enumerator, "Invalid enumerator disposal");
                            assign(address, ((Touches.Enumerator) value(address)).dispose());
                            break;
                        }
                        require(extended >= 1 && extended <= 5, "Unsupported two-byte CIL opcode " + extended);
                        int[] comparisons = {0, 0x2e, 0x30, 0x35, 0x32, 0x37};
                        sp--;
                        stack[sp - 1] = compare(comparisons[extended], stack[sp - 1], stack[sp]) ? 1 : 0;
                        break;
                    }
                    default: throw new IllegalArgumentException("Unsupported CIL 0x" + Integer.toHexString(op) +
                            " in " + method.name + " at " + offset);
                }
                require(sp >= 0, "Empty evaluation stack");
            } catch (GuestFault thrown) {
                // A new exception in a finally abandons the previous leave or exception.
                fault = thrown;
                pending = null;
            }
            if (destination >= 0 || fault != null) {
                sp = 0;
                FinallyClause clause = FinallyClause.next(method.clauses, offset, destination);
                if (clause != null) {
                    pending = new Continuation(destination, fault, pending);
                    il.seek(clause.handler);
                } else if (fault != null) throw fault;
                else il.seek(destination);
            }
        }
        throw new IllegalArgumentException("XNA instruction limit reached in " + method.name);
    }

    private static boolean compare(int branch, Object a, Object b) {
        int cmp;
        if (!(a instanceof Number && b instanceof Number)) {
            require(branch == 0x2e || branch == 0x33 || branch == 0x35, "Invalid reference comparison");
            cmp = a == b ? 0 : 1;
        } else if (branch >= 0x34 && a instanceof Integer && b instanceof Integer) {
            cmp = Integer.compareUnsigned((Integer) a, (Integer) b);
        } else if (a instanceof Long && b instanceof Long) {
            cmp = branch >= 0x34 ? Long.compareUnsigned((Long) a, (Long) b) : Long.compare((Long) a, (Long) b);
        } else {
            double x = ((Number) a).doubleValue(), y = ((Number) b).doubleValue();
            if (Double.isNaN(x) || Double.isNaN(y)) return branch >= 0x33;
            cmp = x == y ? 0 : x < y ? -1 : 1;
        }
        switch (branch) {
            case 0x2e: return cmp == 0;
            case 0x2f: case 0x34: return cmp >= 0;
            case 0x30: case 0x35: return cmp > 0;
            case 0x31: case 0x36: return cmp <= 0;
            case 0x32: case 0x37: return cmp < 0;
            case 0x33: return cmp != 0;
            default: throw new IllegalArgumentException("Invalid CLI comparison");
        }
    }

    private static Number arithmetic(int op, Number a, Number b) {
        if (a instanceof Float || b instanceof Float || a instanceof Double || b instanceof Double) {
            double x = a.doubleValue(), y = b.doubleValue(), result;
            switch (op) {
                case 0x58: result = x + y; break;
                case 0x59: result = x - y; break;
                case 0x5a: result = x * y; break;
                case 0x5b: result = x / y; break;
                case 0x5d: result = x % y; break;
                default: throw new IllegalArgumentException("Unsupported CIL float operation");
            }
            if (a instanceof Double || b instanceof Double) return result;
            return (float) result;
        }
        if (a instanceof Long || b instanceof Long) {
            long x = a.longValue(), y = b.longValue();
            if (op == 0x5b || op == 0x5d) checkDivisor(y, x == Long.MIN_VALUE);
            switch (op) {
                case 0x58: return x + y;
                case 0x59: return x - y;
                case 0x5a: return x * y;
                case 0x5b: return x / y;
                case 0x5d: return x % y;
                default: throw new IllegalArgumentException("Unsupported CIL long operation");
            }
        }
        int x = a.intValue(), y = b.intValue();
        if (op == 0x5b || op == 0x5d) checkDivisor(y, x == Integer.MIN_VALUE);
        switch (op) {
            case 0x58: return x + y;
            case 0x59: return x - y;
            case 0x5a: return x * y;
            case 0x5b: return x / y;
            case 0x5d: return x % y;
            case 0x5f: return x & y;
            case 0x60: return x | y;
            case 0x61: return x ^ y;
            case 0x62: return x << y;
            case 0x63: return x >> y;
            case 0x64: return x >>> y;
            default: throw new IllegalArgumentException("Unsupported CIL integer operation");
        }
    }

    private static void checkDivisor(long divisor, boolean minimum) {
        if (divisor == 0) throw new GuestFault("System.DivideByZeroException");
        if (minimum && divisor == -1) throw new GuestFault("System.OverflowException");
    }
}
