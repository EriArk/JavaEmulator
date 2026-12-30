// SPDX-License-Identifier: GPL-3.0-only
// All guest data below is generated. Upstream thunk bytes come from the
// verified native_thunks.rs selected by run.py in the temporary build tree.
include!("contract.rs");

use regs::ArmReg::*;

const ENTRY: u32 = 0x11000;
const DATA: u32 = 0x12000;
const EXIT: u32 = PROCESS_EXIT_TRAMPOLINE_VA;
const POOL: u32 = THUNK_REGION_BASE;
const RX: Prot = Prot(Prot::READ.bits() | Prot::EXEC.bits());
const RW: Prot = Prot(Prot::READ.bits() | Prot::WRITE.bits());

fn arm(cpu: &mut dyn Cpu, addr: u32, words: &[u32]) {
    for (i, op) in words.iter().enumerate() {
        cpu.write_mem(addr + 4 * i as u32, &op.to_le_bytes()).unwrap();
    }
}

fn layout(cpu: &mut dyn Cpu) {
    assert_eq!(cpu.arch(), Arch::Arm);
    for (base, prot) in [(ENTRY, RX), (DATA, RW), (POOL, RX), (EXIT & !4095, RX),
                         (native::TICK_PAGE_VA, Prot::READ), (DEFAULT_STACK_TOP - 4096, RW)] {
        cpu.map_region(base, 4096, prot).unwrap();
    }
    cpu.write_reg(Sp, DEFAULT_STACK_TOP - 16).unwrap();
    cpu.write_reg(Lr, EXIT).unwrap();
    cpu.add_code_hook(EXIT).unwrap();
    cpu.write_mem(EXIT, &return_stub_bytes(Arch::Arm)).unwrap();
}

fn imports(cpu: &mut dyn Cpu) {
    let slots = [POOL, POOL + THUNK_STRIDE, POOL + 3 * THUNK_STRIDE];
    install_coalesced_code_hooks(cpu, &slots).unwrap();
    for (i, addr) in slots.iter().enumerate() {
        cpu.write_mem(*addr, &return_stub_bytes(cpu.arch())).unwrap();
        cpu.write_mem(DATA + 4 * i as u32, &addr.to_le_bytes()).unwrap();
    }
    arm(cpu, ENTRY, &[
        0xe92d4010, // push {r4,lr}
        0xe3a00015, // mov r0,#21
        0xe3a01004, // mov r1,#4
        0xe3a02003, // mov r2,#3
        0xe3a03002, // mov r3,#2
        0xe3a0400c, // mov r4,#12
        0xe52d4008, // str r4,[sp,#-8]!
        0xe595c004, // ldr ip,[r5,#4] from the IAT
        0xe12fff3c, // blx ip
        0xe5860000, // str r0,[r6]
        0xe28dd008, // add sp,sp,#8
        0xe8bd8010, // pop {r4,pc}
    ]);
    cpu.write_reg(R4, 0x12345678).unwrap();
    cpu.write_reg(R5, DATA).unwrap();
    cpu.write_reg(R6, DATA + 0x40).unwrap();
    assert_eq!(cpu.run_until_hook(ENTRY, 1).unwrap(), StopReason::InstructionLimit);
    assert_eq!(cpu.read_reg(Sp).unwrap(), DEFAULT_STACK_TOP - 24);
    assert_eq!(cpu.read_reg(Pc).unwrap(), ENTRY + 4);
    assert_eq!(cpu.run_until_hook(ENTRY + 4, 40).unwrap(), StopReason::Hook(slots[1]));
    assert_eq!(cpu.read_reg(Pc).unwrap(), slots[1]);
    assert_eq!(cpu.read_reg(Lr).unwrap(), ENTRY + 36);
    // A diagnostic host call uses the real register and stack ABI.
    let thunk = Thunk {
        thunk_va: slots[1], iat_va: DATA + 4, dll: "probe.dll".into(),
        binding: ImportBinding::Name("Sum".into()), friendly_name: None,
    };
    let mut state = KernelState { mem_op_scratch: vec![] };
    let mut ctx = CallCtx { cpu, thunk: &thunk, kernel: &mut state };
    let mut sum = 0;
    for i in 0..5 { sum += ctx.arg_u32(i).unwrap(); }
    assert_eq!(sum, 42);
    cpu.write_return(sum).unwrap();
    let lr = cpu.read_reg(Lr).unwrap();
    assert_eq!(cpu.run_until_hook(lr, 12).unwrap(), StopReason::Hook(EXIT));
    assert_eq!(cpu.read_u32_le(DATA + 0x40).unwrap(), 42);
    assert_eq!(cpu.read_reg(R4).unwrap(), 0x12345678);
    assert_eq!(cpu.read_reg(Sp).unwrap(), DEFAULT_STACK_TOP - 16);
}

