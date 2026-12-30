// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import static io.github.eriark.abyssme.wp7.runtime.Bytes.require;

import java.util.HashMap;
import java.util.Map;

/** Read the entry class from a small IL-only PE32 image. ECMA-335 II.22 through II.25. */
final class Assembly {
    static final String XNA = "Microsoft.Xna.Framework.";
    static final String GAME = XNA + "Game";
    static final String ENUMERATOR = XNA + "Input.Touch.TouchCollection+Enumerator";
    static final String NULLABLE_RECT = "System.Nullable`1<" + XNA + "Rectangle>";
    private final Bytes image, sections, strings, blobs, users, tables;
    private final int[] rows = new int[45], offsets = new int[45], widths;
    private final int str, blob;
    private final int firstMethod, lastMethod, firstField, lastField;
    private final Map<Integer, Method> methods = new HashMap<>();
    private final Map<Integer, String> literals = new HashMap<>();
    private int codeBytes = 1048576;
    final Object[] fields;

    static final class Method {
        final String owner, name;
        final String typeArgument;
        final int args;
        final boolean instance, result;
        Bytes body;
        FinallyClause[] clauses = FinallyClause.NONE;
        int stack;
        Object[] locals = new Object[0];

        Method(String owner, String name, Bytes signature) {
            this.owner = owner;
            this.name = name;
            typeArgument = null;
            int flags = signature.u8();
            require((flags & 0xcf) == 0, "Unsupported CLI calling convention");
            instance = (flags & 32) != 0;
            if ((flags & 16) != 0) signature.compressed();
            args = signature.compressed();
            require(args <= 32, "Too many method arguments");
            result = signature.u8() != 1;
        }

        Method(Method definition, String typeArgument) {
            owner = definition.owner;
            name = definition.name;
            args = definition.args;
            instance = definition.instance;
            result = definition.result;
            this.typeArgument = typeArgument;
        }
    }

