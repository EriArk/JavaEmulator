#!/usr/bin/env python3
# SPDX-License-Identifier: 0BSD
"""Generate an independent, unsigned ARMv7 guest test for touchHLE (Python 3.8+, no SDK).

    python3 es2_triangle.py Triangle.ipa
    python3 es2_triangle.py --mode es1 ES1Arrays.ipa
    python3 es2_triangle.py --mode msaa ES2MSAA.ipa
    python3 es2_triangle.py --mode rgb565 ES2RGB565.ipa
    python3 es2_triangle.py --mode landscape-right GLRight.ipa
    python3 es2_triangle.py --mode landscape-left GLLeft.ipa
    python3 es2_triangle.py --mode touch-path TouchPath.ipa

Tap to switch between cyan and yellow. Check the guest log for PASS on each draw.
Touch Path also reports UIKit phases, tap counts and all delivered view points.
"""

import argparse
import functools
import plistlib
import struct
import zipfile
from typing import NamedTuple

LICENSE = """Copyright (c) 2027 ES2 Triangle contributors

Permission to use, copy, modify, and/or distribute this software for any
purpose with or without fee is hereby granted.

THE SOFTWARE IS PROVIDED "AS IS" AND THE AUTHOR DISCLAIMS ALL WARRANTIES WITH
REGARD TO THIS SOFTWARE INCLUDING ALL IMPLIED WARRANTIES OF MERCHANTABILITY
AND FITNESS. IN NO EVENT SHALL THE AUTHOR BE LIABLE FOR ANY SPECIAL, DIRECT,
INDIRECT, OR CONSEQUENTIAL DAMAGES OR ANY DAMAGES WHATSOEVER RESULTING FROM
LOSS OF USE, DATA OR PROFITS, WHETHER IN AN ACTION OF CONTRACT, NEGLIGENCE
OR OTHER TORTIOUS ACTION, ARISING OUT OF OR IN CONNECTION WITH THE USE OR
PERFORMANCE OF THIS SOFTWARE.
"""

VERTEX = """attribute vec2 position;
attribute vec3 tint;
varying lowp vec3 color;
void main() {
    gl_Position = vec4(position, 0.0, 1.0);
    color = tint;
}
"""
FRAGMENT = """precision mediump float;
varying lowp vec3 color;
void main() {
    gl_FragColor = vec4(color, 1.0);
}
"""


class Fixture(NamedTuple):
    executable: str
    title: str
    bundle_suffix: str
    marker: str


FIXTURES = {
    'es2': Fixture('Triangle', 'ES2 Triangle', 'es2triangle', 'ES2'),
    'es1': Fixture('ES1Arrays', 'ES1.1 Arrays', 'es1arrays', 'ES1'),
    'msaa': Fixture('ES2MSAA', 'ES2 MSAA', 'es2msaa', 'MSAA'),
    'rgb565': Fixture('ES2RGB565', 'ES2 RGB565', 'es2rgb565', 'RGB565'),
    'landscape-right': Fixture('GLRight', 'GL Landscape Right', 'glright', 'RIGHT'),
    'landscape-left': Fixture('GLLeft', 'GL Landscape Left', 'glleft', 'LEFT'),
    'touch-path': Fixture('TouchPath', 'Touch Path', 'touchpath', 'PATH'),
}

# RGBA bytes as little-endian words in guest memory and NSLog.
CYAN, YELLOW = 0xffffff00, 0xff00ffff


def words(*values):
    return struct.pack('<%dI' % len(values), *values)


class Section:
    def __init__(self, name, address, flags=0):
        self.name, self.base, self.flags = name, address, flags
        self.raw = bytearray()

    def add(self, raw):
        address = self.base + len(self.raw)
        self.raw.extend(raw)
        return address

    def put(self, *values):
        return self.add(words(*values))


# Fixed virtual addresses keep pointers within a single ARM MOVW. No PIE.
text = Section('__text', 0x1800, 0x80000400)
strings = Section('__cstring', 0x2800, 2)
data = Section('__data', 0x3000)
selectors = Section('__objc_selrefs', 0x3400, 0x10000005)
classes = Section('__objc_classrefs', 0x3500, 0x10000000)
objects = Section('__objc_data', 0x3600)
classlist = Section('__objc_classlist', 0x3800, 0x10000000)
formats = Section('__cfstring', 0x3900)
functions = Section('__nl_symbol_ptr', 0x3c00, 6)
imports, relocations, labels, branches = {}, {}, {}, {}
cached = functools.lru_cache(None)


