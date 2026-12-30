// SPDX-License-Identifier: GPL-3.0-only
// The cache has Reborn's CPU and PE crates only. Supply the host loop, a
// linear RGB565 surface and just the state read by its real input handlers.
extern crate self as pocket_kernel;
use pocket_cpu::{regs::ArmReg, Arch, CpuError, StopReason};
mod async_keys;
mod gapi;

type KernelError = CpuError;

struct Surface {
    width: u32,
    height: u32,
    bpp: u32,
    pixels: Vec<u8>,
}
impl Surface {
    fn stride_bytes(&self) -> u32 { self.width * 2 }
}

pub struct KernelState {
    pending_input: std::collections::VecDeque<InputEvent>,
    pressed_keys: [bool; 256],
    async_keys: async_keys::AsyncKeys,
    gapi_action_key: u16,
    gapi_keys_queried: bool,
    gapi_column_major: bool,
    guest_fb_pitch: u32,
    framebuffer: Surface,
}

fn gx_open_display(ctx: &mut CallCtx<'_>) -> Result<DispatchOutcome, KernelError> {
    let size = ctx.kernel.framebuffer.pixels.len() as u32;
    ctx.cpu.map_region(SYNTHETIC_FRAMEBUFFER_BASE, pocket_cpu::round_up_to_page(size),
                       Prot::READ | Prot::WRITE)?;
    Ok(DispatchOutcome::ReturnedR0(1))
}

fn gx_begin_draw(_: &mut CallCtx<'_>) -> Result<DispatchOutcome, KernelError> {
    Ok(DispatchOutcome::ReturnedR0(SYNTHETIC_FRAMEBUFFER_BASE))
}

fn gx_end_draw(ctx: &mut CallCtx<'_>) -> Result<DispatchOutcome, KernelError> {
    ctx.cpu.read_mem_into(SYNTHETIC_FRAMEBUFFER_BASE, &mut ctx.kernel.framebuffer.pixels)?;
    Ok(DispatchOutcome::ReturnedR0(1))
}

fn run_reborn(image: pocket_pe::LoadedImage, cpu: &mut SkyCpu, session: &mut Session)
        -> anyhow::Result<()> {
    let mut kernel = KernelState {
        pending_input: Default::default(), pressed_keys: [false; 256],
        async_keys: Default::default(), gapi_action_key: gapi::VK_A,
        gapi_keys_queried: false, gapi_column_major: false, guest_fb_pitch: 0,
        framebuffer: Surface { width: 320, height: 240, bpp: 16, pixels: vec![0; 320 * 240 * 2] },
    };
    for section in &image.sections {
        let va = image.image_base + section.virtual_address;
        let mut prot = Prot::NONE;
        if section.is_executable() { prot |= Prot::EXEC; }
        if section.is_readable() { prot |= Prot::READ; }
        if section.is_writable() { prot |= Prot::WRITE; }
        cpu.map_region(va, pocket_cpu::round_up_to_page(section.virtual_size), prot)?;
        cpu.write_mem(va, &section.data)?;
    }
    cpu.map_region(DEFAULT_STACK_TOP - 65536, 65536, Prot::READ | Prot::WRITE)?;
    cpu.write_reg(ArmReg::Sp, DEFAULT_STACK_TOP - 16)?;
    cpu.write_reg(ArmReg::Lr, PROCESS_EXIT_TRAMPOLINE_VA)?;
    cpu.map_region(THUNK_REGION_BASE, 4096, Prot::READ | Prot::EXEC)?;
    let mut slots = Vec::new();
    let mut thunks = Vec::new();
    for import in &image.imports {
        let va = THUNK_REGION_BASE + slots.len() as u32 * THUNK_STRIDE;
        cpu.write_mem(va, &return_stub_bytes(Arch::Arm))?;
        cpu.write_mem(import.iat_va, &va.to_le_bytes())?;
        slots.push(va);
        thunks.push(Thunk { thunk_va: va, iat_va: import.iat_va, dll: import.dll.clone(),
                            binding: import.binding.clone(), friendly_name: None });
    }
    install_coalesced_code_hooks(cpu, &slots)?;
    let mut pc = image.entry_va();
    for _ in 0..4096 {
        match cpu.run_until_hook(pc, 32768)? {
            StopReason::InstructionLimit => pc = cpu.read_reg(ArmReg::Pc)?,
            StopReason::Hook(va) => {
                let thunk = &thunks[slots.binary_search(&va).unwrap()];
                let result = session.call(cpu, thunk, &mut kernel)?;
                match arm_key_result(thunk, result) {
                    DispatchOutcome::ReturnedR0(value) => cpu.write_return(value)?,
                    DispatchOutcome::Halt => return Ok(()),
                    _ => panic!("Unexpected GAPI outcome"),
                }
                pc = cpu.read_reg(ArmReg::Lr)?;
            }
            stop => panic!("Unexpected stop {stop:?}"),
        }
    }
    anyhow::bail!("Dock Push exceeded the slice budget")
}