fn coredll(cpu: &mut dyn Cpu) {
    let iat = DATA + 0x100;
    let dst = DATA + 0x200;
    let result = DATA + 0x300;
    let code = ENTRY + 0x400;
    let mut slots = vec![];
    for (i, &(name, _)) in HANDLERS.iter().enumerate() {
        let va = POOL + 0x120 + i as u32 * THUNK_STRIDE;
        assert!(native::native_thunk_for("coredll.dll", name).is_none());
        cpu.write_mem(va, &return_stub_bytes(Arch::Arm)).unwrap();
        cpu.write_mem(iat + 4 * i as u32, &va.to_le_bytes()).unwrap();
        slots.push(va);
    }
    install_coalesced_code_hooks(cpu, &slots).unwrap();
    for (reg, value) in [(R5, iat), (R6, result), (R7, dst), (R8, 3.5f32.to_bits()),
                         (R9, 12f32.to_bits()), (R10, EXIT)] {
        cpu.write_reg(reg, value).unwrap();
    }
    arm(cpu, code, &[
        0xe3a00005, 0xe3a01025, 0xe595c000, 0xe12fff3c, // __rt_udiv(5, 37)
        0xe4860004, 0xe4861004,                         // store quotient and remainder
        0xe1a00008, 0xe1a01009, 0xe595c004, 0xe12fff3c, // __muls(3.5, 12)
        0xe4860004, 0xe1a00007, 0xe3a010a5, 0xe3a02010,
        0xe595c008, 0xe12fff3c, 0xe4860004,             // memset(dst, 0xa5, 16)
        0xe1a00007, 0xe3a01001, 0xe595c00c, 0xe12fff3c, // InterlockedExchangeAdd(dst, 1)
        0xe4860004, 0xe12fff1a,                         // store old value and exit via r10
    ]);
    let mut state = KernelState { mem_op_scratch: vec![] };
    let mut pc = code;
    for (i, &(name, handler)) in HANDLERS.iter().enumerate() {
        assert_eq!(cpu.run_until_hook(pc, 16).unwrap(), StopReason::Hook(slots[i]));
        let thunk = Thunk {
            thunk_va: slots[i], iat_va: iat + 4 * i as u32, dll: "coredll.dll".into(),
            binding: ImportBinding::Name(name.into()), friendly_name: None,
        };
        let outcome = handler(&mut CallCtx { cpu, thunk: &thunk, kernel: &mut state }).unwrap();
        match outcome {
            DispatchOutcome::ReturnedR0(v) => cpu.write_return(v).unwrap(),
            DispatchOutcome::ReturnedR0R1(a, b) => cpu.write_return_pair(a, b).unwrap(),
            _ => panic!("unexpected dispatch outcome for {name}"),
        }
        pc = cpu.read_reg(Lr).unwrap();
    }
    assert_eq!(cpu.run_until_hook(pc, 8).unwrap(), StopReason::Hook(EXIT));
    for (i, expected) in [7, 2, 42f32.to_bits(), dst, 0xa5a5a5a5].iter().enumerate() {
        assert_eq!(cpu.read_u32_le(result + i as u32 * 4).unwrap(), *expected);
    }
    assert_eq!(cpu.read_u32_le(dst).unwrap(), 0xa5a5a5a6);
    assert_eq!(cpu.read_mem(dst + 4, 12).unwrap(), [0xa5; 12]);
    assert_eq!(cpu.read_u8(dst + 16).unwrap(), 0);
    println!("Four coredll handlers passed through ARM import slots and LR returns");
}

