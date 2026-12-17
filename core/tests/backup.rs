use muna_core::{backup, records};
use std::time::{Duration, Instant};

const PASSWORD: &[u8] = b"synthetic password";

/// Synthetic records only, migrated to a valid v2 document.
fn document() -> Vec<u8> {
    records::migrate(
        br#"[{"name":"Synthetic","birthday":"2000-02-29","notes":"synthetic"},{"title":"Event","date":"2024-03-02"}]"#,
        0,
    )
    .unwrap()
}

#[test]
fn round_trip_and_header_layout() {
    let doc = document();
    let file = backup::seal(&doc, PASSWORD).unwrap();
    assert_eq!(file.len(), doc.len() + 62);
    assert_eq!(&file[0..4], b"MUNA");
    assert_eq!(file[4], 1);
    assert_eq!(file[5], 1);
    assert_eq!(u32::from_le_bytes(file[6..10].try_into().unwrap()), 65_536);
    assert_eq!(u32::from_le_bytes(file[10..14].try_into().unwrap()), 3);
    assert_eq!(u32::from_le_bytes(file[14..18].try_into().unwrap()), 1);
    assert_eq!(backup::open(&file, PASSWORD).unwrap(), doc);
    // Fresh salt and nonce on every seal.
    assert_ne!(file, backup::seal(&doc, PASSWORD).unwrap());
}

#[test]
fn wrong_password_rejected() {
    let file = backup::seal(&document(), PASSWORD).unwrap();
    assert!(backup::open(&file, b"wrong password").is_none());
}

#[test]
fn bit_flips_rejected() {
    let file = backup::seal(&document(), PASSWORD).unwrap();
    // Magic, version, kdf, m_cost, salt, nonce, ciphertext, tag.
    for pos in [0, 4, 5, 6, 18, 34, 46, file.len() - 1] {
        let mut damaged = file.clone();
        damaged[pos] ^= 1;
        assert!(backup::open(&damaged, PASSWORD).is_none(), "pos {pos}");
    }
}

#[test]
fn truncation_rejected() {
    let file = backup::seal(&document(), PASSWORD).unwrap();
    for cut in [0, 1, 4, 45, 46, 61, file.len() - 1] {
        assert!(backup::open(&file[..cut], PASSWORD).is_none(), "cut {cut}");
    }
}

#[test]
fn bad_magic_version_kdf_rejected() {
    let base = backup::seal(&document(), PASSWORD).unwrap();
    let mut file = base.clone();
    file[0..4].copy_from_slice(b"XXXX");
    assert!(backup::open(&file, PASSWORD).is_none());
    let mut file = base.clone();
    file[4] = 2;
    assert!(backup::open(&file, PASSWORD).is_none());
    let mut file = base.clone();
    file[5] = 0;
    assert!(backup::open(&file, PASSWORD).is_none());
}

#[test]
fn out_of_bounds_kdf_params_rejected_before_deriving() {
    let base = backup::seal(&document(), PASSWORD).unwrap();
    for (offset, value) in [
        (6, 7_u32),
        (6, 262_145),
        (10, 0),
        (10, 11),
        (14, 0),
        (14, 5),
    ] {
        let mut file = base.clone();
        file[offset..offset + 4].copy_from_slice(&value.to_le_bytes());
        let start = Instant::now();
        assert!(backup::open(&file, PASSWORD).is_none());
        assert!(
            start.elapsed() < Duration::from_secs(1),
            "offset {offset} value {value} took too long"
        );
    }
}

#[test]
fn password_length_bounds() {
    let doc = document();
    for len in [0, 7, 129, 256] {
        assert!(backup::seal(&doc, &vec![b'x'; len]).is_none(), "len {len}");
    }
    let short = vec![b'x'; 8];
    let long = vec![b'x'; 128];
    let file = backup::seal(&doc, &short).unwrap();
    assert_eq!(backup::open(&file, &short).unwrap(), doc);
    assert!(backup::open(&file, &vec![b'x'; 7]).is_none());
    assert!(backup::open(&file, &vec![b'x'; 129]).is_none());
    let file = backup::seal(&doc, &long).unwrap();
    assert_eq!(backup::open(&file, &long).unwrap(), doc);
}

#[test]
fn oversized_file_rejected_before_allocating() {
    let file = vec![0_u8; backup::MAX_FILE + 1];
    let start = Instant::now();
    assert!(backup::open(&file, PASSWORD).is_none());
    assert!(start.elapsed() < Duration::from_secs(1));
}

#[test]
fn seal_rejects_invalid_document() {
    assert!(backup::seal(b"not a vault", PASSWORD).is_none());
    assert!(backup::seal(br#"{"version":3,"nextId":1,"records":[]}"#, PASSWORD).is_none());
}

#[test]
fn empty_vault_round_trip() {
    let doc = records::migrate(b"[]", 0).unwrap();
    let file = backup::seal(&doc, PASSWORD).unwrap();
    assert_eq!(file.len(), doc.len() + 62);
    assert_eq!(backup::open(&file, PASSWORD).unwrap(), doc);
}

#[test]
#[ignore = "host timings; run with -- --ignored --nocapture"]
fn default_parameter_timings() {
    let doc = document();
    let start = Instant::now();
    let file = backup::seal(&doc, PASSWORD).unwrap();
    let seal_ms = start.elapsed().as_secs_f64() * 1000.0;
    let start = Instant::now();
    let opened = backup::open(&file, PASSWORD).unwrap();
    let open_ms = start.elapsed().as_secs_f64() * 1000.0;
    assert_eq!(opened, doc);
    println!(
        "backup seal {seal_ms:.1} ms, open {open_ms:.1} ms \
         (argon2id m=65536 KiB t=3 p=1, {} byte document)",
        doc.len()
    );
}
