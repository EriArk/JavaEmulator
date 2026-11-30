// SPDX-License-Identifier: AGPL-3.0-only
const std = @import("std");
const core = @import("core");
const Vm = core.interp.Vm;
const get = @import("../_helpers.zig").instField;
const bitmap = @import("AnimBitmap.zig");
const first = 0xd1ea9b34;
const last = 0xd1ea9848;
const next = 0xd1ea03d0;
const prev = 0xd1ea6158;
const owner = 0xFFFF5017; // Native-only list membership.
fn set(vm: *Vm, h: u32, field: u32, value: u32) void {
    const inst = vm.heap.get(h) orelse return;
    inst.field_map.put(field, value) catch vm.signalFault(0, "sprite list");
}
pub fn add(vm: *Vm, a: core.bridge.ArgFrame) i16 {
    const pf = a.this();
    const s = a.handle(1);
    if (s == 0 or get(vm, s, owner) != 0) return 0;
    const tail = get(vm, pf, last);
    if (tail == 0) set(vm, pf, first, s) else set(vm, tail, next, s);
    set(vm, s, prev, tail);
    set(vm, s, next, 0);
    set(vm, s, owner, pf);
    set(vm, pf, last, s);
    return 0;
}
fn unlink(vm: *Vm, pf: u32, s: u32) void {
    const p = get(vm, s, prev);
    const n = get(vm, s, next);
    if (p == 0) set(vm, pf, first, n) else set(vm, p, next, n);
    if (n == 0) set(vm, pf, last, p) else set(vm, n, prev, p);
    set(vm, s, owner, 0);
    set(vm, s, prev, 0);
    set(vm, s, next, 0);
}
pub fn remove(vm: *Vm, a: core.bridge.ArgFrame) i16 {
    if (a.handle(1) != 0 and get(vm, a.handle(1), owner) == a.this()) unlink(vm, a.this(), a.handle(1));
    return 0;
}
pub fn clear(vm: *Vm, a: core.bridge.ArgFrame) i16 {
    var count = vm.heap.instances.count();
    while (count > 0) : (count -= 1) {
        const s = get(vm, a.this(), first);
        if (s == 0) break;
        unlink(vm, a.this(), s);
    }
    return 0;
}
const Layer = struct {
    sprite: u32,
    depth: i32,
    fn below(_: void, a: Layer, b: Layer) bool {
        return a.depth < b.depth;
    }
};
pub fn draw(vm: *Vm, a: core.bridge.ArgFrame) void {
    const pf = a.this();
    var s = get(vm, pf, first);
    var layers: std.ArrayList(Layer) = .empty;
    defer layers.deinit(vm.allocator);
    var limit = vm.heap.instances.count();
    while (s != 0 and limit > 0) : (limit -= 1) {
        if (get(vm, s, 0xf2581bda) != 0)
            layers.append(vm.allocator, .{ .sprite = s, .depth = @bitCast(get(vm, s, 0xd042d35a)) }) catch return;
        s = get(vm, s, next);
    }
    std.sort.block(Layer, layers.items, {}, Layer.below);
    for (layers.items) |layer| {
        s = layer.sprite;
        const anim = get(vm, s, 0x3bcb9986);
        const obj = vm.heap.get(anim) orelse continue;
        if (obj.class_hash != 0xe7167d52) continue;
        var args = [_]u32{ anim, a.handle(1), get(vm, pf, 0xd0422195) +% get(vm, s, 0xd042f048) -% a.getU32(2), get(vm, pf, 0xd042301c) +% get(vm, s, 0xd042e1c1) -% a.getU32(3), get(vm, s, 0xd0427787), get(vm, s, 0xd042773a) };
        _ = bitmap.draw(vm, .{ .ptr = &args });
    }
}
