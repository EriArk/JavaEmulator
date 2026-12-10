// SPDX-License-Identifier: AGPL-3.0-only
const std = @import("std");
const core = @import("core");
const natives = @import("natives");
const check = std.testing;
const Vm = core.interp.Vm;
const Frame = core.interp.Frame;

fn frame(words: []u32, code: []const u8) Frame {
    return .{ .method = undefined, .class_hash = 0, .bytecode = code, .slab = words, .locals_count = 0, .sp = 0, .pc = 0 };
}

fn call(vm: *Vm, idx: u32, args: []const u32) !u32 {
    var words: [4]u32 = undefined;
    @memcpy(words[0..args.len], args);
    var f = frame(&words, &.{});
    try natives.dispatch(vm, idx, &f);
    return f.ret_value[0];
}

test "short array opcodes preserve high bytes, signed elements and independent neighbours" {
    const a = check.allocator;
    var registry = core.class_registry.Registry.init(a);
    defer registry.deinit();
    var vm = try Vm.init(a, a, &registry, 32);
    defer vm.deinit(a);
    const ops = comptime core.opcodes.buildOpTable();
    var words: [8]u32 = undefined;
    var f = frame(&words, &.{ 0x15, 0 });
    try f.push(80);
    try ops[0xbc](&vm, &f, 0xbc);
    const array = try f.pop();
    for ([_]u32{ 0x0b99, 0xfffe }, 69..) |value, idx| {
        try f.push(array);
        try f.push(@intCast(idx));
        try f.push(value);
        try ops[0x56](&vm, &f, 0x56);
    }
    for ([_]u32{ 0, 0x0b99, 0xfffffffe, 0 }, 68..) |value, idx| {
        try f.push(array);
        try f.push(@intCast(idx));
        try ops[0x35](&vm, &f, 0x35);
        try check.expectEqual(value, try f.pop());
    }
}

test "raw bitmap rows have byte padding and both palette entries can be edited" {
    const a = check.allocator;
    var registry = core.class_registry.Registry.init(a);
    defer registry.deinit();
    var vm = try Vm.init(a, a, &registry, 32);
    defer vm.deinit(a);
    const image = try vm.heap.alloc(0);
    const bytes = try vm.heap.alloc(0);
    const palette = try vm.heap.alloc(0);
    const table = try vm.heap.alloc(0);
    const img = vm.heap.get(image).?;
    img.pix_w = 3;
    img.pix_h = 2;
    vm.heap.get(bytes).?.bytes = try a.dupe(u8, &.{ 0xa0, 0x40 });
    try check.expectEqual(@as(u32, 4), try call(&vm, 29, &.{ bytes, 1 }));
    _ = try call(&vm, 28, &.{ image, bytes, 1 });
    try check.expectEqualSlices(u8, &.{ 1, 0, 1, 0, 1, 0 }, img.pixel_indices.?);
    try check.expectEqual(@as(u32, 2), try call(&vm, 16, &.{image}));
    try img.field_map.put(0xfd9580df, palette);
    try vm.heap.get(palette).?.field_map.put(0x18221e93, table);
    const colors = try a.alloc(u32, 2);
    vm.heap.get(table).?.ints = colors;
    _ = try call(&vm, 17, &.{image});
    try check.expectEqualSlices(u32, &.{ 0, 0xffffffff }, colors);
    colors[1] = 0xff225599;
    _ = try call(&vm, 15, &.{image});
    try check.expectEqual(@as(u32, 0xff995522), img.pixels.?[0]);
}

test "packed Resource.readBytes returns decoded data, signed scalars and the correct cursor" {
    // The ordinary loader reads the flag directory from this synthetic EXN.
    // The SDK simulator is a local test input (same layout as a game session).
    const a = std.heap.page_allocator;
    try core.boot(a, "display.ini");
    defer core.shutdown();
    var raw = [_]u8{0} ** 96;
    @memcpy(raw[0..4], "NEXE");
    @memcpy(raw[20..26], "sample");
    raw[52] = 2;
    raw[56] = 72;
    raw[60] = 74;
    raw[64] = raw.len;
    raw[69] = 0x81;
    raw[72] = 0xfe;
    raw[74] = 0x50; // codec 5, four literal bytes after a zero control word
    raw[83] = 4;
    @memcpy(raw[91..95], "test");
    try std.fs.cwd().writeFile(.{ .sub_path = "compat-test.exn", .data = &raw });
    defer std.fs.cwd().deleteFile("compat-test.exn") catch {};
    try core.loadExn("compat-test.exn");
    var registry = core.class_registry.Registry.init(a);
    defer registry.deinit();
    var vm = try Vm.init(a, a, &registry, 32);
    defer vm.deinit(a);
    vm.exn_raw = &raw;
    const res = try vm.heap.alloc(0);
    _ = try call(&vm, 30, &.{ res, 0 });
    try check.expectEqual(@as(u32, 0xfffffffe), try call(&vm, 34, &.{res}));
    try check.expectEqual(@as(u32, 0), try call(&vm, 36, &.{ res, 4 }));
    _ = try call(&vm, 30, &.{ res, 1 });
    const out = try call(&vm, 36, &.{ res, 4 });
    try check.expectEqualSlices(u8, "test", vm.heap.get(out).?.bytes.?);
    try check.expectEqual(@as(u32, 4), vm.heap.get(res).?.field_map.get(0xd042ab2b).?);
}

test "a static call with too few operands reports a guest stack error" {
    const a = check.allocator;
    var registry = core.class_registry.Registry.init(a);
    defer registry.deinit();
    var vm = try Vm.init(a, a, &registry, 32);
    defer vm.deinit(a);
    const ops = comptime core.opcodes.buildOpTable();
    var words: [4]u32 = undefined;
    var f = frame(&words, &.{ 2, 0, 0, 0, 0, 0, 1, 0, 0, 0 });
    try check.expectError(error.StackUnderflow, ops[0xf2](&vm, &f, 0xf2));
}

test "SMS tariff query returns a guest String for each configured slot" {
    const a = check.allocator;
    try core.boot(std.heap.page_allocator, "display.ini");
    defer core.shutdown();
    var registry = core.class_registry.Registry.init(a);
    defer registry.deinit();
    var vm = try Vm.init(a, a, &registry, 32);
    defer vm.deinit(a);
    const sms = try vm.heap.alloc(0x6bddc5b7);
    for ([_]u32{ 0, 3, 100 }, [_][]const u8{ "0.00 EURO_", "0.30 EURO_", "0.00 EURO_" }) |slot, expected| {
        try vm.heap.get(sms).?.field_map.put(0xd0425580, slot);
        const text = try call(&vm, 100, &.{sms});
        try check.expectEqual(@as(u32, 0x7772dde3), vm.heap.get(text).?.class_hash);
        try check.expectEqualStrings(expected, vm.heap.get(text).?.bytes.?);
    }
}
