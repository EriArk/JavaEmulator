// SPDX-License-Identifier: GPL-3.0-only
//! Append the generated arm_key_result function and run with rustc --test.
use pocket_kernel::{DispatchOutcome::{self, *}, Thunk};
use pocket_pe::ImportBinding::{self, *};

fn thunk(binding: ImportBinding, friendly: Option<&str>) -> Thunk {
    Thunk {
        thunk_va: 0x70000000, iat_va: 0x13080, dll: "COREDLL.DLL".into(),
        binding, friendly_name: friendly.map(str::to_owned),
    }
}

fn keys() -> impl Iterator<Item = Thunk> {
    [(826, "GetAsyncKeyState"), (860, "GetKeyState")].into_iter().flat_map(|(n, name)| {
        [thunk(Name(name.into()), None), thunk(Ordinal(n), Some(name))]
    })
}

#[test]
fn zero_released_history_and_positive_values_stay_unsigned() {
    for key in keys() {
        // Zero includes a null result. 1 may report a press since the last poll.
        for value in 0..=0x7fff {
            assert_eq!(arm_key_result(&key, ReturnedR0(value)), ReturnedR0(value));
        }
    }
}

#[test]
fn only_sky_extends_bit_15_and_preserves_all_flags() {
    for key in keys() {
        for value in 0x8000..=0xffff {
            let expected = if cfg!(feature = "sky") { value | 0xffff0000 } else { value };
            assert_eq!(arm_key_result(&key, ReturnedR0(value)), ReturnedR0(expected));
        }
    }
}

#[test]
fn unrelated_or_unresolved_imports_keep_the_original_word() {
    let mut other = thunk(Name("GetKeyState".into()), None);
    other.dll = "other.dll".into();
    for call in [other, thunk(Ordinal(826), None), thunk(Name("GetTickCount".into()), None),
                 thunk(Name("GetKeyState".into()), Some("GetTickCount"))] {
        assert_eq!(arm_key_result(&call, ReturnedR0(0x8001)), ReturnedR0(0x8001));
    }
}

#[test]
fn full_words_register_pairs_and_control_flow_are_untouched() {
    for key in keys() {
        for result in [ReturnedR0(0x18000), ReturnedR0(0xffff8001), ReturnedR0(0x80000000),
                       ReturnedR0R1(0x8000, 1), JumpTo(0x8000), Halt, Unimplemented] {
            assert_eq!(arm_key_result(&key, result), result);
        }
    }
}