    Assembly(byte[] data, String assembly, String entry) {
        image = new Bytes(data);
        require(image.u16() == 0x5a4d, "An IL-only Windows Phone assembly is required");
        Bytes pe = image.from(image.from(60).i32());
        require(pe.i32() == 0x4550 && pe.u16() == 0x14c, "Expected a managed PE32 assembly");
        int count = pe.u16();
        pe.skip(12);
        int optional = pe.u16();
        pe.skip(2);
        require(count > 0 && count <= 32 && optional >= 216 && pe.u16() == 0x10b,
                "Unsupported PE32 header");
        sections = pe.slice(24 + optional, 40 * count);
        Bytes cli = address(pe.from(24 + 96 + 14 * 8).i32());
        require(cli.i32() >= 72, "Missing CLI header");
        cli.skip(4);
        Bytes metadata = address(cli.i32()).slice(0, cli.i32());
        require((cli.i32() & 0x11) == 1, "Only IL-only game code is supported");
        require(metadata.i32() == 0x424a5342, "Missing CLI metadata");
        metadata.skip(8);
        metadata.skip(metadata.i32());
        metadata.skip(2);
        int streams = metadata.u16();
        require(streams <= 16, "Too many CLI metadata streams");
        Map<String, Bytes> heaps = new HashMap<>();
        for (int i = 0; i < streams; i++) {
            Bytes part = metadata.slice(metadata.i32(), metadata.i32());
            String name = metadata.zeroTerminated(32);
            metadata.seek((metadata.position() + 3) & ~3);
            require(heaps.put(name, part) == null, "Duplicate CLI metadata stream");
        }
        strings = heaps.get("#Strings");
        blobs = heaps.get("#Blob");
        users = heaps.get("#US");
        tables = heaps.get("#~");
        require(tables != null && strings != null && blobs != null, "Missing CLI tables");
        tables.skip(6);
        int sizes = tables.u8();
        str = (sizes & 1) == 0 ? 2 : 4;
        int guid = (sizes & 2) == 0 ? 2 : 4;
        blob = (sizes & 4) == 0 ? 2 : 4;
        tables.skip(1);
        long valid = tables.i64();
        tables.skip(8);
        require((valid >>> rows.length) == 0, "Unsupported CLI table");
        for (int t = 0; t < rows.length; t++) {
            if ((valid & (1L << t)) != 0) rows[t] = tables.i32();
            // Even a coded index with five tag bits fits in two bytes at this limit.
            require(rows[t] >= 0 && rows[t] < 2048, "Large CLI tables are not supported");
        }
        widths = new int[] {
            2 + str + 3 * guid, 2 + 2 * str, 10 + 2 * str, 2, 2 + str + blob, 2,
            10 + str + blob, 2, 4 + str, 4, 2 + str + blob, 4 + blob, 4 + blob,
            2 + blob, 4 + blob, 8, 6, blob, 4, 2, 4 + str, 4, 2, 2 + str + blob,
            6, 6, str, blob, 6 + str, 6, 8, 4, 16 + blob + 2 * str, 4, 12,
            12 + 2 * blob + 2 * str, 6, 14, 4 + str + blob, 10 + 2 * str, 10 + str,
            4, 6 + str, 2 + blob, 4
        };
        for (int t = 0; t < rows.length; t++) {
            offsets[t] = tables.position();
            tables.skip(widths[t] * rows[t]);
        }
        require(rows[32] == 1 && assembly.equals(text(row(32, 1).from(16 + blob))),
                "The XAP entry assembly does not match its manifest");
        int type = 0;
        for (int i = 1; i <= rows[2]; i++) {
            if (entry.equals(typeName(row(2, i).from(4)))) {
                require(type == 0, "Ambiguous XNA entry class");
                type = i;
            }
        }
        require(type != 0, "XNA entry class not found");
        Bytes def = row(2, type).from(4 + 2 * str);
        int base = def.u16();
        require((base & 3) == 1 && GAME.equals(reference(base >>> 2)), "Expected a direct XNA Game subclass");
        firstField = def.u16();
        firstMethod = def.u16();
        Bytes next = type == rows[2] ? null : row(2, type + 1).from(6 + 2 * str);
        lastField = next == null ? rows[4] + 1 : next.u16();
        lastMethod = next == null ? rows[6] + 1 : next.u16();
        require(firstField > 0 && firstField <= lastField && lastField <= rows[4] + 1 &&
                firstMethod > 0 && firstMethod < lastMethod && lastMethod <= rows[6] + 1,
                "Invalid XNA member range");
        fields = new Object[lastField - firstField];
        for (int i = firstField; i < lastField; i++) {
            Bytes sig = signature(row(4, i).from(2 + str));
            require(sig.u8() == 6, "Invalid CLI field");
            fields[i - firstField] = defaultValue(sig);
        }
    }

    private Bytes address(int rva) {
        for (int i = 0; i < sections.size; i += 40) {
            Bytes s = sections.from(i + 12);
            long delta = (long) rva - s.i32();
            int size = s.i32(), start = s.i32();
            if (rva > 0 && delta >= 0 && delta < size) return image.slice(start, size).from((int) delta);
        }
        throw new IllegalArgumentException("Invalid CLI section address");
    }

    private Bytes row(int table, int id) {
        require(id > 0 && id <= rows[table], "Invalid CLI table index");
        return tables.slice(offsets[table] + (id - 1) * widths[table], widths[table]);
    }

    private String text(Bytes reader) {
        return strings.from(reader.index(str)).zeroTerminated(512);
    }

    private String typeName(Bytes reader) {
        String name = text(reader), namespace = text(reader);
        return namespace.isEmpty() ? name : namespace + "." + name;
    }

    private String reference(int id) {
        return reference(id, true);
    }

    private String reference(int id, boolean nested) {
        Bytes type = row(1, id);
        int scope = type.u16();
        String name = typeName(type);
        if (nested && (scope & 3) == 3) {
            String full = reference(scope >>> 2, false) + "+" + name;
            require(ENUMERATOR.equals(full), "Unsupported nested type");
            return full;
        }
        require((scope & 3) == 2, "Expected an external type reference");
        String lib = text(row(35, scope >>> 2).from(12 + blob));
        if (name.startsWith(XNA)) {
            require(lib.equals("Microsoft.Xna.Framework") || lib.startsWith("Microsoft.Xna.Framework."),
                    "Missing XNA assembly reference");
        } else {
            require(lib.equals("mscorlib") || lib.equals("System") || lib.equals("System.Windows") ||
                    lib.equals("System.Private.CoreLib"),
                    "Unsupported assembly " + lib);
        }
        return name;
    }