fn thunks(cpu: &mut dyn Cpu) {
    // The middle slot outside both hook ranges must execute its own code.
    let va = POOL + 2 * THUNK_STRIDE;
    let text = DATA + 0x80;
    cpu.write_mem(text, b"WinCE\0").unwrap();
    cpu.write_mem(text + 16, &[65, 0, 66, 0, 67, 0, 0, 0]).unwrap();
    cpu.write_mem(native::TICK_PAGE_VA, &0x12345678u32.to_le_bytes()).unwrap();
    for (name, arg, expected) in [
        ("strlen", text, 5), ("lstrlenW", text + 16, 3),
        ("GetTickCount", 0, 0x12345678), ("timeGetTime", 0, 0x12345678),
    ] {
        let code = native::native_thunk_for("COREDLL.dll", name).unwrap();
        cpu.write_mem(va, &native::thunk_bytes(&code)).unwrap();
        cpu.write_arg(0, arg).unwrap();
        cpu.write_reg(Lr, EXIT).unwrap();
        assert_eq!(cpu.run_until_hook(va, 64).unwrap(), StopReason::Hook(EXIT), "{name}");
        assert_eq!(cpu.read_return().unwrap(), expected, "{name}");
    }
    for name in ["__muls", "__rt_udiv", "__i64tod", "memcpy"] {
        assert!(native::native_thunk_for("coredll.dll", name).is_none());
        #[cfg(feature = "sky-reborn")]
        assert!(native::native_thunk_at("coredll.dll", name, va).is_none());
    }
    assert!(native::native_thunk_for("other.dll", "strlen").is_none());
    let code = native::constant_return_thunk(77).unwrap();
    cpu.write_mem(va, &native::thunk_bytes(&code)).unwrap();
    assert_eq!(cpu.run_until_hook(va, 4).unwrap(), StopReason::Hook(EXIT));
    assert_eq!(cpu.read_return().unwrap(), 77);
    assert!(cpu.add_code_hook_range(10, 9).is_err());
    cpu.add_code_hook_range(POOL + 4, POOL + 12).unwrap();
    assert_eq!(cpu.run_until_hook(POOL + 60, 1).unwrap(), StopReason::Hook(POOL + 60));
    assert_eq!(cpu.run_until_hook(POOL + 96, 1).unwrap(), StopReason::Hook(POOL + 96));
}

fn thumb(cpu: &mut dyn Cpu) {
    let start = ENTRY + 0x200;
    let callee = start + 0x20;
    arm(cpu, start, &[0xe12fff34, WINCE_BREAKPOINT]); // blx r4, WinCE breakpoint
    cpu.add_instruction_hook(start + 4).unwrap();
    cpu.write_reg(R4, callee | 1).unwrap();
    cpu.write_mem(callee, &[0x07, 0x20, 0x01, 0x30, 0x70, 0x47]).unwrap();
    assert_eq!(cpu.run_until_hook(start, 2).unwrap(), StopReason::InstructionLimit);
    let pc = cpu.read_reg(Pc).unwrap();
    let t = (cpu.read_reg(Cpsr).unwrap() >> 5) & 1;
    assert_eq!((pc, t, cpu.read_return().unwrap()), (callee + 2, 1, 7));
    assert_eq!(cpu.run_until_hook(pc | t, 4).unwrap(), StopReason::Hook(start + 4));
    assert_eq!(cpu.read_return().unwrap(), 8);
    assert_eq!(cpu.read_reg(Cpsr).unwrap() & 32, 0);

    // Thumb BLX into a hooked ARM slot, then resume at a tagged LR.
    cpu.write_reg(R4, POOL).unwrap();
    cpu.write_mem(callee, &[0xa0, 0x47, 0x02, 0x30, 0x28, 0x47]).unwrap();
    cpu.write_reg(R5, EXIT).unwrap();
    assert_eq!(cpu.run_until_hook(callee | 1, 2).unwrap(), StopReason::Hook(POOL));
    let lr = cpu.read_reg(Lr).unwrap();
    assert_eq!(lr, callee + 3);
    cpu.write_return(40).unwrap();
    assert_eq!(cpu.run_until_hook(lr, 3).unwrap(), StopReason::Hook(EXIT));
    assert_eq!(cpu.read_return().unwrap(), 42);
}