@cached
def string(s):
    return strings.add(s.encode('ascii') + b'\0')


class Value:
    """A word in guest memory. Pass .addr to give GL an output pointer."""
    def __init__(self, addr):
        self.addr = addr


def slot(value=0):
    return Value(data.put(value))


@cached
def selector(s):
    return Value(selectors.put(string(s)))


@cached
def host(name):
    address = classes.put(0)
    relocations[address] = '_OBJC_CLASS_$_' + name
    return Value(address)


def objc_class(name, parent, instance_methods, class_methods=()):
    """No ivars. The loader resolves the superclass and metaclass links."""
    def record(meta, methods, isa):
        table = objects.put(12, len(methods)) if methods else 0
        for sel, signature, entry in methods:
            objects.put(string(sel), string(signature), labels[entry])
        size = 20 if meta else 4
        ro = objects.put(int(meta), size, size, 0, string(name), table, 0, 0, 0, 0)
        cls = objects.put(isa, 0, 0, 0, ro)
        if meta:
            relocations[cls] = '_OBJC_METACLASS_$_NSObject'
        relocations[cls + 4] = ('_OBJC_METACLASS_$_' if meta else '_OBJC_CLASS_$_') + parent
        return cls

    meta = record(True, class_methods, 0)
    cls = record(False, instance_methods, meta)
    classlist.put(cls)
    return cls


# Small ARM-state emitter for the iPhone OS soft-float calling convention.
emit = text.put
R0 = object()  # previous call's result


def label(name):
    labels[name] = emit()


def branch(target, cond=14):
    branches[emit(cond << 28 | 0x0a000000)] = target


def movw(reg, n, cond=14):
    assert 0 <= n <= 0xffff
    emit(cond << 28 | 0x03000000 | (n & 0xf000) << 4 | reg << 12 | (n & 0xfff))


def load(reg, arg):
    if arg is R0:
        assert reg == 0
    elif isinstance(arg, Value):
        movw(reg, arg.addr)
        emit(0xe5900000 | reg << 16 | reg << 12)  # ldr reg,[reg]
    else:
        movw(reg, arg & 0xffff)
        if arg >> 16:
            emit(0xe3400000 | (arg >> 28) << 16 | reg << 12 | (arg >> 16 & 0xfff))


def store(dest):
    movw(12, dest.addr)
    emit(0xe58c0000)  # str r0,[ip]


def begin(name):
    label(name)
    emit(0xe92d4010, 0xe24dd010)  # push {r4,lr}; reserve four outgoing stack words


def call(name, *args):
    assert len(args) <= 8
    if name not in imports:
        imports[name] = Value(functions.put(0))
    for i, arg in enumerate(args):
        load(i if i < 4 else 12, arg)
        if i >= 4:
            emit(0xe58dc000 | (i - 4) * 4)  # str ip,[sp,#offset]
    load(12, imports[name])
    if name.startswith('gl'):
        emit(0xe35c0000)  # cmp ip,#0. An incomplete host may leave imports unset.
        movw(1, string('missing ' + name), 0)
        branch('missing', 0)
    emit(0xe12fff3c)  # blx ip


def msg(receiver, name, *args):
    call('objc_msgSend', receiver, selector(name), *args)


def check(stage, actual=R0, expected=1):
    load(0, actual)
    load(1, expected)
    emit(0xe1500001)  # cmp r0,r1
    movw(1, string(stage), 1)
    branch('fail', 1)  # bne


def nonzero(stage, actual=R0):
    load(0, actual)
    emit(0xe3500000)
    movw(1, string(stage), 0)
    branch('fail', 0)  # beq


def require_multisample(stage, count):
    load(0, count)
    emit(0xe3500002)  # cmp r0,#2
    movw(1, string(stage), 11)
    branch('fail', 11)  # blt, including the host's single-sample fallback


