# Thumb LDMIA in the shared ARM interpreter, 30 December 2026

Local Linux x86-64 check for #161 against `685f1ca9`, following the
[WinCE result](2026-12-30-wince-runtime.md). The portable [MRE build](../../engines/mre/portable/build.sh)
compiles [arm.c](../../engines/arm/sky/arm.c). Its [callback path](../../engines/mre/portable/machine.c)
uses `arm_jump` and `arm_step`. [MotoEZX and MotoMAGX](../../engines/gp2x/motorola-portable/armv6.c)
include that file and override only ARM dispatch. GP32, GP2X, Wiz, Caanoo,
Zodiac and Didj also select the shared adapter in their [build scripts](2026-12-30-arm-hints.md).
Only the shared and Motorola CPU variants ran here.

[Arm DDI 0406, A8.8.58](https://documentation-service.arm.com/static/5f8daeb7f86e16515cdb8c4e#page=397)
specifies Thumb T1 from ARMv4T onward. When the list includes the base, its
loaded word must survive. SkyEmu's `arm9t_mult_ldst` always sets W. For
those lists alone the adapter now calls the same phased `arm9_block_transfer`
with W clear. Other lists, STMIA and ARM instructions keep their handlers.
No upstream input, pin, API or state layout changed.

## Generated execution

Both variants produced the same [probe](../../tools/arm-sky-probe/thumb.c) results.

| Check per variant | Before | After |
| --- | --- | --- |
| Base included, incorrect final value | 777 of 1,024 | 0 of 1,024 |
| Base excluded, correct writeback | 1,016 of 1,016 | 1,016 of 1,016 |
| Direct and restored BX destinations | `0x2008` | `0x3000` |
| Thumb STMIA and ARM LDMIA controls | Pass | Pass |

The sweep covers all eight bases and 255 nonempty masks. It checks ordered
word reads, no writes, R0–R7, PC advancement by two and CPSR `0xa0000030`.
At `0x1000`, `0xc811` loads R0 and R4 from `0x2000` and `0x2004`.
`0x4700` branches through R0 with ARMv4T BX. The probe stops before fetching
the target and repeats from a snapshot taken after the first word.
The [existing controls](../../tools/arm-sky-probe/hints.c) also passed twice
per updated variant, including eight PLD cases each and Motorola media and VFP.

## Offline reproduction

Run in Bash from the repository root. The [verifier](../../engines/arm/sky/prepare.py)
checked the cached MIT SkyEmu header and license against its SHA-256 pins.
Objects and six logs stayed under ignored `build/continuation-1229/thumb-shared-PoxiBE`.

```bash
set -e
d=build/continuation-1229
source "$d/environment"
thumb_short() { python3 -B "$d/gentle.py" "$@"; }
D=$(mktemp -d "$d/thumb-shared-XXXXXX")
export TMPDIR="$PWD/$D"
export ABYSSME_SKYEMU_SOURCES=build/continuation-wince/check-yem_crcn/native/sky
thumb_short python3 -B engines/arm/sky/prepare.py "$D/sky"
mkdir -p "$D/old/arm/sky" "$D/old/gp2x/motorola-portable"
for f in arm/sky/{arm.c,arm.h} gp2x/motorola-portable/{armv6.c,vfp.inc}
do
    git show "685f1ca9:engines/$f" > "$D/old/$f"
done
flags=(-std=gnu11 -O0 -fwrapv -fno-strict-aliasing -Wall -Wextra -Werror
       -Wno-unused-function -Wno-unused-parameter -Iengines/arm/sky -isystem "$D/sky/src")
for test in thumb hints
do
    thumb_short cc "${flags[@]}" -c "tools/arm-sky-probe/$test.c" -o "$D/$test.o"
done
for stage in before after
do
    src=engines
    expected=0
    if [[ $stage == before ]]
    then
        src="$D/old"
        expected=1
    fi
    thumb_short cc "${flags[@]}" -c "$src/arm/sky/arm.c" -o "$D/$stage-arm.o"
    thumb_short cc "${flags[@]}" -c "$src/gp2x/motorola-portable/armv6.c" -o "$D/$stage-moto.o"
    for variant in arm moto
    do
        out="$D/$stage-$variant"
        thumb_short cc "$D/thumb.o" "$out.o" -lm -o "$out"
        status=0
        thumb_short "$out" || status=$?
        test "$status" = "$expected"
        if [[ $stage == after ]]
        then
            thumb_short cc "$D/hints.o" "$out.o" -lm -o "$D/hints-$variant"
            thumb_short "$D/hints-$variant" "$variant"
        fi
    done
done
```

Generated instructions and a synthetic bus only. No empty list, fault,
interrupt, legacy in-flight save, game, firmware, complete player, APK,
device, Show FPS or release check. Actual game impact remains unverified.
