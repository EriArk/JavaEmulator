// SPDX-License-Identifier: GPL-3.0-only
const RESULT: u32 = 0x12100;
const LENGTH: u32 = 0x51;

fn check_result(bytes: &[u8]) {
    let word = |start| u32::from_le_bytes(bytes[start..start + 4].try_into().unwrap());
    assert_eq!(word(0), 7);
    assert_eq!(word(4), 2);
    assert_eq!(word(8), 42.0f32.to_bits());
    assert_eq!(word(12), 0x12140);
    assert_eq!(word(16), 0xa5a5a5a5);
    assert_eq!(word(0x40), 0xa5a5a5a6);
    assert_eq!(&bytes[0x44..0x50], &[0xa5; 12]);
    assert_eq!(bytes[0x50], 0);
}
