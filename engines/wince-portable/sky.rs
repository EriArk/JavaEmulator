// SPDX-License-Identifier: GPL-3.0-only
//! PocketHLE ARM backend. Both pinned CPU traits use the same guest ABI.
//! The C instance owns all pages and hooks. No callback crosses into Rust.

use crate::{regs::ArmReg, Arch, Cpu, CpuError, Prot, StopReason};
use std::ffi::{c_int, c_void};
use std::ptr::NonNull;

#[repr(C)]
#[derive(Default)]
struct Stop {
    address: u32,
    size: u32,
}

type Handle = *mut c_void;

#[link(name = "wince_sky", kind = "static")]
extern "C" {
    fn wce_new() -> Handle;
    fn wce_free(cpu: Handle);
    fn wce_map(cpu: Handle, va: u32, size: u32, prot: u32) -> c_int;
    fn wce_check(cpu: Handle, va: u32, size: u32, required: u32) -> c_int;
    fn wce_read(cpu: Handle, va: u32, dst: *mut u8, size: u32) -> c_int;
    fn wce_write(cpu: Handle, va: u32, src: *const u8, size: u32) -> c_int;
    fn wce_get(cpu: Handle, reg: u32) -> u32;
    fn wce_set(cpu: Handle, reg: u32, value: u32) -> c_int;
    fn wce_hook(cpu: Handle, first: u32, last: u32) -> c_int;
    fn wce_run(cpu: Handle, start: u32, budget: u64, timeout_us: u64, stop: *mut Stop) -> c_int;

    #[cfg(feature = "sky-reborn")]
    fn wce_protect(cpu: Handle, va: u32, size: u32, prot: u32) -> c_int;
    #[cfg(feature = "sky-reborn")]
    fn wce_unmap(cpu: Handle, va: u32, size: u32) -> c_int;
    #[cfg(not(feature = "sky-reborn"))]
    fn wce_make_executable(cpu: Handle, va: u32, size: u32) -> c_int;
}

pub struct SkyCpu {
    handle: NonNull<c_void>,
    requested: bool,
    timeout_us: u64,
    #[cfg(feature = "sky-reborn")]
    fpscr: u32,
}

impl SkyCpu {
    pub fn new() -> Result<Self, CpuError> {
        let handle = NonNull::new(unsafe { wce_new() })
            .ok_or_else(|| CpuError::Backend("SkyEmu allocation failed".into()))?;
        Ok(Self {
            handle,
            requested: false,
            timeout_us: 0,
            #[cfg(feature = "sky-reborn")]
            fpscr: 0,
        })
    }

    fn ptr(&self) -> Handle {
        self.handle.as_ptr()
    }
}

impl Drop for SkyCpu {
    fn drop(&mut self) {
        unsafe { wce_free(self.ptr()) }
    }
}

fn size32(len: usize) -> Result<u32, CpuError> {
    u32::try_from(len).map_err(|_| CpuError::Unsupported("buffer exceeds guest address space"))
}

// Status codes in sky.h. Only wce_run returns an instruction limit or a hook.
fn checked(status: c_int, va: u32, size: u32) -> Result<(), CpuError> {
    match status {
        0 => Ok(()),
        1 => Err(CpuError::BadMemory { va, size }),
        2 => Err(CpuError::Backend("guest memory allocation failed".into())),
        3 => Err(CpuError::Unsupported("invalid ARM state or hook interval")),
        6 => Err(CpuError::Backend(format!("unsupported instruction at 0x{va:08x}"))),
        _ => Err(CpuError::Backend(format!("unexpected SkyEmu status {status}"))),
    }
}

impl Cpu for SkyCpu {
    fn arch(&self) -> Arch {
        Arch::Arm
    }

    fn map_region(&mut self, va: u32, size: u32, prot: Prot) -> Result<(), CpuError> {
        checked(unsafe { wce_map(self.ptr(), va, size, prot.bits()) }, va, size)
    }