def link_program(program, status):
    call('glCreateProgram')
    nonzero('program')
    store(program)
    for kind, source, stage in [(0x8b31, VERTEX, 'vertex'), (0x8b30, FRAGMENT, 'fragment')]:
        shader = slot()
        call('glCreateShader', kind)
        nonzero('create ' + stage)
        store(shader)
        call('glShaderSource', shader, 1, data.put(string(source)), 0)
        call('glCompileShader', shader)
        load(0, 0)
        store(status)
        call('glGetShaderiv', shader, 0x8b81, status.addr)
        check('compile ' + stage, status)
        call('glAttachShader', program, shader)
    call('glBindAttribLocation', program, 0, string('position'))
    call('glBindAttribLocation', program, 1, string('tint'))
    call('glLinkProgram', program)
    load(0, 0)
    store(status)
    call('glGetProgramiv', program, 0x8b82, status.addr)
    check('link', status)


def guest(mode='es2'):
    es1, msaa = mode == 'es1', mode in ('msaa', 'rgb565')
    rgb565 = mode == 'rgb565'
    # Controller-only launch, deliberately no orientation key in Info.plist.
    orientation = {'landscape-right': 3, 'landscape-left': 4, 'touch-path': 3}.get(mode)
    trace = mode == 'touch-path'
    api = 1 if es1 else 2
    rb, fb = 0x8d41, 0x8d40
    render, frame, width, height, x, y = [slot() for _ in range(6)]
    context, window, view = slot(), slot(), slot()
    if not es1:
        program, status = slot(), slot()
    center, corner, error, shown, colors, expected = [slot() for _ in range(6)]
    bounds = [slot() for _ in range(4)]
    vertices = (-.82, -.60, .82, -.60, 0, .65)
    if msaa:
        # Vertices 0,1,2 are collinear. An unindexed draw cannot pass the center check.
        vertices = (0, -.60) + vertices
        indices = data.add(struct.pack('<4H', 2, 3, 1, 0))  # last halfword is padding
    positions = data.add(struct.pack('<%df' % len(vertices), *vertices))
    if es1:
        cyan = data.put(CYAN, CYAN, CYAN)  # four unsigned bytes per vertex
        yellow = data.put(YELLOW, YELLOW, YELLOW)
    else:
        count = len(vertices) // 2
        cyan = data.add(struct.pack('<3f', 0, 1, 1) * count)
        yellow = data.add(struct.pack('<3f', 1, 1, 0) * count)

    def note(fmt, *args):
        fmt = 'ABYSS ' + FIXTURES[mode].marker + ' ' + fmt
        obj = formats.put(0, 0x7c8, string(fmt), len(fmt))
        relocations[obj] = '___CFConstantStringClassReference'
        call('NSLog', obj, *args)

    def fbo(name, *args):
        call(name + ('OES' if es1 else ''), *args)

    def attach(target, color, prefix=''):
        fbo('glGenFramebuffers', 1, target.addr)
        nonzero(prefix + 'framebuffer', target)
        fbo('glBindFramebuffer', fb, target)
        fbo('glFramebufferRenderbuffer', fb, 0x8ce0, rb, color)
        fbo('glCheckFramebufferStatus', fb)
        check(prefix + 'framebuffer status', expected=0x8cd5)

    def midpoint(extent, half):
        nonzero('size', extent)
        emit(0xe1a000a0)  # lsr r0,r0,#1
        store(half)

    label('layer')
    load(0, host('CAEAGLLayer'))
    emit(0xe12fff1e)  # bx lr

    if trace:
        # Reuse the landscape conversion and check for all three callbacks.
        phase, taps = slot(), slot()
        for callback, value in (('move', 1), ('end', 2)):
            begin(callback)
            load(0, value)
            store(phase)
            branch('point')
    begin('tap')
    if trace:
        load(0, 0)
        store(phase)
        label('point')
    if orientation:
        touch = slot()
        wx, wy, vx, vy = [slot() for _ in range(4)]
        emit(0xe1a00002)  # mov r0,r2 (touch set)
        msg(R0, 'anyObject')
        nonzero('touch')
        store(touch)
    load(0, colors)
    emit(0xe3500000)
    branch('done', 0)  # initialization failed
    if orientation:
        for target, point in ((0, wx), (view, vx)):
            call('objc_msgSend_stret', point.addr, touch, selector('locationInView:'), target)
        for component in (wx, wy, vx, vy):
            call('lroundf', component)
            store(component)
        if trace:
            msg(touch, 'tapCount')
            store(taps)
            note('phase=%u taps=%u view=(%d,%d)', phase, taps, vx, vy)
        else:
            note('window=(%d,%d) view=(%d,%d)', wx, wy, vx, vy)
        # One axis is unchanged, the other is reflected about the window center.
        if orientation == 3:
            check('view x', vx, wy)
            load(0, wx)
            load(1, vy)
        else:
            check('view y', vy, wx)
            load(0, wy)
            load(1, vx)
        emit(0xe0800001)  # add r0,r0,r1
        check('reflected axis', expected=height if orientation == 3 else width)
        if trace:
            load(0, phase)
            emit(0xe3500000)  # cmp r0,#0
            branch('done', 1)  # Only change color on touchesBegan.
        load(0, colors)
    load(1, cyan)
    emit(0xe1500001)
    branch('cyan', 1)
    load(0, yellow)
    store(colors)
    load(0, YELLOW)
    store(expected)
    branch('draw')

    methods = [('touchesBegan:withEvent:', 'v16@0:4@8@12', 'tap')]
    if trace:
        methods.extend([('touchesMoved:withEvent:', 'v16@0:4@8@12', 'move'),
                        ('touchesEnded:withEvent:', 'v16@0:4@8@12', 'end')])
    if orientation:
        # Snapshot the geometry a guest would use to allocate during layout.
        receiver = slot()
        layout = [slot() for _ in range(4)]
        begin('layout')
        store(receiver)
        call('objc_msgSend_stret', layout[0].addr, receiver, selector('bounds'))
        branch('done')
        methods.append(('layoutSubviews', 'v8@0:4', 'layout'))
    triangle = objc_class('TriangleView', 'UIView', methods,
                          [('layerClass', '#8@0:4', 'layer')])
    if orientation:
        controller = slot()
        label('supports')
        emit(0xe3520000 | orientation)  # cmp r2,#orientation
        movw(0, 0)
        movw(0, 1, 0)  # movweq
        emit(0xe12fff1e)
        label('appeared')
        branch('setup')
        rotation = objc_class('TriangleController', 'UIViewController', [
            ('shouldAutorotateToInterfaceOrientation:', 'c12@0:4i8', 'supports'),
            ('viewDidAppear:', 'v12@0:4c8', 'appeared')])
    begin('launch')
    msg(host('UIScreen'), 'mainScreen')
    store(view)
    call('objc_msgSend_stret', bounds[0].addr, view, selector('bounds'))
    msg(host('UIWindow'), 'alloc')
    msg(R0, 'initWithFrame:', *bounds)
    store(window)
    msg(triangle, 'alloc')
    msg(R0, 'initWithFrame:', *bounds)
    store(view)
    msg(view, 'setOpaque:', 1)
    if orientation:
        msg(rotation, 'new')
        store(controller)
        msg(controller, 'setView:', view)
        msg(window, 'makeKeyAndVisible')
        if orientation == 3:
            msg(window, 'setRootViewController:', controller)
        else:
            msg(window, 'addSubview:', view)
        branch('done')
        begin('setup')  # Allocate inside viewDidAppear:, before attachment returns.
        msg(controller, 'interfaceOrientation')
        check('orientation', expected=orientation)
        check('layout width', layout[2], bounds[3])
        check('layout height', layout[3], bounds[2])
    else:
        msg(window, 'addSubview:', view)
        msg(window, 'makeKeyAndVisible')

    msg(host('EAGLContext'), 'alloc')
    msg(R0, 'initWithAPI:', api)
    nonzero('initWithAPI:%d' % api)
    store(context)
    msg(host('EAGLContext'), 'setCurrentContext:', context)
    check('setCurrentContext')
    msg(context, 'API')
    check('API', expected=api)
    note('context API=%d' % api)

    if rgb565:
        # Do not advertise ES2-only multisampling to an ES1 context.
        extension = string('GL_APPLE_framebuffer_multisample')
        alt, props, internal = slot(), slot(), slot()
        msg(host('EAGLContext'), 'alloc')
        msg(R0, 'initWithAPI:', 1)
        nonzero('ES1 context')
        store(alt)
        for ctx, name in ((alt, 'ES1'), (context, 'ES2'), (alt, 'ES1 again')):
            msg(host('EAGLContext'), 'setCurrentContext:', ctx)
            check('switch ' + name)
            call('glGetString', 0x1f03)  # GL_EXTENSIONS
            nonzero('extensions ' + name)
            call('strstr', R0, extension)
            if ctx is alt:
                check(name + ' MSAA', expected=0)
            else:
                nonzero(name + ' MSAA')
        msg(host('EAGLContext'), 'setCurrentContext:', context)
        check('restore ES2')
        note('ES1 ES2 ES1 capabilities OK')

    fbo('glGenRenderbuffers', 1, render.addr)
    nonzero('renderbuffer', render)
    fbo('glBindRenderbuffer', rb, render)
    msg(view, 'layer')
    drawable = slot()
    store(drawable)
    nonzero('layer')
    if rgb565:
        def constant(text):
            obj = formats.put(0, 0x7c8, string(text), len(text))
            relocations[obj] = '___CFConstantStringClassReference'
            return obj

        msg(host('NSDictionary'), 'dictionaryWithObject:forKey:',
            constant('RGB565'), constant('ColorFormat'))
        nonzero('properties')
        store(props)
        msg(drawable, 'setDrawableProperties:', props)
    if orientation:
        rect = [slot() for _ in range(4)]
        for target, name in ((view, 'view'), (drawable, 'layer')):
            call('objc_msgSend_stret', rect[0].addr, target, selector('bounds'))
            check(name + ' width', rect[2], bounds[3])
            check(name + ' height', rect[3], bounds[2])
    msg(context, 'renderbufferStorage:fromDrawable:', rb, drawable)
    check('storage')
    if rgb565:
        fbo('glGetRenderbufferParameteriv', rb, 0x8d44, internal.addr)
        check('drawable format', internal, 0x8d62)
    for size, half, key in [(width, x, 0x8d42), (height, y, 0x8d43)]:
        fbo('glGetRenderbufferParameteriv', rb, key, size.addr)
        if mode == 'es2':
            midpoint(size, half)
        else:
            nonzero('size', size)
    attach(frame, render)
    note('drawable %ux%u', width, height)
    if orientation:
        for extent, dimension, name in ((rect[2], width, 'width'), (rect[3], height, 'height')):
            call('lroundf', extent)
            check('drawable ' + name, expected=dimension)

    if msaa:
        maximum, samples, ms_render, ms_frame = slot(), slot(), slot(), slot()
        call('glGetIntegerv', 0x8d57, maximum.addr)  # GL_MAX_SAMPLES_APPLE
        require_multisample('MAX_SAMPLES_APPLE', maximum)
        call('glGenRenderbuffers', 1, ms_render.addr)
        nonzero('MSAA renderbuffer', ms_render)
        call('glBindRenderbuffer', rb, ms_render)
        # Match the drawable format. Drivers may round the requested count up.
        call('glRenderbufferStorageMultisampleAPPLE', rb, 2, 0x8d62 if rgb565 else 0x8058, width, height)
        call('glGetError')
        check('MSAA storage', expected=0)
        call('glGetRenderbufferParameteriv', rb, 0x8cab, samples.addr)
        require_multisample('RENDERBUFFER_SAMPLES_APPLE', samples)
        attach(ms_frame, ms_render, 'MSAA ')
        note('max=%u samples=%u', maximum, samples)
    if not es1:
        link_program(program, status)
        note('compiled and linked')

    label('cyan')
    load(0, cyan)
    store(colors)
    load(0, CYAN)
    store(expected)

    label('draw')
    fbo('glBindRenderbuffer', rb, render)
    fbo('glBindFramebuffer', fb, frame)
    if msaa:
        # Poison the drawable on every frame so a missing resolve cannot reuse pixels.
        call('glClearColor', 0x3f800000, 0, 0, 0x3f800000)
        call('glClear', 0x4000)
        call('glBindFramebuffer', fb, ms_frame)
    call('glViewport', 0, 0, width, height)
    if mode != 'es2':
        # The host can scale storage and viewport while glReadPixels uses physical pixels.
        viewport = [slot() for _ in range(4)]
        call('glGetIntegerv', 0x0ba2, viewport[0].addr)  # GL_VIEWPORT
        midpoint(viewport[2], x)
        midpoint(viewport[3], y)
    call('glClearColor', 0, 0, 0, 0x3f800000)
    call('glClear', 0x4000)
    # Fresh context, no bound buffers. All arrays live in guest memory.
    if es1:
        call('glVertexPointer', 2, 0x1406, 0, positions)
        call('glColorPointer', 4, 0x1401, 0, colors)
        call('glEnableClientState', 0x8074)  # GL_VERTEX_ARRAY
        call('glEnableClientState', 0x8076)  # GL_COLOR_ARRAY
    else:
        call('glUseProgram', program)
        for loc, count, ptr in [(0, 2, positions), (1, 3, colors)]:
            call('glVertexAttribPointer', loc, count, 0x1406, 0, 0, ptr)
            call('glEnableVertexAttribArray', loc)
    if msaa:
        call('glDrawElements', 4, 3, 0x1403, indices)  # GL_UNSIGNED_SHORT
        call('glGetError')
        check('indexed draw', expected=0)
        call('glBindFramebuffer', 0x8ca8, ms_frame)  # GL_READ_FRAMEBUFFER_APPLE
        call('glBindFramebuffer', 0x8ca9, frame)     # GL_DRAW_FRAMEBUFFER_APPLE
        call('glResolveMultisampleFramebufferAPPLE')
        call('glGetError')
        check('resolve', expected=0)
        call('glBindFramebuffer', fb, frame)  # both bindings must point to the drawable
        call('glBindRenderbuffer', rb, render)
    else:
        call('glDrawArrays', 4, 0, 3)
    load(0, 0)  # poison both outputs on every frame
    store(center)
    store(corner)
    call('glReadPixels', x, y, 1, 1, 0x1908, 0x1401, center.addr)
    call('glReadPixels', 0, 0, 1, 1, 0x1908, 0x1401, corner.addr)
    call('glGetError')
    store(error)
    msg(context, 'presentRenderbuffer:', rb)
    store(shown)
    note('center=%08x corner=%08x error=%x present=%u', center, corner, error, shown)
    check('GL error', error, 0)
    check('present', shown)
    check('corner', corner, 0xff000000)
    check('center', center, expected)
    note('PASS')
    branch('done')

    label('missing')
    load(0, 0)
    label('fail')
    emit(0xe1a02000)  # mov r2,r0. r1 holds the stage string.
    note('FAIL %s value=%x')
    load(0, 0)
    store(colors)
    label('done')
    emit(0xe28dd010, 0xe8bd8010)  # release stack arguments and pop {r4,pc}

    delegate = objc_class('TriangleDelegate', 'NSObject',
                          [('applicationDidFinishLaunching:', 'v12@0:4@8', 'launch')])
    label('start')
    emit(0xe1a0400d, 0xe3cdd007)  # save initial stack in r4, align sp
    msg(host('NSAutoreleasePool'), 'new')
    call('NSStringFromClass', delegate)
    # UIApplicationMain(argc, argv, nil, NSStringFromClass(TriangleDelegate))
    emit(0xe1a03000, 0xe3a02000, 0xe2841004, 0xe5940000)
    call('UIApplicationMain')
    call('exit', 0)
    for pc, name in branches.items():
        distance = (labels[name] - pc - 8) // 4
        offset = pc - text.base
        text.raw[offset:offset + 3] = words(distance & 0xffffff)[:3]