fn thumb_load_multiple(cpu: &mut dyn Cpu) {
    // Load an ARM import address and a value to keep across the call.
    let code = ENTRY + 0x600;
    let table = DATA + 0x3c0;
    let sp = cpu.read_reg(Sp).unwrap();
    cpu.write_mem(code, &[
        0x10, 0xb5, // push {r4,lr}
        0x11, 0xc8, // ldmia r0,{r0,r4}
        0x80, 0x47, // blx r0
        0x00, 0x19, // adds r0,r0,r4
        0x10, 0xbd, // pop {r4,pc}
    ]).unwrap();
    cpu.write_mem(table, &POOL.to_le_bytes()).unwrap();
    cpu.write_mem(table + 4, &2u32.to_le_bytes()).unwrap();
    cpu.write_reg(R0, table).unwrap();
    cpu.write_reg(R4, 99).unwrap();
    cpu.write_reg(Lr, EXIT).unwrap();
    assert_eq!(cpu.run_until_hook(code | 1, 4).unwrap(), StopReason::Hook(POOL));
    assert_eq!(cpu.read_reg(R0).unwrap(), POOL);
    assert_eq!(cpu.read_reg(R4).unwrap(), 2);
    let lr = cpu.read_reg(Lr).unwrap();
    assert_eq!(lr, code + 7);
    cpu.write_return(40).unwrap();
    assert_eq!(cpu.run_until_hook(lr, 3).unwrap(), StopReason::Hook(EXIT));
    assert_eq!(cpu.read_return().unwrap(), 42);
    assert_eq!(cpu.read_reg(R4).unwrap(), 99);
    assert_eq!(cpu.read_reg(Sp).unwrap(), sp);

    // The second word still needs read access, even after R0 was loaded.
    cpu.write_reg(R0, DATA + 4092).unwrap();
    assert!(matches!(cpu.run_until_hook((code + 2) | 1, 1),
                     Err(CpuError::BadMemory { va, size: 4 }) if va == DATA + 4096));
    assert_eq!(cpu.read_reg(Pc).unwrap(), code + 2);

    // Every nonempty Thumb-1 register list, including the base alone.
    let regs = [R0, R1, R2, R3, R4, R5, R6, R7];
    cpu.write_reg(Cpsr, 0xa0000030).unwrap();
    for i in 0..8u32 {
        cpu.write_mem(table + 4 * i, &(100 + i).to_le_bytes()).unwrap();
    }
    for (n, base) in regs.into_iter().enumerate() {
        for list in 1..=255u8 {
            cpu.write_mem(code, &[list, 0xc8 | n as u8]).unwrap();
            cpu.write_reg(base, table).unwrap();
            let bit = 1 << n;
            let expected = if list & bit != 0 {
                100 + (list & (bit - 1)).count_ones()
            } else {
                table + 4 * list.count_ones()
            };
            assert_eq!(cpu.run_until_hook(code | 1, 1).unwrap(), StopReason::InstructionLimit);
            assert_eq!(cpu.read_reg(base).unwrap(), expected, "{base:?} list {list:#04x}");
            assert_eq!(cpu.read_reg(Pc).unwrap(), code + 2);
            assert_eq!(cpu.read_reg(Cpsr).unwrap(), 0xa0000030);
        }
    }
    println!("Thumb LDMIA passed the import return and all 2040 base and register list combinations");
}

