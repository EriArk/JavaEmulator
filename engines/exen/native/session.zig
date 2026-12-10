// SPDX-License-Identifier: AGPL-3.0-only
const std = @import("std");
const exen = @import("core");
const natives = @import("natives");
pub const std_options: std.Options = .{ .log_level = .warn };
extern fn exen_melody(data: [*]const u8, len: usize) callconv(.c) void;
extern fn exen_silence() callconv(.c) void;
extern fn exen_store_eeprom(data: [*]const u8) bool;
extern fn exen_read_eeprom(data: [*]u8) bool;

var eeprom: [2048]u8 = undefined;
var context_offset: usize = 0;
fn prepareContext(path: []const u8) !void {
    const file = try std.fs.cwd().openFile(path, .{});
    defer file.close();
    var hdr: [8]u8 = undefined;
    if (try file.readAll(&hdr) != hdr.len) return error.InvalidGame;
    const id: u32 = @bitCast(@as(i32, std.mem.readInt(i16, hdr[4..6], .little)));
    const count = std.mem.readInt(u16, eeprom[0x21c..0x21e], .little);
    var pos: usize = 0x224;
    var valid: u16 = 0;
    while (valid < count and pos + 28 <= eeprom.len) : (valid += 1) {
        const size = std.mem.readInt(u32, eeprom[pos + 8 ..][0..4], .little);
        if (size < 28 or size > eeprom.len - pos) break;
        if (size >= 60 + 300 and std.mem.readInt(u32, eeprom[pos + 12 ..][0..4], .little) == id) {
            context_offset = pos + 60;
            return;
        }
        pos += size;
    }
    // Each game has its own copy of the simulator settings; reserve its save record here.
    if (eeprom.len - pos < 608) {
        pos = 0x224;
        valid = 0;
    }
    @memset(eeprom[pos..][0..608], 0);
    std.mem.writeInt(u32, eeprom[pos + 8 ..][0..4], 608, .little);
    std.mem.writeInt(u32, eeprom[pos + 12 ..][0..4], id, .little);
    std.mem.writeInt(u16, eeprom[0x21c..0x21e], valid + 1, .little);
    context_offset = pos + 60;
    if (!exen_store_eeprom(&eeprom)) return error.EepromWrite;
}
fn loadContext(_: []const u8, out: []u8) usize {
    if (out.len > 300) return 0;
    @memcpy(out, eeprom[context_offset..][0..out.len]);
    return out.len;
}
fn saveContext(_: []const u8, data: []const u8) usize {
    if (data.len > 300) return 0;
    var next = eeprom;
    @memcpy(next[context_offset..][0..data.len], data);
    if (!exen_store_eeprom(&next)) return 0;
    eeprom = next;
    return data.len;
}
export fn exen_open(path: [*:0]const u8) bool {
    if (!exen_read_eeprom(&eeprom)) return false;
    prepareContext(std.mem.span(path)) catch return false;
    exen.setSaveBackend(.{ .save = saveContext, .load = loadContext });
    exen.audio.backend = .{ .play_fn = exen_melody, .stop_fn = exen_silence };
    exen.boot(std.heap.c_allocator, "display.ini") catch {
        exen.shutdown();
        return false;
    };
    exen.setNativeDispatcher(&natives.dispatch);
    exen.setNativeNames(&natives.native_names);
    exen.loadExn(std.mem.span(path)) catch {
        exen.shutdown();
        return false;
    };
    exen.lcd_presented = true;
    return true;
}
export fn exen_close() void {
    exen.shutdown();
}
export fn exen_period() u32 {
    return if (exen.g_timer_period_ms == 0) 50 else std.math.clamp(exen.g_timer_period_ms, 1, 60000);
}
export fn exen_key(code: i32, down: bool) void {
    exen.queueKey(code, down);
}
export fn exen_step(ms: u32) void {
    exen.tick(ms);
}
export fn exen_done() bool {
    return exen.vmExitRequested();
}
export fn exen_lcd(w: *u32, h: *u32) ?[*]const u32 {
    if (!exen.lcd_presented) return null;
    const fb = exen.framebuffer() orelse return null;
    w.* = fb.width;
    h.* = fb.height;
    exen.lcd_presented = false;
    return fb.pixels.ptr;
}
export fn exen_capacity() usize {
    return exen.stateSize() + eeprom.len;
}
export fn exen_save(data: [*]u8, len: usize) usize {
    if (len < exen_capacity()) return 0;
    @memcpy(data[0..eeprom.len], &eeprom);
    return eeprom.len + (exen.saveState(data[eeprom.len..len]) catch return 0);
}
export fn exen_restore(data: [*]const u8, len: usize) bool {
    if (len <= eeprom.len) return false;
    exen.loadState(data[eeprom.len..len]) catch return false;
    @memcpy(&eeprom, data[0..eeprom.len]);
    exen.lcd_presented = true;
    return exen_store_eeprom(&eeprom);
}

// Game resources use PNG containers with ExEn-compressed scanlines.
export fn exen_icon(path: [*:0]const u8, out: [*]u32, capacity: usize) usize {
    const a = std.heap.c_allocator;
    const game = std.fs.cwd().readFileAlloc(a, std.mem.span(path), 16 << 20) catch return 0;
    defer a.free(game);
    if (game.len < 60) return 0;
    const count = std.mem.readInt(u32, game[52..56], .little);
    if (count > (game.len - 60) / 5) return 0;
    const flags = 60 + @as(usize, count) * 4;
    for ([_]bool{ true, false }) |tagged| {
        for (0..count) |i| {
            if (tagged != (game[flags + i] == 255)) continue;
            const begin = std.mem.readInt(u32, game[56 + i * 4 ..][0..4], .little);
            const end = std.mem.readInt(u32, game[60 + i * 4 ..][0..4], .little);
            if (end > game.len or begin >= end or end - begin < 30) continue;
            const chunk = game[begin..end];
            const off = std.mem.indexOf(u8, chunk[0..@min(38, chunk.len)], "\x89PNG\r\n\x1a\n") orelse continue;
            const info = exen.png.parsePng(chunk, off) catch continue;
            const w: usize = info.width;
            const h: usize = info.height;
            if (w == 0 or h == 0 or w > 512 or h > 512 or w * h + 2 > capacity or (!tagged and (w > h * 3 or h > w * 3))) continue;
            const scratch = a.alloc(u8, 2 << 20) catch return 0;
            defer a.free(scratch);
            var mem = std.heap.FixedBufferAllocator.init(scratch);
            const image = exen.png.decodePngToAbgr(mem.allocator(), chunk, off) catch continue;
            if (image.pixels.len != w * h) continue;
            out[0] = @intCast(w);
            out[1] = @intCast(h);
            for (image.pixels, 0..) |c, j| out[j + 2] = (c & 0xff00ff00) | ((c & 255) << 16) | ((c >> 16) & 255);
            return w * h + 2;
        }
    }
    return 0;
}
