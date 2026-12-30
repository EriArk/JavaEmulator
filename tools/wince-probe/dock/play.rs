// SPDX-License-Identifier: GPL-3.0-only
//! Run Dock Push through real PE imports. Stop at the last requested present.
use pocket_cpu::{sky::SkyCpu, Cpu, Prot};
use pocket_pe::ImportBinding;
use std::fs::File;
use std::io::{BufWriter, Write};

#[cfg(not(reborn))]
use pocket_kernel::{gapi, DispatchOutcome, Dispatcher, InputEvent, KernelError,
                    KernelState, Process, Thunk, SYNTHETIC_FRAMEBUFFER_BASE as SYNTHETIC_FB_BASE};
#[cfg(reborn)]
include!("reborn.rs");
include!("calls.rs");

// Bit positions follow the queried GXKeyList, not the microkit hardware mask.
const KEYS: [u16; 6] = [0x26, 0x28, 0x25, 0x27, 0xd1, 0xd2];

struct Session {
    inputs: Vec<u8>,
    frame: usize,
    calls: usize,
    capture: BufWriter<File>,
}

impl Session {
    fn present(&mut self, kernel: &mut KernelState) -> DispatchOutcome {
        let fb = &kernel.framebuffer;
        let (w, h) = (fb.width as usize, fb.height as usize);
        assert_eq!((w, h), if cfg!(reborn) { (320, 240) } else { (240, 320) });
        let left = w - 160; // bytes
        let top = (h - 128) / 2;
        assert_eq!(fb.pixels.len(), w * h * 2);
        for (y, row) in fb.pixels.chunks_exact(w * 2).enumerate() {
            if (top..top + 128).contains(&y) {
                assert!(row[..left].iter().chain(&row[left+320..]).all(|&b| b == 0));
                self.capture.write_all(&row[left..left+320]).unwrap();
            } else {
                assert!(row.iter().all(|&b| b == 0));
            }
        }
        let previous = self.inputs[self.frame];
        self.frame += 1;
        let Some(&next) = self.inputs.get(self.frame) else {
            return DispatchOutcome::Halt;
        };
        // A polling-only game never drains the window queue. Inject just the
        // transitions. Return maps to A after the key query, APP2 aliases B.
        for (i, host) in [0x26, 0x28, 0x25, 0x27, 0x0d, 0xc2].into_iter().enumerate() {
            if (next ^ previous) & (1 << i) == 0 { continue; }
            let vk = gapi::remap_host_key(host, kernel.gapi_keys_queried);
            kernel.pending_input.push_back(if next & (1 << i) != 0 {
                InputEvent::KeyDown { vk }
            } else {
                InputEvent::KeyUp { vk }
            });
        }
        DispatchOutcome::ReturnedR0(1)
    }

    fn call(&mut self, cpu: &mut dyn Cpu, thunk: &Thunk, kernel: &mut KernelState)
            -> Result<DispatchOutcome, KernelError> {
        // Four startup calls, then six polls, BeginDraw and EndDraw per frame.
        let step = self.calls.saturating_sub(4) % 8;
        let slot = if self.calls < 4 { self.calls } else if step < 6 { 6 } else { step - 2 };
        let (dll, name, handler) = HANDLERS[slot];
        assert!(thunk.dll.eq_ignore_ascii_case(dll));
        assert!(matches!(&thunk.binding, ImportBinding::Name(n) if n == name), "{name}");
        assert_eq!(cpu.read_u32_le(thunk.iat_va)?, thunk.thunk_va);
        let mut ctx = CallCtx { cpu, thunk, kernel };
        if slot == 6 {
            assert_eq!(ctx.arg_u32(0)?, u32::from(KEYS[step]));
        }
        let outcome = handler(&mut ctx)?;
        let DispatchOutcome::ReturnedR0(value) = outcome else { panic!("{name}") };
        if slot == 6 {
            assert_eq!((value >> 15) & 1, u32::from((self.inputs[self.frame] >> step) & 1),
                       "frame {} VK {:x}", self.frame, KEYS[step]);
        } else {
            assert_ne!(value, 0, "{name}");
        }
        self.calls += 1;
        Ok(if slot == 5 { self.present(kernel) } else { outcome })
    }
}

#[cfg(not(reborn))]
impl Dispatcher for Session {
    fn dispatch(&mut self, cpu: &mut dyn Cpu, thunk: &Thunk, kernel: &mut KernelState)
            -> Result<DispatchOutcome, KernelError> {
        self.call(cpu, thunk, kernel)
    }
}

fn main() -> anyhow::Result<()> {
    let mut args = std::env::args_os().skip(1);
    let image = pocket_pe::load_file(args.next().expect("DockPush.exe"))?;
    assert_eq!((image.machine, image.subsystem, image.entry_va()), (pocket_pe::machine::ARM, 9, 0x11000));
    assert_eq!(image.imports.len(), HANDLERS.len());
    let inputs = std::fs::read(args.next().expect("input masks"))?;
    assert!(inputs.first() == Some(&0) && inputs.len() <= 128 && inputs.iter().all(|&b| b < 64));
    let capture = BufWriter::new(File::create_new(args.next().expect("new RGB565 file"))?);
    let mut session = Session { inputs, frame: 0, calls: 0, capture };
    let mut cpu = SkyCpu::new()?;
    #[cfg(not(reborn))]
    {
        let mut process = Process::map_into(image, &mut cpu, &|_, _| None, &session)?;
        run_main_loop(&mut cpu, &mut process, &mut session, 32768, 4096)?;
        println!("Pocket PC framebuffer counter {}", process.state.framebuffer.frame_counter);
    }
    #[cfg(reborn)]
    run_reborn(image, &mut cpu, &mut session)?;
    session.capture.flush()?;
    assert_eq!(session.frame, session.inputs.len());
    assert_eq!(session.calls, 4 + 8 * session.frame);
    println!("{} frames, {} key polls, {} calls", session.frame, session.frame * 6, session.calls);
    Ok(())
}