    fn write_mem(&mut self, va: u32, data: &[u8]) -> Result<(), CpuError> {
        let size = size32(data.len())?;
        checked(unsafe { wce_write(self.ptr(), va, data.as_ptr(), size) }, va, size)
    }

    fn read_mem(&mut self, va: u32, len: u32) -> Result<Vec<u8>, CpuError> {
        checked(unsafe { wce_check(self.ptr(), va, len, 0) }, va, len)?;
        let mut bytes = Vec::new();
        bytes.try_reserve_exact(len as usize)
            .map_err(|_| CpuError::Backend("guest read allocation failed".into()))?;
        bytes.resize(len as usize, 0);
        self.read_mem_into(va, &mut bytes)?;
        Ok(bytes)
    }

    fn read_mem_into(&mut self, va: u32, dst: &mut [u8]) -> Result<(), CpuError> {
        let size = size32(dst.len())?;
        checked(unsafe { wce_read(self.ptr(), va, dst.as_mut_ptr(), size) }, va, size)
    }

    fn read_reg(&mut self, reg: ArmReg) -> Result<u32, CpuError> {
        Ok(unsafe { wce_get(self.ptr(), reg as u32) })
    }

    fn write_reg(&mut self, reg: ArmReg, value: u32) -> Result<(), CpuError> {
        checked(unsafe { wce_set(self.ptr(), reg as u32, value) }, 0, 0)
    }

    fn add_code_hook(&mut self, va: u32) -> Result<(), CpuError> {
        self.add_code_hook_range(va, va)
    }

    fn add_instruction_hook(&mut self, va: u32) -> Result<(), CpuError> {
        self.add_code_hook(va)
    }

    fn add_code_hook_range(&mut self, lo: u32, hi: u32) -> Result<(), CpuError> {
        checked(unsafe { wce_hook(self.ptr(), lo, hi) }, 0, 0)
    }

    fn request_stop(&mut self) {
        self.requested = true;
    }

    fn run_until_hook(&mut self, start: u32, budget: u64) -> Result<StopReason, CpuError> {
        if std::mem::take(&mut self.requested) {
            return Ok(StopReason::Requested);
        }
        let mut stop = Stop::default();
        match unsafe { wce_run(self.ptr(), start, budget, self.timeout_us, &mut stop) } {
            4 => Ok(StopReason::InstructionLimit),
            5 => Ok(StopReason::Hook(stop.address)),
            rc => {
                checked(rc, stop.address, stop.size)?;
                Err(CpuError::Backend("missing SkyEmu stop reason".into()))
            }
        }
    }

    #[cfg(not(feature = "sky-reborn"))]
    fn flush_instruction_cache(&mut self, va: u32, size: u32) -> Result<(), CpuError> {
        checked(unsafe { wce_make_executable(self.ptr(), va, size) }, va, size)
    }

    #[cfg(feature = "sky-reborn")]
    fn unmap_region(&mut self, va: u32, size: u32) -> Result<(), CpuError> {
        checked(unsafe { wce_unmap(self.ptr(), va, size) }, va, size)
    }

    #[cfg(feature = "sky-reborn")]
    fn protect_region(&mut self, va: u32, size: u32, prot: Prot) -> Result<(), CpuError> {
        checked(unsafe { wce_protect(self.ptr(), va, size, prot.bits()) }, va, size)
    }

    #[cfg(feature = "sky-reborn")]
    fn check_guest_access(&self, va: u32, len: u32, required: Prot) -> Result<(), CpuError> {
        checked(unsafe { wce_check(self.ptr(), va, len, required.bits()) }, va, len)
    }

    #[cfg(feature = "sky-reborn")]
    fn set_slice_timeout_us(&mut self, us: u64) -> Result<(), CpuError> {
        self.timeout_us = us;
        Ok(())
    }

    #[cfg(feature = "sky-reborn")]
    fn read_fpscr(&mut self) -> Result<u32, CpuError> {
        Ok(self.fpscr)
    }

    #[cfg(feature = "sky-reborn")]
    fn write_fpscr(&mut self, value: u32) -> Result<(), CpuError> {
        self.fpscr = value;
        Ok(())
    }
}
