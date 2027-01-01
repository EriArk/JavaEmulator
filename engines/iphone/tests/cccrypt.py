#!/usr/bin/env python3
# SPDX-License-Identifier: 0BSD
"""Generate an unsigned ARMv7 CCCrypt guest. Read the ABYSS CCCrypt lines at launch."""

import argparse

import es2_triangle as arm


ENCRYPT, DECRYPT = 0, 1
AES, PKCS7, ECB = 0, 1, 2
BUFFER_TOO_SMALL = -4301


def note(fmt, *args):
    fmt = 'ABYSS CCCrypt ' + fmt
    obj = arm.formats.put(0, 0x7c8, arm.string(fmt), len(fmt))
    arm.relocations[obj] = '___CFConstantStringClassReference'
    arm.call('NSLog', obj, *args)


def guest(mode):
    # NIST SP 800-38A, F.1.1 and F.2.1, all four blocks in document order.
    # https://nvlpubs.nist.gov/nistpubs/Legacy/SP/nistspecialpublication800-38a.pdf
    def vector(s):
        return arm.data.add(bytes.fromhex(s))

    key = vector('2b7e151628aed2a6abf7158809cf4f3c')
    iv = vector('000102030405060708090a0b0c0d0e0f')
    plain = vector('6bc1bee22e409f96e93d7e117393172a ae2d8a571e03ac9c9eb76fac45af8e51 '
                   '30c81c46a35ce411e5fbc1191a0a52ef f69f2445df4f9b17ad2b417be66c3710')
    cbc = vector('7649abac8119b246cee98e9b12e9197d 5086cb9b507219ee95db113a917678b2 '
                 '73bed6b8e3c1743b7116e69e22229516 3ff1caa1681fac09120eca307586e1a7')
    ecb = vector('3ad77bb40d7a3660a89ecaf32466ef97 f5d3d58503b9699de785895a96fdbaaf '
                 '43b1cd7f598ece23881b00e3ed030688 7b0c785e27e8ad3f8223207104725dd4')
    payload = b'\x00AbyssME\xff\x00guest\x80\x01'
    dummy = arm.data.add(payload.ljust(20, b'\0'))  # align the next word
    rc = arm.slot()

    arm.begin('launch')
    arm.emit(0xe24dd010)  # add four outgoing words to begin's four, keep SP aligned
    arm.imports['CCCrypt'] = arm.Value(arm.functions.put(0))
    arm.nonzero('missing _CCCrypt', arm.imports['CCCrypt'])

    def crypt(stage, op, options, src, size, capacity, needed, expected=None, status=0):
        moved = arm.slot(0xffffffff)  # fresh for every call, even for equal lengths
        out = arm.data.add(b'\xa5' * max(capacity, needed))
        # ARMv7 has four register arguments and seven more words at SP..SP+24.
        tail = (16, 0 if options & ECB else iv, src, size, out, capacity, moved.addr)
        for i, arg in enumerate(tail):
            arm.load(12, arg)
            arm.emit(0xe58dc000 | (4 * i))  # str ip,[sp,#offset]
        arm.call('CCCrypt', op, AES, options, key)
        arm.store(rc)
        note('%s rc=%d moved=%u', arm.string(stage), rc, moved)
        arm.check(stage + ' rc', rc, status & 0xffffffff)
        arm.check(stage + ' moved', moved, needed)
        if expected is not None:
            arm.call('memcmp', out, expected, needed)
            arm.check(stage + ' bytes', expected=0)
        return out

    for name, flag, ciphertext in [('CBC', 0, cbc), ('ECB', ECB, ecb)]:
        crypt(name + ' NIST enc', ENCRYPT, flag, plain, 64, 64, 64, ciphertext)
        crypt(name + ' NIST dec', DECRYPT, flag, ciphertext, 64, 64, 64, plain)
        padded = crypt(name + ' PKCS7 enc', ENCRYPT, flag | PKCS7, dummy, len(payload), 32, 32)
        crypt(name + ' PKCS7 dec', DECRYPT, flag | PKCS7, padded, 32, 32, len(payload), dummy)

    # The Android shim reports the required size without copying on failure.
    untouched = arm.data.add(b'\xa5' * 32)
    crypt('CBC PKCS7 short', ENCRYPT, PKCS7, dummy, len(payload), 31, 32,
          untouched, BUFFER_TOO_SMALL)
    note('PASS')
    arm.branch('done')
    arm.label('fail')
    arm.emit(0xe1a02000)  # mov r2,r0. The stage string is already in r1.
    note('FAIL %s value=%d')
    arm.label('done')
    arm.emit(0xe28dd020, 0xe8bd8010)  # release eight words, pop {r4,pc}

    delegate = arm.objc_class('CipherDelegate', 'NSObject', [
        ('applicationDidFinishLaunching:', 'v12@0:4@8', 'launch')])
    arm.label('start')
    arm.emit(0xe1a0400d, 0xe3cdd007)  # save initial stack in r4, align sp
    arm.msg(arm.host('NSAutoreleasePool'), 'new')
    arm.call('NSStringFromClass', delegate)
    arm.emit(0xe1a03000, 0xe3a02000, 0xe2841004, 0xe5940000)
    arm.call('UIApplicationMain')
    arm.call('exit', 0)
    for pc, name in arm.branches.items():
        distance = (arm.labels[name] - pc - 8) // 4
        offset = pc - arm.text.base
        arm.text.raw[offset:offset + 3] = arm.words(distance & 0xffffff)[:3]


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('output', help='destination IPA filename')
    args = parser.parse_args()
    # Only the standalone CLI substitutes the guest in the shared Mach-O writer.
    arm.FIXTURES['cccrypt'] = arm.Fixture('CCCryptCheck', 'CCCrypt Check', 'cccrypt', 'CCCrypt')
    arm.guest = guest
    arm.build(args.output, 'cccrypt')
