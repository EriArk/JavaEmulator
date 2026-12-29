// SPDX-License-Identifier: GPL-3.0-only
//! A small dispatcher for the generated guest. PE loading, IAT installation,
//! process creation, CPU slices and return handling use PocketHLE's kernel.
use pocket_cpu::{sky::SkyCpu, Cpu};
use pocket_kernel::{run_main_loop, DispatchOutcome, Dispatcher, KernelError, KernelState,
                    Process, Thunk, PROCESS_EXIT_TRAMPOLINE_VA};
use pocket_pe::{machine, ImportBinding};

include!("../sky_handlers.rs");
include!("../sky_checks.rs");

#[derive(Default)]
struct GuestApi(usize);

impl Dispatcher for GuestApi {
    fn dispatch(&mut self, cpu: &mut dyn Cpu, thunk: &Thunk, kernel: &mut KernelState)
            -> Result<DispatchOutcome, KernelError> {
        let (expected, handler) = HANDLERS[self.0];
        assert!(thunk.dll.eq_ignore_ascii_case("coredll.dll"));
        assert!(matches!(&thunk.binding, ImportBinding::Name(name) if name == expected));
        assert_eq!(thunk.iat_va, 0x12060 + 4 * self.0 as u32);
        assert_eq!(cpu.read_u32_le(thunk.iat_va)?, thunk.thunk_va);
        self.0 += 1;
        handler(&mut CallCtx { cpu, thunk, kernel })
    }
}

fn main() -> anyhow::Result<()> {
    let path = std::env::args_os().nth(1).expect("Pass a generated PE");
    let mut api = GuestApi::default();
    let mut cpu = SkyCpu::new()?;
    let image = pocket_pe::load_file(&path)?;
    assert_eq!(image.imports.len(), HANDLERS.len());
    assert_eq!(image.subsystem, 9);
    assert_eq!(image.entry_va(), 0x11000 | u32::from(image.machine == machine::THUMB));
    let mut process = Process::map_into(image, &mut cpu, &|_, _| None, &api)?;
    run_main_loop(&mut cpu, &mut process, &mut api, 1, 128)?;
    assert_eq!(api.0, HANDLERS.len());
    check_result(&cpu.read_mem(RESULT, LENGTH)?);
    assert_eq!(cpu.read_reg(pocket_cpu::regs::ArmReg::Pc)?, PROCESS_EXIT_TRAMPOLINE_VA);
    let mut unsupported = pocket_pe::load_file(&path)?;
    unsupported.machine = machine::MIPS_R4000;
    assert!(matches!(Process::map_into(unsupported, &mut SkyCpu::new()?, &|_, _| None, &api),
                     Err(KernelError::Loader(reason)) if reason.contains("SkyEmu")));
    println!("{path:?} passed kernel mapping, four HLE calls, exit and MIPS rejection");
    Ok(())
}