// Run independently with rustc --test. Capture the guest's mono PCM at the
// waveOutWrite boundary, before any host resampling or device scheduling.
#[cfg_attr(test, test)]
fn arm_mixer() {
    let mut emulator = factory::Emulator::with_sky_cpu().unwrap();
    let cpu = emulator.cpu();
    layout(cpu);
    let src = DATA + 0x100;
    let hdr = DATA + 0x300;
    let dst = DATA + 0x400;
    let gains = [32767i16, 28672, 30720, 24576];
    let wave = |t: i32| ((t % 32 - 16).abs() * 4096 - 32768).min(32767) as i16;
    let mut expected = Vec::new();
    for t in 0..32 {
        let voices = [wave(t), wave(t + 1), wave(t + 2), wave(t + 4)];
        let bytes: Vec<_> = voices.iter().flat_map(|s| s.to_le_bytes()).collect();
        cpu.write_mem(src + t as u32 * 8, &bytes).unwrap();
        // Four Q15 gains and a four-way average, with one final rounding down.
        let sum: i64 = voices.iter().zip(gains).map(|(&s, g)| i64::from(s) * i64::from(g)).sum();
        expected.push(sum.div_euclid(4 * 32768) as i16);
    }
    let size = 2 * expected.len() as u32;
    arm(cpu, hdr, &[dst, size, 0, 0, 2, 0, 0, 0]); // WAVEHDR, WHDR_PREPARED
    cpu.write_mem(dst + size, &[0xa5; 4]).unwrap();
    cpu.write_mem(POOL, &return_stub_bytes(Arch::Arm)).unwrap();
    cpu.write_mem(DATA, &POOL.to_le_bytes()).unwrap();
    install_coalesced_code_hooks(cpu, &[POOL]).unwrap();
    let packed = |a: i16, b: i16| u32::from(a as u16) | (u32::from(b as u16) << 16);
    for (reg, value) in [(R0, src), (R1, hdr), (R2, expected.len() as u32), (R8, DATA),
                         (R3, packed(gains[0], gains[2])), (R12, packed(gains[1], gains[3]))] {
        cpu.write_reg(reg, value).unwrap();
    }
    arm(cpu, ENTRY, &[
        0xe92d47f0, 0xe591a000,             // push {r4-r10,lr}, ldr r10,[r1]
        0xe8b000c0,                         // loop: ldmia r0!,{r6,r7}
        0xe3a04000, 0xe3a05000,             // clear the r5:r4 accumulator
        0xe1454386, 0xe1454ca6,             // smlalbb r4,r5,r6,r3 / smlaltb r4,r5,r6,ip
        0xe14543c7, 0xe1454ce7,             // smlalbt r4,r5,r7,r3 / smlaltt r4,r5,r7,ip
        0xe1a048a4, 0xe1844785,             // r4 = (r4 >> 17) | (r5 << 15)
        0xe0ca40b2, 0xe2522001, 0x1afffff3, // strh r4,[r10],#2 / subs r2,r2,#1 / bne loop
        0xe3a00001, 0xe3a02020,             // waveOutWrite(1, header, 32)
        0xe598c000, 0xe12fff3c, 0xe8bd87f0, // ldr ip,[r8] / blx ip / pop {r4-r10,pc}
    ]);
    assert_eq!(cpu.run_until_hook(ENTRY, 400).unwrap(), StopReason::Hook(POOL));
    let thunk = Thunk {
        thunk_va: POOL, iat_va: DATA, dll: "coredll.dll".into(),
        binding: ImportBinding::Name("waveOutWrite".into()), friendly_name: None,
    };
    let mut state = KernelState { mem_op_scratch: vec![] };
    let mut ctx = CallCtx { cpu, thunk: &thunk, kernel: &mut state };
    assert_eq!((ctx.arg_u32(0).unwrap(), ctx.arg_u32(1).unwrap(), ctx.arg_u32(2).unwrap()),
               (1, hdr, 32));
    assert_eq!((cpu.read_u32_le(hdr).unwrap(), cpu.read_u32_le(hdr + 4).unwrap()), (dst, size));
    let bytes = cpu.read_mem(dst, size).unwrap();
    let actual: Vec<_> = bytes.chunks_exact(2).map(|b| i16::from_le_bytes([b[0], b[1]])).collect();
    assert_eq!(actual, expected);
    assert_eq!(cpu.read_mem(dst + size, 4).unwrap(), [0xa5; 4]);
    cpu.write_return(0).unwrap();
    let lr = cpu.read_reg(Lr).unwrap();
    assert_eq!(cpu.run_until_hook(lr, 2).unwrap(), StopReason::Hook(EXIT));
    assert_eq!(cpu.read_reg(Sp).unwrap(), DEFAULT_STACK_TOP - 16);
    println!("ARM four-voice mix at waveOutWrite: {actual:?}");
}