    private String externalType(int index) {
        require((index & 3) == 1, "Expected an external value type");
        return reference(index >>> 2);
    }

    private String nullableRectangle(Bytes sig) {
        require(sig.u8() == 17 && externalType(sig.compressed()).equals("System.Nullable`1") &&
                sig.compressed() == 1 && sig.u8() == 17 && externalType(sig.compressed()).equals(XNA + "Rectangle"),
                "Unsupported CLI generic value type");
        return NULLABLE_RECT;
    }

    private String specification(int id) {
        Bytes sig = signature(row(27, id));
        require(sig.u8() == 21, "Expected a CLI generic instance");
        String type = nullableRectangle(sig);
        require(sig.position() == sig.size, "Invalid CLI generic instance");
        return type;
    }

    String valueType(int token) {
        if (token >>> 24 == 27) return specification(token & 0xffffff);
        require(token >>> 24 == 1, "Expected a framework type");
        return reference(token & 0xffffff);
    }

    private Bytes signature(Bytes row) {
        Bytes reader = blobs.from(row.index(blob));
        int length = reader.compressed();
        return reader.slice(reader.position(), length);
    }

    private Object defaultValue(Bytes sig) {
        int kind = sig.u8();
        boolean array = kind == 29;
        if (array) kind = sig.u8();
        switch (kind) {
            case 2: case 3: case 4: case 5: case 6: case 7: case 8: case 9: return array ? null : 0;
            case 10: case 11: return array ? null : 0L;
            case 12: return array ? null : 0f;
            case 13: return array ? null : 0d;
            case 14: case 28: return null;
            case 18: sig.compressed(); return null;
            case 17: {
                int index = sig.compressed();
                if (array) return null;
                if ((index & 3) == 0) {
                    Bytes type = row(2, index >>> 2).from(4 + 2 * str);
                    require(externalType(type.u16()).equals("System.Enum"), "Unsupported local value type");
                    Bytes field = row(4, type.u16()).from(2);
                    require(text(field).equals("value__"), "Missing enum backing field");
                    Bytes value = signature(field);
                    require(value.u8() == 6 && value.u8() == 8, "Expected an Int32 enum");
                    return 0;
                }
                return Xna.zero(externalType(index));
            }
            case 21: nullableRectangle(sig); return null;
            default: throw new IllegalArgumentException("Unsupported CLI field or local type " + kind);
        }
    }

    String literal(int token) {
        require((token >>> 24) == 0x70 && users != null, "Expected a CLI string");
        String s = literals.get(token);
        if (s == null) {
            Bytes reader = users.from(token & 0xffffff);
            int length = reader.compressed();
            require((length & 1) != 0 && length <= 8193 && literals.size() < 512, "Unsupported CLI string");
            s = reader.utf16(length - 1);
            literals.put(token, s);
        }
        return s;
    }

    int field(int token) {
        int id = token & 0xffffff;
        require((token >>> 24) == 4 && id >= firstField && id < lastField, "Expected an entry class field");
        return id - firstField;
    }

    String arrayType(int token) {
        require(token >>> 24 == 1, "Expected an external array element type");
        String type = reference(token & 0xffffff);
        require(type.equals("System.Int32") || type.equals(XNA + "Color"), "Unsupported array of " + type);
        return type;
    }

    /** Resolve a compiler-generated array initializer to its declared static field bytes. */
    Bytes initializer(int token) {
        require(token >>> 24 == 4, "Expected a static field token");
        int field = token & 0xffffff;
        Bytes def = row(4, field);
        require((def.u16() & 0x110) == 0x110, "Expected an initialized static field");
        def.skip(str);
        Bytes sig = signature(def);
        require(sig.u8() == 6 && sig.u8() == 17, "Expected a value type initializer");
        int type = sig.compressed();
        require((type & 3) == 0, "Expected a local initializer type");
        int size = 0;
        for (int i = 1; i <= rows[15]; i++) {
            Bytes layout = row(15, i);
            layout.skip(2);
            int bytes = layout.i32();
            if (layout.u16() == (type >>> 2)) {
                size = bytes;
                break;
            }
        }
        require(size > 0 && size <= 1048576, "Missing or oversized array initializer");
        for (int i = 1; i <= rows[29]; i++) {
            Bytes fieldRva = row(29, i);
            int rva = fieldRva.i32();
            if (fieldRva.u16() == field) return address(rva).slice(0, size);
        }
        throw new IllegalArgumentException("Missing static array data");
    }

