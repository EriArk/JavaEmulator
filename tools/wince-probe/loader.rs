// SPDX-License-Identifier: GPL-3.0-only
//! Small host test for the real pocket-pe and pocket-cpu crates.
//! This test supplies section mapping, IAT binding and a four-call dispatch loop.
use pocket_cpu::{regs::ArmReg, sky::SkyCpu, Arch, Cpu, CpuError, Prot, StopReason};
use pocket_pe::ImportBinding;
type KernelError = CpuError;
include!("calls.rs");
include!("checks.rs");

fn main() {
    let path = std::env::args_os().nth(1).expect("Pass a generated guest");
    let image = pocket_pe::load_file(&path).unwrap();
    assert_eq!(image.subsystem, 9);
    assert_eq!(image.imports.len(), HANDLERS.len());
    let mut cpu = SkyCpu::new().unwrap();
    for section in &image.sections {
        let va = image.image_base + section.virtual_address;
        let mut prot = Prot::NONE;
        if section.is_executable() { prot |= Prot::EXEC; }
        if section.is_readable() { prot |= Prot::READ; }
        if section.is_writable() { prot |= Prot::WRITE; }
        cpu.map_region(va, pocket_cpu::round_up_to_page(section.virtual_size), prot).unwrap();
        cpu.write_mem(va, &section.data).unwrap();
    }
    for va in [THUNK_REGION_BASE, PROCESS_EXIT_TRAMPOLINE_VA & !4095] {
        cpu.map_region(va, 4096, Prot::READ | Prot::EXEC).unwrap();
    }
    cpu.map_region(DEFAULT_STACK_TOP - 4096, 4096, Prot::READ | Prot::WRITE).unwrap();
    cpu.write_reg(ArmReg::Sp, DEFAULT_STACK_TOP - 16).unwrap();
    cpu.write_reg(ArmReg::Lr, PROCESS_EXIT_TRAMPOLINE_VA).unwrap();
    cpu.add_code_hook(PROCESS_EXIT_TRAMPOLINE_VA).unwrap();
    let mut slots = Vec::new();
    for (i, import) in image.imports.iter().enumerate() {
        let va = THUNK_REGION_BASE + i as u32 * THUNK_STRIDE;
        cpu.write_mem(va, &return_stub_bytes(Arch::Arm)).unwrap();
        cpu.write_mem(import.iat_va, &va.to_le_bytes()).unwrap();
        slots.push(va);
    }
    install_coalesced_code_hooks(&mut cpu, &slots).unwrap();
    let mut state = KernelState { mem_op_scratch: vec![] };
    let mut pc = image.entry_va();
    for (i, import) in image.imports.iter().enumerate() {
        let (name, handler) = HANDLERS[i];
        assert!(import.dll.eq_ignore_ascii_case("coredll.dll"));
        assert!(matches!(&import.binding, ImportBinding::Name(n) if n == name));
        assert_eq!(cpu.run_until_hook(pc, 32).unwrap(), StopReason::Hook(slots[i]));
        let thunk = Thunk {
            thunk_va: slots[i], iat_va: import.iat_va, dll: import.dll.clone(),
            binding: import.binding.clone(), friendly_name: None,
        };
        match handler(&mut CallCtx { cpu: &mut cpu, thunk: &thunk, kernel: &mut state }).unwrap() {
            DispatchOutcome::ReturnedR0(v) => cpu.write_return(v).unwrap(),
            DispatchOutcome::ReturnedR0R1(a, b) => cpu.write_return_pair(a, b).unwrap(),
            _ => panic!("unexpected outcome for {name}"),
        }
        pc = cpu.read_reg(ArmReg::Lr).unwrap();
    }
    assert_eq!(cpu.run_until_hook(pc, 8).unwrap(), StopReason::Hook(PROCESS_EXIT_TRAMPOLINE_VA));
    check_result(&cpu.read_mem(RESULT, LENGTH).unwrap());
    println!("{path:?} passed pocket-pe, pocket-cpu/sky and four coredll handlers");
    #[cfg(cab_setup)]
    test_setup(&mut cpu);
}

#[cfg(cab_setup)]
fn test_setup(cpu: &mut SkyCpu) {
    // Use Reborn's own ARM callback generator and synthetic DLL functions.
    let start = 0x6000_0000;
    let result = start + 0x1000;
    let attach = start + 0x400;
    let init = start + 0x420;
    let exit = start + 0x440;
    cpu.map_region(start, 0x2000, Prot::ALL).unwrap();
    let program = harness(result, result + 0x100, 0x10000, Some(attach), Some(init), exit);
    cpu.write_mem(start, &program).unwrap();
    for success in [0u32, 1] {
        for (address, value) in [(attach, success), (init, 0), (exit, 0)] {
            cpu.write_mem(address, &(0xe3a00000 | value).to_le_bytes()).unwrap();
            cpu.write_mem(address + 4, &ARM_BX_LR).unwrap();
        }
        cpu.write_reg(ArmReg::Lr, PROCESS_EXIT_TRAMPOLINE_VA).unwrap();
        assert_eq!(cpu.run_until_hook(start, 128).unwrap(), StopReason::Hook(PROCESS_EXIT_TRAMPOLINE_VA));
        assert_eq!(cpu.read_u32_le(result).unwrap(), success);
    }
    println!("Reborn CAB setup callback code passed attach rejection and completion");
}