#[test]
fn arm_mixer_accumulator() {
    let mut emulator = factory::Emulator::with_sky_cpu().unwrap();
    let cpu = emulator.cpu();
    layout(cpu);
    cpu.write_reg(R6, 0xfffd8000).unwrap(); // -3, -32768
    cpu.write_reg(R7, 0xfffe7fff).unwrap(); // -2, 32767
    // Each lane pair encounters both a set low sign bit and a carry or borrow.
    let products = [-32768i64 * 32767, -3 * 32767, -32768 * -2, -3 * -2];
    for (lane, product) in products.into_iter().enumerate() {
        let op = 0xe1454786 | (lane as u32) << 5; // smlalxy r4,r5,r6,r7
        for seed in [0x1234567880000000u64, 0, u64::MAX, i64::MAX as u64, i64::MIN as u64] {
            arm(cpu, ENTRY, &[op, op & 0x0fffffff]); // second instruction is EQ with Z clear
            cpu.write_reg(R4, seed as u32).unwrap();
            cpu.write_reg(R5, (seed >> 32) as u32).unwrap();
            cpu.write_reg(Cpsr, 0xa8000010).unwrap();
            for pc in [ENTRY, ENTRY + 4] {
                assert_eq!(cpu.run_until_hook(pc, 1).unwrap(), StopReason::InstructionLimit);
                let actual = (u64::from(cpu.read_reg(R5).unwrap()) << 32)
                    | u64::from(cpu.read_reg(R4).unwrap());
                assert_eq!(actual, seed.wrapping_add_signed(product), "op={op:#x} seed={seed:#x}");
                assert_eq!(cpu.read_reg(Pc).unwrap(), pc + 4);
                assert_eq!(cpu.read_reg(Cpsr).unwrap(), 0xa8000010);
            }
        }
    }
}

#[test]
fn arm_mixer_decode() {
    let mut emulator = factory::Emulator::with_sky_cpu().unwrap();
    let cpu = emulator.cpu();
    layout(cpu);
    cpu.write_reg(R4, 99).unwrap();
    cpu.write_reg(R6, 0xfffd8000).unwrap();
    cpu.write_reg(R7, 0xfffe7fff).unwrap();
    // The other signed halfword operations still have a single destination.
    let bb = -32768i32 * 32767;
    let wb = ((-163840i64 * 32767) >> 16) as i32;
    for (op, result) in [(0xe1054786, bb + 99), (0xe1254786, wb + 99),
                         (0xe12507a6, wb), (0xe1650786, bb)] {
        arm(cpu, ENTRY, &[op]);
        assert_eq!(cpu.run_until_hook(ENTRY, 1).unwrap(), StopReason::InstructionLimit);
        assert_eq!(cpu.read_reg(R5).unwrap(), result as u32, "op={op:#x}");
        assert_eq!(cpu.read_reg(R4).unwrap(), 99);
    }
    // Reserved condition, duplicate destinations and PC in each operand.
    for op in [0xf1454786, 0xe1444786, 0xe14f4786, 0xe145f786, 0xe1454f86, 0xe145478f] {
        arm(cpu, ENTRY, &[op]);
        assert!(matches!(cpu.run_until_hook(ENTRY, 1), Err(CpuError::Backend(_))), "op={op:#x}");
        assert_eq!(cpu.read_reg(Pc).unwrap(), ENTRY);
        assert_eq!(cpu.read_reg(R4).unwrap(), 99);
        assert_eq!(cpu.read_reg(R5).unwrap(), bb as u32);
    }
}

