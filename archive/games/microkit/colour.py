# SPDX-License-Identifier: MIT
import struct,subprocess,tempfile
from pathlib import Path
root=Path(__file__).resolve().parent
def uf2(data):
    payload=bytearray(data)
    crc=0xffffffff
    for b in payload[:252]:
        crc^=b<<24
        for _ in range(8):
            crc=((crc<<1)^(0x04c11db7 if crc>>31 else 0))&0xffffffff
    struct.pack_into('<I',payload,252,crc)
    count=(len(payload)+255)//256
    return b''.join(struct.pack('<8I256s220xI',0xa324655,0x9e5d5157,0x2000,
        0x10000000+i*256,256,i,count,0xe48bff56,payload[i*256:i*256+256],0xab16f30) for i in range(count))
with tempfile.TemporaryDirectory() as tmp:
    for board,address,folders in [('TINY',0x10000,['bat-bay','gem-trail']),('META',0x4000,['dock-push','switch-rail']),('PICO',0x10000000,['ink-tide','orbit-stop'])]:
        for slug in folders:
            folder=root.parent/slug
            name=slug.title().replace('-','')
            subprocess.run(['clang','--target=arm-none-eabi','-mcpu=cortex-m0plus','-mthumb','-Oz',
                '-nostdlib','-ffreestanding','-fuse-ld=lld','-D'+board,
                f'-Wl,--defsym,ORIGIN_ADDR={address},-T,{root}/board.ld',folder/'game.c','-o','game'],cwd=tmp,check=True)
            subprocess.run(['llvm-objcopy','-O','binary','game','raw'],cwd=tmp,check=True)
            data=(Path(tmp)/'raw').read_bytes()
            if board=='PICO': (folder/(name+'.uf2')).write_bytes(uf2(data))
            else: (folder/(name+'.bin')).write_bytes(data)