def macho(mode='es2', *, framework='OpenGLES', emit_guest=None):
    code = (text, strings)
    writable = (data, selectors, classes, objects, classlist, formats, functions)
    # The RGB565 guest also switches contexts three times. Give the extra
    # assertions a page without changing the other probe images.
    text_size = 0x3000 if mode == 'rgb565' else 0x2000
    strings.base = 0x3000 if mode == 'rgb565' else 0x2800
    for section in writable:
        section.base = 0x1000 + text_size + (section.base & 0xfff)
    # A caller can generate several independent archives in the same interpreter.
    for section in code + writable:
        section.raw.clear()
    for table in (imports, relocations, labels, branches):
        table.clear()
    for lookup in (string, selector, host):
        lookup.cache_clear()
    (emit_guest or guest)(mode)
    # The first segment is __PAGEZERO. External relocation offsets are thus
    # absolute addresses. Functions instead use LC_DYSYMTAB indirect indices.
    names = ['_' + f for f in imports] + sorted(set(relocations.values()))
    link = Section('__LINKEDIT', text_size + 0x1000)  # file offsets
    symoff = link.put()
    pool = bytearray(b' \0')
    for name in names:
        link.put(len(pool), 1, 0)  # nlist: undefined external
        pool.extend(name.encode('ascii') + b'\0')
    indirect = link.put(*range(len(imports)))
    extrel = link.put()
    for address, name in sorted(relocations.items()):
        link.put(address, 0x0c000000 | names.index(name))
    stroff = link.add(pool)
    commands = []

    def segment(name, address, size, off, length, prot, sections=()):
        name = name.encode('ascii')
        cmd = words(1, 56 + 68 * len(sections)) + name.ljust(16, b'\0')
        cmd += words(address, size, off, length, prot, prot, len(sections), 0)
        for s in sections:
            cmd += struct.pack('<16s16s', s.name.encode('ascii'), name)
            cmd += words(s.base, len(s.raw), s.base - 0x1000, 0 if s is strings else 2,
                         0, 0, s.flags, 0, 0)
        commands.append(cmd)

    segment('__PAGEZERO', 0, 4096, 0, 0, 0)
    segment('__TEXT', 0x1000, text_size, 0, text_size, 5, code)
    segment('__DATA', data.base, 4096, text_size, 4096, 3, writable)
    segment('__LINKEDIT', data.base + 4096, 4096, link.base, len(link.raw), 1)
    commands.append(words(2, 24, symoff, len(names), stroff, len(pool)))
    commands.append(words(11, 80, 0, 0, 0, 0, 0, len(names), 0, 0, 0, 0, 0, 0,
                          indirect, len(imports), extrel, len(relocations), 0, 0))
    commands.append(words(14, 28, 12) + b'/usr/lib/dyld'.ljust(16, b'\0'))
    libs = ['/usr/lib/libSystem.B.dylib', '/usr/lib/libobjc.A.dylib']
    for lib in ('CoreFoundation', 'Foundation', 'UIKit', 'QuartzCore', framework):
        libs.append('/System/Library/Frameworks/%s.framework/%s' % (lib, lib))
    for lib in libs:
        path = lib.encode('ascii') + bytes(4 - len(lib) % 4)
        commands.append(words(12, 24 + len(path), 24, 0, 0, 0) + path)
    commands.append(words(0x25, 16, 0x30000, 0))  # LC_VERSION_MIN_IPHONEOS
    commands.append(words(5, 84, 1, 17, *([0] * 15), labels['start'], 0))
    body = b''.join(commands)
    image = words(0xfeedface, 12, 9, 2, len(commands), len(body), 0x0c) + body
    for s in code + writable + (link,):
        offset = s.base if s is link else s.base - 0x1000
        if len(image) > offset or len(link.raw) > 4096:
            raise ValueError('section overlap at ' + s.name)
        image = image.ljust(offset, b'\0') + s.raw
    return image