fn memory(cpu: &mut dyn Cpu) {
    // Host copies cover adjacent pages, fail before writing into holes,
    // and must never wrap through the top page into an unrelated mapping.
    let last = 0xfffff000;
    cpu.map_region(last, 4096, RW).unwrap();
    cpu.map_region(0, 4096, Prot::NONE).unwrap();
    cpu.write_mem(last + 4094, &[1, 2]).unwrap();
    assert!(cpu.write_mem(last + 4095, &[3, 4]).is_err());
    assert_eq!(cpu.read_mem(last + 4094, 2).unwrap(), [1, 2]);
    assert!(cpu.read_mem(last + 4095, 2).is_err());
    assert!(cpu.map_region(last, 8192, RW).is_err());
    assert!(cpu.map_region(ENTRY - 4096, 8192, RX).is_err());
    assert!(cpu.read_mem(ENTRY - 1, 1).is_err());
    assert!(cpu.map_region(0x30301, 4096, RW).is_err());
    assert!(cpu.map_region(0x30000, 0, RW).is_err());
    cpu.write_mem(DATA - 2, &[1, 2, 3, 4]).unwrap();
    assert_eq!(cpu.read_u32_le(DATA - 2).unwrap(), 0x04030201);
    assert!(cpu.write_mem(DATA + 4095, &[1, 2]).is_err());
    assert_eq!(cpu.read_u8(DATA + 4095).unwrap(), 0);

    let va = ENTRY + 0x300;
    arm(cpu, va, &[0xe5810000, 0xe5910000, 0xee000a10]); // STR, LDR, VFP
    cpu.write_reg(R1, native::TICK_PAGE_VA).unwrap();
    assert!(matches!(cpu.run_until_hook(va, 1), Err(CpuError::BadMemory { va: native::TICK_PAGE_VA, size: 4 })));
    assert_eq!(cpu.read_reg(Pc).unwrap(), va);
    assert_eq!(cpu.read_u32_le(native::TICK_PAGE_VA).unwrap(), 0x12345678);
    cpu.write_reg(R1, 0x90000000).unwrap();
    assert!(matches!(cpu.run_until_hook(va + 4, 1), Err(CpuError::BadMemory { va: 0x90000000, size: 4 })));
    assert!(matches!(cpu.run_until_hook(va + 8, 1), Err(CpuError::Backend(_))));
    assert!(matches!(cpu.run_until_hook(DATA, 1), Err(CpuError::BadMemory { .. })));
    assert!(cpu.run_until_hook(ENTRY + 2, 1).is_err());
    assert!(cpu.write_reg(Cpsr, 0).is_err());

    // No speculative fetch into the non-executable next page.
    arm(cpu, DATA - 4, &[0xe12fff1e]);
    cpu.write_reg(Lr, EXIT).unwrap();
    assert_eq!(cpu.run_until_hook(DATA - 4, 2).unwrap(), StopReason::Hook(EXIT));
    cpu.request_stop();
    assert_eq!(cpu.run_until_hook(ENTRY, 1).unwrap(), StopReason::Requested);
    arm(cpu, va, &[0xeafffffe]); // b .
    assert_eq!(cpu.run_until_hook(va, 7).unwrap(), StopReason::InstructionLimit);
    assert_eq!(cpu.read_reg(Pc).unwrap(), va);
}

fn preload(cpu: &mut dyn Cpu) {
    // Copy the last word of a buffer. Looking ahead crosses into a hole,
    // looking back points at an odd byte that must never become a Thumb PC.
    let code = ENTRY + 0x500;
    let src = DATA + 4092;
    let dst = DATA + 0x380;
    cpu.write_mem(src, &0x11223344u32.to_le_bytes()).unwrap();
    cpu.write_mem(src - 16, &[0xa5]).unwrap();
    arm(cpu, code, &[
        0xf5d0f010, 0xf550f010, // pld [r0, #16] and [r0, #-16]
        0xf7d0f102, 0xf750f102, // pld [r0, +/-r2, lsl #2]
        0xe5903000, 0xe5813000, 0xe12fff1e, // ldr r3,[r0], str r3,[r1], bx lr
        0xe5d03010, 0xe7503102, // ldrb r3,[r0,#16] and [r0,-r2,lsl #2]
        0xf750f112, // bit 4 set in the register form is not PLD
    ]);
    for (reg, value) in [(R0, src), (R1, dst), (R2, 4), (Lr, EXIT), (Cpsr, 0xa0000010)] {
        cpu.write_reg(reg, value).unwrap();
    }
    for pc in (code..code + 16).step_by(4) {
        assert_eq!(cpu.run_until_hook(pc, 1).unwrap(), StopReason::InstructionLimit);
        assert_eq!(cpu.read_reg(Pc).unwrap(), pc + 4);
        assert_eq!(cpu.read_reg(Cpsr).unwrap(), 0xa0000010);
    }
    assert_eq!(cpu.run_until_hook(code + 16, 4).unwrap(), StopReason::Hook(EXIT));
    assert_eq!(cpu.read_u32_le(dst).unwrap(), 0x11223344);
    assert!(matches!(cpu.run_until_hook(code + 28, 1),
                     Err(CpuError::BadMemory { va, size: 1 }) if va == src + 16));
    assert_eq!(cpu.run_until_hook(code + 32, 1).unwrap(), StopReason::InstructionLimit);
    assert_eq!(cpu.read_reg(R3).unwrap(), 0xa5);
    assert!(matches!(cpu.run_until_hook(code + 36, 1), Err(CpuError::Backend(_))));
    println!("ARM PLD preserved control flow across the buffer end and LDRB checked access");
}

