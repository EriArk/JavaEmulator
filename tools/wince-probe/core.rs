// SPDX-License-Identifier: GPL-3.0-only
//! Exercise the real WinCeDispatcher and Emulator on a full builder.
use pocket_core::Emulator;
include!("../sky_checks.rs");

fn main() -> anyhow::Result<()> {
    let path = std::env::args_os().nth(1).expect("Pass a generated PE");
    let mut emulator = Emulator::with_sky_cpu()?;
    emulator.max_slices = 128;
    emulator.instruction_budget_per_slice = 1;
    let process = emulator.load_pe(&path)?;
    assert_eq!(process.image.imports.len(), 4);
    emulator.run()?;
    check_result(&emulator.read_guest_memory(RESULT, LENGTH)?);
    println!("{path:?} passed pocket-core/sky and WinCeDispatcher");
    Ok(())
}