def build(path, mode='es2'):
    write_ipa(path, FIXTURES[mode], macho(mode), LICENSE)


def write_ipa(path, fixture, executable, license_text):
    info = dict(CFBundleExecutable=fixture.executable, CFBundleName=fixture.title,
                CFBundleDisplayName=fixture.title, CFBundlePackageType='APPL',
                CFBundleIdentifier='art.abysstail.runtimecheck.' + fixture.bundle_suffix,
                CFBundleVersion='1', MinimumOSVersion='3.0', UIStatusBarHidden=True)
    files = {'Info.plist': plistlib.dumps(info), fixture.executable: executable,
             'LICENSE.txt': license_text.encode()}
    with zipfile.ZipFile(path, 'w') as archive:
        for name, contents in files.items():
            entry = zipfile.ZipInfo('Payload/%s.app/%s' % (fixture.executable, name))
            entry.create_system = 3
            entry.external_attr = (0o100755 if name == fixture.executable else 0o100644) << 16
            archive.writestr(entry, contents, compress_type=zipfile.ZIP_DEFLATED, compresslevel=9)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('--mode', choices=FIXTURES, default='es2',
                        help='fixture to emit (default: es2)')
    parser.add_argument('output', help='destination IPA filename')
    args = parser.parse_args()
    build(args.output, args.mode)