#[cfg(not(feature = "sky-reborn"))]
fn profile(cpu: &mut dyn Cpu) {
    arm(cpu, DATA, &[0xe3a0001b, 0xe12fff1e]);
    assert!(cpu.flush_instruction_cache(DATA + 4095, 2).is_err());
    assert!(cpu.run_until_hook(DATA, 1).is_err());
    cpu.flush_instruction_cache(DATA, 8).unwrap();
    assert_eq!(cpu.run_until_hook(DATA, 3).unwrap(), StopReason::Hook(EXIT));
    assert_eq!(cpu.read_return().unwrap(), 27);
    println!("Pocket PC 0.3.2 explicit code publication passed");
}

#[cfg(feature = "sky-reborn")]
fn profile(cpu: &mut dyn Cpu) {
    let va = 0x400000;
    struct Budget;
    impl image_pages::ImagePageBudget for Budget {}
    assert!(!cpu.map_image_region(va, 8192, RX, vec![1, 2, 3], std::sync::Arc::new(Budget)).unwrap());
    assert_eq!(cpu.read_u32_le(va).unwrap(), 0x030201);
    assert!(cpu.check_guest_access(va, 1, Prot::WRITE).is_err());
    cpu.protect_region(va + 4096, 4096, RW).unwrap();
    assert!(cpu.check_guest_access(va + 4095, 2, RX).is_err());
    cpu.check_guest_access(va + 4095, 2, Prot::READ).unwrap();
    assert!(cpu.unmap_region(va, 12288).is_err());
    cpu.unmap_region(va, 4096).unwrap();
    assert!(cpu.read_mem(va, 1).is_err());
    cpu.map_region(va, 4096, RX).unwrap();
    assert_eq!(cpu.read_u32_le(va).unwrap(), 0);
    assert!(!cpu.set_kernel_mode(true).unwrap());
    assert!(cpu.set_kernel_mode(false).unwrap());
    assert_eq!(cpu.read_reg(Sp).unwrap(), DEFAULT_STACK_TOP - 16);
    cpu.write_fpscr(0x1234).unwrap();
    assert_eq!(cpu.read_fpscr().unwrap(), 0x1234);
    cpu.set_slice_timeout_us(100).unwrap();
    assert_eq!(cpu.run_until_hook(ENTRY + 0x300, 0).unwrap(), StopReason::InstructionLimit);
    println!("Gizmondo 0.4.9 eager images, protection, unmap and scheduler timeout passed");
}

fn main() {
    arm_mixer();
    let mut emulator = factory::Emulator::with_sky_cpu().unwrap();
    let cpu = emulator.cpu();
    layout(cpu);
    imports(cpu);
    coredll(cpu);
    thunks(cpu);
    thumb(cpu);
    thumb_load_multiple(cpu);
    memory(cpu);
    preload(cpu);
    profile(cpu);
    let mut second = factory::Emulator::with_sky_cpu().unwrap();
    let other = second.cpu();
    layout(other);
    assert_eq!(other.read_u32_le(DATA + 0x40).unwrap(), 0);
    arm(other, POOL, &[0xe3a00063, 0xe12fff1e]);
    assert_eq!(other.run_until_hook(POOL, 4).unwrap(), StopReason::Hook(EXIT));
    assert_eq!(other.read_return().unwrap(), 99);
    drop(second);
    assert_eq!(cpu.read_u32_le(DATA + 0x40).unwrap(), 42);
    assert_eq!(cpu.run_until_hook(POOL, 4).unwrap(), StopReason::Hook(POOL));
    println!("ARM/Thumb, IAT, stack, native thunks, faults and CPU isolation passed");
}