    String externalField(int token) {
        require((token >>> 24) == 10, "Expected an external field");
        Bytes member = row(10, token & 0xffffff);
        int parent = member.u16();
        require((parent & 7) == 1, "Expected an XNA field");
        return reference(parent >>> 3) + "." + text(member);
    }

    Method find(String name, int args, boolean required) {
        for (int i = firstMethod; i < lastMethod; i++) {
            Bytes def = row(6, i).from(8);
            if (!text(def).equals(name)) continue;
            Method method = new Method("", name, signature(def));
            if (method.args == args && !method.result && method.instance != name.equals(".cctor"))
                return method(0x06000000 | i);
        }
        require(!required, "Missing XNA method " + name);
        return null;
    }

    Method method(int token) {
        Method method = methods.get(token);
        if (method != null) return method;
        int id = token & 0xffffff;
        switch (token >>> 24) {
            case 6:
                require(id >= firstMethod && id < lastMethod, "Only entry class calls are supported");
                Bytes def = row(6, id);
                int rva = def.i32();
                require((def.u16() & 7) == 0, "Expected a managed IL method");
                def.skip(2);
                method = new Method("", text(def), signature(def));
                decodeBody(method, address(rva));
                codeBytes -= method.body.size;
                require(codeBytes >= 0, "CLI code limit reached");
                FinallyClause.verify(method.body, method.clauses);
                break;
            case 10:
                Bytes ref = row(10, id);
                int parent = ref.u16();
                require((parent & 7) == 1 || (parent & 7) == 4, "Expected an external method");
                String owner = (parent & 7) == 4 ? specification(parent >>> 3) : reference(parent >>> 3);
                method = new Method(owner, text(ref), signature(ref));
                break;
            case 43:
                Bytes spec = row(43, id);
                int target = spec.u16();
                require((target & 1) == 1, "Only external generic methods are supported");
                Method generic = method(0x0a000000 | (target >>> 1));
                Bytes type = signature(spec);
                boolean load = generic.owner.equals(XNA + "Content.ContentManager") && generic.name.equals("Load");
                boolean upload = generic.owner.equals(XNA + "Graphics.Texture2D") && generic.name.equals("SetData");
                require((load || upload) && type.u8() == 10 && type.compressed() == 1 &&
                        type.u8() == (load ? 18 : 17), "Unsupported generic XNA method");
                int typeIndex = type.compressed();
                require((typeIndex & 3) == 1, "Unsupported XNA content type");
                method = new Method(generic, reference(typeIndex >>> 2));
                break;
            default: throw new IllegalArgumentException("Unsupported CLI method token");
        }
        methods.put(token, method);
        return method;
    }

    private void decodeBody(Method method, Bytes reader) {
        int format = reader.u8();
        if ((format & 3) == 2) {
            method.stack = 8;
            method.body = reader.slice(1, format >>> 2);
            return;
        }
        require((format & ~0x18) == 3 && reader.u8() == 0x30, "Unsupported method header");
        int header = 12;
        method.stack = reader.u16();
        int size = reader.i32(), localToken = reader.i32();
        require(method.stack <= 128 && size > 0 && size <= 65536, "Unsupported CLI method size");
        if (localToken != 0) {
            require((localToken >>> 24) == 17, "Invalid local signature");
            Bytes sig = signature(row(17, localToken & 0xffffff));
            require(sig.u8() == 7, "Invalid CLI locals");
            int count = sig.compressed();
            require(count <= 128, "Too many CLI locals");
            method.locals = new Object[count];
            for (int i = 0; i < count; i++) method.locals[i] = defaultValue(sig);
        }
        method.body = reader.slice(header, size);
        if ((format & 8) != 0)
            method.clauses = FinallyClause.read(reader.from((header + size + 3) & ~3), size);
    }
}
